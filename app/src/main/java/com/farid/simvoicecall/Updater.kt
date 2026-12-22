package com.farid.simvoicecall

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * অটো আপডেট: GitHub Releases থেকে নতুন সংস্করণ দেখা, APK ডাউনলোড,
 * তারপর সিস্টেম installer খোলা। নীরবে install Android দেয় না —
 * ব্যবহারকারীকে Install বাটনে চাপ দিতেই হবে (সেটাই নিরাপদ)।
 * স্থায়ী (pinned) signing key থাকায় আপডেট আগেরটার উপরেই install হয়, ডেটা থাকে।
 */
object Updater {
    private const val LATEST_URL =
        "https://api.github.com/repos/faridahmed6682-bussiness/sim-voice-call-android/releases/latest"

    fun currentVersionCode(ctx: Context): Int = try {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
    } catch (e: Exception) { 0 }

    fun currentVersionName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (e: Exception) { "?" }

    /** নেটওয়ার্ক কল — background thread থেকে ডাকুন। স্পষ্ট ফলাফল/ত্রুটির কারণসহ ফেরত দেয়। */
    fun checkLatestResult(ctx: Context): UpdateCheckResult {
        val curCode = currentVersionCode(ctx)
        val curName = currentVersionName(ctx)
        val primary = fetchJson(LATEST_URL)
        return when (primary.code) {
            in 200..299 -> UpdaterLogic.parseLatestReleaseResult(primary.body, curCode, curName)
            404 -> {
                // প্রাইভেট রিপো অথবা prerelease-only হলে /releases?per_page=1 দিয়ে একবার যাচাই করি
                val fallbackUrl = LATEST_URL.replace("/releases/latest", "/releases?per_page=1")
                val fb = fetchJson(fallbackUrl)
                when {
                    fb.code in 200..299 -> {
                        val arr = try { MiniJson.parse(fb.body) as? List<*> } catch (e: Exception) { null }
                        val first = arr?.firstOrNull() as? Map<*, *>
                        if (first == null) {
                            UpdateCheckResult.Error("GitHub-এ এখনো কোনো রিলিজ প্রকাশিত হয়নি (HTTP 404)")
                        } else {
                            UpdaterLogic.parseLatestReleaseResult(MiniJson.stringify(first), curCode, curName)
                        }
                    }
                    fb.code == 404 -> UpdateCheckResult.Error(
                        "GitHub রিপো প্রাইভেট অথবা কোনো প্রকাশিত রিলিজ পাওয়া যায়নি (HTTP 404)"
                    )
                    else -> UpdateCheckResult.Error(httpErrorBn(fb.code))
                }
            }
            else -> UpdateCheckResult.Error(httpErrorBn(primary.code))
        }
    }

    /** নেটওয়ার্ক কল — background thread থেকে ডাকুন। নতুন না থাকলে null। */
    fun checkLatest(ctx: Context): UpdateInfo? =
        when (val r = checkLatestResult(ctx)) {
            is UpdateCheckResult.Available -> r.info
            is UpdateCheckResult.UpToDate -> null
            is UpdateCheckResult.Error -> throw Exception(r.reasonBn)
        }

    private data class HttpResp(val code: Int, val body: String)

    private fun httpErrorBn(code: Int): String = when (code) {
        403 -> "GitHub API সীমা সাময়িকভাবে শেষ (HTTP 403) — কিছুক্ষণ পরে চেষ্টা করুন বা GitHub পেজ খুলুন"
        404 -> "GitHub রিলিজ পাওয়া যায়নি (HTTP 404) — রিপো প্রাইভেট হতে পারে"
        in 500..599 -> "GitHub সার্ভারে সাময়িক সমস্যা (HTTP $code)"
        else -> "GitHub থেকে আপডেট তথ্য আসেনি (HTTP $code)"
    }

    private fun fetchJson(urlStr: String): HttpResp {
        var current = urlStr
        repeat(5) {
            val conn = URL(current).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 20_000
                conn.readTimeout = 30_000
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "SIM-Voice-Call-Updater")
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location").orEmpty()
                    if (!loc.startsWith("https://")) {
                        throw Exception("অনিরাপদ redirect আটকানো হয়েছে")
                    }
                    current = loc
                    return@repeat
                }
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                return HttpResp(code, body)
            } finally {
                conn.disconnect()
            }
        }
        throw Exception("GitHub redirect সীমা পার হয়েছে")
    }

    /** GitHub রিলিজ পেজ ব্রাউজারে খোলে। */
    fun openReleasesPage(ctx: Context) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(UpdaterLogic.RELEASES_PAGE_URL))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        } catch (e: Exception) {
            AppLog.add(ctx, "GitHub পেজ খোলা যায়নি: ${e.message}")
        }
    }

    /**
     * APK ডাউনলোড (background thread)। progress 0..100, জানা না থাকলে -1।
     * সাইজ/sha256 মিলিয়ে দেখা হয় (release notes বা asset digest থেকে)।
     */
    fun download(ctx: Context, info: UpdateInfo, progress: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "sim-voice-call-update.apk")
        val tmp = File(dir, "sim-voice-call-update.apk.tmp")
        var current = info.apkUrl
        var downloaded = false
        for (hop in 0 until 6) {
            val conn = URL(current).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 30_000
                conn.readTimeout = 120_000
                conn.setRequestProperty("User-Agent", "SIM-Voice-Call-Updater")
                conn.instanceFollowRedirects = false
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location").orEmpty()
                    if (!loc.startsWith("https://")) {
                        throw Exception("অনিরাপদ ডাউনলোড redirect আটকানো হয়েছে")
                    }
                    current = loc
                    continue
                }
                if (code !in 200..299) throw Exception("APK ডাউনলোড হয়নি (HTTP $code)")
                val total = if (info.apkSize > 0) info.apkSize else conn.contentLengthLong
                var done = 0L
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            done += n
                            if (done > 100L * 1024 * 1024) throw Exception("APK অস্বাভাবিক বড়, বন্ধ করা হয়েছে")
                            progress(if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else -1)
                        }
                    }
                }
                downloaded = true
                break
            } finally {
                conn.disconnect()
            }
        }
        if (!downloaded) throw Exception("APK ডাউনলোড redirect সীমা পার হয়েছে")
        if (info.apkSize > 0 && tmp.length() != info.apkSize) {
            tmp.delete()
            throw Exception("ডাউনলোড অসম্পূর্ণ (সাইজ মেলেনি) — আবার চেষ্টা করুন")
        }
        if (info.sha256.isNotEmpty()) {
            val digest = MessageDigest.getInstance("SHA-256")
            tmp.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            if (hex != info.sha256) {
                tmp.delete()
                throw Exception("APK যাচাই মেলেনি (sha256) — আপডেট বাতিল, আবার চেষ্টা করুন")
            }
        }
        if (out.exists()) out.delete()
        if (!tmp.renameTo(out)) {
            tmp.copyTo(out, overwrite = true)
            tmp.delete()
        }
        return out
    }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    /** "অজানা অ্যাপ install" অনুমতির সেটিংস খোলে। */
    fun openInstallPermissionSettings(ctx: Context) {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${ctx.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        } catch (e: Exception) {
            AppLog.add(ctx, "Install অনুমতির সেটিংস খোলা যায়নি: ${e.message}")
        }
    }

    /** সিস্টেম installer খোলে — ব্যবহারকারী Install চাপবেন। */
    fun launchInstaller(ctx: Context, apk: File) {
        val uri = Uri.parse("content://com.farid.simvoicecall.share/${apk.name}")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }
}
