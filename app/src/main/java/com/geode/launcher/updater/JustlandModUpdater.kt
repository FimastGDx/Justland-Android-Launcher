package com.geode.launcher.updater

import android.content.Context
import com.geode.launcher.utils.Constants
import com.geode.launcher.utils.DownloadUtils
import com.geode.launcher.utils.LaunchUtils
import com.geode.launcher.utils.PreferenceUtils
import com.geode.launcher.utils.ProgressCallback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.coroutines.executeAsync
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * Keeps the mandatory JustLand mod (fimastgd.justland) up to date from JustLand's CDN.
 *
 * latestVersion.txt holds a version code; <code>.geode in the same directory is the mod
 * archive. It is installed into the profile's Geode mods directory and loaded by the
 * mandatory-mod logic in the JustLand loader.
 */
object JustlandModUpdater {
    const val MOD_FILENAME = "fimastgd.justland.geode"
    private const val VERSION_FILENAME = ".fimastgd.justland.version"

    suspend fun fetchLatestVersion(httpClient: OkHttpClient): Int {
        val request = Request.Builder()
            .url(Constants.JUSTLAND_MOD_LATEST_VERSION_URL)
            .build()

        return httpClient.newCall(request).executeAsync().use { response ->
            if (!response.isSuccessful) {
                throw IOException("justlandmod latestVersion.txt returned HTTP ${response.code}")
            }

            response.body.string().trim().toIntOrNull()
                ?: throw IOException("justlandmod latestVersion.txt does not contain a version code")
        }
    }

    fun modsDirectory(context: Context): File {
        return File(LaunchUtils.getBaseDirectory(context), "game/geode/mods")
    }

    fun installedFile(context: Context): File {
        return File(modsDirectory(context), MOD_FILENAME)
    }

    private fun versionFile(context: Context): File {
        return File(modsDirectory(context), VERSION_FILENAME)
    }

    fun isValidMod(file: File): Boolean {
        if (!file.exists()) return false
        return try {
            ZipFile(file).use { zip -> zip.getEntry("mod.json") != null }
        } catch (_: IOException) {
            false
        }
    }

    /** Remembers which CDN version code is installed, both in the mods dir and in preferences. */
    fun recordInstalledVersion(context: Context, version: Int) {
        try {
            versionFile(context).writeText(version.toString())
        } catch (_: IOException) {
            // the preference below is still a valid fallback
        }
        PreferenceUtils.get(context).setInt(PreferenceUtils.Key.JUSTLAND_MOD_VERSION, version)
    }

    fun installedVersion(context: Context): Int {
        val fromFile = try {
            versionFile(context).takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull() ?: 0
        } catch (_: IOException) {
            0
        }
        val fromPrefs = PreferenceUtils.get(context).getInt(PreferenceUtils.Key.JUSTLAND_MOD_VERSION)
        return maxOf(fromFile, fromPrefs)
    }

    fun needsUpdate(context: Context, latest: Int): Boolean {
        return !installedFile(context).exists() || latest > installedVersion(context)
    }

    suspend fun download(
        context: Context,
        httpClient: OkHttpClient,
        version: Int,
        onProgress: ProgressCallback?
    ) {
        val modsDir = modsDirectory(context)
        modsDir.mkdirs()

        val tmpFile = File(modsDir, ".download-justland-$version.tmp")
        try {
            DownloadUtils.downloadFile(
                httpClient,
                "${Constants.JUSTLAND_MOD_CDN_BASE}/$version.geode",
                tmpFile,
                onProgress
            )

            // only replace the working mod with something that is actually a Geode mod archive
            ZipFile(tmpFile).use { zip ->
                if (zip.getEntry("mod.json") == null) {
                    throw IOException("mod.json is missing from the JustLand mod archive")
                }
            }

            val target = installedFile(context)
            if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
            }

            recordInstalledVersion(context, version)
        } finally {
            tmpFile.delete()
        }
    }
}
