package com.farid.simvoicecall

import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * ব্যবহারকারীর নিজের Infobip Base URL ও API key দিয়ে ডিজিটাল ভয়েস কল (TTS বা MP3/WAV URL)।
 * কোনো API key অ্যাপে হার্ডকোড নেই; key Android Keystore-এ AES-GCM এনক্রিপ্টেড থাকে ও হেডারে যায়।
 */
object InfobipClient {

    class InfobipError(val code: Int, msg: String) : Exception(msg)

    data class CallResultInfo(
        val ok: Boolean,
        val messageId: String,
        val statusName: String,
        val description: String
    )

    data class HttpResp(val code: Int, val body: String)

    fun interface HttpTransport {
        fun postJson(url: String, authHeader: String, body: String): HttpResp
    }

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

    val LANGUAGES = listOf(
        "bn" to "বাংলা (bn)",
        "en" to "ইংরেজি (en)"
    )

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
        if (cleanAudio.isNotEmpty() && !cleanAudio.startsWith("https://", ignoreCase = true)) {
            throw InfobipError(400, "Audio URL অবশ্যই https:// দিয়ে শুরু হতে হবে")
        }
        val cleanText = textRaw.trim()
        if (cleanAudio.isEmpty() && cleanText.isEmpty()) {
            throw InfobipError(400, "মেসেজ লিখুন অথবা MP3/WAV Audio URL দিন")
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
     * `destinations: [{"to": "..."}]`, ঐচ্ছিক `from`, এবং TTS হলে শুধু `text` + `language` ("bn") — `voice` object নেই।
     */
    fun buildVoicePayload(
        from: String,
        to: String,
        text: String,
        language: String = "bn",
        audioFileUrl: String = ""
    ): String {
        val validTo = normalizeBdMobile(to)
            ?: throw InfobipError(400, "সঠিক বাংলাদেশি To নম্বর ছাড়া payload বানানো যাবে না")
        val cleanAudio = audioFileUrl.trim()
        if (cleanAudio.isNotEmpty() && !cleanAudio.startsWith("https://", ignoreCase = true)) {
            throw InfobipError(400, "Audio URL অবশ্যই https:// দিয়ে শুরু হতে হবে")
        }
        val cleanText = text.trim()
        if (cleanAudio.isEmpty() && cleanText.isEmpty()) {
            throw InfobipError(400, "মেসেজ লিখুন অথবা MP3/WAV Audio URL দিন")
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
        return MiniJson.stringify(
            linkedMapOf<String, Any?>("messages" to listOf(msg))
        )
    }

    fun parseResponse(code: Int, body: String, secretToRedact: String = ""): CallResultInfo {
        val root = try { MiniJson.parse(body) as? Map<*, *> } catch (_: Exception) { null }
        if (code in 200..299) {
            val messages = root?.get("messages") as? List<*>
            val first = messages?.firstOrNull() as? Map<*, *>
                ?: throw InfobipError(code, "Infobip থেকে কোনো message status পাওয়া যায়নি")
            val status = first["status"] as? Map<*, *>
            val msgId = first["messageId"]?.toString().orEmpty()
            val groupName = status?.get("groupName")?.toString().orEmpty().uppercase()
            val statusName = status?.get("name")?.toString().orEmpty().ifBlank { "ACCEPTED" }
            val descRaw = status?.get("description")?.toString().orEmpty()
            val desc = sanitizeErrorDetail(descRaw, secretToRedact).ifBlank { "কল গ্রহণ করা হয়েছে" }
            val upperName = statusName.uppercase()
            val isRejected = groupName in REJECTED_GROUPS ||
                upperName.startsWith("REJECTED") ||
                upperName.startsWith("UNDELIVERABLE") ||
                upperName.startsWith("EXPIRED")
            if (isRejected) {
                throw InfobipError(code, "Infobip কল প্রত্যাখ্যান করেছে ($statusName): $desc")
            }
            return CallResultInfo(ok = true, messageId = msgId, statusName = statusName, description = desc)
        }
        val reqErr = root?.get("requestError") as? Map<*, *>
        val svcEx = reqErr?.get("serviceException") as? Map<*, *>
        val baseText = svcEx?.get("text")?.toString().orEmpty()
        val valErrors = svcEx?.get("validationErrors") as? Map<*, *>
        val valSummary = valErrors?.entries?.joinToString("; ") { (k, v) ->
            val vText = (v as? List<*>)?.joinToString(", ") ?: v?.toString().orEmpty()
            "$k: $vText"
        }.orEmpty()
        val combined = listOf(baseText, valSummary).filter { it.isNotBlank() }.joinToString(" — ")
        val detail = sanitizeErrorDetail(
            if (combined.isNotBlank()) combined else body.take(400),
            secretToRedact
        )
        throw InfobipError(code, friendlyError(code, detail))
    }

    private fun friendlyError(code: Int, detail: String): String {
        val suffix = if (detail.isNotBlank()) " ($detail)" else ""
        return when (code) {
            401 -> "Infobip API key ভুল বা মেয়াদ শেষ$suffix"
            403 -> "অনুমতি নেই — ফ্রি ট্রায়ালে শুধু ভেরিফাই করা নম্বরেই কল যাবে$suffix"
            400 -> "তথ্য বা নম্বর ফরম্যাট ঠিক নয়$suffix"
            404 -> "Base URL ঠিক নয় (পোর্টাল থেকে কপি করুন)$suffix"
            429 -> "কল সীমা বা রেট লিমিট শেষ হয়েছে$suffix"
            in 500..599 -> "Infobip সার্ভারে সাময়িক সমস্যা (HTTP $code)$suffix"
            else -> "Infobip এরর (HTTP $code)$suffix"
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

    /** Infobip Advanced Voice API (`POST /tts/3/advanced`) দিয়ে টেস্ট কল পাঠায়। */
    fun sendVoiceCall(
        baseUrlRaw: String,
        apiKey: String,
        fromRaw: String,
        toRaw: String,
        text: String,
        language: String = "bn",
        audioFileUrl: String = "",
        transport: HttpTransport = defaultTransport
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
        val payload = buildVoicePayload(
            from = req.from,
            to = req.to,
            text = req.text,
            language = req.language,
            audioFileUrl = req.audioFileUrl
        )
        val resp = transport.postJson(
            url = "${req.baseUrl}/tts/3/advanced",
            authHeader = "App ${req.apiKey}",
            body = payload
        )
        return parseResponse(resp.code, resp.body, req.apiKey)
    }
}
