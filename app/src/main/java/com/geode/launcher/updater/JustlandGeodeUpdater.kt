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
 * Installs the JustLand-hosted Geode loader instead of the upstream GitHub release.
 *
 * Archive layout (<version>.geode, a zip):
 *   Geode.android32.so, Geode.android64.so, Geode.dll, resources/...
 *
 * The loader for this device's ABI goes to filesDir/launcher/, which is where
 * GeometryDashActivity.loadExternalGeode looks first. resources/ goes to the
 * same directory the upstream updater uses for the loader's resources.
 */
object JustlandGeodeUpdater {
    suspend fun fetchLatestVersion(httpClient: OkHttpClient): Int {
        val request = Request.Builder()
            .url(Constants.GEODE_LATEST_VERSION_URL)
            .build()

        return httpClient.newCall(request).executeAsync().use { response ->
            if (!response.isSuccessful) {
                throw IOException("latestVersion.txt returned HTTP ${response.code}")
            }

            response.body.string().trim().toIntOrNull()
                ?: throw IOException("latestVersion.txt does not contain a version code")
        }
    }

    fun installedFile(context: Context): File {
        return File(File(context.filesDir, "launcher"), LaunchUtils.geodeFilename)
    }

    fun installedVersion(context: Context): Int {
        val stored = PreferenceUtils.get(context).getInt(PreferenceUtils.Key.JUSTLAND_GEODE_VERSION)
        return maxOf(Constants.BAKED_GEODE_VERSION, stored)
    }

    /**
     * True when there is no loader on disk yet (the APK doesn't contain one, so the
     * first launch always downloads) or when the CDN publishes a newer version.
     */
    fun needsUpdate(context: Context, latest: Int): Boolean {
        return !installedFile(context).exists() || latest > installedVersion(context)
    }

    suspend fun download(
        context: Context,
        httpClient: OkHttpClient,
        version: Int,
        onProgress: ProgressCallback?
    ) {
        val launcherDir = File(context.filesDir, "launcher")
        launcherDir.mkdirs()

        val archive = File(launcherDir, "download-$version.geode.tmp")
        try {
            DownloadUtils.downloadFile(
                httpClient,
                "${Constants.GEODE_CDN_BASE}/$version.geode",
                archive,
                onProgress
            )

            extract(context, archive)
        } finally {
            archive.delete()
        }
    }

    private fun extract(context: Context, archive: File) {
        ZipFile(archive).use { zip ->
            val geodeName = LaunchUtils.geodeFilename
            val geodeEntry = zip.getEntry(geodeName)
                ?: throw IOException("$geodeName is missing from the Geode archive")

            // write to a temp name first so a failed copy never leaves a half-written loader
            val target = installedFile(context)
            val tmpTarget = File(target.parentFile, "$geodeName.tmp")
            zip.getInputStream(geodeEntry).use { input ->
                tmpTarget.outputStream().use { input.copyTo(it) }
            }

            if (!tmpTarget.renameTo(target)) {
                tmpTarget.copyTo(target, overwrite = true)
                tmpTarget.delete()
            }

            extractResources(context, zip)
        }
    }

    private fun extractResources(context: Context, zip: ZipFile) {
        val finalDir = LaunchUtils.getGeodeResourcesDirectory(context)
        finalDir.parentFile?.mkdirs()

        val tmpDir = File(finalDir.parentFile, "tmp-justland-geode.loader")
        tmpDir.deleteRecursively()
        tmpDir.mkdirs()

        val tmpCanonical = tmpDir.canonicalPath + File.separator
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory || !entry.name.startsWith("resources/")) continue

            val target = File(tmpDir, entry.name.removePrefix("resources/"))
            // refuse entries that would escape the resources directory
            if (!target.canonicalPath.startsWith(tmpCanonical)) {
                throw IOException("unsafe path in Geode archive: ${entry.name}")
            }

            target.parentFile?.mkdirs()
            zip.getInputStream(entry).use { input ->
                target.outputStream().use { input.copyTo(it) }
            }
        }

        finalDir.deleteRecursively()
        if (!tmpDir.renameTo(finalDir)) {
            tmpDir.copyRecursively(finalDir, overwrite = true)
            tmpDir.deleteRecursively()
        }
    }
}
