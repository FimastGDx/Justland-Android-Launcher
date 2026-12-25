package com.geode.launcher.utils

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * Minimal ZIP reader for the launcher.
 *
 * Geode 6.1 packages may use Zstandard (method 93) for binaries and resources, which
 * android's java.util.zip.ZipFile rejects even though the Geode loader reads them fine.
 * mod.json is still deflated, so it is read straight from the central directory without
 * validating every entry in the archive.
 */
object GeodeArchive {
    private const val CENTRAL_SIGNATURE = 0x02014b50
    private const val LOCAL_SIGNATURE = 0x04034b50
    private const val METHOD_STORED = 0
    private const val METHOD_DEFLATED = 8
    private const val MAX_EOCD_SEARCH = 22 + 0xffff
    private const val MAX_METADATA_SIZE = 1024 * 1024

    private data class Entry(
        val method: Int,
        val compressedSize: Int,
        val uncompressedSize: Int,
        val crc32: Long,
        val localHeaderOffset: Long,
    )

    fun readModJson(file: File): String? {
        return try {
            readEntry(file, "mod.json")?.toString(Charsets.UTF_8)
        } catch (_: IOException) {
            null
        } catch (_: DataFormatException) {
            null
        }
    }

    fun readModVersion(file: File): String? {
        val json = readModJson(file) ?: return null
        return try {
            Json.parseToJsonElement(json).jsonObject["version"]?.jsonPrimitive?.content
                ?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun isValidMod(file: File): Boolean {
        if (!file.isFile) return false
        val json = readModJson(file) ?: return false
        return try {
            val obj = Json.parseToJsonElement(json).jsonObject
            !obj["id"]?.jsonPrimitive?.content.isNullOrBlank() ||
                !obj["version"]?.jsonPrimitive?.content.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun readEntry(file: File, name: String): ByteArray? {
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            if (length < 22) return null

            val tailLen = minOf(length, MAX_EOCD_SEARCH.toLong()).toInt()
            val tailStart = length - tailLen
            val tail = ByteArray(tailLen)
            raf.seek(tailStart)
            raf.readFully(tail)

            val eocdIndex = findEocd(tail) ?: return null
            val eocd = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
            val totalEntries = eocd.getShort(eocdIndex + 10).toInt() and 0xffff
            val centralOffset = eocd.getInt(eocdIndex + 16).toLong() and 0xffffffffL
            if (centralOffset < 0 || centralOffset >= length) return null

            raf.seek(centralOffset)
            val header = ByteArray(46)
            for (i in 0 until totalEntries) {
                raf.readFully(header)
                val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                if (buf.getInt(0) != CENTRAL_SIGNATURE) return null

                val method = buf.getShort(10).toInt() and 0xffff
                val crc = buf.getInt(16).toLong() and 0xffffffffL
                val compressedSize = buf.getInt(20).toLong() and 0xffffffffL
                val uncompressedSize = buf.getInt(24).toLong() and 0xffffffffL
                val nameLen = buf.getShort(28).toInt() and 0xffff
                val extraLen = buf.getShort(30).toInt() and 0xffff
                val commentLen = buf.getShort(32).toInt() and 0xffff
                val localHeaderOffset = buf.getInt(42).toLong() and 0xffffffffL

                val nameBytes = ByteArray(nameLen)
                raf.readFully(nameBytes)
                val entryName = String(nameBytes, Charsets.UTF_8)
                raf.seek(raf.filePointer + extraLen + commentLen)

                if (entryName != name) continue

                val entry = Entry(
                    method = method,
                    compressedSize = compressedSize.toInt(),
                    uncompressedSize = uncompressedSize.toInt(),
                    crc32 = crc,
                    localHeaderOffset = localHeaderOffset,
                )
                return readEntryData(raf, length, entry)
            }
        }
        return null
    }

    private fun readEntryData(raf: RandomAccessFile, fileLength: Long, entry: Entry): ByteArray? {
        if (entry.method != METHOD_STORED && entry.method != METHOD_DEFLATED) return null
        if (entry.compressedSize < 0 || entry.uncompressedSize < 0) return null
        if (entry.uncompressedSize > MAX_METADATA_SIZE) return null
        if (entry.localHeaderOffset < 0 || entry.localHeaderOffset >= fileLength) return null

        raf.seek(entry.localHeaderOffset)
        val local = ByteArray(30)
        raf.readFully(local)
        val lbuf = ByteBuffer.wrap(local).order(ByteOrder.LITTLE_ENDIAN)
        if (lbuf.getInt(0) != LOCAL_SIGNATURE) return null

        val localNameLen = lbuf.getShort(26).toInt() and 0xffff
        val localExtraLen = lbuf.getShort(28).toInt() and 0xffff
        val dataStart = entry.localHeaderOffset + 30 + localNameLen + localExtraLen
        if (dataStart < 0 || dataStart + entry.compressedSize > fileLength) return null

        raf.seek(dataStart)
        val compressed = ByteArray(entry.compressedSize)
        raf.readFully(compressed)

        val data = when (entry.method) {
            METHOD_STORED -> {
                if (entry.uncompressedSize != entry.compressedSize) return null
                compressed
            }
            else -> inflate(compressed, entry.uncompressedSize) ?: return null
        }

        val crc32 = CRC32()
        crc32.update(data)
        if (crc32.value != entry.crc32) return null

        return data
    }

    private fun inflate(data: ByteArray, expectedSize: Int): ByteArray? {
        if (expectedSize == 0) return ByteArray(0)
        val inflater = Inflater(true) // zip entries use raw deflate
        try {
            inflater.setInput(data)
            val out = ByteArray(expectedSize)
            var offset = 0
            while (offset < expectedSize) {
                val count = inflater.inflate(out, offset, expectedSize - offset)
                if (count == 0) {
                    if (inflater.finished()) break
                    if (inflater.needsInput() || inflater.needsDictionary()) return null
                    break
                }
                offset += count
            }
            return if (offset == expectedSize) out else null
        } finally {
            inflater.end()
        }
    }

    private fun findEocd(tail: ByteArray): Int? {
        for (i in tail.size - 22 downTo 0) {
            if (tail[i].toInt() and 0xff == 0x50 &&
                tail[i + 1].toInt() and 0xff == 0x4b &&
                tail[i + 2].toInt() and 0xff == 0x05 &&
                tail[i + 3].toInt() and 0xff == 0x06
            ) {
                val commentLen = (tail[i + 20].toInt() and 0xff) or
                    ((tail[i + 21].toInt() and 0xff) shl 8)
                if (i + 22 + commentLen <= tail.size) return i
            }
        }
        return null
    }
}
