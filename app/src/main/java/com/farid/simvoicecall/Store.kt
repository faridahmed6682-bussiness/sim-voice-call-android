package com.farid.simvoicecall

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** সাধারণ সেটিংস (API key এখানে নয় — SecureStore-এ)। */
object Prefs {
    private fun p(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun getString(ctx: Context, k: String, def: String): String = p(ctx).getString(k, def) ?: def
    fun putString(ctx: Context, k: String, v: String) { p(ctx).edit().putString(k, v).apply() }
    fun getBool(ctx: Context, k: String, def: Boolean): Boolean = p(ctx).getBoolean(k, def)
    fun putBool(ctx: Context, k: String, v: Boolean) { p(ctx).edit().putBoolean(k, v).apply() }
    fun getInt(ctx: Context, k: String, def: Int): Int = p(ctx).getInt(k, def)
    fun putInt(ctx: Context, k: String, v: Int) { p(ctx).edit().putInt(k, v).apply() }
    fun getLong(ctx: Context, k: String, def: Long): Long = p(ctx).getLong(k, def)
    fun putLong(ctx: Context, k: String, v: Long) { p(ctx).edit().putLong(k, v).apply() }

    const val TEMPLATE = "template"
    const val VOICE_SOURCE = "voiceSource"       // TTS / REC
    const val RECORDING_ID = "recordingId"
    const val REPEAT = "repeat"
    const val BOOST = "boost"
    const val DELAY_SEC = "delaySec"
    const val FOLLOWUP_ENABLED = "followUpEnabled"
    const val FOLLOWUP_DELAY_MIN = "followUpDelayMin"
    const val FOLLOWUP_ROUNDS = "followUpRounds"
    const val FOLLOWUP_PAUSED = "followUpPaused"
    const val CALLING_HOURS_GUARD = "callingHoursGuard"
    const val WAKE_LOCK = "wakeLock"
    const val SERVER_URL = "serverUrl"
    const val SIM_ID = "simId"
    const val SIM_COMPONENT = "simComponent"
    const val LAST_ORDER_ID = "lastOrderId"
    const val LAST_ORDER_ANSWERED = "lastOrderAnswered"
    const val CALLED_ORDER_IDS = "calledOrderIds"
    const val TTS_VOICE = "ttsVoice"
    const val TTS_SPEED = "ttsSpeedX100"
    const val TTS_PITCH = "ttsPitchX100"
    const val GEMINI_TEXT_MODEL = "geminiTextModel"
    const val GEMINI_TTS_MODEL = "geminiTtsModel"
    const val GEMINI_VOICE = "geminiVoice"
    const val TTS_NATURAL_NORMALIZE = "ttsNaturalNormalize"
    const val TTS_SENTENCE_PAUSE = "ttsSentencePause"
    const val TTS_PAUSE_MS = "ttsPauseMs"
    const val HYBRID_GREETING = "hybridGreeting"
    const val DAILY_CALL_LIMIT = "dailyCallLimit"
    const val RANDOM_DELAY_ENABLED = "randomDelayEnabled"
    const val RANDOM_DELAY_MIN = "randomDelayMin"
    const val RANDOM_DELAY_MAX = "randomDelayMax"
    const val SMS_TEMPLATE = "smsTemplate"
    const val DAILY_STATS_DATE = "dailyStatsDate"
    const val DAILY_CALLS = "dailyCalls"
    const val DAILY_ANSWERED = "dailyAnswered"
    const val DAILY_DURATION_SEC = "dailyDurationSec"
    const val AI_INCOMING_ENABLED = "aiIncomingEnabled"
    const val AI_AUTO_ANSWER = "aiAutoAnswer"
    const val AI_AUTO_ANSWER_DELAY_SEC = "aiAutoAnswerDelaySec"
    const val AI_VOICE_MODE = "aiVoiceMode"          // DEVICE_TTS / GEMINI_TTS
    const val AI_SYSTEM_PROMPT = "aiSystemPrompt"
    const val AI_GREETING = "aiGreeting"
    const val AI_MAX_TURNS = "aiMaxTurns"
    const val AI_AUTO_SPEAKER = "aiAutoSpeaker"
    const val AI_ECHO_GAP_MS = "aiEchoGapMs"
    const val AI_TIMEOUT_SEC = "aiTimeoutSec"
    const val AI_OFFLINE_MESSAGE = "aiOfflineMessage"
    const val AI_SCHEDULE_ENABLED = "aiScheduleEnabled"
    const val AI_SCHEDULE_START_HOUR = "aiScheduleStartHour"
    const val AI_SCHEDULE_END_HOUR = "aiScheduleEndHour"
    const val GEMINI_KEY_CURSOR = "geminiKeyCursor"
    const val ELEVEN_VOICE_ID = "elevenVoiceId"
    const val ELEVEN_VOICE_NAME = "elevenVoiceName"
    const val ELEVEN_MODEL_ID = "elevenModelId"
    const val ELEVEN_STABILITY = "elevenStabilityX100"
    const val ELEVEN_SIMILARITY = "elevenSimilarityX100"
    const val DARK_MODE = "darkMode"
    const val AUTO_PAUSE_FAIL_LIMIT = "autoPauseFailLimit"
    const val BACKGROUND_CALL_MODE = "backgroundCallMode"
    const val SCREEN_OFF_AUTO_CALL = "screenOffAutoCall"
    const val OUTGOING_VOICE_GENDER = "outgoingVoiceGender"
    const val INCOMING_VOICE_GENDER = "incomingVoiceGender"
    const val AUDIO_OUTPUT_MODE = "audioOutputMode"       // AUTO / LOOPBACK / SPEAKER
    const val LOOPBACK_VOLUME_PCT = "loopbackVolumePct"   // 25..100
    const val LOOPBACK_BOOST = "loopbackBoost"            // Boolean
    const val LOOPBACK_CLARITY_EQ = "loopbackClarityEq"   // Boolean
    const val LOOPBACK_BOOST_DB = "loopbackBoostDb"       // 0..15 dB
    const val LOOPBACK_LIMITER = "loopbackLimiter"        // Boolean (anti-clipping)
    const val LOOPBACK_ACCESSIBILITY_STREAM = "loopbackAccessibilityStream" // Boolean (bypass in-call media ducking)
    const val INFOBIP_BASE_URL = "infobipBaseUrl"
    const val INFOBIP_FROM = "infobipFrom"
    const val INFOBIP_TO = "infobipTo"
    const val INFOBIP_LANG = "infobipLang"
    const val INFOBIP_AUDIO_URL = "infobipAudioUrl"
    const val INFOBIP_AUDIO_EXPIRES_AT_MS = "infobipAudioExpiresAtMs"
    const val INFOBIP_AUDIO_SOURCE_SIG = "infobipAudioSourceSig"
    const val INFOBIP_MESSAGE = "infobipMessage"
    const val INFOBIP_RETRY_ENABLED = "infobipRetryEnabled"
    const val INFOBIP_VIP_BYPASS = "infobipVipBypass"
    const val INFOBIP_AUTO_FOLLOWUP = "infobipAutoFollowup"
    const val INFOBIP_SELECTED_VOICE_IDS = "infobipSelectedVoiceIds"
    const val INFOBIP_LAST_MSG_ID = "infobipLastMsgId"
    const val INFOBIP_LAST_TO = "infobipLastTo"
    const val INFOBIP_LAST_STATUS = "infobipLastStatus"
    const val INFOBIP_LAST_GROUP = "infobipLastGroup"
    const val INFOBIP_LAST_TERMINAL = "infobipLastTerminal"
    const val INFOBIP_LAST_AT_MS = "infobipLastAtMs"
    const val CLOUD_PROVIDER = "cloudProvider"
    const val CUSTOM_AUTH_TYPE = "customProviderAuthType"
    const val CUSTOM_HEADER_NAME = "customProviderHeaderName"
    const val CUSTOM_JSON_TEMPLATE = "customProviderJsonTemplate"
    const val LEGACY_INFOBIP_CALLS_CONFIG_ID = "infobipCallsConfigId"

    fun providerUrlKey(id: String) = "provUrl_$id"
    fun providerAccountKey(id: String) = "provAccount_$id"
    fun providerFromKey(id: String) = "provFrom_$id"

    /** পুরোনো Calls API-এর ক্যাশ করা config ID মুছে ফেলে। */
    fun clearLegacyInfobipCallsConfig(ctx: Context): Boolean {
        val prefs = p(ctx)
        var removed = false
        InfobipClient.clearLegacyCallsConfig(
            hasKey = { prefs.contains(it) },
            removeKey = { key ->
                prefs.edit().remove(key).apply()
                removed = true
            }
        )
        return removed
    }

    fun calledOrderIds(ctx: Context): MutableSet<String> =
        (p(ctx).getStringSet(CALLED_ORDER_IDS, emptySet()) ?: emptySet()).toMutableSet()

    fun markOrderCalled(ctx: Context, id: String) {
        val s = calledOrderIds(ctx); s.add(id)
        p(ctx).edit().putStringSet(CALLED_ORDER_IDS, s).apply()
    }
}

/** API key: Android Keystore AES-GCM দিয়ে এনক্রিপ্ট করে রাখা হয়, কখনো লগ হয় না। */
object SecureStore {
    private const val ALIAS = "simvoicecall_api_key"
    private const val PREF = "secure"
    private const val KEY = "apiKeyEnc"

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun saveApiKey(ctx: Context, plain: String) = saveSecret(ctx, KEY, plain)
    fun apiKey(ctx: Context): String = secret(ctx, KEY)
    fun hasApiKey(ctx: Context): Boolean = apiKey(ctx).isNotEmpty()

    fun saveGeminiKey(ctx: Context, plain: String) = saveSecret(ctx, GEMINI_KEY, plain)
    fun geminiKey(ctx: Context): String = secret(ctx, GEMINI_KEY)
    fun hasGeminiKey(ctx: Context): Boolean = geminiKey(ctx).isNotEmpty()
    fun removeGeminiKey(ctx: Context) = saveSecret(ctx, GEMINI_KEY, "")

    fun saveGeminiKeyPoolJson(ctx: Context, json: String) = saveSecret(ctx, GEMINI_POOL_KEY, json)
    fun geminiKeyPoolJson(ctx: Context): String = secret(ctx, GEMINI_POOL_KEY)

    fun saveElevenKey(ctx: Context, plain: String) = saveSecret(ctx, ELEVEN_KEY, plain)
    fun elevenKey(ctx: Context): String = secret(ctx, ELEVEN_KEY)
    fun hasElevenKey(ctx: Context): Boolean = elevenKey(ctx).isNotEmpty()
    fun removeElevenKey(ctx: Context) = saveSecret(ctx, ELEVEN_KEY, "")

    fun saveInfobipKey(ctx: Context, plain: String) = saveSecret(ctx, INFOBIP_KEY, plain)
    fun infobipKey(ctx: Context): String = secret(ctx, INFOBIP_KEY)
    fun hasInfobipKey(ctx: Context): Boolean = infobipKey(ctx).isNotEmpty()
    fun removeInfobipKey(ctx: Context) = saveSecret(ctx, INFOBIP_KEY, "")

    fun saveProviderSecret(ctx: Context, providerId: String, plain: String) {
        if (providerId == CloudVoiceProvider.INFOBIP.id) saveInfobipKey(ctx, plain)
        else saveSecret(ctx, "provSecret_${providerId}Enc", plain)
    }
    fun providerSecret(ctx: Context, providerId: String): String =
        if (providerId == CloudVoiceProvider.INFOBIP.id) infobipKey(ctx)
        else secret(ctx, "provSecret_${providerId}Enc")
    fun hasProviderSecret(ctx: Context, providerId: String): Boolean =
        providerSecret(ctx, providerId).isNotEmpty()

    private const val GEMINI_KEY = "geminiKeyEnc"
    private const val GEMINI_POOL_KEY = "geminiKeyPoolEnc"
    private const val ELEVEN_KEY = "elevenKeyEnc"
    private const val INFOBIP_KEY = "infobipKeyEnc"

    private fun saveSecret(ctx: Context, name: String, plain: String) {
        if (plain.isBlank()) {
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(name).apply()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val stored = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ct, Base64.NO_WRAP)
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(name, stored).apply()
    }

    private fun secret(ctx: Context, name: String): String {
        val stored = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(name, null)
            ?: return ""
        return try {
            val (ivB64, ctB64) = stored.split(":", limit = 2)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE, secretKey(),
                GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP))
            )
            String(cipher.doFinal(Base64.decode(ctB64, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }
}

/** অ্যাপের ভিতরের লগ — স্ক্রিনে দেখায়, ফাইলে শেষ ৩০০ লাইন থাকে। */
object AppLog {
    private val lines = ArrayList<String>()
    private val listeners = ArrayList<() -> Unit>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized fun add(ctx: Context, msg: String) {
        val line = "[${fmt.format(Date())}] $msg"
        lines.add(line)
        while (lines.size > 300) lines.removeAt(0)
        try {
            val f = File(ctx.filesDir, "log.txt")
            f.appendText(line + "\n")
            if (f.length() > 200_000) {
                val tail = f.readLines().takeLast(300)
                f.writeText(tail.joinToString("\n") + "\n")
            }
        } catch (e: Exception) { /* লগ লেখা ব্যর্থ হলে অ্যাপ থামবে না */ }
        listeners.toList().forEach { try { it() } catch (e: Exception) {} }
    }

    @Synchronized fun text(): String = lines.joinToString("\n")
    @Synchronized fun addListener(l: () -> Unit) { if (!listeners.contains(l)) listeners.add(l) }
    @Synchronized fun removeListener(l: () -> Unit) { listeners.remove(l) }
}

/** bulk কিউ — filesDir/queue.json, প্রতিটি পরিবর্তনে সেভ (রিস্টার্টেও থাকে)। */
object QueueStore {
    private var cache: MutableList<QueueEntry>? = null

    private fun readEntries(f: File): MutableList<QueueEntry>? {
        if (!f.exists()) return null
        val parsed = MiniJson.parse(f.readText()) as? List<*> ?: return null
        val list = ArrayList<QueueEntry>()
        parsed.forEach { item ->
            (item as? Map<*, *>)?.let { m -> QueueEntry.fromMap(m)?.let { list.add(it) } }
        }
        return list
    }

    @Synchronized fun load(ctx: Context): MutableList<QueueEntry> {
        cache?.let { return it }
        val f = File(ctx.filesDir, "queue.json")
        val bak = File(ctx.filesDir, "queue.json.bak")
        var list: MutableList<QueueEntry>? = null
        try {
            list = readEntries(f)
        } catch (e: Exception) {
            // corrupt ফাইল মুছি না — পাশে রেখে backup থেকে ফিরিয়ে আনি
            try {
                f.renameTo(File(ctx.filesDir, "queue.json.corrupt-${System.currentTimeMillis()}"))
            } catch (e2: Exception) {}
            AppLog.add(ctx, "কিউ ফাইল নষ্ট ছিল, backup থেকে ফিরিয়ে আনা হচ্ছে")
            try { list = readEntries(bak) } catch (e3: Exception) { list = null }
            if (list != null) AppLog.add(ctx, "backup থেকে ${list.size}টি নম্বর ফিরে এসেছে")
        }
        if (list == null) {
            try { list = readEntries(bak) } catch (e: Exception) { list = null }
        }
        val result = list ?: ArrayList()
        cache = result
        return result
    }

    @Synchronized fun save(ctx: Context) {
        val list = cache ?: return
        val main = File(ctx.filesDir, "queue.json")
        val bak = File(ctx.filesDir, "queue.json.bak")
        try {
            if (main.exists()) main.copyTo(bak, overwrite = true)
        } catch (e: Exception) {}
        val tmp = File(ctx.filesDir, "queue.json.tmp")
        tmp.writeText(MiniJson.stringify(list.map { it.toMap() }))
        if (!tmp.renameTo(main)) {
            tmp.copyTo(main, overwrite = true)
            tmp.delete()
        }
    }

    @Synchronized fun clear(ctx: Context) {
        cache = ArrayList()
        save(ctx)
    }
}

data class Recording(
    val id: String, val name: String, val fileName: String,
    val source: String, // recorded / imported / ai-tts
    val createdAtMs: Long,
    val text: String = "",        // AI ভয়েস হলে মূল লেখা
    val voiceName: String = "",   // AI ভয়েস হলে TTS ভয়েসের নাম
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f
)

/** রেকর্ডিংয়ের তালিকা — filesDir/recordings.json + অডিও ফাইল filesDir/recordings/ */
object Recordings {
    fun dir(ctx: Context): File = File(ctx.filesDir, "recordings").apply { mkdirs() }
    fun file(ctx: Context, r: Recording): File = File(dir(ctx), r.fileName)

    @Synchronized fun list(ctx: Context): List<Recording> {
        val f = File(ctx.filesDir, "recordings.json")
        if (!f.exists()) return emptyList()
        return try {
            val parsed = MiniJson.parse(f.readText()) as? List<*> ?: return emptyList()
            parsed.mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                Recording(
                    id = m["id"]?.toString() ?: return@mapNotNull null,
                    name = m["name"]?.toString() ?: "",
                    fileName = m["fileName"]?.toString() ?: return@mapNotNull null,
                    source = m["source"]?.toString() ?: "recorded",
                    createdAtMs = (m["createdAtMs"] as? Number)?.toLong() ?: 0,
                    text = m["text"]?.toString() ?: "",
                    voiceName = m["voiceName"]?.toString() ?: "",
                    speed = (m["speed"] as? Number)?.toFloat() ?: 1.0f,
                    pitch = (m["pitch"] as? Number)?.toFloat() ?: 1.0f
                )
            }.filter { file(ctx, it).exists() }
        } catch (e: Exception) { emptyList() }
    }

    @Synchronized fun saveAll(ctx: Context, items: List<Recording>) {
        val maps = items.map {
            linkedMapOf<String, Any?>(
                "id" to it.id, "name" to it.name, "fileName" to it.fileName,
                "source" to it.source, "createdAtMs" to it.createdAtMs,
                "text" to it.text, "voiceName" to it.voiceName,
                "speed" to it.speed.toDouble(), "pitch" to it.pitch.toDouble()
            )
        }
        File(ctx.filesDir, "recordings.json").writeText(MiniJson.stringify(maps))
    }

    @Synchronized fun add(ctx: Context, r: Recording) {
        saveAll(ctx, list(ctx) + r)
    }

    @Synchronized fun delete(ctx: Context, r: Recording) {
        try { file(ctx, r).delete() } catch (e: Exception) {}
        saveAll(ctx, list(ctx).filter { it.id != r.id })
    }

    fun selected(ctx: Context): Recording? {
        val id = Prefs.getString(ctx, Prefs.RECORDING_ID, "")
        return list(ctx).firstOrNull { it.id == id } ?: list(ctx).firstOrNull()
    }
}

/** দৈনিক কল ও মিনিটের হিসাব — তারিখ বদলালে স্বয়ংক্রিয়ভাবে রিসেট হয়। */
object DailyStats {
    data class Snapshot(val date: String, val calls: Int, val answered: Int, val durationSec: Long)

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun ensureDate(ctx: Context): String {
        val t = today()
        if (Prefs.getString(ctx, Prefs.DAILY_STATS_DATE, "") != t) {
            Prefs.putString(ctx, Prefs.DAILY_STATS_DATE, t)
            Prefs.putInt(ctx, Prefs.DAILY_CALLS, 0)
            Prefs.putInt(ctx, Prefs.DAILY_ANSWERED, 0)
            Prefs.putInt(ctx, Prefs.DAILY_DURATION_SEC, 0)
        }
        return t
    }

    @Synchronized fun record(ctx: Context, answered: Boolean, durationSec: Long) {
        ensureDate(ctx)
        Prefs.putInt(ctx, Prefs.DAILY_CALLS, Prefs.getInt(ctx, Prefs.DAILY_CALLS, 0) + 1)
        if (answered) {
            Prefs.putInt(ctx, Prefs.DAILY_ANSWERED, Prefs.getInt(ctx, Prefs.DAILY_ANSWERED, 0) + 1)
        }
        val addSec = durationSec.coerceIn(0, 3600).toInt()
        Prefs.putInt(ctx, Prefs.DAILY_DURATION_SEC,
            Prefs.getInt(ctx, Prefs.DAILY_DURATION_SEC, 0) + addSec)
        DailyHistoryStore.recordOutgoing(ctx, answered)
    }

    @Synchronized fun snapshot(ctx: Context): Snapshot {
        val d = ensureDate(ctx)
        return Snapshot(
            date = d,
            calls = Prefs.getInt(ctx, Prefs.DAILY_CALLS, 0),
            answered = Prefs.getInt(ctx, Prefs.DAILY_ANSWERED, 0),
            durationSec = Prefs.getInt(ctx, Prefs.DAILY_DURATION_SEC, 0).toLong()
        )
    }

    fun summaryBn(ctx: Context): String {
        val s = snapshot(ctx)
        val mins = (s.durationSec + 59) / 60
        val limit = Prefs.getInt(ctx, Prefs.DAILY_CALL_LIMIT, 0)
        val limitTxt = if (limit > 0) " / সীমা $limit" else ""
        return "আজকের হিসাব: কল ${s.calls}$limitTxt · উত্তর ${s.answered} · আনুমানিক ${mins} মিনিট"
    }
}

/** Do Not Call (ব্লক লিস্ট) — filesDir/dnc.json (E.164 ফরম্যাটে)। */
object DncStore {
    private var cache: MutableSet<String>? = null

    @Synchronized fun load(ctx: Context): MutableSet<String> {
        cache?.let { return it }
        val f = File(ctx.filesDir, "dnc.json")
        val set = LinkedHashSet<String>()
        if (f.exists()) {
            try {
                val list = MiniJson.parse(f.readText()) as? List<*>
                list?.forEach { item ->
                    val s = item?.toString() ?: return@forEach
                    if (s.isNotBlank()) set.add(s)
                }
            } catch (e: Exception) {}
        }
        cache = set
        return set
    }

    @Synchronized private fun save(ctx: Context, set: Set<String>) {
        File(ctx.filesDir, "dnc.json").writeText(MiniJson.stringify(set.toList()))
    }

    @Synchronized fun contains(ctx: Context, rawPhone: String): Boolean {
        val ok = BdPhone.validate(rawPhone) as? PhoneResult.Ok ?: return false
        return ok.e164 in load(ctx)
    }

    @Synchronized fun addText(ctx: Context, rawText: String): Pair<Int, Int> {
        val set = load(ctx)
        val parsed = Importer.parse(rawText, existing = emptySet())
        var added = 0
        for (e in parsed.entries) {
            if (set.add(e.phone)) added++
        }
        save(ctx, set)
        return added to parsed.invalid.size
    }

    @Synchronized fun remove(ctx: Context, rawPhone: String): Boolean {
        val set = load(ctx)
        val key = (BdPhone.validate(rawPhone) as? PhoneResult.Ok)?.e164 ?: rawPhone.trim()
        val removed = set.remove(key)
        if (removed) save(ctx, set)
        return removed
    }

    @Synchronized fun clear(ctx: Context) {
        val set = load(ctx)
        set.clear()
        save(ctx, set)
    }
}

/** কাস্টম বাংলা স্ক্রিপ্ট টেমপ্লেট স্টোর (বিল্ট-ইন + ব্যবহারকারীর সেভ করা)। */
object TemplateStore {
    @Synchronized fun customList(ctx: Context): List<ScriptTemplate> {
        val f = File(ctx.filesDir, "templates.json")
        if (!f.exists()) return emptyList()
        return try {
            val list = MiniJson.parse(f.readText()) as? List<*> ?: return emptyList()
            list.mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                val id = m["id"]?.toString() ?: return@mapNotNull null
                val title = m["title"]?.toString() ?: return@mapNotNull null
                val body = m["body"]?.toString() ?: return@mapNotNull null
                ScriptTemplate(id = id, title = title, body = body, builtIn = false)
            }
        } catch (e: Exception) { emptyList() }
    }

    @Synchronized fun all(ctx: Context): List<ScriptTemplate> =
        BuiltInTemplates.ALL + customList(ctx)

    @Synchronized fun addCustom(ctx: Context, title: String, body: String): ScriptTemplate {
        val tpl = ScriptTemplate(
            id = "tpl_${System.currentTimeMillis()}",
            title = title.trim(),
            body = body.trim(),
            builtIn = false
        )
        saveCustom(ctx, customList(ctx) + tpl)
        return tpl
    }

    @Synchronized fun deleteCustom(ctx: Context, id: String) {
        saveCustom(ctx, customList(ctx).filter { it.id != id })
    }

    private fun saveCustom(ctx: Context, items: List<ScriptTemplate>) {
        val maps = items.map {
            linkedMapOf<String, Any?>("id" to it.id, "title" to it.title, "body" to it.body)
        }
        File(ctx.filesDir, "templates.json").writeText(MiniJson.stringify(maps))
    }
}

/** ইনকামিং Gemini AI কলের রেকর্ড ও স্ট্রাকচার্ড সারাংশ। */
data class AiCallRecord(
    val id: String,
    val callerNumber: String,
    val startedAtMs: Long,
    val durationSec: Long,
    val turns: Int,
    val summary: String,
    val transcript: List<GeminiClient.ChatMessage>,
    val callerName: String = "",
    val orderOrTopic: String = "",
    val callbackNeeded: Boolean = false,
    val apiKeyLabel: String = "",
    val modelUsed: String = ""
)

/** ইনকামিং AI কলের সারাংশ স্টোর — filesDir/ai_call_logs.json (সর্বশেষ ৫০টি)। */
object AiCallLogStore {
    private const val FILE_NAME = "ai_call_logs.json"
    private const val MAX_RECORDS = 50

    @Synchronized fun list(ctx: Context): List<AiCallRecord> {
        val f = File(ctx.filesDir, FILE_NAME)
        if (!f.exists()) return emptyList()
        return try {
            val raw = MiniJson.parse(f.readText()) as? List<*> ?: return emptyList()
            raw.mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                val msgsRaw = m["transcript"] as? List<*> ?: emptyList<Any?>()
                val msgs = msgsRaw.mapNotNull { mm ->
                    val cm = mm as? Map<*, *> ?: return@mapNotNull null
                    val role = cm["role"]?.toString() ?: return@mapNotNull null
                    val text = cm["text"]?.toString() ?: ""
                    GeminiClient.ChatMessage(role, text)
                }
                AiCallRecord(
                    id = m["id"]?.toString() ?: return@mapNotNull null,
                    callerNumber = m["callerNumber"]?.toString() ?: "অজানা নম্বর",
                    startedAtMs = (m["startedAtMs"] as? Number)?.toLong() ?: 0L,
                    durationSec = (m["durationSec"] as? Number)?.toLong() ?: 0L,
                    turns = (m["turns"] as? Number)?.toInt() ?: msgs.count { it.role == "user" },
                    summary = m["summary"]?.toString() ?: "",
                    transcript = msgs,
                    callerName = m["callerName"]?.toString() ?: "",
                    orderOrTopic = m["orderOrTopic"]?.toString() ?: "",
                    callbackNeeded = m["callbackNeeded"] == true,
                    apiKeyLabel = m["apiKeyLabel"]?.toString() ?: "",
                    modelUsed = m["modelUsed"]?.toString() ?: ""
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized fun add(ctx: Context, record: AiCallRecord) {
        val updated = (listOf(record) + list(ctx)).take(MAX_RECORDS)
        save(ctx, updated)
        DailyHistoryStore.recordAiCall(ctx)
    }

    @Synchronized fun clear(ctx: Context) {
        save(ctx, emptyList())
    }

    private fun save(ctx: Context, records: List<AiCallRecord>) {
        val maps = records.map { r ->
            linkedMapOf<String, Any?>(
                "id" to r.id,
                "callerNumber" to r.callerNumber,
                "startedAtMs" to r.startedAtMs,
                "durationSec" to r.durationSec,
                "turns" to r.turns,
                "summary" to r.summary,
                "callerName" to r.callerName,
                "orderOrTopic" to r.orderOrTopic,
                "callbackNeeded" to r.callbackNeeded,
                "apiKeyLabel" to r.apiKeyLabel,
                "modelUsed" to r.modelUsed,
                "transcript" to r.transcript.map { m ->
                    linkedMapOf<String, Any?>("role" to m.role, "text" to m.text)
                }
            )
        }
        File(ctx.filesDir, FILE_NAME).writeText(MiniJson.stringify(maps))
    }
}

/**
 * এনক্রিপ্টেড বাল্ক Gemini API Key পুল।
 * প্রতিটি key Android Keystore AES-GCM দিয়ে SecureStore-এ থাকে, কখনো লগ হয় না।
 * পুল খালি থাকলে আগের সিঙ্গেল Gemini key স্বয়ংক্রিয়ভাবে ব্যবহৃত হয়।
 */
object GeminiKeyPoolStore {
    private var cache: MutableList<ApiKeyItem>? = null

    @Synchronized fun list(ctx: Context): List<ApiKeyItem> = load(ctx).toList()

    @Synchronized private fun load(ctx: Context): MutableList<ApiKeyItem> {
        cache?.let { return it }
        val json = SecureStore.geminiKeyPoolJson(ctx)
        val parsedList = if (json.isNotBlank()) {
            try {
                val raw = MiniJson.parse(json) as? List<*> ?: emptyList<Any?>()
                raw.mapNotNull { item ->
                    val m = item as? Map<*, *> ?: return@mapNotNull null
                    val id = m["id"]?.toString() ?: return@mapNotNull null
                    val key = m["key"]?.toString() ?: return@mapNotNull null
                    ApiKeyItem(
                        id = id,
                        label = m["label"]?.toString() ?: "Key",
                        key = key,
                        enabled = m["enabled"] != false,
                        cooldownUntilMs = (m["cooldownUntilMs"] as? Number)?.toLong() ?: 0L,
                        lastError = m["lastError"]?.toString() ?: ""
                    )
                }.toMutableList()
            } catch (e: Exception) { mutableListOf() }
        } else mutableListOf()

        // আগের সিঙ্গেল key থাকলে migration হিসেবে পুলে রাখি
        val legacy = SecureStore.geminiKey(ctx)
        if (parsedList.isEmpty() && legacy.isNotEmpty()) {
            parsedList.add(ApiKeyItem(id = "gk_legacy", label = "প্রাথমিক Key", key = legacy))
        }
        cache = parsedList
        return parsedList
    }

    @Synchronized private fun save(ctx: Context, items: List<ApiKeyItem>) {
        if (items.isEmpty()) {
            SecureStore.saveGeminiKeyPoolJson(ctx, "")
            return
        }
        val maps = items.map {
            linkedMapOf<String, Any?>(
                "id" to it.id,
                "label" to it.label,
                "key" to it.key,
                "enabled" to it.enabled,
                "cooldownUntilMs" to it.cooldownUntilMs,
                "lastError" to it.lastError
            )
        }
        SecureStore.saveGeminiKeyPoolJson(ctx, MiniJson.stringify(maps))
    }

    @Synchronized fun addBulk(ctx: Context, rawText: String): Pair<Int, Int> {
        val list = load(ctx)
        val existing = list.map { it.key }.toSet()
        val (added, invalid) = ApiKeyPoolLogic.parseBulkInput(rawText, existing, list.size + 1)
        if (added.isNotEmpty()) {
            list.addAll(added)
            save(ctx, list)
            // fallback compatibility এর জন্য প্রথম সক্রিয় key সিঙ্গেল স্লটেও রাখি
            if (!SecureStore.hasGeminiKey(ctx)) SecureStore.saveGeminiKey(ctx, added.first().key)
        }
        return added.size to invalid
    }

    @Synchronized fun toggle(ctx: Context, id: String, enabled: Boolean) {
        val list = load(ctx)
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(enabled = enabled, lastError = if (enabled) "" else list[idx].lastError)
            save(ctx, list)
        }
    }

    @Synchronized fun remove(ctx: Context, id: String) {
        val list = load(ctx)
        val removed = list.removeAll { it.id == id }
        if (removed) save(ctx, list)
    }

    @Synchronized fun resetCooldowns(ctx: Context) {
        val list = load(ctx)
        for (i in list.indices) {
            list[i] = list[i].copy(cooldownUntilMs = 0L, lastError = "")
        }
        save(ctx, list)
    }

    @Synchronized fun clear(ctx: Context) {
        cache = mutableListOf()
        SecureStore.saveGeminiKeyPoolJson(ctx, "")
        SecureStore.removeGeminiKey(ctx)
    }

    @Synchronized fun hasAnyEnabledKey(ctx: Context): Boolean =
        load(ctx).any { it.enabled && it.key.isNotBlank() } || SecureStore.hasGeminiKey(ctx)

    @Synchronized fun nextCandidates(ctx: Context): List<ApiKeyItem> {
        val list = load(ctx)
        val cursor = Prefs.getInt(ctx, Prefs.GEMINI_KEY_CURSOR, 0)
        val candidates = ApiKeyPoolLogic.pickCandidates(list, System.currentTimeMillis(), cursor)
        if (list.isNotEmpty()) {
            Prefs.putInt(ctx, Prefs.GEMINI_KEY_CURSOR, (cursor + 1) % list.size)
        }
        return candidates
    }

    @Synchronized fun markError(ctx: Context, id: String, httpCode: Int, message: String) {
        val list = load(ctx)
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val until = System.currentTimeMillis() + ApiKeyPoolLogic.cooldownDurationMs(httpCode)
            list[idx] = list[idx].copy(cooldownUntilMs = until, lastError = message.take(80))
            save(ctx, list)
        }
    }

    @Synchronized fun markSuccess(ctx: Context, id: String) {
        val list = load(ctx)
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0 && (list[idx].cooldownUntilMs > 0L || list[idx].lastError.isNotEmpty())) {
            list[idx] = list[idx].copy(cooldownUntilMs = 0L, lastError = "")
            save(ctx, list)
        }
    }
}

/** VIP / জরুরি বাইপাস নম্বর তালিকা (এই নম্বরগুলোতে AI অটো-রিসিভ করবে না)। */
object VipStore {
    private var cache: MutableSet<String>? = null

    @Synchronized fun load(ctx: Context): MutableSet<String> {
        cache?.let { return it }
        val f = File(ctx.filesDir, "vip.json")
        val set = HashSet<String>()
        if (f.exists()) {
            try {
                val arr = MiniJson.parse(f.readText()) as? List<*>
                arr?.forEach { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() }?.let { s -> set.add(s) } }
            } catch (e: Exception) {}
        }
        cache = set
        return set
    }

    @Synchronized private fun save(ctx: Context, set: Set<String>) {
        File(ctx.filesDir, "vip.json").writeText(MiniJson.stringify(set.toList()))
    }

    @Synchronized fun isVip(ctx: Context, rawPhone: String): Boolean =
        VipBypassLogic.isVip(rawPhone, load(ctx))

    @Synchronized fun addText(ctx: Context, rawText: String): Int {
        val set = load(ctx)
        var added = 0
        rawText.split(Regex("[\\r\\n,;\\s]+")).forEach { token ->
            val clean = token.trim()
            if (clean.length < 3) return@forEach
            val norm = (BdPhone.validate(clean) as? PhoneResult.Ok)?.e164 ?: clean
            if (set.add(norm)) added++
        }
        save(ctx, set)
        return added
    }

    @Synchronized fun remove(ctx: Context, phone: String) {
        val set = load(ctx)
        if (set.remove(phone)) save(ctx, set)
    }

    @Synchronized fun clear(ctx: Context) {
        load(ctx).clear()
        save(ctx, emptySet())
    }
}

/** একাধিক ব্যবসায়িক ক্যাম্পেইন প্রোফাইল স্টোর। */
object CampaignProfileStore {
    private const val FILE_NAME = "campaigns.json"

    @Synchronized fun list(ctx: Context): List<CampaignProfile> {
        val f = File(ctx.filesDir, FILE_NAME)
        if (!f.exists()) return emptyList()
        return try {
            val raw = MiniJson.parse(f.readText()) as? List<*> ?: return emptyList()
            raw.mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                val id = m["id"]?.toString() ?: return@mapNotNull null
                CampaignProfile(
                    id = id,
                    name = m["name"]?.toString() ?: "প্রোফাইল",
                    template = m["template"]?.toString() ?: Scripts.DEFAULT_TEMPLATE,
                    voiceSource = m["voiceSource"]?.toString() ?: "TTS",
                    repeat = (m["repeat"] as? Number)?.toInt() ?: 1,
                    delaySec = (m["delaySec"] as? Number)?.toInt() ?: 10,
                    aiGreeting = m["aiGreeting"]?.toString() ?: GeminiClient.DEFAULT_INCOMING_GREETING,
                    aiSystemPrompt = m["aiSystemPrompt"]?.toString() ?: GeminiClient.DEFAULT_INCOMING_SYSTEM_PROMPT
                )
            }
        } catch (e: Exception) { emptyList() }
    }

    @Synchronized fun saveProfile(ctx: Context, profile: CampaignProfile) {
        val updated = list(ctx).filter { it.id != profile.id } + profile
        saveAll(ctx, updated)
    }

    @Synchronized fun delete(ctx: Context, id: String) {
        saveAll(ctx, list(ctx).filter { it.id != id })
    }

    private fun saveAll(ctx: Context, items: List<CampaignProfile>) {
        val maps = items.map {
            linkedMapOf<String, Any?>(
                "id" to it.id,
                "name" to it.name,
                "template" to it.template,
                "voiceSource" to it.voiceSource,
                "repeat" to it.repeat,
                "delaySec" to it.delaySec,
                "aiGreeting" to it.aiGreeting,
                "aiSystemPrompt" to it.aiSystemPrompt
            )
        }
        File(ctx.filesDir, FILE_NAME).writeText(MiniJson.stringify(maps))
    }
}

/** গত ৭ দিনের কল/উত্তর/AI কল ইতিহাস — হোম ট্যাবের নেটিভ চার্টের জন্য। */
object DailyHistoryStore {
    private const val FILE_NAME = "daily_history.json"
    private val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val labelFmt = SimpleDateFormat("dd/MM", Locale.US)

    private fun todayKey(): String = keyFmt.format(Date())

    @Synchronized private fun loadMap(ctx: Context): LinkedHashMap<String, Triple<Int, Int, Int>> {
        val map = LinkedHashMap<String, Triple<Int, Int, Int>>()
        val f = File(ctx.filesDir, FILE_NAME)
        if (!f.exists()) return map
        try {
            val raw = MiniJson.parse(f.readText()) as? List<*> ?: return map
            for (item in raw) {
                val m = item as? Map<*, *> ?: continue
                val d = m["date"]?.toString() ?: continue
                val c = (m["calls"] as? Number)?.toInt() ?: 0
                val a = (m["answered"] as? Number)?.toInt() ?: 0
                val ai = (m["aiCalls"] as? Number)?.toInt() ?: 0
                map[d] = Triple(c, a, ai)
            }
        } catch (e: Exception) {}
        return map
    }

    @Synchronized private fun saveMap(ctx: Context, map: Map<String, Triple<Int, Int, Int>>) {
        val trimmed = map.entries.sortedBy { it.key }.takeLast(14)
        val rows = trimmed.map { (k, v) ->
            linkedMapOf<String, Any?>(
                "date" to k,
                "calls" to v.first,
                "answered" to v.second,
                "aiCalls" to v.third
            )
        }
        File(ctx.filesDir, FILE_NAME).writeText(MiniJson.stringify(rows))
    }

    @Synchronized fun recordOutgoing(ctx: Context, answered: Boolean) {
        val map = loadMap(ctx)
        val k = todayKey()
        val prev = map[k] ?: Triple(0, 0, 0)
        map[k] = Triple(prev.first + 1, prev.second + if (answered) 1 else 0, prev.third)
        saveMap(ctx, map)
    }

    @Synchronized fun recordAiCall(ctx: Context) {
        val map = loadMap(ctx)
        val k = todayKey()
        val prev = map[k] ?: Triple(0, 0, 0)
        map[k] = Triple(prev.first, prev.second, prev.third + 1)
        saveMap(ctx, map)
    }

    @Synchronized fun last7Days(ctx: Context): List<DailyHistoryPoint> {
        val map = loadMap(ctx)
        val cal = java.util.Calendar.getInstance()
        val result = ArrayList<DailyHistoryPoint>(7)
        cal.add(java.util.Calendar.DAY_OF_YEAR, -6)
        for (i in 0 until 7) {
            val k = keyFmt.format(cal.time)
            val lbl = if (i == 6) "আজ" else labelFmt.format(cal.time)
            val v = map[k] ?: Triple(0, 0, 0)
            result.add(DailyHistoryPoint(k, lbl, v.first, v.second, v.third))
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return result
    }
}

/** নিরাপদ ব্যাকআপ/রিস্টোর — টেমপ্লেট, ক্যাম্পেইন প্রোফাইল, VIP ও DNC (কোনো API key নয়)। */
object BackupStore {
    fun exportJson(ctx: Context): String = SafeBackupLogic.encode(
        SafeBackupPayload(
            templates = TemplateStore.customList(ctx),
            campaigns = CampaignProfileStore.list(ctx),
            vipNumbers = VipStore.load(ctx).toList().sorted(),
            dncNumbers = DncStore.load(ctx).toList().sorted()
        )
    )

    fun importJson(ctx: Context, json: String): String {
        val payload = SafeBackupLogic.decode(json)
            ?: throw Exception("ব্যাকআপ ফাইলটি সঠিক JSON নয়")
        var tCount = 0
        val existingTpls = TemplateStore.customList(ctx).map { it.title }.toSet()
        for (t in payload.templates) {
            if (t.title !in existingTpls) {
                TemplateStore.addCustom(ctx, t.title, t.body)
                tCount++
            }
        }
        var cCount = 0
        for (c in payload.campaigns) {
            CampaignProfileStore.saveProfile(
                ctx,
                c.copy(
                    aiGreeting = c.aiGreeting.ifBlank { GeminiClient.DEFAULT_INCOMING_GREETING },
                    aiSystemPrompt = c.aiSystemPrompt.ifBlank { GeminiClient.DEFAULT_INCOMING_SYSTEM_PROMPT }
                )
            )
            cCount++
        }
        val vipAdded = if (payload.vipNumbers.isNotEmpty()) {
            VipStore.addText(ctx, payload.vipNumbers.joinToString("\n"))
        } else 0
        val (dncAdded, _) = if (payload.dncNumbers.isNotEmpty()) {
            DncStore.addText(ctx, payload.dncNumbers.joinToString("\n"))
        } else 0 to 0
        return "রিস্টোর সম্পন্ন ✓ টেমপ্লেট: ${tCount}টি · প্রোফাইল: ${cCount}টি · VIP: ${vipAdded}টি · DNC: ${dncAdded}টি"
    }
}




