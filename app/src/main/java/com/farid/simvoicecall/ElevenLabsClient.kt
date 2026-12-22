package com.farid.simvoicecall

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * ব্যবহারকারীর নিজের ElevenLabs API key দিয়ে (ঐচ্ছিক) কাস্টম ভয়েস ক্লোন ও TTS।
 * কোনো key অ্যাপে বসানো নেই; key Android Keystore-এ এনক্রিপ্টেড থাকে ও হেডারে (xi-api-key) যায়।
 */
object ElevenLabsClient {
    private const val BASE = "https://api.elevenlabs.io/v1"

    val MODELS = listOf(
        "eleven_flash_v2_5" to "Flash v2.5 (দ্রুত, বাংলা সমর্থিত)",
        "eleven_multilingual_v2" to "Multilingual v2 (সর্বোচ্চ মান)"
    )

    class ElevenError(val code: Int, msg: String) : Exception(msg)

    data class VoiceItem(
        val voiceId: String,
        val name: String,
        val category: String
    ) {
        val isCloned: Boolean
            get() = category.equals("cloned", true) || category.equals("generated", true)

        fun displayLabel(): String = if (isCloned) "$name (ক্লোন)" else "$name ($category)"
    }

    /** অ্যাকাউন্টের সব ভয়েস (ক্লোন করা + প্রিমড) তালিকা আনে। */
    fun listVoices(apiKey: String): List<VoiceItem> {
        val conn = (URL("$BASE/voices").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("xi-api-key", apiKey)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw ElevenError(code, friendlyError(code))
            val root = MiniJson.parse(body) as? Map<*, *> ?: return emptyList()
            val arr = root["voices"] as? List<*> ?: return emptyList()
            return arr.mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                val id = m["voice_id"]?.toString() ?: return@mapNotNull null
                val name = m["name"]?.toString() ?: id
                val cat = m["category"]?.toString() ?: "premade"
                VoiceItem(id, name, cat)
            }.sortedWith(compareBy({ !it.isCloned }, { it.name.lowercase() }))
        } finally {
            conn.disconnect()
        }
    }

    /**
     * নির্দিষ্ট Voice ID দিয়ে বাংলা/বহুভাষী অডিও (MP3) বানিয়ে ফাইলে সেভ করে।
     */
    fun synthesizeToFile(
        apiKey: String,
        voiceId: String,
        modelId: String,
        text: String,
        stability: Float = 0.5f,
        similarityBoost: Float = 0.78f,
        outFile: File
    ) {
        val cleanId = voiceId.trim()
        if (cleanId.isEmpty()) throw ElevenError(400, "আগে Voice ID বসান বা তালিকা থেকে বাছুন")
        val payload = MiniJson.stringify(
            linkedMapOf<String, Any?>(
                "text" to text,
                "model_id" to modelId.ifBlank { MODELS[0].first },
                "voice_settings" to linkedMapOf<String, Any?>(
                    "stability" to stability.coerceIn(0f, 1f).toDouble(),
                    "similarity_boost" to similarityBoost.coerceIn(0f, 1f).toDouble()
                )
            )
        )
        val conn = (URL("$BASE/text-to-speech/$cleanId").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 25_000
            readTimeout = 90_000
            setRequestProperty("xi-api-key", apiKey)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "audio/mpeg")
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw ElevenError(code, friendlyError(code))
            }
            conn.inputStream.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            if (!outFile.exists() || outFile.length() == 0L) {
                throw ElevenError(0, "ElevenLabs থেকে খালি অডিও এসেছে")
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * ব্যবহারকারীর নিজের পরিষ্কার রেকর্ডিং আপলোড করে Instant Voice Clone তৈরি করে।
     * ব্যবহারকারীর স্পষ্ট সম্মতি নিশ্চিত হওয়ার পরেই কেবল UI থেকে কল করা হবে।
     */
    fun createVoiceClone(
        apiKey: String,
        voiceName: String,
        sampleFile: File,
        description: String = "User-consented custom voice clone"
    ): String {
        if (!sampleFile.exists() || sampleFile.length() < 4_000L) {
            throw ElevenError(400, "স্যাম্পল অডিও ফাইলটি খুব ছোট বা পাওয়া যায়নি")
        }
        val boundary = "----SimVoiceCallBoundary${System.currentTimeMillis()}"
        val crlf = "\r\n"
        val mime = when (sampleFile.extension.lowercase()) {
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            "ogg" -> "audio/ogg"
            else -> "audio/mp4"
        }

        val bos = ByteArrayOutputStream()
        val dos = DataOutputStream(bos)
        fun writeField(name: String, value: String) {
            dos.writeBytes("--$boundary$crlf")
            dos.writeBytes("Content-Disposition: form-data; name=\"$name\"$crlf$crlf")
            dos.write(value.toByteArray(Charsets.UTF_8))
            dos.writeBytes(crlf)
        }
        writeField("name", voiceName.trim().ifBlank { "My Custom Voice" })
        writeField("description", description)

        dos.writeBytes("--$boundary$crlf")
        dos.writeBytes(
            "Content-Disposition: form-data; name=\"files\"; filename=\"${sampleFile.name}\"$crlf"
        )
        dos.writeBytes("Content-Type: $mime$crlf$crlf")
        sampleFile.inputStream().use { it.copyTo(dos) }
        dos.writeBytes(crlf)
        dos.writeBytes("--$boundary--$crlf")
        dos.flush()

        val bytes = bos.toByteArray()
        val conn = (URL("$BASE/voices/add").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 30_000
            readTimeout = 120_000
            setRequestProperty("xi-api-key", apiKey)
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setFixedLengthStreamingMode(bytes.size)
        }
        try {
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw ElevenError(code, friendlyError(code))
            val root = MiniJson.parse(body) as? Map<*, *>
            return root?.get("voice_id")?.toString()
                ?: throw ElevenError(0, "Voice ID পাওয়া যায়নি")
        } finally {
            conn.disconnect()
        }
    }

    private fun friendlyError(code: Int): String = when (code) {
        401 -> "ElevenLabs API key সঠিক নয়"
        403 -> "এই কাজের জন্য ElevenLabs অ্যাকাউন্টে অনুমতি বা প্ল্যান নেই"
        404 -> "এই Voice ID পাওয়া যায়নি — তালিকা রিফ্রেশ করুন"
        429 -> "ElevenLabs কোটা বা সীমা শেষ হয়েছে"
        else -> "ElevenLabs সমস্যা (HTTP $code)"
    }
}
