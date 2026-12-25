package com.geode.launcher.updater

import android.content.Context
import com.geode.launcher.utils.Constants
import com.geode.launcher.utils.DownloadUtils
import com.geode.launcher.utils.LaunchUtils
import com.geode.launcher.utils.PreferenceUtils
import com.geode.launcher.utils.ProgressCallback
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.okio.decodeFromBufferedSource
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.coroutines.executeAsync
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * Keeps the mandatory Node IDs mod (geode.node-ids) up to date from the official Geode index.
 *
 * The index returns the latest version, its archive download link and SHA-256 hash. The
 * archive is installed into the profile's Geode mods directory and loaded by the
 * mandatory-mod logic in the JustLand loader.
 */
object NodeIdsUpdater {
    const val MOD_FILENAME = "geode.node-ids.geode"

    data class LatestVersion(
        val version: String,
        val downloadUrl: String,
        val hash: String? = null,
    )

    @Serializable
    private data class Payload(
        val version: String? = null,
        @SerialName("download_link")
        val downloadLink: String? = null,
        val hash: String? = null,
    )

    @Serializable
    private data class Response(
        val payload: Payload? = null,
        val error: String? = null,
    )

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun fetchLatestVersion(httpClient: OkHttpClient): LatestVersion {
        val request = Request.Builder()
            .url(Constants.NODE_IDS_LATEST_VERSION_URL)
            .build()

        return httpClient.newCall(request).executeAsync().use { response ->
            if (!response.isSuccessful) {
                throw IOException("node-ids latest version returned HTTP ${response.code}")
            }

            val format = Json {
                ignoreUnknownKeys = true
            }
            val body = format.decodeFromBufferedSource<Response>(response.body.source())
            val payload = body.payload
                ?: throw IOException("node-ids latest version returned an error: ${body.error}")

            val version = payload.version
            val downloadUrl = payload.downloadLink
            if (version.isNullOrBlank() || downloadUrl.isNullOrBlank()) {
                throw IOException("node-ids latest version response is missing version or download link")
            }

            LatestVersion(version, downloadUrl, payload.hash)
        }
    }

    fun modsDirectory(context: Context): File {
        return File(LaunchUtils.getBaseDirectory(context), "game/geode/mods")
    }

    fun installedFile(context: Context): File {
        return File(modsDirectory(context), MOD_FILENAME)
    }

    fun isValidMod(file: File): Boolean {
        if (!file.exists()) return false
        return try {
            ZipFile(file).use { zip -> zip.getEntry("mod.json") != null }
        } catch (_: IOException) {
            false
        }
    }

    /** Reads the version from the installed archive's mod.json, falling back to preferences. */
    fun installedVersion(context: Context): String {
        val file = installedFile(context)
        if (file.exists()) {
            try {
                ZipFile(file).use { zip ->
                    val entry = zip.getEntry("mod.json")
                    if (entry != null) {
                        val text = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                        val version = Json.parseToJsonElement(text)
                            .jsonObject["version"]?.jsonPrimitive?.content
                        if (!version.isNullOrBlank()) return version
                    }
                }
            } catch (_: Exception) {
                // fall back to the stored preference below
            }
        }
        return PreferenceUtils.get(context).getString(PreferenceUtils.Key.NODE_IDS_VERSION) ?: ""
    }

    /** Compares dotted version strings ("1.25.1", "v1.25.0"). Returns <0, 0 or >0. */
    fun compareVersions(a: String, b: String): Int {
        fun parts(value: String): List<Int?> {
            return value.trim().removePrefix("v").removePrefix("V")
                .split('.')
                .map { it.toIntOrNull() }
        }

        val left = parts(a)
        val right = parts(b)
        val size = maxOf(left.size, right.size)
        for (i in 0 until size) {
            val l = left.getOrNull(i) ?: 0
            val r = right.getOrNull(i) ?: 0
            when {
                l == null && r == null -> return a.compareTo(b)
                l == null -> return -1
                r == null -> return 1
                l != r -> return l.compareTo(r)
            }
        }
        return 0
    }

    fun needsUpdate(context: Context, latest: String): Boolean {
        if (!installedFile(context).exists()) return true
        val installed = installedVersion(context)
        return installed.isBlank() || compareVersions(latest, installed) > 0
    }

    suspend fun download(
        context: Context,
        httpClient: OkHttpClient,
        latest: LatestVersion,
        onProgress: ProgressCallback?,
    ) {
        val modsDir = modsDirectory(context)
        modsDir.mkdirs()

        val tmpFile = File(modsDir, ".download-node-ids-${latest.version}.tmp")
        try {
            val hash = DownloadUtils.downloadFile(
                httpClient,
                latest.downloadUrl,
                tmpFile,
                onProgress,
            )

            if (!latest.hash.isNullOrBlank() && !hash.equals(latest.hash, ignoreCase = true)) {
                throw IOException("Node IDs archive hash mismatch: expected ${latest.hash}, got $hash")
            }

            // only replace the working mod with something that is actually a Geode mod archive
            ZipFile(tmpFile).use { zip ->
                if (zip.getEntry("mod.json") == null) {
                    throw IOException("mod.json is missing from the Node IDs archive")
                }
            }

            val target = installedFile(context)
            if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
            }

            PreferenceUtils.get(context).setString(PreferenceUtils.Key.NODE_IDS_VERSION, latest.version)
        } finally {
            tmpFile.delete()
        }
    }
}
