package ir.muse.app.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import ir.muse.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionTag: String,
    val apkUrl: String,
    val releaseNotes: String,
)

object AppUpdater {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/mmk31585/android-music/releases/latest"

    /**
     * Checks GitHub Releases for a newer signed APK version.
     * Silently returns null if offline, up to date, or rate-limited.
     */
    suspend fun checkForUpdate(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MUSE-Android/${BuildConfig.VERSION_NAME}")
            }
            val body = try {
                if (conn.responseCode !in 200..299) return@withContext null
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }

            val root = Json.parseToJsonElement(body).jsonObject
            val tag = root["tag_name"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (tag.isBlank() || !isNewerVersion(tag, BuildConfig.VERSION_NAME)) {
                return@withContext null
            }

            val assets = root["assets"]?.jsonArray ?: return@withContext null
            val apkAsset = assets.firstOrNull { elem ->
                val name = elem.jsonObject["name"]?.jsonPrimitive?.content?.lowercase().orEmpty()
                name.endsWith(".apk")
            }?.jsonObject ?: return@withContext null

            val apkUrl = apkAsset["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
            if (apkUrl.isBlank()) return@withContext null

            val notes = root["body"]?.jsonPrimitive?.content?.trim().orEmpty().take(360)
            AppUpdateInfo(
                versionTag = tag,
                apkUrl = apkUrl,
                releaseNotes = notes,
            )
        }.getOrNull()
    }

    /**
     * Downloads the APK into cacheDir/updates/ with buffered 64KB streaming
     * and throttled progress callbacks (at most every 120ms or 1% step) so
     * the IO thread never stalls waiting on main-thread Compose recompositions.
     * Reuses a complete cached APK if the file size already matches.
     */
    suspend fun downloadApk(
        context: Context,
        update: AppUpdateInfo,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeTag = update.versionTag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dest = File(dir, "MUSE-$safeTag.apk")

        // Clean stale APKs for other versions only
        dir.listFiles()?.forEach { old ->
            if (old.isFile && old.name != dest.name && !old.name.endsWith(".part")) {
                old.delete()
            }
        }

        val conn = (URL(update.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 30000
            instanceFollowRedirects = true
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", "MUSE-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (conn.responseCode !in 200..299) {
                error("دانلود نسخه جدید ناموفق بود (HTTP ${conn.responseCode})")
            }
            val total = conn.contentLengthLong

            // Reuse already downloaded APK if size matches Content-Length exactly
            if (total > 0L && dest.exists() && dest.length() == total) {
                withContext(Dispatchers.Main) { onProgress(1f) }
                return@withContext dest
            }

            val partFile = File(dir, "MUSE-$safeTag.apk.part")
            var downloaded = 0L
            var lastReportMs = 0L
            var lastPercent = -1

            BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                BufferedOutputStream(FileOutputStream(partFile), 64 * 1024).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0L) {
                            val fraction = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            val percent = (fraction * 100).toInt()
                            val nowMs = System.currentTimeMillis()
                            if (percent != lastPercent && (nowMs - lastReportMs >= 120L || percent == 100)) {
                                lastPercent = percent
                                lastReportMs = nowMs
                                withContext(Dispatchers.Main) { onProgress(fraction) }
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (dest.exists()) dest.delete()
            if (!partFile.renameTo(dest)) {
                partFile.copyTo(dest, overwrite = true)
                partFile.delete()
            }

            withContext(Dispatchers.Main) { onProgress(1f) }
            dest
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Launches Android's package installer for the downloaded APK.
     * On Android 8+, prompts the user to allow installs from this source if needed.
     */
    fun installApk(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(installIntent)
            true
        }.getOrDefault(false)
    }

    internal fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteTag)
        val currentParts = parseVersionParts(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return cleaned.split(".").map { it.toIntOrNull() ?: 0 }
    }
}
