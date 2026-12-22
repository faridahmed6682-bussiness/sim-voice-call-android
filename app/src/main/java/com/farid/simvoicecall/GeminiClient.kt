package com.farid.simvoicecall

import android.content.Context
import android.util.Base64
import java.io.File
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * ব্যবহারকারীর নিজের Gemini API key দিয়ে (ঐচ্ছিক) স্ক্রিপ্ট লেখা ও Gemini TTS।
 * কোনো key অ্যাপে বসানো নেই; key না থাকলে/কোটা শেষ হলে ফোনের TTS-ই চলবে।
 * key কখনো লগ হয় না, হেডারে যায় (URL-এ নয়)।
 */
object GeminiClient {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta"

    /** মডেলের তালিকা আনা না গেলে এই নামগুলো দেখানো হয় (নাম বদলাতে পারে)। */
    // Fallback-এ শুধু flash — pro মডেল কখনো নীরবে বাছা হবে না (খরচ হতে পারে)
    val FALLBACK_TEXT_MODELS = listOf(
        "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash"
    )
    val FALLBACK_TTS_MODELS = listOf(
        "gemini-2.5-flash-preview-tts"
    )

    /** pro মডেল = ফ্রি নয়, খরচ হতে পারে — UI confirm ছাড়া চলবে না। */
    fun isProModel(model: String): Boolean = model.contains("pro", ignoreCase = true)

    fun modelLabel(m: ModelInfo): String = m.name + when {
        isProModel(m.name) -> " (pro — খরচ হতে পারে, ফ্রি নয়)"
        m.likelyFree -> " (flash — সাধারণত ফ্রি টিয়ার, নিশ্চিত নয়)"
        else -> " (ফ্রি কিনা জানা নেই)"
    }
    val TTS_VOICES = listOf(
        "Kore", "Puck", "Zephyr", "Charon", "Fenrir", "Aoede", "Leda", "Orus", "Callirrhoe"
    )

    class GeminiError(val code: Int, msg: String) : Exception(msg)

    data class ModelInfo(val name: String, val displayName: String, val likelyFree: Boolean)

    data class ChatMessage(val role: String, val text: String)

    const val DEFAULT_INCOMING_GREETING =
        "আসসালামু আলাইকুম। আমি এই নম্বরের এআই সহকারী বলছি। কীভাবে আপনাকে সাহায্য করতে পারি?"

    const val DEFAULT_INCOMING_SYSTEM_PROMPT =
        "তুমি বাংলাদেশের একজন ভদ্র ও দ্রুত উত্তর দেওয়া বাংলা ফোন অ্যাসিস্ট্যান্ট। " +
        "ফোন কলে সরাসরি কথা হচ্ছে, তাই প্রতিটি উত্তর খুব ছোট (১–২টি সহজ বাক্য), স্বাভাবিক ও ভদ্র রাখো। " +
        "কোনো markdown, বুলেট, ইমোজি বা তারকাচিহ্ন লিখবে না। " +
        "কলারের প্রশ্ন বা বার্তা মন দিয়ে শোনো ও প্রাসঙ্গিক উত্তর দাও। " +
        "কলার যদি বিদায় নেন বা কথা শেষ করতে চান, তবে সুন্দর বিদায় জানিয়ে একদম শেষে [END_CALL] লিখো।"

    /**
     * TTS-এর জন্য Gemini উত্তর পরিষ্কার করে এবং কল শেষ করার নির্দেশক [END_CALL] শনাক্ত করে।
     */
    fun cleanReplyForSpeech(raw: String): Pair<String, Boolean> {
        val shouldEnd = raw.contains("[END_CALL]", ignoreCase = true)
        val cleaned = raw
            .replace(Regex("\\[END_CALL\\]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[*_#`~]+"), "")
            .replace(Regex("^\\s*[-•]\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned to shouldEnd
    }

    private fun request(path: String, method: String, apiKey: String, body: String?): String {
        val conn = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 30_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("x-goog-api-key", apiKey)
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val friendly = when (code) {
                    400 -> "Gemini অনুরোধ বুঝতে পারেনি (মডেলের নাম/লেখা দেখুন)"
                    401, 403 -> "Gemini API key ঠিক নেই বা এই মডেলে অনুমতি নেই"
                    404 -> "এই Gemini মডেল পাওয়া যায়নি (নাম বদলে যেতে পারে, তালিকা রিফ্রেশ করুন)"
                    429 -> "Gemini ফ্রি কোটা শেষ/সীমা ছাড়িয়েছে — ফোনের TTS ব্যবহার করুন"
                    else -> "Gemini সমস্যা (HTTP $code)"
                }
                throw GeminiError(code, friendly)
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    fun listModels(apiKey: String): List<ModelInfo> {
        val root = MiniJson.parse(request("/models?pageSize=200", "GET", apiKey, null))
            as? Map<*, *> ?: return emptyList()
        val models = root["models"] as? List<*> ?: return emptyList()
        return models.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val fullName = m["name"]?.toString() ?: return@mapNotNull null
            val methods = (m["supportedGenerationMethods"] as? List<*>)
                ?.map { it.toString() } ?: emptyList()
            if ("generateContent" !in methods) return@mapNotNull null
            val name = fullName.removePrefix("models/")
            ModelInfo(
                name = name,
                displayName = m["displayName"]?.toString() ?: name,
                // ফ্রি টিয়ারে সাধারণত flash মডেল থাকে; নিশ্চয়তা অ্যাকাউন্টভেদে বদলায়
                likelyFree = name.contains("flash") && !name.contains("pro")
            )
        }.sortedWith(compareBy({ !it.likelyFree }, { it.name }))
    }

    fun generateText(apiKey: String, model: String, prompt: String): String {
        val body = MiniJson.stringify(
            linkedMapOf<String, Any?>(
                "contents" to listOf(
                    linkedMapOf<String, Any?>(
                        "parts" to listOf(linkedMapOf<String, Any?>("text" to prompt))
                    )
                )
            )
        )
        val root = MiniJson.parse(
            request("/models/$model:generateContent", "POST", apiKey, body)
        ) as? Map<*, *> ?: throw GeminiError(0, "Gemini উত্তর বোঝা যায়নি")
        val candidates = root["candidates"] as? List<*> ?: emptyList<Any?>()
        val first = candidates.firstOrNull() as? Map<*, *>
            ?: throw GeminiError(0, "Gemini কোনো লেখা দেয়নি")
        val content = first["content"] as? Map<*, *> ?: throw GeminiError(0, "Gemini উত্তর খালি")
        val parts = content["parts"] as? List<*> ?: emptyList<Any?>()
        val text = parts.mapNotNull { (it as? Map<*, *>)?.get("text")?.toString() }
            .joinToString("").trim()
        if (text.isEmpty()) throw GeminiError(0, "Gemini কোনো লেখা দেয়নি")
        return text
    }

    fun scriptPrompt(topic: String, current: String): String =
        if (current.isBlank()) {
            "তুমি বাংলাদেশের একটি অনলাইন দোকানের জন্য ফোনে শোনানোর বাংলা ভয়েস মেসেজ লিখবে। " +
            "বিষয়: $topic। নিয়ম: সহজ বাংলা, ৪-৬ বাক্য, আসসালামু আলাইকুম দিয়ে শুরু, " +
            "{name} লিখলে গ্রাহকের নাম বসবে এমন জায়গায় {name} রাখো, শেষে ধন্যবাদ। " +
            "শুধু মেসেজের লেখাটাই দাও, আর কিছু নয়।"
        } else {
            "নিচের বাংলা ভয়েস মেসেজটি আরও সুন্দর, সহজ ও ভদ্র করে লিখে দাও। " +
            "৪-৬ বাক্য রাখো, {name} থাকলে রেখে দাও। শুধু নতুন লেখাটাই দাও।\n\n$current"
        }

    /**
     * ইনকামিং কলে কলারের সাথে multi-turn কথোপকথনের উত্তর তৈরি করে।
     */
    fun generateChatReply(
        apiKey: String,
        model: String,
        systemInstruction: String,
        history: List<ChatMessage>
    ): String {
        val contents = history.map { msg ->
            val role = if (msg.role == "model") "model" else "user"
            linkedMapOf<String, Any?>(
                "role" to role,
                "parts" to listOf(linkedMapOf<String, Any?>("text" to msg.text))
            )
        }
        val payload = linkedMapOf<String, Any?>(
            "contents" to contents,
            "generationConfig" to linkedMapOf<String, Any?>(
                "temperature" to 0.6,
                "maxOutputTokens" to 180
            )
        )
        if (systemInstruction.isNotBlank()) {
            payload["system_instruction"] = linkedMapOf<String, Any?>(
                "parts" to listOf(linkedMapOf<String, Any?>("text" to systemInstruction.trim()))
            )
        }
        val body = MiniJson.stringify(payload)
        val root = MiniJson.parse(
            request("/models/$model:generateContent", "POST", apiKey, body)
        ) as? Map<*, *> ?: throw GeminiError(0, "Gemini উত্তর বোঝা যায়নি")
        val candidates = root["candidates"] as? List<*> ?: emptyList<Any?>()
        val first = candidates.firstOrNull() as? Map<*, *>
            ?: throw GeminiError(0, "Gemini কোনো উত্তর দেয়নি")
        val content = first["content"] as? Map<*, *> ?: throw GeminiError(0, "Gemini উত্তর খালি")
        val parts = content["parts"] as? List<*> ?: emptyList<Any?>()
        val text = parts.mapNotNull { (it as? Map<*, *>)?.get("text")?.toString() }
            .joinToString("").trim()
        if (text.isEmpty()) throw GeminiError(0, "Gemini কোনো উত্তর দেয়নি")
        return text
    }

    /** কল শেষে পুরো কথোপকথনের ছোট বাংলা সারাংশ তৈরি করে। */
    fun summarizeCall(
        apiKey: String,
        model: String,
        callerNumber: String,
        history: List<ChatMessage>
    ): String {
        val transcript = history.joinToString("\n") { msg ->
            val speaker = if (msg.role == "model") "AI" else "কলার"
            "$speaker: ${msg.text}"
        }
        val prompt = "নিচের ইনকামিং ফোন কলের ($callerNumber) বাংলা সারাংশ ২–৩টি ছোট বাক্যে লিখো " +
            "(কলার কী চেয়েছিলেন, কোনো নাম/ঠিকানা/অর্ডার থাকলে উল্লেখ করো, এবং করণীয় যদি থাকে):\n\n$transcript"
        return generateText(apiKey, model, prompt)
    }

    data class FailoverResult<T>(
        val value: T,
        val keyLabel: String,
        val modelUsed: String
    )

    private fun flashModelChain(preferredModel: String): List<String> {
        val list = ArrayList<String>()
        if (preferredModel.isNotBlank()) list.add(preferredModel)
        // শুধু flash মডেলগুলোতে অটো-ফলব্যাক (pro মডেলে কখনো নীরবে যাবে না)
        for (m in FALLBACK_TEXT_MODELS) {
            if (m !in list && !isProModel(m)) list.add(m)
        }
        return list
    }

    /** বাল্ক API key পুল + ফ্ল্যাশ মডেল চেইনের মধ্যে স্বয়ংক্রিয় ফলব্যাকসহ চ্যাট উত্তর। */
    fun generateChatReplyWithFailover(
        ctx: Context,
        preferredModel: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        onSwitch: (String) -> Unit = {}
    ): FailoverResult<String> {
        val keys = GeminiKeyPoolStore.nextCandidates(ctx)
        if (keys.isEmpty()) throw GeminiError(401, "কোনো সক্রিয় Gemini API key নেই")
        val models = flashModelChain(preferredModel)
        var lastError: Exception? = null
        for (item in keys) {
            for (model in models) {
                try {
                    val reply = generateChatReply(item.key, model, systemInstruction, history)
                    GeminiKeyPoolStore.markSuccess(ctx, item.id)
                    return FailoverResult(reply, item.label, model)
                } catch (e: GeminiError) {
                    lastError = e
                    if (e.code == 404) {
                        onSwitch("মডেল $model পাওয়া যায়নি — পরের মডেলে চেষ্টা")
                        continue
                    }
                    if (ApiKeyPoolLogic.shouldFailover(e.code)) {
                        GeminiKeyPoolStore.markError(ctx, item.id, e.code, e.message ?: "HTTP ${e.code}")
                        onSwitch("${item.label} সমস্যা (HTTP ${e.code}) — পরের key/মডেলে যাচ্ছি")
                        if (e.code == 401 || e.code == 403 || e.code == 429) break
                    } else {
                        throw e
                    }
                } catch (e: Exception) {
                    lastError = e
                    throw e
                }
            }
        }
        throw lastError ?: GeminiError(0, "সব Gemini API key/মডেল ব্যর্থ হয়েছে")
    }

    /** বাল্ক API key পুল + ফ্ল্যাশ মডেল ফলব্যাকসহ সাধারণ টেক্সট জেনারেশন। */
    fun generateTextWithFailover(
        ctx: Context,
        preferredModel: String,
        prompt: String
    ): FailoverResult<String> {
        val keys = GeminiKeyPoolStore.nextCandidates(ctx)
        if (keys.isEmpty()) throw GeminiError(401, "কোনো সক্রিয় Gemini API key নেই")
        val models = flashModelChain(preferredModel)
        var lastError: Exception? = null
        for (item in keys) {
            for (model in models) {
                try {
                    val out = generateText(item.key, model, prompt)
                    GeminiKeyPoolStore.markSuccess(ctx, item.id)
                    return FailoverResult(out, item.label, model)
                } catch (e: GeminiError) {
                    lastError = e
                    if (e.code == 404) continue
                    if (ApiKeyPoolLogic.shouldFailover(e.code)) {
                        GeminiKeyPoolStore.markError(ctx, item.id, e.code, e.message ?: "HTTP ${e.code}")
                        if (e.code == 401 || e.code == 403 || e.code == 429) break
                    } else throw e
                } catch (e: Exception) {
                    lastError = e
                    throw e
                }
            }
        }
        throw lastError ?: GeminiError(0, "সব Gemini API key/মডেল ব্যর্থ হয়েছে")
    }

    /** বাল্ক API key পুল ফলব্যাকসহ Gemini TTS। */
    fun synthesizeTtsWithFailover(
        ctx: Context,
        model: String,
        text: String,
        voiceName: String,
        outFile: File
    ): String {
        val keys = GeminiKeyPoolStore.nextCandidates(ctx)
        if (keys.isEmpty()) throw GeminiError(401, "কোনো সক্রিয় Gemini API key নেই")
        var lastError: Exception? = null
        for (item in keys) {
            try {
                synthesizeTts(item.key, model, text, voiceName, outFile)
                GeminiKeyPoolStore.markSuccess(ctx, item.id)
                return item.label
            } catch (e: GeminiError) {
                lastError = e
                if (ApiKeyPoolLogic.shouldFailover(e.code)) {
                    GeminiKeyPoolStore.markError(ctx, item.id, e.code, e.message ?: "HTTP ${e.code}")
                    continue
                }
                throw e
            }
        }
        throw lastError ?: GeminiError(0, "সব Gemini API key-এ TTS ব্যর্থ হয়েছে")
    }

    /** কল শেষে স্ট্রাকচার্ড বাংলা সারাংশ (নাম, বিষয়/অর্ডার, কলব্যাক দরকার কিনা)। */
    fun summarizeCallStructured(
        ctx: Context,
        preferredModel: String,
        callerNumber: String,
        history: List<ChatMessage>
    ): StructuredCallSummary {
        val transcript = history.joinToString("\n") { msg ->
            val speaker = if (msg.role == "model") "AI" else "কলার"
            "$speaker: ${msg.text}"
        }
        val prompt = """
            নিচের ইনকামিং ফোন কলের ($callerNumber) কথোপকথন থেকে শুধু বৈধ JSON উত্তর দাও (markdown ছাড়া):
            {"callerName":"","orderOrTopic":"","callbackNeeded":true,"summary":""}
            নিয়ম:
            - callerName: কলার নাম বললে বাংলায় লিখো, নইলে ""
            - orderOrTopic: অর্ডার, পণ্য, ঠিকানা বা মূল প্রশ্ন সংক্ষেপে
            - callbackNeeded: মানুষের কলব্যাক লাগলে true, নইলে false
            - summary: ২ বাক্যে পরিষ্কার বাংলা সারাংশ

            কথোপকথন:
            $transcript
        """.trimIndent()
        val res = generateTextWithFailover(ctx, preferredModel, prompt)
        return StructuredCallSummary.parseFromText(res.value)
    }

    /**
     * Gemini TTS: উত্তর আসে raw PCM (L16, সাধারণত 24kHz mono) base64-এ;
     * WAV হেডার বসিয়ে ফাইলে সেভ করা হয়।
     */
    fun synthesizeTts(apiKey: String, model: String, text: String, voiceName: String,
                      outFile: File) {
        val body = MiniJson.stringify(
            linkedMapOf<String, Any?>(
                "contents" to listOf(
                    linkedMapOf<String, Any?>(
                        "parts" to listOf(linkedMapOf<String, Any?>("text" to text))
                    )
                ),
                "generationConfig" to linkedMapOf<String, Any?>(
                    "responseModalities" to listOf("AUDIO"),
                    "speechConfig" to linkedMapOf<String, Any?>(
                        "voiceConfig" to linkedMapOf<String, Any?>(
                            "prebuiltVoiceConfig" to linkedMapOf<String, Any?>(
                                "voiceName" to voiceName
                            )
                        )
                    )
                )
            )
        )
        val root = MiniJson.parse(
            request("/models/$model:generateContent", "POST", apiKey, body)
        ) as? Map<*, *> ?: throw GeminiError(0, "Gemini TTS উত্তর বোঝা যায়নি")
        val candidates = root["candidates"] as? List<*> ?: emptyList<Any?>()
        val first = candidates.firstOrNull() as? Map<*, *>
            ?: throw GeminiError(0, "Gemini TTS কোনো অডিও দেয়নি")
        val content = first["content"] as? Map<*, *> ?: throw GeminiError(0, "Gemini TTS উত্তর খালি")
        val parts = content["parts"] as? List<*> ?: emptyList<Any?>()
        var pcm: ByteArray? = null
        var sampleRate = 24_000
        for (part in parts) {
            val inline = (part as? Map<*, *>)?.get("inlineData") as? Map<*, *> ?: continue
            val data = inline["data"]?.toString() ?: continue
            val mime = inline["mimeType"]?.toString() ?: ""
            Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull()?.let {
                sampleRate = it
            }
            pcm = Base64.decode(data, Base64.DEFAULT)
            break
        }
        val bytes = pcm ?: throw GeminiError(0, "Gemini TTS কোনো অডিও দেয়নি")
        outFile.outputStream().use { out ->
            out.write(wavHeader(bytes.size, sampleRate, channels = 1, bitsPerSample = 16))
            out.write(bytes)
        }
    }

    private fun wavHeader(dataSize: Int, sampleRate: Int, channels: Int,
                          bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val header = ByteArray(44)
        fun putString(offset: Int, s: String) {
            s.toByteArray(Charsets.US_ASCII).copyInto(header, offset)
        }
        fun putInt(offset: Int, v: Int) {
            header[offset] = (v and 0xff).toByte()
            header[offset + 1] = ((v shr 8) and 0xff).toByte()
            header[offset + 2] = ((v shr 16) and 0xff).toByte()
            header[offset + 3] = ((v shr 24) and 0xff).toByte()
        }
        fun putShort(offset: Int, v: Int) {
            header[offset] = (v and 0xff).toByte()
            header[offset + 1] = ((v shr 8) and 0xff).toByte()
        }
        putString(0, "RIFF"); putInt(4, 36 + dataSize); putString(8, "WAVE")
        putString(12, "fmt "); putInt(16, 16); putShort(20, 1)
        putShort(22, channels); putInt(24, sampleRate); putInt(28, byteRate)
        putShort(32, blockAlign); putShort(34, bitsPerSample)
        putString(36, "data"); putInt(40, dataSize)
        return header
    }
}
