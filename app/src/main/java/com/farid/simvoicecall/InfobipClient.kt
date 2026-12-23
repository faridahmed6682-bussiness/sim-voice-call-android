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

    val LANGUAGES = listOf(
        "bn-BD" to "বাংলা (বাংলাদেশ - bn-BD)",
        "bn-IN" to "বাংলা (ভারত - bn-IN)",
        "en" to "ইংরেজি (en)"
    )

    /** খালি বা ভুল Base URL যাচাই করে https://{host} ফরম্যাটে ফেরত দেয়। */
    fun normalizeBaseUrl(raw: String): String? {
        var s = raw.trim().trimEnd('/')
        if (s.isEmpty()) return null
        if (!s.startsWith("https://", ignoreCase = true)) {
            if (s.startsWith("http://", ignoreCase = true)) return null
            s = "https://$s"
        }
        return try {
            val u = URL(s)
            if (u.protocol != "https" || u.host.isNullOrBlank()) null
            else "https://${u.host}"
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

    /** বাংলাদেশি বা আন্তর্জাতিক নম্বরকে (বাংলা/ইংরেজি ডিজিট) E.164 ডিজিটে (+ ছাড়া) রূপান্তর করে। */
    fun normalizePhone(raw: String): String? {
        val digits = asciiDigits(raw)
        if (digits.isEmpty()) return null
        val normalized = when {
            digits.startsWith("00") && digits.length > 10 -> digits.drop(2)
            digits.startsWith("01") && digits.length == 11 -> "88$digits"
            else -> digits
        }
        return if (normalized.length in 8..15) normalized else null
    }

    fun buildVoicePayload(
        from: String,
        to: String,
        text: String,
        language: String,
        gender: String,
        audioFileUrl: String = ""
    ): String {
        val msg = linkedMapOf<String, Any?>(
            "destinations" to listOf(
                linkedMapOf<String, Any?>("to" to to)
            )
        )
        val cleanFrom = asciiDigits(from)
        if (cleanFrom.length in 6..15) {
            msg["from"] = cleanFrom
        }
        val cleanAudio = audioFileUrl.trim()
        if (cleanAudio.isNotEmpty()) {
            msg["audioFileUrl"] = cleanAudio
        } else {
            msg["text"] = text.trim()
            msg["language"] = language.ifBlank { "bn-BD" }
            msg["voice"] = linkedMapOf<String, Any?>(
                "gender" to if (gender.equals("male", ignoreCase = true)) "male" else "female"
            )
        }
        return MiniJson.stringify(
            linkedMapOf<String, Any?>("messages" to listOf(msg))
        )
    }

    fun parseResponse(code: Int, body: String): CallResultInfo {
        val root = try { MiniJson.parse(body) as? Map<*, *> } catch (_: Exception) { null }
        if (code in 200..299) {
            val messages = root?.get("messages") as? List<*>
            val first = messages?.firstOrNull() as? Map<*, *>
            val status = first?.get("status") as? Map<*, *>
            val msgId = first?.get("messageId")?.toString().orEmpty()
            val statusName = status?.get("name")?.toString().orEmpty().ifBlank { "ACCEPTED" }
            val desc = status?.get("description")?.toString().orEmpty()
                .ifBlank { "কল গ্রহণ করা হয়েছে" }
            return CallResultInfo(ok = true, messageId = msgId, statusName = statusName, description = desc)
        }
        val reqErr = root?.get("requestError") as? Map<*, *>
        val svcEx = reqErr?.get("serviceException") as? Map<*, *>
        val baseText = svcEx?.get("text")?.toString().orEmpty()
        val valErrors = svcEx?.get("validationErrors") as? Map<*, *>
        val valSummary = valErrors?.entries?.take(2)?.joinToString("; ") { (k, v) ->
            val vText = (v as? List<*>)?.joinToString(", ") ?: v?.toString().orEmpty()
            "$k: $vText"
        }.orEmpty()
        val detail = listOf(baseText, valSummary).filter { it.isNotBlank() }.joinToString(" — ")
        val msg = friendlyError(code, detail)
        throw InfobipError(code, msg)
    }

    private fun friendlyError(code: Int, detail: String): String {
        val suffix = if (detail.isNotBlank()) " (${detail.take(120)})" else ""
        return when (code) {
            401 -> "Infobip API key ভুল বা মেয়াদ শেষ$suffix"
            403 -> "অনুমতি নেই — ফ্রি ট্রায়ালে শুধু ভেরিফাই করা নম্বরেই কল যাবে$suffix"
            400 -> "তথ্য বা নম্বর ফরম্যাট ঠিক নয়$suffix"
            404 -> "Base URL ঠিক নয় (পোর্টাল থেকে কপি করুন)$suffix"
            429 -> "কল সীমা বা রেট লিমিট শেষ হয়েছে$suffix"
            in 500..599 -> "Infobip সার্ভারে সাময়িক সমস্যা (HTTP $code)"
            else -> "Infobip এরর (HTTP $code)$suffix"
        }
    }

    /** Infobip Advanced Voice API (`POST /tts/3/advanced`) দিয়ে টেস্ট কল পাঠায়। */
    fun sendVoiceCall(
        baseUrlRaw: String,
        apiKey: String,
        fromRaw: String,
        toRaw: String,
        text: String,
        language: String = "bn-BD",
        gender: String = "female",
        audioFileUrl: String = ""
    ): CallResultInfo {
        val base = normalizeBaseUrl(baseUrlRaw)
            ?: throw InfobipError(400, "সঠিক Infobip Base URL দিন (যেমন https://xxxxx.api.infobip.com)")
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) throw InfobipError(401, "আগে Infobip API key সেভ করুন")
        val normalizedFrom = normalizePhone(fromRaw)
            ?: if (asciiDigits(fromRaw).length in 6..15) asciiDigits(fromRaw)
            else throw InfobipError(
                400,
                "From নম্বর (Sender ID) দিন — Infobip পোর্টালের Voice টেস্ট পেজে দেখানো নম্বরটি (যেমন 442032864231)"
            )
        val to = normalizePhone(toRaw)
            ?: throw InfobipError(400, "সঠিক প্রাপকের নম্বর দিন (যেমন 017XXXXXXXX বা 88017XXXXXXXX)")
        val cleanAudio = audioFileUrl.trim()
        if (cleanAudio.isNotEmpty() && !cleanAudio.startsWith("https://", ignoreCase = true)) {
            throw InfobipError(400, "Audio URL অবশ্যই https:// দিয়ে শুরু হতে হবে")
        }
        if (cleanAudio.isEmpty() && text.trim().isEmpty()) {
            throw InfobipError(400, "মেসেজ লিখুন অথবা MP3/WAV Audio URL দিন")
        }
        val payload = buildVoicePayload(
            from = normalizedFrom,
            to = to,
            text = text,
            language = language,
            gender = gender,
            audioFileUrl = cleanAudio
        )
        val conn = (URL("$base/tts/3/advanced").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 25_000
            readTimeout = 35_000
            setRequestProperty("Authorization", "App $cleanKey")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload)
                it.flush()
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return parseResponse(code, body)
        } finally {
            conn.disconnect()
        }
    }
}
