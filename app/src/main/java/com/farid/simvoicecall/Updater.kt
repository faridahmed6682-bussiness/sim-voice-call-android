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

    /** নেটওয়ার্ক কল — background thread থেকে ডাকুন। নতুন না থাকলে null। */
    fun checkLatest(ctx: Context): UpdateInfo? {
        val conn = URL(LATEST_URL).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 20_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "SIM-Voice-Call-Updater")
            val code = conn.responseCode
            if (code !in 200..299) throw Exception("GitHub থেকে আপডেট তথ্য আসেনি (HTTP $code)")
            val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val info = UpdaterLogic.parseLatestRelease(json) ?: return null
            return if (UpdaterLogic.isNewer(info.versionCode, currentVersionCode(ctx))) info
            else null
        } finally {
            conn.disconnect()
        }
    }

    /**
     * APK ডাউনলোড (background thread)। progress 0..100, জানা না থাকলে -1।
     * সাইজ/sha256 মিলিয়ে দেখা হয় (release notes-এ sha থাকলে)।
     */
    fun download(ctx: Context, info: UpdateInfo, progress: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "sim-voice-call-update.apk")
        val tmp = File(dir, "sim-voice-call-update.apk.tmp")
        val conn = URL(info.apkUrl).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 30_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("User-Agent", "SIM-Voice-Call-Updater")
            conn.instanceFollowRedirects = true
            val code = conn.responseCode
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
        } finally {
            conn.disconnect()
        }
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
