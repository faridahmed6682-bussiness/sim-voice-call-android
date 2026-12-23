package com.farid.simvoicecall

import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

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
    private val TERMINAL_CALL_STATES = setOf(
        "FINISHED", "FAILED", "BUSY", "NO_ANSWER", "CANCELLED", "REJECTED", "DISCONNECTED"
    )
    const val MAX_AUDIO_BYTES = 4 * 1024 * 1024L
    val SUPPORTED_AUDIO_EXTS = setOf("wav", "mp3", "m4a", "ogg", "aac")

    data class CallsVoiceResult(
        val ok: Boolean,
        val fileId: String,
        val callId: String,
        val callsConfigurationId: String,
        val description: String
    )

    interface CallsTransport {
        fun get(url: String, authHeader: String): HttpResp
        fun postJson(url: String, authHeader: String, body: String): HttpResp
        fun postMultipartFile(url: String, authHeader: String, file: File, mimeType: String): HttpResp
    }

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

    fun audioMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "m4a", "mp4" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            "aac" -> "audio/aac"
            else -> "application/octet-stream"
        }
    }

    /** Calls API আপলোডের আগে অডিও ফাইল (অস্তিত্ব, এক্সটেনশন, ৪ MB সীমা) যাচাই করে। */
    fun validateAudioFile(file: File) {
        if (!file.exists() || !file.isFile) {
            throw InfobipError(400, "বাছাই করা অডিও ফাইলটি পাওয়া যায়নি")
        }
        val len = file.length()
        if (len <= 0L) {
            throw InfobipError(400, "অডিও ফাইলটি খালি")
        }
        if (len > MAX_AUDIO_BYTES) {
            val mb = String.format(java.util.Locale.US, "%.2f", len / (1024.0 * 1024.0))
            throw InfobipError(400, "অডিও ফাইলটি $mb MB — Infobip সর্বোচ্চ ৪ MB অনুমোদন করে")
        }
        val ext = file.name.substringAfterLast('.', "").lowercase()
        if (ext !in SUPPORTED_AUDIO_EXTS) {
            throw InfobipError(400, "অসমর্থিত ফরম্যাট (.$ext) — WAV/MP3/M4A/OGG/AAC দিন")
        }
    }

    fun buildCallsCreatePayload(
        callsConfigurationId: String,
        to: String,
        from: String = ""
    ): String {
        val cfg = callsConfigurationId.trim()
        if (cfg.isEmpty()) {
            throw InfobipError(400, "Calls Configuration ID পাওয়া যায়নি")
        }
        val validTo = normalizeBdMobile(to)
            ?: throw InfobipError(400, "সঠিক বাংলাদেশি To নম্বর ছাড়া কল পাঠানো যাবে না")
        val cleanFrom = normalizeOptionalFrom(from)
            ?: throw InfobipError(400, "From নম্বর ঠিক নয় (ঐচ্ছিক — খালি রাখতে পারেন)")
        val body = linkedMapOf<String, Any?>(
            "callsConfigurationId" to cfg,
            "endpoint" to linkedMapOf<String, Any?>(
                "type" to "PHONE",
                "phoneNumber" to validTo
            )
        )
        if (cleanFrom.isNotEmpty()) {
            body["from"] = cleanFrom
        }
        return MiniJson.stringify(body)
    }

    fun buildCallsPlayPayload(fileId: String, loopCount: Int = 1): String {
        val cleanId = fileId.trim()
        if (cleanId.isEmpty()) {
            throw InfobipError(400, "আপলোড হওয়া ফাইলের ID পাওয়া যায়নি")
        }
        return MiniJson.stringify(
            linkedMapOf<String, Any?>(
                "loopCount" to loopCount.coerceIn(1, 5),
                "content" to linkedMapOf<String, Any?>(
                    "type" to "FILE",
                    "fileId" to cleanId
                )
            )
        )
    }

    private fun readHttpResp(conn: HttpURLConnection): HttpResp {
        val code = conn.responseCode
        val respBody = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        return HttpResp(code, respBody)
    }

    private val defaultCallsTransport = object : CallsTransport {
        override fun get(url: String, authHeader: String): HttpResp {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 25_000
                instanceFollowRedirects = false
                setRequestProperty("Authorization", authHeader)
                setRequestProperty("Accept", "application/json")
            }
            return try { readHttpResp(conn) } finally { conn.disconnect() }
        }

        override fun postJson(url: String, authHeader: String, body: String): HttpResp {
            return defaultTransport.postJson(url, authHeader, body)
        }

        override fun postMultipartFile(
            url: String,
            authHeader: String,
            file: File,
            mimeType: String
        ): HttpResp {
            val boundary = "----SimVoiceCall${UUID.randomUUID().toString().replace("-", "")}"
            val safeName = file.name.replace(Regex("[\"\\r\\n]"), "_")
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 25_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("Authorization", authHeader)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }
            return try {
                DataOutputStream(conn.outputStream).use { out ->
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\n")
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
                readHttpResp(conn)
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun parseOrThrowError(resp: HttpResp, apiKey: String, stepLabel: String): Map<*, *> {
        val root = try { MiniJson.parse(resp.body) as? Map<*, *> } catch (_: Exception) { null }
        if (resp.code in 200..299) {
            return root ?: emptyMap<String, Any?>()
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
            if (combined.isNotBlank()) combined else resp.body.take(400),
            apiKey
        )
        val extraHint = if (resp.code == 401 || resp.code == 403) {
            " (Calls API-এর জন্য API key-তে calls:manage ও calls:media:manage পারমিশন লাগবে)"
        } else ""
        throw InfobipError(resp.code, "$stepLabel ব্যর্থ: ${friendlyError(resp.code, detail)}$extraHint")
    }

    private fun resolveCallsConfigurationId(
        baseUrl: String,
        authHeader: String,
        apiKey: String,
        transport: CallsTransport
    ): String {
        val listResp = transport.get("$baseUrl/calls/1/configurations", authHeader)
        if (listResp.code in 200..299) {
            val parsed = try { MiniJson.parse(listResp.body) } catch (_: Exception) { null }
            val items = when (parsed) {
                is Map<*, *> -> parsed["results"] as? List<*>
                is List<*> -> parsed
                else -> null
            }
            val existingId = (items?.firstOrNull() as? Map<*, *>)?.get("id")?.toString().orEmpty().trim()
            if (existingId.isNotEmpty()) return existingId
        } else if (listResp.code == 401 || listResp.code == 403) {
            parseOrThrowError(listResp, apiKey, "Calls কনফিগ পড়া")
        }
        val createResp = transport.postJson(
            "$baseUrl/calls/1/configurations",
            authHeader,
            MiniJson.stringify(linkedMapOf<String, Any?>("name" to "SIM Voice Call"))
        )
        val created = parseOrThrowError(createResp, apiKey, "Calls কনফিগ তৈরি")
        val newId = created["id"]?.toString().orEmpty().trim()
        if (newId.isEmpty()) {
            throw InfobipError(createResp.code, "Calls কনফিগ তৈরি হয়েছে কিন্তু ID পাওয়া যায়নি")
        }
        return newId
    }

    /**
     * অ্যাপের সেভ করা ভয়েস ফাইল Infobip Calls API-তে আপলোড করে কল পাঠায় ও রিসিভ হলে ফাইলটি বাজায়।
     * ধাপ: POST /calls/1/files -> GET/POST /calls/1/configurations -> POST /calls/1/calls
     *      -> poll GET /calls/1/calls/{callId} -> POST /calls/1/calls/{callId}/play
     */
    fun sendRecordedVoiceCall(
        baseUrlRaw: String,
        apiKey: String,
        fromRaw: String,
        toRaw: String,
        audioFile: File,
        savedCallsConfigId: String = "",
        transport: CallsTransport = defaultCallsTransport,
        pollIntervalMs: Long = 1500L,
        maxWaitMs: Long = 65_000L,
        sleepFn: (Long) -> Unit = { Thread.sleep(it) },
        onProgress: (String) -> Unit = {}
    ): CallsVoiceResult {
        val req = validateRequest(
            baseUrlRaw = baseUrlRaw,
            apiKeyRaw = apiKey,
            fromRaw = fromRaw,
            toRaw = toRaw,
            textRaw = "voice-file",
            languageRaw = "bn",
            audioFileUrlRaw = ""
        )
        validateAudioFile(audioFile)
        val authHeader = "App ${req.apiKey}"

        // 1. Upload audio file to Infobip Calls media storage
        onProgress("১/৪ অডিও আপলোড হচ্ছে (${audioFile.name})…")
        val uploadResp = transport.postMultipartFile(
            url = "${req.baseUrl}/calls/1/files",
            authHeader = authHeader,
            file = audioFile,
            mimeType = audioMimeType(audioFile.name)
        )
        val uploadMap = parseOrThrowError(uploadResp, req.apiKey, "অডিও আপলোড")
        val fileId = (uploadMap["id"] ?: uploadMap["fileId"])?.toString().orEmpty().trim()
        if (fileId.isEmpty()) {
            throw InfobipError(uploadResp.code, "অডিও আপলোড হয়েছে কিন্তু fileId পাওয়া যায়নি")
        }

        // 2. Resolve or create Calls Configuration
        onProgress("২/৪ Calls কনফিগ প্রস্তুত হচ্ছে…")
        var configId = savedCallsConfigId.trim().ifEmpty {
            resolveCallsConfigurationId(req.baseUrl, authHeader, req.apiKey, transport)
        }

        // 3. Create outbound call leg (retry once with fresh config if cached config returns 404)
        onProgress("৩/৪ কল পাঠানো হচ্ছে — রিং হলে রিসিভ করুন…")
        var callResp = transport.postJson(
            url = "${req.baseUrl}/calls/1/calls",
            authHeader = authHeader,
            body = buildCallsCreatePayload(configId, req.to, req.from)
        )
        if (callResp.code == 404 && savedCallsConfigId.isNotBlank()) {
            configId = resolveCallsConfigurationId(req.baseUrl, authHeader, req.apiKey, transport)
            callResp = transport.postJson(
                url = "${req.baseUrl}/calls/1/calls",
                authHeader = authHeader,
                body = buildCallsCreatePayload(configId, req.to, req.from)
            )
        }
        val callMap = parseOrThrowError(callResp, req.apiKey, "কল শুরু")
        val callId = (callMap["id"] ?: callMap["callId"])?.toString().orEmpty().trim()
        if (callId.isEmpty()) {
            throw InfobipError(callResp.code, "কল তৈরি হয়েছে কিন্তু callId পাওয়া যায়নি")
        }

        // 4. Poll until answered (ESTABLISHED / answerTime)
        var elapsed = 0L
        var lastState = callMap["state"]?.toString().orEmpty().uppercase().ifBlank { "CALLING" }
        var answered = lastState == "ESTABLISHED" ||
            callMap["answerTime"]?.toString().orEmpty().isNotBlank()
        while (!answered && elapsed <= maxWaitMs) {
            if (lastState in TERMINAL_CALL_STATES) {
                throw InfobipError(409, "কল রিসিভ হয়নি বা কেটে গেছে ($lastState)")
            }
            if (elapsed > 0L) sleepFn(pollIntervalMs)
            val statusResp = transport.get("${req.baseUrl}/calls/1/calls/$callId", authHeader)
            if (statusResp.code == 404) {
                throw InfobipError(404, "রিসিভ হওয়ার আগেই কল শেষ হয়ে গেছে (Call ID: $callId)")
            }
            val stMap = parseOrThrowError(statusResp, req.apiKey, "কলের অবস্থা যাচাই")
            lastState = stMap["state"]?.toString().orEmpty().uppercase().ifBlank { lastState }
            val answerTime = stMap["answerTime"]?.toString().orEmpty()
            answered = lastState == "ESTABLISHED" || answerTime.isNotBlank()
            if (!answered && lastState in TERMINAL_CALL_STATES) {
                throw InfobipError(409, "কল রিসিভ হয়নি বা কেটে গেছে ($lastState)")
            }
            if (!answered) {
                onProgress("৩/৪ কলের অপেক্ষা ($lastState)… রিসিভ করুন")
            }
            elapsed += pollIntervalMs
        }
        if (!answered) {
            throw InfobipError(408, "নির্দিষ্ট সময়ে কল রিসিভ হয়নি (শেষ অবস্থা: $lastState)")
        }

        // 5. Play uploaded audio file on the established call
        onProgress("৪/৪ আপনার তৈরি ভয়েস বাজানো হচ্ছে…")
        val playResp = transport.postJson(
            url = "${req.baseUrl}/calls/1/calls/$callId/play",
            authHeader = authHeader,
            body = buildCallsPlayPayload(fileId = fileId, loopCount = 1)
        )
        parseOrThrowError(playResp, req.apiKey, "ভয়েস প্লে")
        return CallsVoiceResult(
            ok = true,
            fileId = fileId,
            callId = callId,
            callsConfigurationId = configId,
            description = "কল রিসিভ হয়েছে ও '${audioFile.name}' বাজানো শুরু হয়েছে"
        )
    }
}
