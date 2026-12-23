package com.farid.simvoicecall

import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * ব্যবহারকারীর নিজের Infobip Base URL ও API key দিয়ে ডিজিটাল ভয়েস কল (`POST /tts/3/advanced`)।
 * কোনো API key অ্যাপে হার্ডকোড নেই; key Android Keystore-এ AES-GCM এনক্রিপ্টেড থাকে ও শুধু Infobip হেডারে যায়।
 * সেভ করা ভয়েস ফাইল পাঠাতে Calls API-এর বদলে ফ্রি টেম্পোরারি হোস্টে (১ ঘণ্টা পর অটো-ডিলিট) আপলোড করে
 * সরাসরি পাবলিক `audioFileUrl` হিসেবে `POST /tts/3/advanced`-এ পাঠানো হয় — কোনো config/webhook লাগে না।
 */
object InfobipClient {

    class InfobipError(val code: Int, msg: String) : Exception(msg)

    data class CallResultInfo(
        val ok: Boolean,
        val messageId: String,
        val statusName: String,
        val description: String,
        val audioFileUrl: String = "",
        val groupName: String = "",
        val errorId: Int? = null,
        val isTerminal: Boolean = false,
        val isDelivered: Boolean = false,
        val audioExpiresAtMs: Long = 0L
    )

    data class BulkRecipient(
        val name: String,
        val phone: String,
        val note: String = ""
    )

    data class BulkItemResult(
        val to: String,
        val originalPhone: String,
        val ok: Boolean,
        val messageId: String,
        val statusName: String,
        val description: String,
        val groupName: String = "",
        val errorId: Int? = null
    )

    data class BulkCampaignResult(
        val bulkId: String,
        val audioFileUrl: String,
        val sentCount: Int,
        val rejectedCount: Int,
        val skippedInvalid: Int,
        val skippedDnc: Int,
        val cancelled: Boolean,
        val results: List<BulkItemResult>,
        val audioFileUrls: List<String> = emptyList(),
        val audioExpiresAtMs: Long = 0L
    )

    data class HttpResp(val code: Int, val body: String)

    fun interface HttpTransport {
        fun postJson(url: String, authHeader: String, body: String): HttpResp
    }

    fun interface GetTransport {
        fun get(url: String, authHeader: String): HttpResp
    }

    data class AudioUploadState(
        val url: String,
        val expiresAtMs: Long,
        val sourceSig: String = ""
    )

    data class RemoteAudioProbe(
        val ok: Boolean,
        val httpCode: Int = 0,
        val contentType: String = "",
        val contentLength: Long = -1L,
        val errorBn: String = ""
    )

    fun interface RemoteAudioProber {
        fun probe(url: String): RemoteAudioProbe
    }

    data class VoiceLogEntry(
        val messageId: String,
        val to: String,
        val groupName: String,
        val statusName: String,
        val errorName: String,
        val errorId: Int? = null,
        val description: String,
        val durationSec: Long,
        val answerTime: String,
        val mappedStatus: EntryStatus,
        val summaryBn: String,
        val isTerminal: Boolean = false,
        val isDelivered: Boolean = false
    )

    /** ফ্রি, কার্ড-ফ্রি টেম্পোরারি অডিও আপলোড (Infobip API key কখনো এই হোস্টে যায় না)। */
    interface TempAudioUploader {
        fun uploadAndGetPublicUrl(file: File, unguessableName: String, mimeType: String): String
        fun verifyHeadOk(publicUrl: String): Boolean
    }

    data class CallRetryConfig(
        val ringTimeoutSec: Int = DEFAULT_RING_TIMEOUT_SEC,
        val validityPeriodMin: Int = DEFAULT_VALIDITY_PERIOD_MIN,
        val retryEnabled: Boolean = false,
        val retryMinPeriodMin: Int = DEFAULT_RETRY_PERIOD_MIN,
        val retryMaxPeriodMin: Int = DEFAULT_RETRY_PERIOD_MIN,
        val retryMaxCount: Int = DEFAULT_RETRY_MAX_COUNT
    )

    data class ValidatedRequest(
        val baseUrl: String,
        val apiKey: String,
        val from: String,
        val to: String,
        val text: String,
        val language: String,
        val audioFileUrl: String
    )

    private val INFOBIP_HOST_REGEX = Regex("^[a-z0-9-]+\\.api\\.infobip\\.com$")
    private val BD_MOBILE_REGEX = Regex("^8801[3-9][0-9]{8}$")
    private val AUTH_HEADER_REGEX = Regex("(?i)(App|Bearer)\\s+[A-Za-z0-9._-]+")
    private val HEX_TOKEN_REGEX = Regex("\\b[0-9a-fA-F]{24,}(-[0-9a-fA-F]{4,}){0,4}\\b")
    private val REJECTED_GROUPS = setOf("REJECTED", "UNDELIVERABLE", "EXPIRED")
    private val TERMINAL_GROUPS = setOf("DELIVERED", "REJECTED", "UNDELIVERABLE", "EXPIRED")

    const val LEGACY_CALLS_CONFIG_PREF_KEY = "infobipCallsConfigId"
    const val TEMP_UPLOAD_ENDPOINT = "https://litterbox.catbox.moe/resources/internals/api.php"
    const val TEMP_UPLOAD_EXPIRE = "1h"
    const val TEMP_UPLOAD_TTL_MS = 60L * 60L * 1000L
    const val AUDIO_URL_REFRESH_BUFFER_MS = 5L * 60L * 1000L
    const val MAX_AUDIO_BYTES = 4 * 1024 * 1024L
    const val DEFAULT_RING_TIMEOUT_SEC = 45
    const val DEFAULT_VALIDITY_PERIOD_MIN = 30
    const val DEFAULT_RETRY_PERIOD_MIN = 2
    const val DEFAULT_RETRY_MAX_COUNT = 4
    const val BULK_BATCH_SIZE = 50

    val SUPPORTED_AUDIO_EXTS = setOf("wav", "mp3", "m4a", "aac", "aiff", "ogg", "wma")

    val LANGUAGES = listOf(
        "bn" to "বাংলা (bn)",
        "en" to "ইংরেজি (en)"
    )

    /** পুরোনো Calls API-এর ক্যাশ করা config ID থাকলে তা পরিষ্কার করে। */
    fun clearLegacyCallsConfig(
        hasKey: (String) -> Boolean,
        removeKey: (String) -> Unit
    ): Boolean {
        return if (hasKey(LEGACY_CALLS_CONFIG_PREF_KEY)) {
            removeKey(LEGACY_CALLS_CONFIG_PREF_KEY)
            true
        } else {
            false
        }
    }

    /** পুরোনো বা আঞ্চলিক ভাষা কোড (যেমন bn-BD/bn-IN) প্রমাণিত সার্ভার ফরম্যাট "bn"-এ আনে। */
    fun normalizeLanguage(raw: String?): String {
        val s = raw?.trim()?.lowercase().orEmpty()
        return when {
            s.isEmpty() || s == "bn" || s.startsWith("bn-") -> "bn"
            s == "en" || s.startsWith("en-") -> "en"
            else -> s
        }
    }

    /** শুধুমাত্র https://{subdomain}.api.infobip.com হোস্ট অনুমোদন করে। */
    fun normalizeBaseUrl(raw: String): String? {
        var s = raw.trim().trimEnd('/')
        if (s.isEmpty()) return null
        if (!s.startsWith("https://", ignoreCase = true)) {
            if (s.startsWith("http://", ignoreCase = true)) return null
            if (s.contains("://")) return null
            s = "https://$s"
        }
        return try {
            val u = URL(s)
            val host = u.host?.lowercase().orEmpty()
            if (u.protocol != "https") return null
            if (!u.userInfo.isNullOrEmpty()) return null
            if (u.port != -1 && u.port != 443) return null
            if (!INFOBIP_HOST_REGEX.matches(host)) return null
            "https://$host"
        } catch (_: Exception) {
            null
        }
    }

    /** পাবলিক audioFileUrl যাচাই করে (অবশ্যই https://, হোস্টসহ, userinfo/স্পেস ছাড়া)। */
    fun isValidPublicAudioUrl(raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty() || s.any { it.isWhitespace() }) return false
        if (!s.startsWith("https://", ignoreCase = true)) return false
        return try {
            val u = URL(s)
            u.protocol == "https" && !u.host.isNullOrBlank() && u.userInfo.isNullOrEmpty()
        } catch (_: Exception) {
            false
        }
    }

    private fun asciiDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (c in raw) {
            when (c) {
                in '0'..'9' -> sb.append(c)
                in '০'..'৯' -> sb.append(('0'.code + (c.code - '০'.code)).toChar())
            }
        }
        return sb.toString()
    }

    /** বাংলাদেশি মোবাইল নম্বর (বাংলা/ইংরেজি ডিজিট, +, 01 বা 8801) → 8801[3-9]xxxxxxxx। */
    fun normalizeBdMobile(raw: String): String? {
        val digits = asciiDigits(raw)
        if (digits.isEmpty()) return null
        val normalized = when {
            digits.startsWith("008801") && digits.length == 15 -> digits.drop(2)
            digits.startsWith("01") && digits.length == 11 -> "88$digits"
            else -> digits
        }
        return if (BD_MOBILE_REGEX.matches(normalized)) normalized else null
    }

    /** ঐচ্ছিক From নম্বর: খালি হলে "", নইলে বৈধ ডিজিট (বাংলা/ইংরেজি)। */
    fun normalizeOptionalFrom(raw: String): String? {
        if (raw.isBlank()) return ""
        val digits = asciiDigits(raw)
        val normalized = when {
            digits.startsWith("00") && digits.length > 10 -> digits.drop(2)
            digits.startsWith("01") && digits.length == 11 -> "88$digits"
            else -> digits
        }
        return if (normalized.length in 6..15) normalized else null
    }

    /** সংবেদনশীল তথ্য (API key/টোকেন) বাদ দিয়ে এরর বার্তা পরিষ্কার করে। */
    fun sanitizeErrorDetail(raw: String, secretToRedact: String = ""): String {
        var out = raw.trim()
        if (out.isEmpty()) return ""
        val key = secretToRedact.trim()
        if (key.length >= 6) {
            out = out.replace(key, "[REDACTED]")
        }
        out = AUTH_HEADER_REGEX.replace(out) { "${it.groupValues[1]} [REDACTED]" }
        out = HEX_TOKEN_REGEX.replace(out, "[REDACTED]")
        return out.replace(Regex("[\\r\\n]+"), " ").trim().take(2000)
    }

    fun audioMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "m4a", "mp4" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            "aac" -> "audio/aac"
            "aiff", "aif" -> "audio/aiff"
            "wma" -> "audio/x-ms-wma"
            else -> "application/octet-stream"
        }
    }

    /** অনুমান করা যায় না এমন র‍্যান্ডম ফাইলনেম তৈরি করে (ব্যবহারকারীর রেকর্ডিং নাম বাইরে যায় না)। */
    fun generateUnguessableFileName(originalName: String): String {
        val ext = originalName.substringAfterLast('.', "").lowercase()
        val safeExt = if (ext in SUPPORTED_AUDIO_EXTS) ext else "m4a"
        val rand = UUID.randomUUID().toString().replace("-", "")
        return "$rand.$safeExt"
    }

    fun fileSignature(file: File): String =
        "${file.name}:${file.length()}:${file.lastModified()}"

    fun retryWindowMs(retryConfig: CallRetryConfig): Long {
        if (!retryConfig.retryEnabled) return 0L
        val count = retryConfig.retryMaxCount.coerceIn(1, 4).toLong()
        val period = retryConfig.retryMaxPeriodMin.coerceAtLeast(1).toLong()
        return count * period * 60_000L
    }

    /** অডিও URL মেয়াদোত্তীর্ণ, ৫ মিনিটের কম বাকি, অথবা রিট্রাই উইন্ডোর চেয়ে কম বাকি কিনা যাচাই করে। */
    fun isAudioUrlExpiredOrExpiring(
        expiresAtMs: Long,
        retryConfig: CallRetryConfig = CallRetryConfig(),
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (expiresAtMs <= 0L) return false
        val remainingMs = expiresAtMs - nowMs
        val minRequiredMs = AUDIO_URL_REFRESH_BUFFER_MS + retryWindowMs(retryConfig)
        return remainingMs < minRequiredMs
    }

    /** অডিও URL-এর মেয়াদ অনুযায়ী `validityPeriod` ও `retry` সীমাবদ্ধ করে যাতে মেয়াদ শেষের পর রিট্রাই না যায়। */
    fun clampRetryConfigForExpiry(
        retryConfig: CallRetryConfig,
        expiresAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): CallRetryConfig {
        if (expiresAtMs <= 0L) return retryConfig
        val remainingMs = expiresAtMs - nowMs
        if (remainingMs < AUDIO_URL_REFRESH_BUFFER_MS) {
            throw InfobipError(
                400,
                "Audio URL-এর মেয়াদ শেষ বা ৫ মিনিটের কম বাকি — অনুগ্রহ করে নতুন করে আপলোড করুন।"
            )
        }
        val remainingMin = (remainingMs / 60_000L).toInt()
        val safeValidity = minOf(
            retryConfig.validityPeriodMin.coerceIn(1, 2880),
            (remainingMin - 1).coerceAtLeast(1)
        )
        if (!retryConfig.retryEnabled) {
            return retryConfig.copy(validityPeriodMin = safeValidity)
        }
        val period = retryConfig.retryMaxPeriodMin.coerceAtLeast(1)
        val retryBudgetMin = minOf(safeValidity, (remainingMin - 2).coerceAtLeast(0))
        val possibleCount = (retryBudgetMin / period).coerceIn(0, retryConfig.retryMaxCount.coerceIn(1, 4))
        return if (possibleCount <= 0) {
            throw InfobipError(
                400,
                "Audio URL-এর বাকি মেয়াদে রিট্রাই সম্পন্ন হবে না — নতুন করে আপলোড করে রিট্রাই পাঠান।"
            )
        } else {
            retryConfig.copy(validityPeriodMin = safeValidity, retryMaxCount = possibleCount)
        }
    }

    fun validateRemoteAudioProbe(probe: RemoteAudioProbe, url: String) {
        if (!isValidPublicAudioUrl(url)) {
            throw InfobipError(400, "Audio URL অবশ্যই বৈধ পাবলিক https:// লিংক হতে হবে")
        }
        if (!probe.ok) {
            val detail = probe.errorBn.ifBlank {
                if (probe.httpCode > 0) "HTTP ${probe.httpCode}" else "লিংক খোলা যায়নি"
            }
            throw InfobipError(502, "Audio URL লাইভ নয় বা খোলা যায়নি ($detail)")
        }
        val ct = probe.contentType.substringBefore(';').trim().lowercase()
        if (ct.isNotEmpty()) {
            val allowed = ct.startsWith("audio/") ||
                ct == "application/ogg" ||
                ct == "video/mp4" ||
                ct == "application/octet-stream"
            if (!allowed) {
                throw InfobipError(
                    400,
                    "Audio URL-টি বৈধ অডিও ফাইল নয় (Content-Type: $ct) — ডিরেক্ট WAV/MP3/M4A লিংক দিন"
                )
            }
        }
        val len = probe.contentLength
        if (len == 0L) {
            throw InfobipError(400, "রিমোট অডিও ফাইলটি খালি (0 byte)")
        }
        if (len >= MAX_AUDIO_BYTES) {
            val mb = String.format(java.util.Locale.US, "%.2f", len / (1024.0 * 1024.0))
            throw InfobipError(400, "রিমোট অডিও ফাইলটি $mb MB — Infobip-এ ৪ MB-এর বেশি ফাইল পাঠানো যাবে না")
        }
    }

    /** audioFileUrl আপলোডের আগে অডিও ফাইল (অস্তিত্ব, এক্সটেনশন, ৪ MB-এর নিচে) যাচাই করে। */
    fun validateAudioFile(file: File) {
        if (!file.exists() || !file.isFile) {
            throw InfobipError(400, "বাছাই করা অডিও ফাইলটি পাওয়া যায়নি")
        }
        val len = file.length()
        if (len <= 0L) {
            throw InfobipError(400, "অডিও ফাইলটি খালি")
        }
        if (len >= MAX_AUDIO_BYTES) {
            val mb = String.format(java.util.Locale.US, "%.2f", len / (1024.0 * 1024.0))
            throw InfobipError(400, "অডিও ফাইলটি $mb MB — Infobip-এ ৪ MB-এর বেশি হতে হবে না (কম্প্রেস করুন বা ছোট ক্লিপ দিন)")
        }
        val ext = file.name.substringAfterLast('.', "").lowercase()
        if (ext !in SUPPORTED_AUDIO_EXTS) {
            throw InfobipError(400, "অসমর্থিত ফরম্যাট (.$ext) — mono 8/16kHz WAV অথবা MP3/M4A দিন")
        }
    }

    /** কোনো কিছু সেভ বা নেটওয়ার্ক কল করার আগে সব ফিল্ড যাচাই করে। */
    fun validateRequest(
        baseUrlRaw: String,
        apiKeyRaw: String,
        fromRaw: String,
        toRaw: String,
        textRaw: String,
        languageRaw: String = "bn",
        audioFileUrlRaw: String = ""
    ): ValidatedRequest {
        val base = normalizeBaseUrl(baseUrlRaw)
            ?: throw InfobipError(
                400,
                "ভুল Base URL — শুধু https://xxxx.api.infobip.com অনুমোদিত"
            )
        val cleanKey = apiKeyRaw.trim()
        if (cleanKey.isEmpty()) {
            throw InfobipError(401, "আগে Infobip API key বসান বা পেস্ট করুন")
        }
        val cleanFrom = normalizeOptionalFrom(fromRaw)
            ?: throw InfobipError(
                400,
                "From নম্বর ঠিক নয় — ট্রায়ালে From খালি রাখুন অথবা ৬–১৫ সংখ্যার বৈধ নম্বর দিন"
            )
        val to = normalizeBdMobile(toRaw)
            ?: throw InfobipError(
                400,
                "সঠিক বাংলাদেশি মোবাইল নম্বর দিন (যেমন 017XXXXXXXX বা 88017XXXXXXXX)"
            )
        val cleanAudio = audioFileUrlRaw.trim()
        if (cleanAudio.isNotEmpty() && !isValidPublicAudioUrl(cleanAudio)) {
            throw InfobipError(400, "Audio URL অবশ্যই বৈধ পাবলিক https:// লিংক হতে হবে")
        }
        val cleanText = textRaw.trim()
        if (cleanAudio.isEmpty() && cleanText.isEmpty()) {
            throw InfobipError(400, "মেসেজ লিখুন অথবা MP3/WAV/M4A Audio URL দিন")
        }
        return ValidatedRequest(
            baseUrl = base,
            apiKey = cleanKey,
            from = cleanFrom,
            to = to,
            text = cleanText,
            language = normalizeLanguage(languageRaw),
            audioFileUrl = cleanAudio
        )
    }

    /**
     * প্রমাণিত Infobip `POST /tts/3/advanced` payload:
     * `destinations: [{"to": "..."}]`, ঐচ্ছিক `from`,
     * audioFileUrl থাকলে শুধু `audioFileUrl` (কোনো `voice`/`text`/`language` নয়),
     * TTS হলে শুধু `text` + `language` ("bn") — `voice` object নেই।
     * রিট্রাই চালু থাকলে `ringTimeout: 45`, `validityPeriod: 30`, ও `retry` অবজেক্ট যুক্ত হয়।
     */
    fun buildVoicePayload(
        from: String,
        to: String,
        text: String,
        language: String = "bn",
        audioFileUrl: String = "",
        retryConfig: CallRetryConfig = CallRetryConfig()
    ): String {
        val validTo = normalizeBdMobile(to)
            ?: throw InfobipError(400, "সঠিক বাংলাদেশি To নম্বর ছাড়া payload বানানো যাবে না")
        val cleanAudio = audioFileUrl.trim()
        if (cleanAudio.isNotEmpty() && !isValidPublicAudioUrl(cleanAudio)) {
            throw InfobipError(400, "Audio URL অবশ্যই বৈধ পাবলিক https:// লিংক হতে হবে")
        }
        val cleanText = text.trim()
        if (cleanAudio.isEmpty() && cleanText.isEmpty()) {
            throw InfobipError(400, "মেসেজ লিখুন অথবা MP3/WAV/M4A Audio URL দিন")
        }
        val msg = linkedMapOf<String, Any?>(
            "destinations" to listOf(
                linkedMapOf<String, Any?>("to" to validTo)
            )
        )
        val cleanFrom = normalizeOptionalFrom(from)
            ?: throw InfobipError(400, "From নম্বর ঠিক নয় (ঐচ্ছিক — খালি রাখতে পারেন)")
        if (cleanFrom.isNotEmpty()) {
            msg["from"] = cleanFrom
        }
        if (cleanAudio.isNotEmpty()) {
            msg["audioFileUrl"] = cleanAudio
        } else {
            msg["text"] = cleanText
            msg["language"] = normalizeLanguage(language)
        }
        msg["ringTimeout"] = retryConfig.ringTimeoutSec.coerceIn(10, 60)
        msg["validityPeriod"] = retryConfig.validityPeriodMin.coerceIn(1, 2880)
        if (retryConfig.retryEnabled) {
            val minP = retryConfig.retryMinPeriodMin.coerceAtLeast(1)
            val maxP = retryConfig.retryMaxPeriodMin.coerceAtLeast(minP)
            msg["retry"] = linkedMapOf<String, Any?>(
                "minPeriod" to minP,
                "maxPeriod" to maxP,
                "maxCount" to retryConfig.retryMaxCount.coerceIn(1, 4)
            )
        }
        return MiniJson.stringify(
            linkedMapOf<String, Any?>("messages" to listOf(msg))
        )
    }

    private fun parseIntOrNull(v: Any?): Int? = when (v) {
        is Number -> v.toInt()
        is String -> v.trim().toIntOrNull()
        else -> null
    }

    private fun pickNumericErrorId(vararg containers: Map<*, *>?): Int? {
        var zeroFallback: Int? = null
        for (c in containers) {
            if (c == null) continue
            for (k in listOf("id", "errorId", "errorCode")) {
                val n = parseIntOrNull(c[k]) ?: continue
                if (n != 0) return n
                if (zeroFallback == null) zeroFallback = n
            }
        }
        return zeroFallback
    }

    fun isNotEnoughCreditsError(
        errorId: Int?,
        errorName: String,
        statusName: String,
        description: String
    ): Boolean {
        val n = errorName.uppercase()
        val s = statusName.uppercase()
        val d = description.lowercase()
        return errorId == 10200 ||
            n.contains("NOT_ENOUGH_CREDIT") ||
            n.contains("INSUFFICIENT_CREDIT") ||
            s.contains("NOT_ENOUGH_CREDIT") ||
            s.contains("INSUFFICIENT_CREDIT") ||
            d.contains("not enough credit") ||
            d.contains("insufficient credit") ||
            d.contains("insufficient balance") ||
            d.contains("not enough balance")
    }

    fun formatRejectionReasonBn(
        errorId: Int?,
        errorName: String,
        statusName: String,
        description: String
    ): String {
        val codeLabel = errorName.ifBlank { statusName }.ifBlank { "REJECTED" }
        val idSuffix = if (errorId != null && errorId != 0) " #$errorId" else ""
        val descPart = if (description.isNotBlank()) " — $description" else ""
        return if (isNotEnoughCreditsError(errorId, errorName, statusName, description)) {
            "Balance/credit নেই, তাই Infobip কল পাঠায়নি ($codeLabel$idSuffix$descPart)"
        } else {
            "Infobip কল প্রত্যাখ্যান করেছে ($codeLabel$idSuffix): ${description.ifBlank { "ব্যর্থ" }}"
        }
    }

    fun formatSingleCallPendingBn(statusName: String, messageId: String, description: String = ""): String =
        buildString {
            append("⏳ Queue-তে আছে, final status-এর অপেক্ষা… (${statusName.ifBlank { "PENDING_ACCEPTED" }})")
            if (description.isNotBlank() && description != "কল গ্রহণ করা হয়েছে") {
                append("\nবিস্তারিত: $description")
            }
            if (messageId.isNotBlank()) append("\nID: $messageId")
        }

    fun formatSingleCallTerminalStatusBn(log: VoiceLogEntry, audioUrl: String = ""): String =
        buildString {
            if (log.isDelivered) {
                append("✅ কল DELIVERED হয়েছে (${log.summaryBn})")
                if (audioUrl.isNotBlank()) append("\nAudio URL: $audioUrl")
            } else {
                append("❌ ${log.summaryBn}")
            }
            if (log.messageId.isNotBlank()) append("\nID: ${log.messageId}")
        }

    fun extractServiceExceptionDetail(
        root: Map<*, *>?,
        fallbackBody: String,
        secretToRedact: String = ""
    ): String {
        val reqErr = root?.get("requestError") as? Map<*, *>
        val svcEx = reqErr?.get("serviceException") as? Map<*, *>
        val msgCode = svcEx?.get("messageId")?.toString().orEmpty().trim()
        val numId = pickNumericErrorId(svcEx, reqErr, root)
        val baseText = svcEx?.get("text")?.toString().orEmpty().trim()
        val valErrors = svcEx?.get("validationErrors") as? Map<*, *>
        val valSummary = valErrors?.entries?.joinToString("; ") { (k, v) ->
            val vText = (v as? List<*>)?.joinToString(", ") ?: v?.toString().orEmpty()
            "$k: $vText"
        }.orEmpty()
        val head = listOfNotNull(
            if (msgCode.isNotBlank() && numId != null && numId != 0) "$msgCode #$numId"
            else msgCode.ifBlank { if (numId != null && numId != 0) "#$numId" else null },
            baseText.ifBlank { null }
        ).joinToString(": ")
        val combined = listOf(head, valSummary).filter { it.isNotBlank() }.joinToString(" — ")
        val raw = if (combined.isNotBlank()) combined else fallbackBody.take(600)
        return sanitizeErrorDetail(raw, secretToRedact)
    }

    fun parseResponse(
        code: Int,
        body: String,
        secretToRedact: String = "",
        usedAudioUrl: String = "",
        audioExpiresAtMs: Long = 0L
    ): CallResultInfo {
        val root = try { MiniJson.parse(body) as? Map<*, *> } catch (_: Exception) { null }
        if (code in 200..299) {
            val messages = root?.get("messages") as? List<*>
            val first = messages?.firstOrNull() as? Map<*, *>
                ?: throw InfobipError(code, "HTTP $code: Infobip থেকে কোনো message status পাওয়া যায়নি")
            val status = first["status"] as? Map<*, *>
            val errObj = first["error"] as? Map<*, *>
            val msgId = first["messageId"]?.toString().orEmpty()
            val groupName = status?.get("groupName")?.toString().orEmpty().uppercase()
            val statusName = status?.get("name")?.toString().orEmpty().ifBlank { "PENDING_ACCEPTED" }
            val errorName = errObj?.get("name")?.toString().orEmpty()
            val numericId = pickNumericErrorId(errObj, status)
            val descRaw = errObj?.get("description")?.toString().orEmpty()
                .ifBlank { status?.get("description")?.toString().orEmpty() }
            val desc = sanitizeErrorDetail(descRaw, secretToRedact).ifBlank { "Queue-তে গ্রহণ করা হয়েছে" }
            val upperName = statusName.uppercase()
            val isRejected = groupName in REJECTED_GROUPS ||
                upperName.startsWith("REJECTED") ||
                upperName.startsWith("UNDELIVERABLE") ||
                upperName.startsWith("EXPIRED")
            if (isRejected) {
                val reason = formatRejectionReasonBn(numericId, errorName, statusName, desc)
                throw InfobipError(code, "HTTP $code: $reason")
            }
            val isDelivered = groupName == "DELIVERED"
            val isTerminal = groupName in TERMINAL_GROUPS
            return CallResultInfo(
                ok = true,
                messageId = msgId,
                statusName = statusName,
                description = desc,
                audioFileUrl = usedAudioUrl,
                groupName = groupName,
                errorId = numericId,
                isTerminal = isTerminal,
                isDelivered = isDelivered,
                audioExpiresAtMs = audioExpiresAtMs
            )
        }
        val detail = extractServiceExceptionDetail(root, body, secretToRedact)
        val rootSvc = (root?.get("requestError") as? Map<*, *>)?.get("serviceException") as? Map<*, *>
        val errCode = pickNumericErrorId(rootSvc, root)
        if (isNotEnoughCreditsError(errCode, rootSvc?.get("messageId")?.toString().orEmpty(), "", detail)) {
            throw InfobipError(code, "HTTP $code: Balance/credit নেই, তাই Infobip কল পাঠায়নি — $detail")
        }
        throw InfobipError(code, friendlyError(code, detail))
    }

    /** সবসময় আসল HTTP status code ও Infobip-এর পূর্ণ sanitized এরর দেখায়। */
    fun friendlyError(code: Int, detail: String): String {
        val suffix = if (detail.isNotBlank()) " — $detail" else ""
        return when (code) {
            401 -> "HTTP 401: Infobip API key ভুল বা মেয়াদ শেষ$suffix"
            403 -> "HTTP 403: অনুমতি নেই — ফ্রি ট্রায়ালে শুধু ভেরিফাই করা নম্বরেই কল যাবে$suffix"
            400 -> "HTTP 400: তথ্য বা নম্বর ফরম্যাট ঠিক নয়$suffix"
            404 -> "HTTP 404: রিসোর্স বা এন্ডপয়েন্ট পাওয়া যায়নি$suffix"
            429 -> "HTTP 429: কল সীমা বা রেট লিমিট শেষ হয়েছে$suffix"
            in 500..599 -> "HTTP $code: Infobip সার্ভারে সাময়িক সমস্যা$suffix"
            else -> "HTTP $code: Infobip এরর$suffix"
        }
    }

    private val defaultTransport = HttpTransport { url, authHeader, body ->
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 25_000
            readTimeout = 35_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", authHeader)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(body)
                it.flush()
            }
            val code = conn.responseCode
            val respBody = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            HttpResp(code, respBody)
        } finally {
            conn.disconnect()
        }
    }

    val defaultTempAudioUploader = object : TempAudioUploader {
        override fun uploadAndGetPublicUrl(
            file: File,
            unguessableName: String,
            mimeType: String
        ): String {
            val boundary = "----SimVoiceAudio${UUID.randomUUID().toString().replace("-", "")}"
            val conn = (URL(TEMP_UPLOAD_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 25_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "SimVoiceCall/1.0")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }
            return try {
                DataOutputStream(conn.outputStream).use { out ->
                    fun writeField(name: String, value: String) {
                        out.writeBytes("--$boundary\r\n")
                        out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                        out.writeBytes("$value\r\n")
                    }
                    writeField("reqtype", "fileupload")
                    writeField("time", TEMP_UPLOAD_EXPIRE)
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"fileToUpload\"; filename=\"$unguessableName\"\r\n")
                    out.writeBytes("Content-Type: $mimeType\r\n\r\n")
                    FileInputStream(file).use { input ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                    }
                    out.writeBytes("\r\n--$boundary--\r\n")
                    out.flush()
                }
                val code = conn.responseCode
                val respBody = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.trim().orEmpty()
                if (code !in 200..299) {
                    val safe = sanitizeErrorDetail(respBody.take(300))
                    throw InfobipError(code, "অডিও আপলোড ব্যর্থ (HTTP $code): $safe")
                }
                respBody
            } finally {
                conn.disconnect()
            }
        }

        override fun verifyHeadOk(publicUrl: String): Boolean =
            defaultRemoteAudioProber.probe(publicUrl).ok
    }

    val defaultRemoteAudioProber = RemoteAudioProber { publicUrl ->
        if (!isValidPublicAudioUrl(publicUrl)) {
            return@RemoteAudioProber RemoteAudioProbe(ok = false, errorBn = "বৈধ https:// লিংক নয়")
        }
        fun runProbe(method: String): RemoteAudioProbe {
            val conn = (URL(publicUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SimVoiceCall/1.0")
                if (method == "GET") setRequestProperty("Range", "bytes=0-0")
            }
            return try {
                val code = conn.responseCode
                val ct = conn.contentType.orEmpty()
                val contentRange = conn.getHeaderField("Content-Range").orEmpty()
                val rangeTotal = contentRange.substringAfter('/', "").trim().toLongOrNull() ?: -1L
                val len = if (rangeTotal >= 0L) rangeTotal else conn.contentLengthLong
                RemoteAudioProbe(
                    ok = code in 200..299,
                    httpCode = code,
                    contentType = ct,
                    contentLength = len,
                    errorBn = if (code in 200..299) "" else "HTTP $code"
                )
            } catch (e: Exception) {
                RemoteAudioProbe(ok = false, errorBn = sanitizeErrorDetail(e.message ?: "নেটওয়ার্ক ত্রুটি"))
            } finally {
                conn.disconnect()
            }
        }
        val head = runProbe("HEAD")
        if (head.httpCode == 405 || head.httpCode == 501) runProbe("GET") else head
    }

    /** রিমোট অডিও URL লাইভ আছে কি না (HEAD), অডিও Content-Type ও <4MB সাইজ যাচাই করে। */
    fun verifyRemoteAudioUrl(
        publicUrl: String,
        prober: RemoteAudioProber = defaultRemoteAudioProber
    ): RemoteAudioProbe {
        if (!isValidPublicAudioUrl(publicUrl)) {
            throw InfobipError(400, "Audio URL অবশ্যই বৈধ পাবলিক https:// লিংক হতে হবে")
        }
        val probe = prober.probe(publicUrl)
        validateRemoteAudioProbe(probe, publicUrl)
        return probe
    }

    /** Infobip Advanced Voice API (`POST /tts/3/advanced`) দিয়ে TTS বা audioFileUrl কল পাঠায়। */
    fun sendVoiceCall(
        baseUrlRaw: String,
        apiKey: String,
        fromRaw: String,
        toRaw: String,
        text: String,
        language: String = "bn",
        audioFileUrl: String = "",
        retryConfig: CallRetryConfig = CallRetryConfig(),
        transport: HttpTransport = defaultTransport,
        audioProber: RemoteAudioProber? = null,
        audioExpiresAtMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ): CallResultInfo {
        val req = validateRequest(
            baseUrlRaw = baseUrlRaw,
            apiKeyRaw = apiKey,
            fromRaw = fromRaw,
            toRaw = toRaw,
            textRaw = text,
            languageRaw = language,
            audioFileUrlRaw = audioFileUrl
        )
        var effectiveRetry = retryConfig
        if (req.audioFileUrl.isNotEmpty()) {
            if (audioExpiresAtMs > 0L) {
                if (isAudioUrlExpiredOrExpiring(audioExpiresAtMs, retryConfig, nowMs)) {
                    throw InfobipError(
                        400,
                        "Audio URL-এর মেয়াদ শেষ বা ৫ মিনিট/রিট্রাই উইন্ডোর কম বাকি — নতুন করে আপলোড করুন।"
                    )
                }
                effectiveRetry = clampRetryConfigForExpiry(retryConfig, audioExpiresAtMs, nowMs)
            }
            if (audioProber != null) {
                verifyRemoteAudioUrl(req.audioFileUrl, audioProber)
            }
        }
        val payload = buildVoicePayload(
            from = req.from,
            to = req.to,
            text = req.text,
            language = req.language,
            audioFileUrl = req.audioFileUrl,
            retryConfig = effectiveRetry
        )
        val resp = transport.postJson(
            url = "${req.baseUrl}/tts/3/advanced",
            authHeader = "App ${req.apiKey}",
            body = payload
        )
        return parseResponse(resp.code, resp.body, req.apiKey, req.audioFileUrl, audioExpiresAtMs)
    }

    /**
     * অ্যাপের সেভ করা রেকর্ডিং ফ্রি টেম্পোরারি হোস্টে (১ ঘণ্টা পর অটো-ডিলিট) এলোমেলো নামে আপলোড করে,
     * ক্যাশ করা URL মেয়াদোত্তীর্ণ বা ৫ মিনিটের কম বাকি (বা রিট্রাই উইন্ডোর কম) হলে নিজেই নতুন করে আপলোড করে,
     * HEAD/Content-Type/Size (<4MB) চেক করে প্রমাণিত `POST /tts/3/advanced` + `audioFileUrl` দিয়ে কল পাঠায়।
     */
    fun uploadAndSendAudioCall(
        baseUrlRaw: String,
        apiKey: String,
        fromRaw: String,
        toRaw: String,
        audioFile: File,
        retryConfig: CallRetryConfig = CallRetryConfig(),
        uploader: TempAudioUploader = defaultTempAudioUploader,
        transport: HttpTransport = defaultTransport,
        onProgress: (String) -> Unit = {},
        existingUpload: AudioUploadState? = null,
        audioProber: RemoteAudioProber? = null,
        nowMs: Long = System.currentTimeMillis()
    ): CallResultInfo {
        val req = validateRequest(
            baseUrlRaw = baseUrlRaw,
            apiKeyRaw = apiKey,
            fromRaw = fromRaw,
            toRaw = toRaw,
            textRaw = "audio-file",
            languageRaw = "bn",
            audioFileUrlRaw = ""
        )
        validateAudioFile(audioFile)

        val sig = fileSignature(audioFile)
        val canReuseCached = existingUpload != null &&
            existingUpload.sourceSig == sig &&
            isValidPublicAudioUrl(existingUpload.url) &&
            !isAudioUrlExpiredOrExpiring(existingUpload.expiresAtMs, retryConfig, nowMs)

        val activeUrl: String
        val activeExpiresAtMs: Long
        if (canReuseCached && existingUpload != null) {
            onProgress("১/৩ আগের ভ্যালিড অডিও লিংক পাওয়া গেছে…")
            activeUrl = existingUpload.url.trim()
            activeExpiresAtMs = existingUpload.expiresAtMs
        } else {
            val unguessableName = generateUnguessableFileName(audioFile.name)
            val mime = audioMimeType(audioFile.name)
            onProgress("১/৩ অডিও ফাইল আপলোড হচ্ছে (১ ঘণ্টা পর অটো-ডিলিট)…")
            val uploadedUrl = try {
                uploader.uploadAndGetPublicUrl(audioFile, unguessableName, mime).trim()
            } catch (e: InfobipError) {
                throw e
            } catch (e: Exception) {
                val safe = sanitizeErrorDetail(e.message ?: "নেটওয়ার্ক সমস্যা", req.apiKey)
                throw InfobipError(502, "অডিও আপলোড ব্যর্থ: $safe")
            }
            if (!isValidPublicAudioUrl(uploadedUrl)) {
                val safe = sanitizeErrorDetail(uploadedUrl.take(200), req.apiKey)
                throw InfobipError(502, "আপলোড হোস্ট থেকে বৈধ পাবলিক https:// লিংক পাওয়া যায়নি ($safe)")
            }
            activeUrl = uploadedUrl
            activeExpiresAtMs = nowMs + TEMP_UPLOAD_TTL_MS
        }

        onProgress("২/৩ পাবলিক লিংক (HEAD, ধরন ও <৪MB) যাচাই হচ্ছে…")
        if (audioProber != null) {
            verifyRemoteAudioUrl(activeUrl, audioProber)
        } else if (!uploader.verifyHeadOk(activeUrl)) {
            throw InfobipError(
                502,
                "আপলোড হওয়া অডিও লিংকটি সরাসরি খোলা যায়নি (HEAD চেক ব্যর্থ)। ভয়েস ট্যাবের '📤 শেয়ার / সেভ' দিয়ে অন্য পাবলিক লিংক Audio URL ঘরে বসিয়ে চেষ্টা করুন।"
            )
        }

        val clampedRetry = clampRetryConfigForExpiry(retryConfig, activeExpiresAtMs, nowMs)
        onProgress("৩/৩ Infobip-এ ডিজিটাল কল পাঠানো হচ্ছে…")
        return sendVoiceCall(
            baseUrlRaw = req.baseUrl,
            apiKey = req.apiKey,
            fromRaw = req.from,
            toRaw = req.to,
            text = "",
            language = "bn",
            audioFileUrl = activeUrl,
            retryConfig = clampedRetry,
            transport = transport,
            audioProber = null,
            audioExpiresAtMs = activeExpiresAtMs,
            nowMs = nowMs
        )
    }

    /** একাধিক গ্রাহকের জন্য `POST /tts/3/advanced` bulk payload বানায় (এক বা একাধিক `audioFileUrl` অথবা `{name}` TTS)। */
    fun buildBulkVoicePayload(
        from: String,
        recipients: List<BulkRecipient>,
        textTemplate: String,
        language: String = "bn",
        audioFileUrl: String = "",
        retryConfig: CallRetryConfig = CallRetryConfig(),
        bulkId: String = "svc-${System.currentTimeMillis()}",
        audioFileUrls: List<String> = emptyList(),
        recipientOffset: Int = 0
    ): String {
        if (recipients.isEmpty()) {
            throw InfobipError(400, "বাল্ক পাঠানোর জন্য কোনো বৈধ নম্বর নেই")
        }
        val cleanFrom = normalizeOptionalFrom(from)
            ?: throw InfobipError(400, "From নম্বর ঠিক নয় (ঐচ্ছিক — খালি রাখতে পারেন)")
        val resolvedUrls = audioFileUrls.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty {
            val single = audioFileUrl.trim()
            if (single.isNotEmpty()) listOf(single) else emptyList()
        }
        for (u in resolvedUrls) {
            if (!isValidPublicAudioUrl(u)) {
                throw InfobipError(400, "Audio URL অবশ্যই বৈধ পাবলিক https:// লিংক হতে হবে")
            }
        }
        val cleanTemplate = textTemplate.trim()
        if (resolvedUrls.isEmpty() && cleanTemplate.isEmpty()) {
            throw InfobipError(400, "মেসেজ লিখুন অথবা ভয়েস ফাইল/Audio URL দিন")
        }
        val normLang = normalizeLanguage(language)
        val messages = recipients.mapIndexed { idx, r ->
            val validTo = normalizeBdMobile(r.phone)
                ?: throw InfobipError(400, "বাল্ক লিস্টে অবৈধ বাংলাদেশি নম্বর পাওয়া গেছে")
            val msg = linkedMapOf<String, Any?>(
                "destinations" to listOf(linkedMapOf<String, Any?>("to" to validTo))
            )
            if (cleanFrom.isNotEmpty()) {
                msg["from"] = cleanFrom
            }
            if (resolvedUrls.isNotEmpty()) {
                msg["audioFileUrl"] = resolvedUrls[(recipientOffset + idx) % resolvedUrls.size]
            } else {
                val rendered = Scripts.render(cleanTemplate, name = r.name, number = validTo).trim()
                msg["text"] = rendered.ifEmpty { cleanTemplate }
                msg["language"] = normLang
            }
            msg["ringTimeout"] = retryConfig.ringTimeoutSec.coerceIn(10, 60)
            msg["validityPeriod"] = retryConfig.validityPeriodMin.coerceIn(1, 2880)
            if (retryConfig.retryEnabled) {
                val minP = retryConfig.retryMinPeriodMin.coerceAtLeast(1)
                val maxP = retryConfig.retryMaxPeriodMin.coerceAtLeast(minP)
                msg["retry"] = linkedMapOf<String, Any?>(
                    "minPeriod" to minP,
                    "maxPeriod" to maxP,
                    "maxCount" to retryConfig.retryMaxCount.coerceIn(1, 4)
                )
            }
            msg
        }
        return MiniJson.stringify(
            linkedMapOf<String, Any?>(
                "bulkId" to bulkId,
                "messages" to messages
            )
        )
    }

    /** বাল্ক `POST /tts/3/advanced` রেসপন্স প্রতিটি গ্রাহক ধরে আলাদাভাবে যাচাই করে। */
    fun parseBulkResponse(
        code: Int,
        body: String,
        batch: List<Pair<BulkRecipient, String>>,
        secretToRedact: String = ""
    ): List<BulkItemResult> {
        val root = try { MiniJson.parse(body) as? Map<*, *> } catch (_: Exception) { null }
        if (code !in 200..299) {
            val detail = extractServiceExceptionDetail(root, body, secretToRedact)
            throw InfobipError(code, friendlyError(code, detail))
        }
        val messages = root?.get("messages") as? List<*>
        if (messages.isNullOrEmpty()) {
            throw InfobipError(code, "HTTP $code: Infobip থেকে কোনো message status পাওয়া যায়নি")
        }
        return batch.mapIndexed { idx, (rec, normTo) ->
            val msgMap = (messages.getOrNull(idx) as? Map<*, *>)
                ?: messages.firstOrNull { (it as? Map<*, *>)?.get("to")?.toString() == normTo } as? Map<*, *>
            if (msgMap == null) {
                BulkItemResult(
                    to = normTo,
                    originalPhone = rec.phone,
                    ok = false,
                    messageId = "",
                    statusName = "MISSING_STATUS",
                    description = "HTTP $code: এই নম্বরের কোনো status পাওয়া যায়নি"
                )
            } else {
                val status = msgMap["status"] as? Map<*, *>
                val errObj = msgMap["error"] as? Map<*, *>
                val msgId = msgMap["messageId"]?.toString().orEmpty()
                val groupName = status?.get("groupName")?.toString().orEmpty().uppercase()
                val statusName = status?.get("name")?.toString().orEmpty().ifBlank { "PENDING_ACCEPTED" }
                val errorName = errObj?.get("name")?.toString().orEmpty()
                val numericId = pickNumericErrorId(errObj, status)
                val rawDesc = errObj?.get("description")?.toString().orEmpty()
                    .ifBlank { status?.get("description")?.toString().orEmpty() }
                val desc = sanitizeErrorDetail(rawDesc, secretToRedact).ifBlank { "Queue-তে গ্রহণ করা হয়েছে" }
                val upperName = statusName.uppercase()
                val isRejected = groupName in REJECTED_GROUPS ||
                    upperName.startsWith("REJECTED") ||
                    upperName.startsWith("UNDELIVERABLE") ||
                    upperName.startsWith("EXPIRED")
                val finalDesc = if (isRejected) {
                    formatRejectionReasonBn(numericId, errorName, statusName, desc)
                } else desc
                BulkItemResult(
                    to = normTo,
                    originalPhone = rec.phone,
                    ok = !isRejected,
                    messageId = msgId,
                    statusName = statusName,
                    description = finalDesc,
                    groupName = groupName,
                    errorId = numericId
                )
            }
        }
    }

    /**
     * কিউয়ের একাধিক নম্বরে Infobip ডিজিটাল বাল্ক কল পাঠায়।
     * - এক বা একাধিক ভয়েস ফাইল দিলে প্রতিটি একবারই আপলোড + HEAD যাচাই করে গ্রাহকদের মধ্যে পালাক্রমে (A/B) ব্যবহার করে।
     * - DNC, ডুপ্লিকেট ও অবৈধ নম্বর আগেই বাদ দেয়।
     * - Infobip API key কখনো আপলোড হোস্টে বা লগে যায় না।
     */
    fun sendBulkVoiceCampaign(
        baseUrlRaw: String,
        apiKey: String,
        fromRaw: String,
        recipients: List<BulkRecipient>,
        textTemplate: String = "",
        language: String = "bn",
        audioFile: File? = null,
        audioFileUrl: String = "",
        dncNumbers: Set<String> = emptySet(),
        retryConfig: CallRetryConfig = CallRetryConfig(),
        batchSize: Int = BULK_BATCH_SIZE,
        bulkId: String = "svc-${System.currentTimeMillis()}",
        uploader: TempAudioUploader = defaultTempAudioUploader,
        transport: HttpTransport = defaultTransport,
        shouldStop: () -> Boolean = { false },
        onProgress: (String) -> Unit = {},
        audioFiles: List<File> = emptyList(),
        audioProber: RemoteAudioProber? = null,
        directAudioExpiresAtMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ): BulkCampaignResult {
        val base = normalizeBaseUrl(baseUrlRaw)
            ?: throw InfobipError(400, "ভুল Base URL — শুধু https://xxxx.api.infobip.com অনুমোদিত")
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw InfobipError(401, "আগে Infobip API key বসান বা পেস্ট করুন")
        }
        val cleanFrom = normalizeOptionalFrom(fromRaw)
            ?: throw InfobipError(400, "From নম্বর ঠিক নয় — ট্রায়ালে From খালি রাখুন অথবা ৬–১৫ সংখ্যার বৈধ নম্বর দিন")
        val filesToUpload = audioFiles.ifEmpty { if (audioFile != null) listOf(audioFile) else emptyList() }
        val cleanDirectUrl = audioFileUrl.trim()
        if (filesToUpload.isEmpty() && cleanDirectUrl.isNotEmpty() && !isValidPublicAudioUrl(cleanDirectUrl)) {
            throw InfobipError(400, "Audio URL অবশ্যই বৈধ পাবলিক https:// লিংক হতে হবে")
        }
        val cleanTemplate = textTemplate.trim()
        if (filesToUpload.isEmpty() && cleanDirectUrl.isEmpty() && cleanTemplate.isEmpty()) {
            throw InfobipError(400, "মেসেজ লিখুন অথবা ভয়েস ফাইল/Audio URL দিন")
        }
        for (f in filesToUpload) {
            validateAudioFile(f)
        }

        val dncNormalized = dncNumbers.mapNotNull { normalizeBdMobile(it) }.toSet()
        val seen = HashSet<String>()
        val validBatchItems = ArrayList<Pair<BulkRecipient, String>>()
        var skippedInvalid = 0
        var skippedDnc = 0
        for (r in recipients) {
            val norm = normalizeBdMobile(r.phone)
            if (norm == null) {
                skippedInvalid++
                continue
            }
            if (norm in dncNormalized) {
                skippedDnc++
                continue
            }
            if (!seen.add(norm)) continue
            validBatchItems.add(r to norm)
        }
        if (validBatchItems.isEmpty()) {
            throw InfobipError(400, "কিউতে পাঠানোর মতো কোনো বৈধ নম্বর নেই (ভুল: $skippedInvalid, DNC বাদ: $skippedDnc)")
        }

        var uploadExpiresAtMs = 0L
        val resolvedAudioUrls = ArrayList<String>()
        if (filesToUpload.isNotEmpty()) {
            for ((fi, file) in filesToUpload.withIndex()) {
                val unguessableName = generateUnguessableFileName(file.name)
                val mime = audioMimeType(file.name)
                onProgress("ভয়েস আপলোড হচ্ছে (${fi + 1}/${filesToUpload.size}) — ১ ঘণ্টা পর অটো-ডিলিট…")
                val uploaded = try {
                    uploader.uploadAndGetPublicUrl(file, unguessableName, mime).trim()
                } catch (e: InfobipError) {
                    throw e
                } catch (e: Exception) {
                    throw InfobipError(502, "অডিও আপলোড ব্যর্থ: ${sanitizeErrorDetail(e.message ?: "নেটওয়ার্ক সমস্যা", cleanKey)}")
                }
                if (!isValidPublicAudioUrl(uploaded)) {
                    throw InfobipError(502, "আপলোড হোস্ট থেকে বৈধ পাবলিক https:// লিংক পাওয়া যায়নি")
                }
                if (audioProber != null) {
                    verifyRemoteAudioUrl(uploaded, audioProber)
                } else if (!uploader.verifyHeadOk(uploaded)) {
                    throw InfobipError(502, "আপলোড হওয়া অডিও লিংকটি সরাসরি খোলা যায়নি (HEAD চেক ব্যর্থ)")
                }
                resolvedAudioUrls.add(uploaded)
            }
            uploadExpiresAtMs = nowMs + TEMP_UPLOAD_TTL_MS
        } else if (cleanDirectUrl.isNotEmpty()) {
            if (directAudioExpiresAtMs > 0L && isAudioUrlExpiredOrExpiring(directAudioExpiresAtMs, retryConfig, nowMs)) {
                throw InfobipError(400, "Audio URL-এর মেয়াদ শেষ বা ৫ মিনিট/রিট্রাই উইন্ডোর কম বাকি — নতুন করে আপলোড করুন।")
            }
            if (audioProber != null) {
                verifyRemoteAudioUrl(cleanDirectUrl, audioProber)
            }
            resolvedAudioUrls.add(cleanDirectUrl)
            uploadExpiresAtMs = directAudioExpiresAtMs
        }

        val effectiveRetry = if (uploadExpiresAtMs > 0L) {
            clampRetryConfigForExpiry(retryConfig, uploadExpiresAtMs, nowMs)
        } else retryConfig

        val safeBatchSize = batchSize.coerceIn(1, BULK_BATCH_SIZE)
        val batches = validBatchItems.chunked(safeBatchSize)
        val allResults = ArrayList<BulkItemResult>(validBatchItems.size)
        var cancelled = false
        var offset = 0
        for ((bi, batch) in batches.withIndex()) {
            if (shouldStop()) {
                cancelled = true
                break
            }
            onProgress("ব্যাচ ${bi + 1}/${batches.size} পাঠানো হচ্ছে (${batch.size}টি নম্বর)…")
            val batchRecipients = batch.map { it.first }
            val payload = buildBulkVoicePayload(
                from = cleanFrom,
                recipients = batchRecipients,
                textTemplate = cleanTemplate,
                language = language,
                audioFileUrl = resolvedAudioUrls.firstOrNull().orEmpty(),
                retryConfig = effectiveRetry,
                bulkId = "$bulkId-b${bi + 1}",
                audioFileUrls = resolvedAudioUrls,
                recipientOffset = offset
            )
            val resp = transport.postJson(
                url = "$base/tts/3/advanced",
                authHeader = "App $cleanKey",
                body = payload
            )
            allResults.addAll(parseBulkResponse(resp.code, resp.body, batch, cleanKey))
            offset += batch.size
        }
        val sentCount = allResults.count { it.ok }
        val rejectedCount = allResults.count { !it.ok }
        return BulkCampaignResult(
            bulkId = bulkId,
            audioFileUrl = resolvedAudioUrls.firstOrNull().orEmpty(),
            sentCount = sentCount,
            rejectedCount = rejectedCount,
            skippedInvalid = skippedInvalid,
            skippedDnc = skippedDnc,
            cancelled = cancelled,
            results = allResults,
            audioFileUrls = resolvedAudioUrls,
            audioExpiresAtMs = uploadExpiresAtMs
        )
    }

    private val MESSAGE_ID_NOTE_REGEX = Regex("ID:\\s*([A-Za-z0-9._-]+)")

    /** কিউ note থেকে Infobip `messageId` বের করে। */
    fun extractMessageId(note: String): String? =
        MESSAGE_ID_NOTE_REGEX.find(note)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    /** VIP নম্বরগুলোকে বাল্ক তালিকার একদম সামনে নিয়ে আসে। */
    fun prioritizeVipRecipients(
        recipients: List<BulkRecipient>,
        vipNumbers: Set<String>
    ): Pair<List<BulkRecipient>, Int> {
        if (vipNumbers.isEmpty()) return recipients to 0
        val vips = ArrayList<BulkRecipient>()
        val rest = ArrayList<BulkRecipient>()
        for (r in recipients) {
            if (VipBypassLogic.isVip(r.phone, vipNumbers)) vips.add(r) else rest.add(r)
        }
        return (vips + rest) to vips.size
    }

    /** Infobip `/tts/3/logs` স্ট্যাটাস ও এরর কোডকে অ্যাপের `EntryStatus`-এ রূপান্তর করে। */
    fun mapLogToEntryStatus(
        groupName: String,
        statusName: String,
        errorName: String,
        durationSec: Long,
        answerTime: String
    ): EntryStatus {
        val g = groupName.uppercase()
        val s = statusName.uppercase()
        val e = errorName.uppercase()
        val hasRealError = e.isNotBlank() && e != "NO_ERROR" &&
            (e.contains("FAIL") || e.contains("ERROR") || e.contains("INVALID") || e.contains("CREDIT"))
        return when {
            e == "VOICE_ANSWERED" || answerTime.isNotBlank() || durationSec > 0L -> EntryStatus.ANSWERED
            e.contains("NO_ANSWER") || s.contains("NO_ANSWER") -> EntryStatus.NO_ANSWER
            e.contains("BUSY") || s.contains("BUSY") -> EntryStatus.BUSY
            g == "REJECTED" || e.contains("REJECT") || s.contains("REJECT") -> EntryStatus.REJECTED
            g == "DELIVERED" && !hasRealError -> EntryStatus.ANSWERED
            g in setOf("UNDELIVERABLE", "EXPIRED") || hasRealError ->
                EntryStatus.FAILED
            else -> EntryStatus.UNKNOWN
        }
    }

    /** Infobip ডেলিভারি রিপোর্টের সংক্ষিপ্ত বাংলা সারাংশ তৈরি করে (লাইভ ট্রান্সক্রিপ্ট নয়)। */
    fun buildStructuredSummaryBn(
        status: EntryStatus,
        durationSec: Long,
        errorName: String,
        description: String,
        errorId: Int? = null,
        statusName: String = ""
    ): String {
        val codeName = errorName.ifBlank { statusName }.trim()
        val idPart = if (errorId != null && errorId != 0) " #$errorId" else ""
        if (status != EntryStatus.ANSWERED && isNotEnoughCreditsError(errorId, errorName, statusName, description)) {
            return formatRejectionReasonBn(errorId, errorName, statusName, description)
        }
        val tagCore = when {
            codeName.isNotBlank() && description.isNotBlank() -> "$codeName$idPart — $description"
            codeName.isNotBlank() -> "$codeName$idPart"
            description.isNotBlank() -> "$description$idPart"
            errorId != null && errorId != 0 -> "#$errorId"
            else -> ""
        }
        val tagSuffix = if (tagCore.isNotBlank()) " ($tagCore)" else ""
        return when (status) {
            EntryStatus.ANSWERED ->
                if (durationSec > 0L) "কল রিসিভ হয়েছে · কথা হয়েছে ${durationSec} সেকেন্ড$tagSuffix"
                else "কল রিসিভ হয়েছে$tagSuffix"
            EntryStatus.NO_ANSWER -> "কল রিসিভ হয়নি (No Answer)$tagSuffix"
            EntryStatus.BUSY -> "নম্বর ব্যস্ত ছিল (Busy)$tagSuffix"
            EntryStatus.REJECTED -> "কল প্রত্যাখ্যাত (Rejected)$tagSuffix"
            EntryStatus.FAILED -> "কল ব্যর্থ (Failed)$tagSuffix"
            else -> "Queue-তে আছে, final status-এর অপেক্ষা…$tagSuffix"
        }
    }

    fun parseVoiceLogs(code: Int, body: String, secretToRedact: String = ""): List<VoiceLogEntry> {
        val root = try { MiniJson.parse(body) as? Map<*, *> } catch (_: Exception) { null }
        if (code !in 200..299) {
            val detail = extractServiceExceptionDetail(root, body, secretToRedact)
            throw InfobipError(code, friendlyError(code, detail))
        }
        val results = (root?.get("results") as? List<*>) ?: emptyList<Any>()
        return results.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val msgId = m["messageId"]?.toString().orEmpty().trim()
            val toRaw = m["to"]?.toString().orEmpty()
            val normTo = normalizeBdMobile(toRaw) ?: toRaw
            val statusObj = m["status"] as? Map<*, *>
            val errObj = m["error"] as? Map<*, *>
            val vcObj = m["voiceCall"] as? Map<*, *>
            val groupName = statusObj?.get("groupName")?.toString().orEmpty().uppercase()
            val statusName = statusObj?.get("name")?.toString().orEmpty()
            val errorName = errObj?.get("name")?.toString().orEmpty()
            val numericId = pickNumericErrorId(errObj, statusObj)
            val descRaw = errObj?.get("description")?.toString().orEmpty()
                .ifBlank { statusObj?.get("description")?.toString().orEmpty() }
            val desc = sanitizeErrorDetail(descRaw, secretToRedact)
            val durationSec = ((vcObj?.get("duration") ?: m["duration"]) as? Number)?.toLong() ?: 0L
            val answerTime = vcObj?.get("answerTime")?.toString().orEmpty()
            val mapped = mapLogToEntryStatus(groupName, statusName, errorName, durationSec, answerTime)
            val isDelivered = groupName == "DELIVERED" && mapped == EntryStatus.ANSWERED
            val isTerminal = groupName in TERMINAL_GROUPS || mapped in setOf(
                EntryStatus.ANSWERED, EntryStatus.NO_ANSWER, EntryStatus.BUSY, EntryStatus.REJECTED, EntryStatus.FAILED
            )
            val summary = buildStructuredSummaryBn(mapped, durationSec, errorName, desc, numericId, statusName)
            VoiceLogEntry(
                messageId = msgId,
                to = normTo,
                groupName = groupName,
                statusName = statusName,
                errorName = errorName,
                errorId = numericId,
                description = desc,
                durationSec = durationSec,
                answerTime = answerTime,
                mappedStatus = mapped,
                summaryBn = summary,
                isTerminal = isTerminal,
                isDelivered = isDelivered
            )
        }
    }

    private val defaultGetTransport = GetTransport { url, authHeader ->
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", authHeader)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val respBody = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            HttpResp(code, respBody)
        } finally {
            conn.disconnect()
        }
    }

    /** গত ৪৮ ঘণ্টার Infobip Voice লগ (`GET /tts/3/logs`) এনে রিসিভ স্ট্যাটাস ও দৈর্ঘ্য দেয়। */
    fun fetchVoiceLogs(
        baseUrlRaw: String,
        apiKey: String,
        messageIds: List<String> = emptyList(),
        bulkId: String = "",
        limit: Int = 100,
        getTransport: GetTransport = defaultGetTransport
    ): List<VoiceLogEntry> {
        val base = normalizeBaseUrl(baseUrlRaw)
            ?: throw InfobipError(400, "ভুল Base URL — শুধু https://xxxx.api.infobip.com অনুমোদিত")
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw InfobipError(401, "আগে Infobip API key বসান বা পেস্ট করুন")
        }
        val params = ArrayList<String>()
        params.add("limit=${limit.coerceIn(1, 1000)}")
        messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(50).forEach { id ->
            params.add("messageId=${URLEncoder.encode(id, "UTF-8")}")
        }
        if (bulkId.isNotBlank()) {
            params.add("bulkId=${URLEncoder.encode(bulkId.trim(), "UTF-8")}")
        }
        val url = "$base/tts/3/logs?${params.joinToString("&")}"
        val resp = getTransport.get(url, "App $cleanKey")
        return parseVoiceLogs(resp.code, resp.body, cleanKey)
    }
}
