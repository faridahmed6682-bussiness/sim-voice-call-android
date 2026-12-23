package com.farid.simvoicecall

import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

/**
 * ওয়েববুক সার্ভার ছাড়াই কাজ করে এমন সব ভেরিফায়েড ক্লাউড ভয়েস প্রোভাইডার + কাস্টম REST API অ্যাডাপ্টার।
 * নোট: Plivo ও SignalWire-এ বহিঃস্থ XML `answer_url` সার্ভার বাধ্যতামূলক, তাই ওগুলো সরাসরি এখানে রাখা হয়নি।
 */
enum class CloudVoiceProvider(
    val id: String,
    val titleBn: String,
    val shortName: String,
    val priceBadgeBn: String,
    val defaultUrl: String,
    val urlHintBn: String,
    val idLabelBn: String,
    val secretLabelBn: String,
    val needsAccountId: Boolean,
    val requiresFrom: Boolean,
    val supportsAudioUrl: Boolean,
    val supportsTts: Boolean,
    val maxAudioBytes: Long,
    val authSummaryBn: String,
    val noteBn: String
) {
    INFOBIP(
        id = "infobip",
        titleBn = "Infobip",
        shortName = "Infobip",
        priceBadgeBn = "১৫ ফ্রি ট্রায়াল",
        defaultUrl = "https://4kp1l8.api.infobip.com",
        urlHintBn = "Base URL (যেমন https://xxxx.api.infobip.com)",
        idLabelBn = "",
        secretLabelBn = "Infobip API Key",
        needsAccountId = false,
        requiresFrom = false,
        supportsAudioUrl = true,
        supportsTts = true,
        maxAudioBytes = InfobipClient.MAX_AUDIO_BYTES,
        authSummaryBn = "App Key",
        noteBn = "ফ্রি ট্রায়ালে ১৫টি কল। বাংলা TTS, audioFileUrl (৪ MB), বাল্ক, মাল্টি-ভয়েস ও ৪৮ ঘণ্টার ডেলিভারি লগ সমর্থিত।"
    ),
    AWAJDIGITAL(
        id = "awajdigital",
        titleBn = "AwajDigital (বাংলাদেশ)",
        shortName = "AwajDigital",
        priceBadgeBn = "🇧🇩 ~৳০.৫৫/মি.",
        defaultUrl = "https://api.awajdigital.com/api",
        urlHintBn = "Base URL (ডিফল্ট: https://api.awajdigital.com/api)",
        idLabelBn = "",
        secretLabelBn = "AwajDigital Bearer Token",
        needsAccountId = false,
        requiresFrom = false,
        supportsAudioUrl = true,
        supportsTts = true,
        maxAudioBytes = InfobipClient.MAX_AUDIO_BYTES,
        authSummaryBn = "Bearer Token",
        noteBn = "বাংলাদেশি সবচেয়ে সাশ্রয়ী ভয়েস/OBD গেটওয়ে (~৳০.৫৫/মি., মাসিক ফি নেই)। সরাসরি বাংলা TTS ও অডিও URL কল সমর্থিত; From (096...) ঐচ্ছিক।"
    ),
    MOCEAN(
        id = "mocean",
        titleBn = "MoceanAPI (এশিয়া/BD)",
        shortName = "MoceanAPI",
        priceBadgeBn = "🌏 সাশ্রয়ী এশিয়া",
        defaultUrl = "https://rest.moceanapi.com/rest/2/voice/dial",
        urlHintBn = "Endpoint (ডিফল্ট: https://rest.moceanapi.com/rest/2/voice/dial)",
        idLabelBn = "",
        secretLabelBn = "Mocean API Token (Bearer)",
        needsAccountId = false,
        requiresFrom = false,
        supportsAudioUrl = true,
        supportsTts = true,
        maxAudioBytes = InfobipClient.MAX_AUDIO_BYTES,
        authSummaryBn = "Bearer Token",
        noteBn = "এশিয়া-কেন্দ্রিক সাশ্রয়ী REST API — webhook ছাড়াই inline TTS (say) ও অডিও URL (play) কল পাঠায়; From ঐচ্ছিক।"
    ),
    TWILIO(
        id = "twilio",
        titleBn = "Twilio",
        shortName = "Twilio",
        priceBadgeBn = "আন্তর্জাতিক $",
        defaultUrl = "https://api.twilio.com",
        urlHintBn = "Base URL (ডিফল্ট: https://api.twilio.com)",
        idLabelBn = "Account SID (ACxxxx…)",
        secretLabelBn = "Auth Token",
        needsAccountId = true,
        requiresFrom = true,
        supportsAudioUrl = true,
        supportsTts = true,
        maxAudioBytes = InfobipClient.MAX_AUDIO_BYTES,
        authSummaryBn = "Basic SID:Token",
        noteBn = "ইনলাইন TwiML (<Say>/<Play>) — webhook ছাড়াই কাজ করে। আন্তর্জাতিক BD রেট তুলনামূলক বেশি ও From আবশ্যক।"
    ),
    CLICKSEND(
        id = "clicksend",
        titleBn = "ClickSend",
        shortName = "ClickSend",
        priceBadgeBn = "আন্তর্জাতিক $",
        defaultUrl = "https://rest.clicksend.com/v3/voice/send",
        urlHintBn = "Endpoint (ডিফল্ট: https://rest.clicksend.com/v3/voice/send)",
        idLabelBn = "ClickSend Username",
        secretLabelBn = "ClickSend API Key",
        needsAccountId = true,
        requiresFrom = false,
        supportsAudioUrl = false,
        supportsTts = true,
        maxAudioBytes = 0L,
        authSummaryBn = "Basic User:Key",
        noteBn = "সহজ JSON REST API — শুধু TTS কল সমর্থিত (অডিও ফাইল URL সমর্থিত নয়)।"
    ),
    MESSAGEBIRD(
        id = "messagebird",
        titleBn = "MessageBird (Bird)",
        shortName = "Bird",
        priceBadgeBn = "আন্তর্জাতিক $",
        defaultUrl = "https://voice.messagebird.com/calls",
        urlHintBn = "Endpoint (ডিফল্ট: https://voice.messagebird.com/calls)",
        idLabelBn = "",
        secretLabelBn = "AccessKey (Live/Test)",
        needsAccountId = false,
        requiresFrom = true,
        supportsAudioUrl = true,
        supportsTts = true,
        maxAudioBytes = InfobipClient.MAX_AUDIO_BYTES,
        authSummaryBn = "AccessKey",
        noteBn = "ইনলাইন callFlow (say/play) — webhook ছাড়াই TTS ও MP3/WAV URL কল যায়। From আবশ্যক।"
    ),
    SINCH(
        id = "sinch",
        titleBn = "Sinch",
        shortName = "Sinch",
        priceBadgeBn = "আন্তর্জাতিক $",
        defaultUrl = "https://calling.api.sinch.com/calling/v1/callouts",
        urlHintBn = "Regional URL (যেমন calling-apse1.api.sinch.com/calling/v1/callouts)",
        idLabelBn = "Application Key",
        secretLabelBn = "Application Secret",
        needsAccountId = true,
        requiresFrom = true,
        supportsAudioUrl = true,
        supportsTts = true,
        maxAudioBytes = 1024L * 1024L,
        authSummaryBn = "Basic AppKey:Secret",
        noteBn = "ttsCallout ও customCallout (playFiles) সমর্থিত। বাহ্যিক অডিও সীমা সর্বোচ্চ ১ MB।"
    ),
    VONAGE(
        id = "vonage",
        titleBn = "Vonage (Nexmo)",
        shortName = "Vonage",
        priceBadgeBn = "আন্তর্জাতিক $",
        defaultUrl = "https://api.nexmo.com/v1/calls",
        urlHintBn = "Endpoint (ডিফল্ট: https://api.nexmo.com/v1/calls)",
        idLabelBn = "",
        secretLabelBn = "Vonage Voice JWT Token",
        needsAccountId = false,
        requiresFrom = true,
        supportsAudioUrl = true,
        supportsTts = true,
        maxAudioBytes = InfobipClient.MAX_AUDIO_BYTES,
        authSummaryBn = "Bearer JWT",
        noteBn = "ইনলাইন NCCO (talk/stream) — webhook ছাড়াই কাজ করে। Vonage ড্যাশবোর্ড/সার্ভার থেকে JWT নিন।"
    ),
    CUSTOM(
        id = "custom",
        titleBn = "যেকোনো BD/কাস্টম API",
        shortName = "Custom BD",
        priceBadgeBn = "🇧🇩 লোকাল OBD",
        defaultUrl = "",
        urlHintBn = "আপনার প্যানেলের HTTPS URL (যেমন MiMSMS/BoomCast/Worker)",
        idLabelBn = "Username / Account ID (Basic হলে)",
        secretLabelBn = "API Key / Bearer Token (ঐচ্ছিক)",
        needsAccountId = false,
        requiresFrom = false,
        supportsAudioUrl = true,
        supportsTts = true,
        maxAudioBytes = InfobipClient.MAX_AUDIO_BYTES,
        authSummaryBn = "Custom JSON",
        noteBn = "প্যানেল-ভিত্তিক BD গেটওয়ে (MiMSMS, BoomCast, BulkSMSDhaka) বা নিজস্ব HTTPS প্রক্সিতে প্রিসেট JSON পাঠায় (SSRF ব্লকসহ)।"
    );

    companion object {
        fun fromId(id: String): CloudVoiceProvider =
            entries.firstOrNull { it.id == id.trim().lowercase() } ?: INFOBIP
    }
}

enum class CustomAuthType(val id: String, val labelBn: String) {
    BEARER("bearer", "Authorization: Bearer <key>"),
    APP("app", "Authorization: App <key>"),
    ACCESS_KEY("access_key", "Authorization: AccessKey <key>"),
    BASIC("basic", "Authorization: Basic <id:key>"),
    X_API_KEY("x_api_key", "X-API-Key: <key>"),
    NONE("none", "কোনো Auth হেডার নেই");

    companion object {
        fun fromId(id: String): CustomAuthType =
            entries.firstOrNull { it.id == id.trim().lowercase() } ?: BEARER
    }
}

data class ProviderRequest(
    val provider: CloudVoiceProvider,
    val url: String,
    val accountId: String = "",
    val secret: String = "",
    val from: String = "",
    val to: String,
    val name: String = "",
    val text: String = "",
    val language: String = "bn",
    val audioFileUrl: String = "",
    val customAuth: CustomAuthType = CustomAuthType.BEARER,
    val customHeaderName: String = "X-API-Key",
    val customJsonTemplate: String = VoiceProviders.DEFAULT_CUSTOM_TEMPLATE,
    val bulkId: String = ""
)

data class ProviderHttpResp(val code: Int, val body: String)

fun interface ProviderTransport {
    fun send(
        url: String,
        contentType: String,
        headers: Map<String, String>,
        body: String
    ): ProviderHttpResp
}

data class ProviderCallResult(
    val ok: Boolean,
    val provider: CloudVoiceProvider,
    val statusCode: Int,
    val callId: String,
    val statusName: String,
    val description: String,
    val audioFileUrl: String = ""
)

data class ProviderBulkResult(
    val provider: CloudVoiceProvider,
    val sentCount: Int,
    val failedCount: Int,
    val skippedInvalid: Int,
    val skippedDnc: Int,
    val cancelled: Boolean,
    val audioFileUrls: List<String>,
    val items: List<Pair<String, ProviderCallResult>>
)

object VoiceProviders {
    data class CustomJsonPreset(
        val id: String,
        val labelBn: String,
        val authType: CustomAuthType,
        val headerName: String,
        val template: String
    )

    const val DEFAULT_CUSTOM_TEMPLATE =
        """{"to":"{{to}}","from":"{{from}}","name":"{{name}}","text":"{{text}}","language":"{{language}}","audioFileUrl":"{{audioFileUrl}}","bulkId":"{{bulkId}}"}"""

    val CUSTOM_PRESETS = listOf(
        CustomJsonPreset(
            id = "bd_std",
            labelBn = "🇧🇩 BD সাধারণ",
            authType = CustomAuthType.BEARER,
            headerName = "X-API-Key",
            template = DEFAULT_CUSTOM_TEMPLATE
        ),
        CustomJsonPreset(
            id = "bd_panel_body",
            labelBn = "🇧🇩 BD প্যানেল বডি",
            authType = CustomAuthType.NONE,
            headerName = "X-API-Key",
            template = """{"apiKey":"{{apiKey}}","userName":"{{accountId}}","mobile":"{{to01}}","message":"{{text}}","audioUrl":"{{audioFileUrl}}"}"""
        ),
        CustomJsonPreset(
            id = "webhook_proxy",
            labelBn = "⚡ Worker প্রক্সি",
            authType = CustomAuthType.X_API_KEY,
            headerName = "X-API-Key",
            template = """{"to":"{{toPlus}}","to01":"{{to01}}","from":"{{from}}","name":"{{name}}","text":"{{text}}","language":"{{language}}","audioFileUrl":"{{audioFileUrl}}","bulkId":"{{bulkId}}"}"""
        )
    )

    private val SINCH_HOST_REGEX = Regex("^calling(-[a-z0-9]+)?\\.api\\.sinch\\.com$")

    /** শুধুমাত্র নিরাপদ পাবলিক https:// URL অনুমোদন করে (localhost ও private IP ব্লক করে)। */
    fun validateSafePublicHttpsUrl(raw: String): String? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        if (!s.contains("://")) s = "https://$s"
        val uri = try { URI(s) } catch (_: Exception) { return null }
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (!uri.userInfo.isNullOrBlank()) return null
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
        if (host.isEmpty() || host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return null
        if (host == "0.0.0.0" || host == "::1" || host == "[::1]") return null
        if (isPrivateOrLocalLiteralIp(host)) return null
        return s
    }

    private fun isPrivateOrLocalLiteralIp(host: String): Boolean {
        val stripped = host.trim('[', ']')
        val ipv4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(stripped)
        if (ipv4 != null) {
            val parts = ipv4.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (parts.size != 4 || parts.any { it !in 0..255 }) return true
            val (a, b, _, _) = parts
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true
            return false
        }
        if (stripped.contains(':')) {
            return try {
                val addr = InetAddress.getByName(stripped)
                addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress
            } catch (_: Exception) {
                true
            }
        }
        return false
    }

    fun isAllowedHost(provider: CloudVoiceProvider, url: String): Boolean {
        val host = try { URI(url).host?.lowercase()?.trimEnd('.') ?: return false } catch (_: Exception) { return false }
        return when (provider) {
            CloudVoiceProvider.INFOBIP -> InfobipClient.normalizeBaseUrl(url) != null
            CloudVoiceProvider.AWAJDIGITAL -> host == "api.awajdigital.com"
            CloudVoiceProvider.MOCEAN -> host == "rest.moceanapi.com"
            CloudVoiceProvider.TWILIO -> host == "api.twilio.com"
            CloudVoiceProvider.CLICKSEND -> host == "rest.clicksend.com"
            CloudVoiceProvider.MESSAGEBIRD -> host == "voice.messagebird.com"
            CloudVoiceProvider.SINCH -> SINCH_HOST_REGEX.matches(host)
            CloudVoiceProvider.VONAGE -> host == "api.nexmo.com"
            CloudVoiceProvider.CUSTOM -> validateSafePublicHttpsUrl(url) != null
        }
    }

    fun toLocalBd01(norm880: String): String {
        val digits = norm880.trim().trimStart('+')
        return if (digits.startsWith("880") && digits.length >= 13) "0" + digits.removePrefix("880") else digits
    }

    fun basicAuthHeader(user: String, pass: String): String {
        val encoded = Base64.getEncoder().encodeToString("$user:$pass".toByteArray(Charsets.UTF_8))
        return "Basic $encoded"
    }

    fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun escapeJsonValue(raw: String): String = buildString {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }

    fun sanitizeSecrets(raw: String, vararg secrets: String): String {
        var out = raw
        for (s in secrets) {
            if (s.length >= 4) out = out.replace(s, "[hidden]")
        }
        return InfobipClient.sanitizeErrorDetail(out)
    }

    fun normalizeAwajDigitalEndpoint(baseUrlRaw: String, hasAudioUrl: Boolean): String {
        val safe = validateSafePublicHttpsUrl(baseUrlRaw.ifBlank { CloudVoiceProvider.AWAJDIGITAL.defaultUrl })
            ?: throw IllegalArgumentException("সঠিক https://api.awajdigital.com URL দিন")
        if (!isAllowedHost(CloudVoiceProvider.AWAJDIGITAL, safe)) {
            throw IllegalArgumentException("AwajDigital-এর জন্য শুধু https://api.awajdigital.com অনুমোদিত")
        }
        val uri = URI(safe)
        val root = "${uri.scheme}://${uri.host}"
        val path = if (hasAudioUrl) "/api/broadcasts/direct" else "/api/broadcasts/direct-tts"
        return "$root$path"
    }

    fun buildAwajDirectAudioPayload(from: String, to: String, audioFileUrl: String): String {
        val map = linkedMapOf<String, Any?>(
            "phoneNumbers" to listOf(toLocalBd01(to)),
            "voices" to listOf(audioFileUrl.trim())
        )
        if (from.isNotBlank()) map["from"] = from.trim()
        return MiniJson.stringify(map)
    }

    fun buildAwajDirectTtsPayload(from: String, to: String, text: String): String {
        val map = linkedMapOf<String, Any?>(
            "to" to listOf(toLocalBd01(to)),
            "text" to text.trim()
        )
        if (from.isNotBlank()) map["from"] = from.trim()
        return MiniJson.stringify(map)
    }

    fun normalizeMoceanEndpoint(baseUrlRaw: String): String {
        val safe = validateSafePublicHttpsUrl(baseUrlRaw.ifBlank { CloudVoiceProvider.MOCEAN.defaultUrl })
            ?: throw IllegalArgumentException("সঠিক https://rest.moceanapi.com URL দিন")
        if (!isAllowedHost(CloudVoiceProvider.MOCEAN, safe)) {
            throw IllegalArgumentException("MoceanAPI-এ শুধু https://rest.moceanapi.com অনুমোদিত")
        }
        val uri = URI(safe)
        return if (uri.path.isNullOrBlank() || uri.path == "/") {
            "${uri.scheme}://${uri.host}/rest/2/voice/dial"
        } else safe
    }

    fun buildMoceanFormBody(
        from: String,
        to: String,
        text: String,
        audioFileUrl: String,
        language: String
    ): String {
        val command = if (audioFileUrl.isNotBlank()) {
            MiniJson.stringify(
                listOf(
                    linkedMapOf<String, Any?>(
                        "action" to "play",
                        "file" to audioFileUrl.trim()
                    )
                )
            )
        } else {
            val langCode = when (InfobipClient.normalizeLanguage(language)) {
                "bn" -> "bn-IN"
                "hi" -> "hi-IN"
                "ar" -> "ar-XA"
                else -> "en-GB"
            }
            MiniJson.stringify(
                listOf(
                    linkedMapOf<String, Any?>(
                        "action" to "say",
                        "language" to langCode,
                        "text" to text.trim()
                    )
                )
            )
        }
        fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
        val parts = ArrayList<String>()
        parts.add("mocean-to=${enc(to)}")
        if (from.isNotBlank()) parts.add("mocean-from=${enc(from.trim())}")
        parts.add("mocean-command=${enc(command)}")
        parts.add("mocean-resp-format=JSON")
        return parts.joinToString("&")
    }

    fun normalizeTwilioEndpoint(baseUrlRaw: String, accountSid: String): String {
        val cleanSid = accountSid.trim()
        if (!cleanSid.matches(Regex("^AC[a-zA-Z0-9]{16,40}$"))) {
            throw IllegalArgumentException("সঠিক Twilio Account SID দিন (AC দিয়ে শুরু)")
        }
        val base = validateSafePublicHttpsUrl(baseUrlRaw.ifBlank { CloudVoiceProvider.TWILIO.defaultUrl })
            ?: throw IllegalArgumentException("সঠিক https://api.twilio.com URL দিন")
        if (!isAllowedHost(CloudVoiceProvider.TWILIO, base)) {
            throw IllegalArgumentException("Twilio-র জন্য শুধু https://api.twilio.com অনুমোদিত")
        }
        val root = URI(base).let { "${it.scheme}://${it.host}" }
        return "$root/2010-04-01/Accounts/$cleanSid/Calls.json"
    }

    fun buildTwilioFormBody(from: String, to: String, text: String, audioFileUrl: String, language: String): String {
        val twiml = if (audioFileUrl.isNotBlank()) {
            "<Response><Play>${escapeXml(audioFileUrl.trim())}</Play></Response>"
        } else {
            val langAttr = when (InfobipClient.normalizeLanguage(language)) {
                "bn" -> "bn-IN"
                "en" -> "en-US"
                "hi" -> "hi-IN"
                "ar" -> "ar-XA"
                else -> "en-US"
            }
            "<Response><Say language=\"$langAttr\">${escapeXml(text.trim())}</Say></Response>"
        }
        fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
        return "To=${enc("+$to")}&From=${enc(formatPlusPhone(from))}&Twiml=${enc(twiml)}"
    }

    fun buildClickSendPayload(from: String, to: String, text: String, language: String): String {
        val langCode = when (InfobipClient.normalizeLanguage(language)) {
            "bn" -> "bn-in"
            "hi" -> "hi-in"
            "ar" -> "ar-xa"
            else -> "en-us"
        }
        val msg = linkedMapOf<String, Any?>(
            "source" to "sim-voice-call",
            "to" to "+$to",
            "body" to text.trim(),
            "lang" to langCode,
            "voice" to "female"
        )
        if (from.isNotBlank()) msg["from"] = formatPlusPhone(from)
        return MiniJson.stringify(linkedMapOf("messages" to listOf(msg)))
    }

    fun buildMessageBirdPayload(from: String, to: String, text: String, audioFileUrl: String, language: String): String {
        val step = if (audioFileUrl.isNotBlank()) {
            linkedMapOf<String, Any?>(
                "action" to "play",
                "options" to linkedMapOf("url" to audioFileUrl.trim())
            )
        } else {
            val langCode = when (InfobipClient.normalizeLanguage(language)) {
                "bn" -> "bn-IN"
                "hi" -> "hi-IN"
                "ar" -> "ar-XA"
                else -> "en-GB"
            }
            linkedMapOf<String, Any?>(
                "action" to "say",
                "options" to linkedMapOf(
                    "payload" to text.trim(),
                    "language" to langCode,
                    "voice" to "female"
                )
            )
        }
        return MiniJson.stringify(
            linkedMapOf(
                "source" to from.trim().trimStart('+'),
                "destination" to to,
                "callFlow" to linkedMapOf(
                    "title" to "SIM Voice Call",
                    "steps" to listOf(step)
                )
            )
        )
    }

    fun buildSinchPayload(from: String, to: String, text: String, audioFileUrl: String, language: String): String {
        return if (audioFileUrl.isNotBlank()) {
            MiniJson.stringify(
                linkedMapOf(
                    "method" to "customCallout",
                    "customCallout" to linkedMapOf(
                        "ice" to linkedMapOf(
                            "action" to linkedMapOf(
                                "name" to "connectPstn",
                                "number" to "+$to",
                                "cli" to formatPlusPhone(from),
                                "maxDuration" to 120
                            ),
                            "instructions" to listOf(
                                linkedMapOf("name" to "answer"),
                                linkedMapOf("name" to "playFiles", "ids" to listOf(audioFileUrl.trim()))
                            )
                        )
                    )
                )
            )
        } else {
            val locale = when (InfobipClient.normalizeLanguage(language)) {
                "bn" -> "bn-IN"
                "hi" -> "hi-IN"
                "ar" -> "ar-XA"
                else -> "en-US"
            }
            MiniJson.stringify(
                linkedMapOf(
                    "method" to "ttsCallout",
                    "ttsCallout" to linkedMapOf(
                        "cli" to formatPlusPhone(from),
                        "destination" to linkedMapOf("type" to "number", "number" to "+$to"),
                        "locale" to locale,
                        "text" to text.trim()
                    )
                )
            )
        }
    }

    fun buildVonagePayload(from: String, to: String, text: String, audioFileUrl: String): String {
        val action = if (audioFileUrl.isNotBlank()) {
            linkedMapOf<String, Any?>(
                "action" to "stream",
                "streamUrl" to listOf(audioFileUrl.trim())
            )
        } else {
            linkedMapOf<String, Any?>(
                "action" to "talk",
                "text" to text.trim()
            )
        }
        return MiniJson.stringify(
            linkedMapOf(
                "to" to listOf(linkedMapOf("type" to "phone", "number" to to)),
                "from" to linkedMapOf("type" to "phone", "number" to from.trim().trimStart('+')),
                "ncco" to listOf(action)
            )
        )
    }

    fun buildCustomPayload(req: ProviderRequest, normTo: String, cleanFrom: String): String {
        val tpl = req.customJsonTemplate.trim().ifEmpty { DEFAULT_CUSTOM_TEMPLATE }
        return tpl
            .replace("{{toPlus}}", escapeJsonValue("+$normTo"))
            .replace("{{to01}}", escapeJsonValue(toLocalBd01(normTo)))
            .replace("{{to}}", escapeJsonValue(normTo))
            .replace("{{from}}", escapeJsonValue(cleanFrom))
            .replace("{{name}}", escapeJsonValue(req.name))
            .replace("{{text}}", escapeJsonValue(req.text.trim()))
            .replace("{{language}}", escapeJsonValue(InfobipClient.normalizeLanguage(req.language)))
            .replace("{{audioFileUrl}}", escapeJsonValue(req.audioFileUrl.trim()))
            .replace("{{accountId}}", escapeJsonValue(req.accountId.trim()))
            .replace("{{apiKey}}", escapeJsonValue(req.secret.trim()))
            .replace("{{bulkId}}", escapeJsonValue(req.bulkId.ifBlank { "svc-${System.currentTimeMillis()}" }))
    }

    private fun formatPlusPhone(raw: String): String {
        val digits = raw.trim().replace(Regex("[^0-9]"), "")
        return if (digits.isNotEmpty()) "+$digits" else ""
    }

    val defaultTransport = ProviderTransport { url, contentType, headers, body ->
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val respBody = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            ProviderHttpResp(code, respBody)
        } finally {
            conn.disconnect()
        }
    }

    fun sendCall(
        req: ProviderRequest,
        transport: ProviderTransport = defaultTransport
    ): ProviderCallResult {
        val p = req.provider
        val normTo = InfobipClient.normalizeBdMobile(req.to)
            ?: throw IllegalArgumentException("সঠিক বাংলাদেশি মোবাইল নম্বর দিন (যেমন 017XXXXXXXX)")
        val cleanFrom = InfobipClient.normalizeOptionalFrom(req.from)
            ?: throw IllegalArgumentException("From নম্বর ঠিক নয় (৬–১৫ সংখ্যা)")
        if (p.requiresFrom && cleanFrom.isEmpty()) {
            throw IllegalArgumentException("${p.shortName}-এ From (ভেরিফায়েড/কেনা) নম্বর আবশ্যক")
        }
        val cleanAudio = req.audioFileUrl.trim()
        if (cleanAudio.isNotEmpty()) {
            if (!p.supportsAudioUrl) {
                throw IllegalArgumentException("${p.shortName} সরাসরি অডিও ফাইল URL সমর্থন করে না — শুধু TTS মেসেজ দিন")
            }
            if (!InfobipClient.isValidPublicAudioUrl(cleanAudio)) {
                throw IllegalArgumentException("Audio URL অবশ্যই বৈধ পাবলিক https:// লিংক হতে হবে")
            }
        }
        val cleanText = req.text.trim()
        if (cleanAudio.isEmpty() && cleanText.isEmpty()) {
            throw IllegalArgumentException("মেসেজ লিখুন অথবা ভয়েস ফাইল/Audio URL দিন")
        }
        val cleanSecret = req.secret.trim()
        val cleanId = req.accountId.trim()
        if (p != CloudVoiceProvider.CUSTOM && cleanSecret.isEmpty()) {
            throw IllegalArgumentException("আগে ${p.secretLabelBn} বসান")
        }
        if (p.needsAccountId && cleanId.isEmpty()) {
            throw IllegalArgumentException("আগে ${p.idLabelBn} বসান")
        }

        val targetUrl: String
        val contentType: String
        val headers = LinkedHashMap<String, String>()
        val body: String

        when (p) {
            CloudVoiceProvider.INFOBIP -> {
                val res = InfobipClient.sendVoiceCall(
                    baseUrlRaw = req.url,
                    apiKey = cleanSecret,
                    fromRaw = cleanFrom,
                    toRaw = normTo,
                    text = cleanText,
                    language = req.language,
                    audioFileUrl = cleanAudio
                )
                return ProviderCallResult(
                    ok = res.ok, provider = p, statusCode = if (res.ok) 200 else 400,
                    callId = res.messageId, statusName = res.statusName,
                    description = res.description, audioFileUrl = res.audioFileUrl
                )
            }
            CloudVoiceProvider.AWAJDIGITAL -> {
                val hasAudio = cleanAudio.isNotEmpty()
                targetUrl = normalizeAwajDigitalEndpoint(req.url, hasAudio)
                contentType = "application/json"
                headers["Authorization"] = "Bearer $cleanSecret"
                body = if (hasAudio) {
                    buildAwajDirectAudioPayload(cleanFrom, normTo, cleanAudio)
                } else {
                    buildAwajDirectTtsPayload(cleanFrom, normTo, cleanText)
                }
            }
            CloudVoiceProvider.MOCEAN -> {
                targetUrl = normalizeMoceanEndpoint(req.url)
                contentType = "application/x-www-form-urlencoded"
                headers["Authorization"] = "Bearer $cleanSecret"
                body = buildMoceanFormBody(cleanFrom, normTo, cleanText, cleanAudio, req.language)
            }
            CloudVoiceProvider.TWILIO -> {
                targetUrl = normalizeTwilioEndpoint(req.url, cleanId)
                contentType = "application/x-www-form-urlencoded"
                headers["Authorization"] = basicAuthHeader(cleanId, cleanSecret)
                body = buildTwilioFormBody(cleanFrom, normTo, cleanText, cleanAudio, req.language)
            }
            CloudVoiceProvider.CLICKSEND -> {
                if (cleanId.isEmpty()) throw IllegalArgumentException("আগে ClickSend Username বসান")
                val safe = validateSafePublicHttpsUrl(req.url.ifBlank { p.defaultUrl })
                    ?: throw IllegalArgumentException("সঠিক ClickSend HTTPS URL দিন")
                if (!isAllowedHost(p, safe)) throw IllegalArgumentException("ClickSend-এ শুধু rest.clicksend.com অনুমোদিত")
                targetUrl = safe
                contentType = "application/json"
                headers["Authorization"] = basicAuthHeader(cleanId, cleanSecret)
                body = buildClickSendPayload(cleanFrom, normTo, cleanText, req.language)
            }
            CloudVoiceProvider.MESSAGEBIRD -> {
                val safe = validateSafePublicHttpsUrl(req.url.ifBlank { p.defaultUrl })
                    ?: throw IllegalArgumentException("সঠিক MessageBird HTTPS URL দিন")
                if (!isAllowedHost(p, safe)) throw IllegalArgumentException("MessageBird-এ শুধু voice.messagebird.com অনুমোদিত")
                targetUrl = safe
                contentType = "application/json"
                headers["Authorization"] = "AccessKey $cleanSecret"
                body = buildMessageBirdPayload(cleanFrom, normTo, cleanText, cleanAudio, req.language)
            }
            CloudVoiceProvider.SINCH -> {
                val safe = validateSafePublicHttpsUrl(req.url.ifBlank { p.defaultUrl })
                    ?: throw IllegalArgumentException("সঠিক Sinch HTTPS URL দিন")
                if (!isAllowedHost(p, safe)) throw IllegalArgumentException("Sinch-এ শুধু calling*.api.sinch.com অনুমোদিত")
                targetUrl = safe
                contentType = "application/json"
                headers["Authorization"] = basicAuthHeader(cleanId, cleanSecret)
                body = buildSinchPayload(cleanFrom, normTo, cleanText, cleanAudio, req.language)
            }
            CloudVoiceProvider.VONAGE -> {
                val safe = validateSafePublicHttpsUrl(req.url.ifBlank { p.defaultUrl })
                    ?: throw IllegalArgumentException("সঠিক Vonage HTTPS URL দিন")
                if (!isAllowedHost(p, safe)) throw IllegalArgumentException("Vonage-এ শুধু api.nexmo.com অনুমোদিত")
                targetUrl = safe
                contentType = "application/json"
                headers["Authorization"] = "Bearer $cleanSecret"
                body = buildVonagePayload(cleanFrom, normTo, cleanText, cleanAudio)
            }
            CloudVoiceProvider.CUSTOM -> {
                val safe = validateSafePublicHttpsUrl(req.url)
                    ?: throw IllegalArgumentException("নিরাপদ পাবলিক https:// URL দিন (localhost/private IP ব্লক করা আছে)")
                targetUrl = safe
                contentType = "application/json"
                when (req.customAuth) {
                    CustomAuthType.BEARER -> if (cleanSecret.isNotEmpty()) headers["Authorization"] = "Bearer $cleanSecret"
                    CustomAuthType.APP -> if (cleanSecret.isNotEmpty()) headers["Authorization"] = "App $cleanSecret"
                    CustomAuthType.ACCESS_KEY -> if (cleanSecret.isNotEmpty()) headers["Authorization"] = "AccessKey $cleanSecret"
                    CustomAuthType.BASIC -> if (cleanSecret.isNotEmpty()) headers["Authorization"] = basicAuthHeader(cleanId, cleanSecret)
                    CustomAuthType.X_API_KEY -> if (cleanSecret.isNotEmpty()) {
                        val hName = req.customHeaderName.trim().ifEmpty { "X-API-Key" }
                        headers[hName] = cleanSecret
                    }
                    CustomAuthType.NONE -> {}
                }
                body = buildCustomPayload(req, normTo, cleanFrom)
            }
        }

        val resp = transport.send(targetUrl, contentType, headers, body)
        return parseResponse(p, resp.code, resp.body, cleanAudio, cleanSecret, cleanId)
    }

    fun parseResponse(
        provider: CloudVoiceProvider,
        code: Int,
        body: String,
        audioFileUrl: String,
        vararg secrets: String
    ): ProviderCallResult {
        val root = try { MiniJson.parse(body) as? Map<*, *> } catch (_: Exception) { null }
        val dataMap = root?.get("data") as? Map<*, *>
        val call0 = (root?.get("calls") as? List<*>)?.firstOrNull() as? Map<*, *>
        val topStatusNum = (root?.get("status") as? Number)?.toInt()
        val call0StatusNum = (call0?.get("status") as? Number)?.toInt()
        val explicitFail = (root?.get("success") == false) ||
            (provider == CloudVoiceProvider.MOCEAN &&
                ((topStatusNum != null && topStatusNum != 0) || (call0StatusNum != null && call0StatusNum != 0)))

        if (code !in 200..299 || explicitFail) {
            val rawErr = listOfNotNull(
                root?.get("err_msg")?.toString(),
                call0?.get("err_msg")?.toString(),
                root?.get("message")?.toString(),
                root?.get("error")?.toString(),
                root?.get("response_msg")?.toString(),
                root?.get("detail")?.toString(),
                dataMap?.get("message")?.toString(),
                body.take(400)
            ).firstOrNull { it.isNotBlank() }.orEmpty()
            val safe = sanitizeSecrets(rawErr, *secrets).ifBlank { "HTTP $code ত্রুটি" }
            throw IllegalStateException("HTTP $code: $safe")
        }
        val callId = listOfNotNull(
            call0?.get("call_uuid")?.toString(),
            call0?.get("session_uuid")?.toString(),
            root?.get("request_id")?.toString(),
            root?.get("broadcast_id")?.toString(),
            dataMap?.get("broadcast_id")?.toString(),
            dataMap?.get("request_id")?.toString(),
            dataMap?.get("id")?.toString(),
            root?.get("sid")?.toString(),
            root?.get("callId")?.toString(),
            root?.get("uuid")?.toString(),
            root?.get("id")?.toString(),
            root?.get("messageId")?.toString()
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        val statusName = when {
            call0StatusNum == 0 || topStatusNum == 0 -> "ACCEPTED"
            else -> root?.get("status")?.toString()
                ?: dataMap?.get("status")?.toString()
                ?: root?.get("response_code")?.toString()
                ?: "ACCEPTED"
        }
        val desc = sanitizeSecrets(
            root?.get("response_msg")?.toString()
                ?: root?.get("message")?.toString()
                ?: dataMap?.get("message")?.toString()
                ?: "${provider.shortName} কল গ্রহণ করেছে",
            *secrets
        )
        return ProviderCallResult(
            ok = true,
            provider = provider,
            statusCode = code,
            callId = callId,
            statusName = statusName,
            description = desc,
            audioFileUrl = audioFileUrl
        )
    }

    fun validateAudioForProvider(provider: CloudVoiceProvider, file: File) {
        if (!provider.supportsAudioUrl) {
            throw IllegalArgumentException("${provider.shortName} অডিও ফাইল URL সমর্থন করে না — শুধু TTS মেসেজ ব্যবহার করুন")
        }
        InfobipClient.validateAudioFile(file)
        if (provider.maxAudioBytes > 0L && file.length() > provider.maxAudioBytes) {
            val mb = provider.maxAudioBytes / (1024L * 1024L)
            throw IllegalArgumentException("${provider.shortName}-এ অডিও সর্বোচ্চ ${mb} MB হতে পারবে")
        }
    }

    fun sendBulk(
        templateReq: ProviderRequest,
        recipients: List<InfobipClient.BulkRecipient>,
        audioFiles: List<File> = emptyList(),
        dncNumbers: Set<String> = emptySet(),
        uploader: InfobipClient.TempAudioUploader = InfobipClient.defaultTempAudioUploader,
        transport: ProviderTransport = defaultTransport,
        shouldStop: () -> Boolean = { false },
        onProgress: (String) -> Unit = {}
    ): ProviderBulkResult {
        val p = templateReq.provider
        val dncNorm = dncNumbers.mapNotNull { InfobipClient.normalizeBdMobile(it) }.toSet()
        val seen = HashSet<String>()
        val valid = ArrayList<Pair<InfobipClient.BulkRecipient, String>>()
        var skippedInvalid = 0
        var skippedDnc = 0
        for (r in recipients) {
            val norm = InfobipClient.normalizeBdMobile(r.phone)
            if (norm == null) { skippedInvalid++; continue }
            if (norm in dncNorm) { skippedDnc++; continue }
            if (!seen.add(norm)) continue
            valid.add(r to norm)
        }
        if (valid.isEmpty()) {
            throw IllegalArgumentException("কিউতে পাঠানোর মতো কোনো বৈধ নম্বর নেই (ভুল: $skippedInvalid, DNC: $skippedDnc)")
        }
        for (f in audioFiles) validateAudioForProvider(p, f)

        val uploadedUrls = ArrayList<String>()
        if (audioFiles.isNotEmpty()) {
            for ((i, f) in audioFiles.withIndex()) {
                onProgress("ভয়েস আপলোড হচ্ছে (${i + 1}/${audioFiles.size}) — ১ ঘণ্টা অটো-ডিলিট…")
                val url = uploader.uploadAndGetPublicUrl(
                    f, InfobipClient.generateUnguessableFileName(f.name), InfobipClient.audioMimeType(f.name)
                ).trim()
                if (!InfobipClient.isValidPublicAudioUrl(url) || !uploader.verifyHeadOk(url)) {
                    throw IllegalStateException("আপলোড হওয়া অডিও লিংক যাচাই ব্যর্থ হয়েছে (HEAD চেক)")
                }
                uploadedUrls.add(url)
            }
        } else if (templateReq.audioFileUrl.isNotBlank()) {
            uploadedUrls.add(templateReq.audioFileUrl.trim())
        }

        val items = ArrayList<Pair<String, ProviderCallResult>>()
        var sent = 0
        var failed = 0
        var cancelled = false
        for ((idx, pair) in valid.withIndex()) {
            if (shouldStop()) { cancelled = true; break }
            val (rec, normTo) = pair
            onProgress("${p.shortName} কল পাঠানো হচ্ছে (${idx + 1}/${valid.size})…")
            val audioUrl = if (uploadedUrls.isNotEmpty()) uploadedUrls[idx % uploadedUrls.size] else ""
            val renderedText = if (audioUrl.isEmpty()) {
                Scripts.render(templateReq.text, name = rec.name, number = normTo).trim().ifEmpty { templateReq.text }
            } else ""
            val singleReq = templateReq.copy(to = normTo, name = rec.name, text = renderedText, audioFileUrl = audioUrl)
            try {
                val res = sendCall(singleReq, transport)
                items.add(normTo to res)
                if (res.ok) sent++ else failed++
            } catch (e: Exception) {
                val errMsg = sanitizeSecrets(e.message ?: "কল ব্যর্থ", templateReq.secret, templateReq.accountId)
                items.add(
                    normTo to ProviderCallResult(
                        ok = false, provider = p, statusCode = 0,
                        callId = "", statusName = "ERROR", description = errMsg, audioFileUrl = audioUrl
                    )
                )
                failed++
            }
        }
        return ProviderBulkResult(
            provider = p, sentCount = sent, failedCount = failed,
            skippedInvalid = skippedInvalid, skippedDnc = skippedDnc,
            cancelled = cancelled, audioFileUrls = uploadedUrls, items = items
        )
    }
}
