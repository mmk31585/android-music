package ir.muse.app.core.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import ir.muse.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class AppUpdateInfo(
    val versionTag: String,
    val apkUrl: String,
    val releaseNotes: String,
    val expectedSizeBytes: Long = -1L,
)

object AppUpdater {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/mmk31585/android-music/releases/latest"
    private const val MAX_DOWNLOAD_ATTEMPTS = 3
    private const val IO_BUFFER_BYTES = 64 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private class InvalidUpdateApkException(message: String) : IllegalStateException(message)

    /**
     * Checks GitHub Releases for a newer signed APK version.
     * Silently returns null if offline, up to date, or rate-limited.
     */
    suspend fun checkForUpdate(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "MUSE-Android/${BuildConfig.VERSION_NAME}")
                .build()

            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@withContext null

            val root = json.parseToJsonElement(body) as? JsonObject ?: return@withContext null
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

            val assetSize = (apkAsset["size"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0L } ?: -1L
            val notes = (root["body"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().take(360)
            AppUpdateInfo(
                versionTag = tag,
                apkUrl = apkUrl,
                releaseNotes = notes,
                expectedSizeBytes = assetSize,
            )
        }.getOrNull()
    }

    private fun updateFileFor(context: Context, versionTag: String): Pair<File, File> {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeTag = versionTag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, "MUSE-$safeTag.apk") to File(dir, "MUSE-$safeTag.apk.part")
    }

    /**
     * Returns an already-downloaded, valid APK for [update] with zero network requests,
     * or null if the APK has not finished downloading or failed validation.
     */
    suspend fun findReadyCachedApk(context: Context, update: AppUpdateInfo): File? =
        withContext(Dispatchers.IO) {
            val (dest, _) = updateFileFor(context, update.versionTag)
            if (!dest.exists() || !dest.isFile || dest.length() <= 0L) return@withContext null
            if (update.expectedSizeBytes > 0L && dest.length() != update.expectedSizeBytes) {
                dest.delete()
                return@withContext null
            }
            return@withContext runCatching {
                validateDownloadedApk(context, dest, update)
                dest
            }.onFailure {
                dest.delete()
            }.getOrNull()
        }

    /**
     * Downloads the APK into cacheDir/updates/ over OkHttp (HTTP/2 + connection pooling)
     * with verified HTTP Range resume, accurate progress even when Content-Length is absent,
     * and automatic retry on flaky mobile connections.
     */
    suspend fun downloadApk(
        context: Context,
        update: AppUpdateInfo,
        onProgress: (Float) -> Unit,
        onBytesProgress: ((downloadedBytes: Long, totalBytes: Long) -> Unit)? = null,
    ): File = withContext(Dispatchers.IO) {
        val (dest, partFile) = updateFileFor(context, update.versionTag)

        // Clean stale APKs for other versions only
        dest.parentFile?.listFiles()?.forEach { old ->
            if (old.isFile && old.name != dest.name && old.name != partFile.name) {
                old.delete()
            }
        }

        // Fast-path: reuse already completed valid APK without opening any network connection
        findReadyCachedApk(context, update)?.let { ready ->
            val knownTotal = if (update.expectedSizeBytes > 0L) update.expectedSizeBytes else ready.length()
            withContext(Dispatchers.Main) {
                onBytesProgress?.invoke(knownTotal, knownTotal)
                onProgress(1f)
            }
            return@withContext ready
        }

        // Drop oversized/corrupted partial file before sending a Range request
        if (partFile.exists() && update.expectedSizeBytes > 0L && partFile.length() >= update.expectedSizeBytes) {
            if (partFile.length() == update.expectedSizeBytes) {
                val validPart = runCatching {
                    validateDownloadedApk(context, partFile, update)
                    true
                }.getOrDefault(false)
                if (validPart) {
                    if (dest.exists()) dest.delete()
                    if (!partFile.renameTo(dest)) {
                        partFile.copyTo(dest, overwrite = true)
                        partFile.delete()
                    }
                    withContext(Dispatchers.Main) {
                        onBytesProgress?.invoke(update.expectedSizeBytes, update.expectedSizeBytes)
                        onProgress(1f)
                    }
                    return@withContext dest
                }
            }
            partFile.delete()
        }

        var lastError: Exception? = null
        var corruptedRetried = false

        for (attempt in 1..MAX_DOWNLOAD_ATTEMPTS) {
            coroutineContext.ensureActive()
            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val reqBuilder = Request.Builder()
                .url(update.apkUrl)
                .header("Accept-Encoding", "identity")
                .header("User-Agent", "MUSE-Android/${BuildConfig.VERSION_NAME}")
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }

            try {
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val code = resp.code
                    if (code !in 200..299 && code != 206) {
                        if (code == 416 && existingBytes > 0L) {
                            partFile.delete()
                            throw IOException("Range mismatch; restarting download")
                        }
                        throw IOException("دانلود نسخه جدید ناموفق بود (HTTP $code)")
                    }

                    val contentRange = resp.header("Content-Range")
                    val isResumed = code == 206 &&
                        existingBytes > 0L &&
                        isMatchingContentRange(contentRange, existingBytes)

                    // If server returned 206 with an unexpected offset, wipe the partial file
                    if (code == 206 && existingBytes > 0L && !isResumed) {
                        partFile.delete()
                        throw IOException("Invalid resume offset; restarting download")
                    }

                    val body = resp.body ?: throw IOException("پاسخ سرور خالی بود.")
                    val remaining = body.contentLength()
                    val total = when {
                        remaining > 0L && isResumed -> existingBytes + remaining
                        remaining > 0L -> remaining
                        update.expectedSizeBytes > 0L -> update.expectedSizeBytes
                        else -> -1L
                    }

                    var downloaded = if (isResumed) existingBytes else 0L
                    var lastReportMs = 0L
                    var lastPercent = -1

                    withContext(Dispatchers.Main) {
                        onBytesProgress?.invoke(downloaded, total)
                        if (total > 0L) {
                            onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }

                    body.byteStream().use { input ->
                        BufferedOutputStream(FileOutputStream(partFile, isResumed), IO_BUFFER_BYTES).use { output ->
                            val buffer = ByteArray(IO_BUFFER_BYTES)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read

                                val nowMs = System.currentTimeMillis()
                                if (total > 0L) {
                                    val fraction = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                    val percent = (fraction * 100).toInt()
                                    if (percent != lastPercent && (nowMs - lastReportMs >= 80L || percent == 100)) {
                                        lastPercent = percent
                                        lastReportMs = nowMs
                                        withContext(Dispatchers.Main) {
                                            onBytesProgress?.invoke(downloaded, total)
                                            onProgress(fraction)
                                        }
                                    }
                                } else if (nowMs - lastReportMs >= 200L) {
                                    lastReportMs = nowMs
                                    withContext(Dispatchers.Main) {
                                        onBytesProgress?.invoke(downloaded, -1L)
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (total > 0L && downloaded < total) {
                        throw IOException("دانلود ناقص بود ($downloaded از $total بایت)")
                    }

                    try {
                        validateDownloadedApk(context, partFile, update)
                    } catch (e: InvalidUpdateApkException) {
                        partFile.delete()
                        if (!corruptedRetried && attempt < MAX_DOWNLOAD_ATTEMPTS) {
                            corruptedRetried = true
                            throw IOException("فایل دریافت‌شده آسیب دیده بود؛ در حال تلاش مجدد...")
                        }
                        throw e
                    }

                    if (dest.exists()) dest.delete()
                    if (!partFile.renameTo(dest)) {
                        partFile.copyTo(dest, overwrite = true)
                        partFile.delete()
                    }

                    withContext(Dispatchers.Main) {
                        val finalTotal = if (total > 0L) total else dest.length()
                        onBytesProgress?.invoke(finalTotal, finalTotal)
                        onProgress(1f)
                    }
                    return@withContext dest
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (e is InvalidUpdateApkException || attempt == MAX_DOWNLOAD_ATTEMPTS) break
            }
        }

        throw lastError ?: IllegalStateException("دانلود نسخه جدید ناموفق بود.")
    }

    private fun getSigningFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
    }

    private fun getPackageArchiveInfoCompat(context: Context, path: String, flags: Int): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(path, flags)
        }
    }

    private fun getInstalledPackageInfoCompat(context: Context, flags: Int): PackageInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, flags)
        }
    }

    private fun signingCertSha256s(info: PackageInfo): Set<String> {
        val rawCerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()

        val digest = MessageDigest.getInstance("SHA-256")
        return rawCerts.mapNotNull { sig ->
            runCatching {
                digest.reset()
                digest.digest(sig.toByteArray()).joinToString("") { b -> "%02x".format(b) }
            }.getOrNull()
        }.toSet()
    }

    internal fun hasCompatibleSigner(installedSigners: Set<String>, downloadedSigners: Set<String>): Boolean {
        if (installedSigners.isEmpty() || downloadedSigners.isEmpty()) return true
        return installedSigners.intersect(downloadedSigners).isNotEmpty()
    }

    private fun validateDownloadedApk(context: Context, apkFile: File, update: AppUpdateInfo) {
        val flags = getSigningFlags()
        val apkInfo = getPackageArchiveInfoCompat(context, apkFile.absolutePath, flags)
            ?: throw InvalidUpdateApkException("فایل دانلودشده یک بسته نصب معتبر اندروید نیست.")
        val expectedVersion = update.versionTag.removePrefix("v").removePrefix("V")
        if (apkInfo.packageName != context.packageName) {
            throw InvalidUpdateApkException("بسته دانلودشده متعلق به برنامه MUSE نیست.")
        }
        if (apkInfo.versionName != expectedVersion) {
            throw InvalidUpdateApkException("نسخه فایل دانلودشده با نسخه انتشار ${update.versionTag} مطابقت ندارد.")
        }

        val installedInfo = getInstalledPackageInfoCompat(context, flags)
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

        val installedSigners = signingCertSha256s(installedInfo)
        val downloadedSigners = signingCertSha256s(apkInfo)
        if (!hasCompatibleSigner(installedSigners, downloadedSigners)) {
            throw InvalidUpdateApkException("امضای دیجیتال نسخه جدید با نسخه نصب‌شده هم‌خوانی ندارد. لطفاً ابتدا نسخه فعلی را حذف و نسخه جدید را نصب کنید.")
        }
    }

    /**
     * Deletes any cached update APKs/partial downloads older than the current version
     * to free device storage.
     */
    suspend fun cleanupOldApks(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates")
            if (!dir.exists()) return@runCatching
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                    val info = if (file.name.endsWith(".apk")) {
                        getPackageArchiveInfoCompat(context, file.absolutePath, 0)
                    } else null
                    val currentCode = runCatching {
                        val inst = getInstalledPackageInfoCompat(context, 0)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) inst.longVersionCode
                        else @Suppress("DEPRECATION") inst.versionCode.toLong()
                    }.getOrDefault(0L)
                    val fileCode = if (info != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
                        else @Suppress("DEPRECATION") info.versionCode.toLong()
                    } else -1L
                    if (info != null && fileCode <= currentCode) {
                        file.delete()
                    }
                }
            }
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

        val uri = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
        }.getOrNull() ?: return false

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

    internal fun isMatchingContentRange(contentRange: String?, expectedStart: Long): Boolean {
        if (contentRange.isNullOrBlank()) return false
        val match = Regex("""^bytes\s+(\d+)-""").find(contentRange.trim()) ?: return false
        val start = match.groupValues.getOrNull(1)?.toLongOrNull() ?: return false
        return start == expectedStart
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
