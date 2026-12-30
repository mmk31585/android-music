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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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

    private class InvalidUpdateApkException(message: String) : IllegalStateException(message)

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

            val root = Json.parseToJsonElement(body) as? JsonObject ?: return@withContext null
            val tag = (root["tag_name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (tag.isBlank() || !isNewerVersion(tag, BuildConfig.VERSION_NAME)) {
                return@withContext null
            }

            val assets = root["assets"] as? JsonArray ?: return@withContext null
            val expectedApkName = "MUSE-$tag.apk"
            val apkAsset = assets.firstOrNull { elem ->
                val obj = elem as? JsonObject ?: return@firstOrNull false
                val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.lowercase().orEmpty()
                name == expectedApkName.lowercase()
            } as? JsonObject ?: return@withContext null

            val apkUrl = (apkAsset["browser_download_url"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (apkUrl.isBlank()) return@withContext null

            val notes = (root["body"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().take(360)
            AppUpdateInfo(
                versionTag = tag,
                apkUrl = apkUrl,
                releaseNotes = notes,
            )
        }.getOrNull()
    }

    /**
     * Downloads the APK into cacheDir/updates/ with a 256KB buffer, HTTP Range
     * resume on flaky mobile connections, and automatic retry (up to 3 attempts).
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
        val partFile = File(dir, "MUSE-$safeTag.apk.part")

        // Clean stale APKs for other versions only
        dir.listFiles()?.forEach { old ->
            if (old.isFile && old.name != dest.name && old.name != partFile.name) {
                old.delete()
            }
        }

        val maxAttempts = 3
        var lastError: Exception? = null

        for (attempt in 1..maxAttempts) {
            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val conn = openFollowingRedirects(update.apkUrl, existingBytes)
            try {
                val code = conn.responseCode
                if (code !in 200..299 && code != HttpURLConnection.HTTP_PARTIAL) {
                    if (code == 416 && existingBytes > 0L) {
                        // Range not satisfiable — restart cleanly
                        partFile.delete()
                        continue
                    }
                    error("دانلود نسخه جدید ناموفق بود (HTTP $code)")
                }

                val isResumed = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
                val remaining = conn.contentLengthLong
                val total = if (remaining > 0L) {
                    if (isResumed) existingBytes + remaining else remaining
                } else {
                    -1L
                }

                // Reuse already completed APK if size matches Content-Length exactly
                if (total > 0L && dest.exists() && dest.length() == total) {
                    try {
                        validateDownloadedApk(context, dest, update)
                    } catch (e: InvalidUpdateApkException) {
                        dest.delete()
                        throw e
                    }
                    withContext(Dispatchers.Main) { onProgress(1f) }
                    return@withContext dest
                }

                var downloaded = if (isResumed) existingBytes else 0L
                var lastReportMs = 0L
                var lastPercent = -1

                val outStream = FileOutputStream(partFile, isResumed)
                BufferedInputStream(conn.inputStream, 256 * 1024).use { input ->
                    BufferedOutputStream(outStream, 256 * 1024).use { output ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                val fraction = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                val percent = (fraction * 100).toInt()
                                val nowMs = System.currentTimeMillis()
                                if (percent != lastPercent && (nowMs - lastReportMs >= 100L || percent == 100)) {
                                    lastPercent = percent
                                    lastReportMs = nowMs
                                    withContext(Dispatchers.Main) { onProgress(fraction) }
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (total > 0L && downloaded < total) {
                    throw java.io.IOException("دانلود ناقص بود ($downloaded از $total بایت)")
                }

                validateDownloadedApk(context, partFile, update)
                if (dest.exists()) dest.delete()
                if (!partFile.renameTo(dest)) {
                    partFile.copyTo(dest, overwrite = true)
                    partFile.delete()
                }

                withContext(Dispatchers.Main) { onProgress(1f) }
                return@withContext dest
            } catch (e: Exception) {
                lastError = e
                if (e is InvalidUpdateApkException || attempt == maxAttempts) break
            } finally {
                conn.disconnect()
            }
        }

        throw lastError ?: IllegalStateException("دانلود نسخه جدید ناموفق بود.")
    }

    private fun validateDownloadedApk(context: Context, apkFile: File, update: AppUpdateInfo) {
        val apkInfo = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            ?: throw InvalidUpdateApkException("فایل دانلودشده یک بسته نصب معتبر اندروید نیست.")
        val expectedVersion = update.versionTag.removePrefix("v").removePrefix("V")
        if (apkInfo.packageName != context.packageName) {
            throw InvalidUpdateApkException("بسته دانلودشده متعلق به برنامه MUSE نیست.")
        }
        if (apkInfo.versionName != expectedVersion) {
            throw InvalidUpdateApkException("نسخه فایل دانلودشده با نسخه انتشار ${update.versionTag} مطابقت ندارد.")
        }

        val installedInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val installedVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installedInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            installedInfo.versionCode.toLong()
        }
        val downloadedVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            apkInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            apkInfo.versionCode.toLong()
        }
        if (downloadedVersionCode <= installedVersionCode) {
            throw InvalidUpdateApkException("فایل نسخه ${update.versionTag} قدیمی‌تر از نسخه نصب‌شده است.")
        }
    }

    private fun openFollowingRedirects(initialUrl: String, rangeStart: Long): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 20000
                instanceFollowRedirects = false
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "MUSE-Android/${BuildConfig.VERSION_NAME}")
                if (rangeStart > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStart-")
                }
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) error("آدرس تغییر مسیر دانلود نامعتبر است.")
                currentUrl = URL(URL(currentUrl), next).toString()
            } else {
                return conn
            }
        }
        error("تعداد تغییر مسیرهای دانلود بیش از حد مجاز بود.")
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
