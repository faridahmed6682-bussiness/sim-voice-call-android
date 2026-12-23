package com.farid.simvoicecall

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.telecom.Call
import android.telecom.VideoProfile
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.File
import java.util.Calendar
import java.util.concurrent.Executors

/**
 * ইনকামিং কলে Gemini মডেলের সাথে লাইভ বাংলা কথোপকথন (half-duplex acoustic bridge)।
 *
 * ধাপ:
 * ১. কল রিসিভ হলে (অটো অথবা "AI দিয়ে উত্তর" বাটন) স্পিকার চালু ও ভলিউম বাড়ায়।
 * ২. স্বাগত বক্তব্য (Greeting) বলে।
 * ৩. ৪৫০ms ইকো-গ্যাপের পর SpeechRecognizer (bn-BD) দিয়ে কলারের কথা শোনে।
 * ৪. কলারের কথা Gemini multi-turn চ্যাটে পাঠিয়ে ১–২ বাক্যের সংক্ষিপ্ত উত্তর আনে।
 * ৫. ফোনের দ্রুত বাংলা TTS (বা Gemini TTS + অটো-ফলব্যাক) দিয়ে উত্তর শোনায়।
 * ৬. কল শেষে কথোপকথনের বাংলা সারাংশ AiCallLogStore-এ সংরক্ষণ করে।
 */
object IncomingAiAgent {
    enum class Phase { IDLE, AUTO_COUNTDOWN, GREETING, LISTENING, THINKING, SPEAKING }

    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    @Volatile var phase: Phase = Phase.IDLE
        private set
    @Volatile var active: Boolean = false
        private set
    @Volatile var statusBn: String = ""
        private set
    @Volatile var partialText: String = ""
        private set
    @Volatile var callerNumber: String = ""
        private set
    @Volatile private var runId: Long = 0L

    private var activeCall: Call? = null
    private var appCtx: Context? = null
    private var recognizer: SpeechRecognizer? = null
    private var savedMusicVolume = -1
    private var startedAtMs = 0L
    private var silentRetries = 0
    private var userTurns = 0
    private var autoAnswerRunnable: Runnable? = null
    private var pendingStartRunnable: Runnable? = null
    private var pendingStartOnActive = false
    private val history = ArrayList<GeminiClient.ChatMessage>()
    private val listeners = ArrayList<() -> Unit>()
    private var maxCallRunnable: Runnable? = null
    private var slowHintRunnable: Runnable? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastKeyLabel = ""
    private var lastModelUsed = ""

    fun addListener(l: () -> Unit) {
        if (!listeners.contains(l)) listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    fun transcriptSnapshot(): List<GeminiClient.ChatMessage> = synchronized(history) {
        history.toList()
    }

    private fun notifyListeners() {
        listeners.toList().forEach { try { it() } catch (e: Exception) {} }
    }

    private fun setPhase(p: Phase, label: String) {
        phase = p
        statusBn = label
        if (active || p == Phase.AUTO_COUNTDOWN) {
            try {
                CallEngine.inCallService?.updateAiNotification(
                    callerNumber.ifBlank { "অজানা নম্বর" },
                    label.ifBlank { "Gemini AI সক্রিয়" }
                )
            } catch (e: Exception) {}
        }
        notifyListeners()
    }

    private fun acquireWakeLock(ctx: Context) {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = ctx.getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "simvoicecall:incoming_ai"
            ).apply {
                setReferenceCounted(false)
                acquire(240_000L) // সর্বোচ্চ ৪ মিনিট নিরাপত্তা টাইমআউট
            }
        } catch (e: Exception) {}
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (e: Exception) {}
        wakeLock = null
    }

    private fun wakeInCallUi(ctx: Context) {
        try {
            val intent = Intent(ctx, InCallActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            ctx.startActivity(intent)
        } catch (e: Exception) {}
    }

    /** নতুন ইনকামিং কল এলে অটো-রিসিভ সেট থাকলে কাউন্টডাউন শুরু করে। */
    fun onIncomingCallAdded(ctx: Context, call: Call) {
        if (CallEngine.busy || active) return
        val enabled = Prefs.getBool(ctx, Prefs.AI_INCOMING_ENABLED, false)
        val autoAnswer = Prefs.getBool(ctx, Prefs.AI_AUTO_ANSWER, false)
        if (!enabled || !autoAnswer) return
        val num = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
        // VIP / জরুরি বাইপাস: এই নম্বরে AI অটো-রিসিভ করবে না
        if (VipStore.isVip(ctx, num)) {
            AppLog.add(ctx, "VIP বাইপাস ($num): সরাসরি রিং বাজছে, AI অটো-রিসিভ করেনি")
            return
        }
        // সময়সূচি চেক: নির্ধারিত সময়ের বাইরে AI অটো-রিসিভ বন্ধ
        val schedOn = Prefs.getBool(ctx, Prefs.AI_SCHEDULE_ENABLED, false)
        val sHour = Prefs.getInt(ctx, Prefs.AI_SCHEDULE_START_HOUR, 21)
        val eHour = Prefs.getInt(ctx, Prefs.AI_SCHEDULE_END_HOUR, 9)
        val nowHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (!AiScheduleLogic.isWithinWindow(nowHour, schedOn, sHour, eHour)) {
            AppLog.add(ctx, "AI সময়সূচির বাইরে ($nowHour:00) — সরাসরি রিং বাজছে")
            return
        }
        if (!GeminiKeyPoolStore.hasAnyEnabledKey(ctx)) {
            AppLog.add(ctx, "ইনকামিং AI অটো-রিসিভ: কোনো সক্রিয় Gemini API key সেভ করা নেই")
            return
        }
        val delaySec = Prefs.getInt(ctx, Prefs.AI_AUTO_ANSWER_DELAY_SEC, 3).coerceIn(1, 20)
        cancelAutoAnswer()
        appCtx = ctx.applicationContext
        activeCall = call
        callerNumber = num
        VoicePlayer.initTts(ctx)
        acquireWakeLock(ctx)
        wakeInCallUi(ctx)
        setPhase(Phase.AUTO_COUNTDOWN, "AI ${delaySec} সেকেন্ডে কল ধরবে…")
        AppLog.add(ctx, "ইনকামিং কল ($callerNumber): ${delaySec} সেকেন্ডে Gemini অটো-রিসিভ")
        autoAnswerRunnable = Runnable {
            autoAnswerRunnable = null
            if (activeCall === call && call.state == Call.STATE_RINGING && !CallEngine.busy) {
                answerAndStart(ctx, call)
            }
        }.also { handler.postDelayed(it, delaySec * 1000L) }
    }

    /** রিং হওয়া কল ধরে ১–১.৩ সেকেন্ড পর (সালাম) Gemini কথোপকথন শুরু করে। */
    fun answerAndStart(ctx: Context, call: Call): Boolean {
        if (!GeminiKeyPoolStore.hasAnyEnabledKey(ctx)) {
            AppLog.add(ctx, "Gemini API key সেভ করা নেই — 'আরও' ট্যাবে গিয়ে key সেভ করুন")
            return false
        }
        cancelAutoAnswer()
        appCtx = ctx.applicationContext
        activeCall = call
        callerNumber = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
        VoicePlayer.initTts(ctx)
        if (call.state == Call.STATE_ACTIVE) {
            return startForCall(ctx, call)
        }
        pendingStartOnActive = true
        acquireWakeLock(ctx)
        wakeInCallUi(ctx)
        setPhase(Phase.GREETING, "কল ধরা হচ্ছে…")
        return try {
            call.answer(VideoProfile.STATE_AUDIO_ONLY)
            true
        } catch (e: Exception) {
            pendingStartOnActive = false
            AppLog.add(ctx, "AI কল ধরা যায়নি: ${e.message}")
            setPhase(Phase.IDLE, "")
            false
        }
    }

    private fun schedulePostAnswerStart(ctx: Context, call: Call, delayMs: Long) {
        pendingStartOnActive = true
        pendingStartRunnable?.let { handler.removeCallbacks(it) }
        if (Prefs.getBool(ctx, Prefs.AI_AUTO_SPEAKER, true)) {
            CallEngine.applyAutoRoute(ctx)
            raiseMediaVolume(ctx)
        }
        setPhase(Phase.GREETING, "কল ধরা হয়েছে — ২ সেকেন্ড পর সালাম শুরু হচ্ছে…")
        pendingStartRunnable = Runnable {
            pendingStartRunnable = null
            if (activeCall === call && pendingStartOnActive && !active) {
                startForCallNow(ctx, call)
            }
        }.also { handler.postDelayed(it, delayMs) }
    }

    /** চলমান যেকোনো নন-বাল্ক কলে Gemini অ্যাসিস্ট্যান্ট চালু করে (কল ধরার অন্তত ১.৮–২.২ সেকেন্ড পর সালাম শুরু)। */
    fun startForCall(ctx: Context, call: Call): Boolean {
        if (CallEngine.isSessionCall(call)) return false
        if (!GeminiKeyPoolStore.hasAnyEnabledKey(ctx)) {
            AppLog.add(ctx, "Gemini API key সেভ করা নেই — 'আরও' ট্যাবে গিয়ে key সেভ করুন")
            return false
        }
        if (call.state == Call.STATE_ACTIVE) {
            val remainingMs = CallTiming.remainingGreetingDelayMs(
                CallEngine.activeAtMs(call),
                System.currentTimeMillis()
            )
            if (remainingMs > 0L) {
                appCtx = ctx.applicationContext
                activeCall = call
                callerNumber = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
                VoicePlayer.initTts(ctx)
                acquireWakeLock(ctx)
                schedulePostAnswerStart(ctx, call, remainingMs)
                return true
            }
        }
        return startForCallNow(ctx, call)
    }

    private fun startForCallNow(ctx: Context, call: Call): Boolean {
        if (CallEngine.isSessionCall(call)) return false
        if (!GeminiKeyPoolStore.hasAnyEnabledKey(ctx)) {
            AppLog.add(ctx, "Gemini API key সেভ করা নেই — 'আরও' ট্যাবে গিয়ে key সেভ করুন")
            return false
        }
        cancelAutoAnswer()
        cancelPendingStart()
        stopInternal(saveLog = false, reason = "")
        appCtx = ctx.applicationContext
        activeCall = call
        callerNumber = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
        active = true
        pendingStartOnActive = false
        runId++
        val myRun = runId
        startedAtMs = System.currentTimeMillis()
        silentRetries = 0
        userTurns = 0
        partialText = ""
        lastKeyLabel = ""
        lastModelUsed = ""
        synchronized(history) { history.clear() }

        acquireWakeLock(ctx)
        wakeInCallUi(ctx)
        VoicePlayer.initTts(ctx)
        if (Prefs.getBool(ctx, Prefs.AI_AUTO_SPEAKER, true)) {
            CallEngine.applyAutoRoute(ctx)
            raiseMediaVolume(ctx)
        }

        // নিরাপত্তা ক্যাপ: সর্বোচ্চ ৩ মিনিট কথোপকথন
        maxCallRunnable = Runnable {
            if (active && myRun == runId) {
                AppLog.add(ctx, "ইনকামিং AI: সর্বোচ্চ ৩ মিনিট শেষ")
                speakThen(ctx, myRun, "সময় শেষ হয়ে যাচ্ছে, ধন্যবাদ। ভালো থাকবেন।", endCallAfter = true)
            }
        }.also { handler.postDelayed(it, 180_000L) }

        val hasMic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        AppLog.add(ctx, "ইনকামিং AI চালু: $callerNumber" +
            if (hasMic) "" else " (মাইক অনুমতি নেই — শুধু স্বাগত বার্তা)")

        val greeting = Prefs.getString(ctx, Prefs.AI_GREETING, GeminiClient.DEFAULT_INCOMING_GREETING)
            .ifBlank { GeminiClient.DEFAULT_INCOMING_GREETING }
        synchronized(history) { history.add(GeminiClient.ChatMessage("model", greeting)) }
        setPhase(Phase.GREETING, "AI স্বাগত জানাচ্ছে…")
        speakThen(ctx, myRun, greeting, endCallAfter = false)
        return true
    }

    /** কল অবস্থার পরিবর্তনে স্বয়ংক্রিয়ভাবে শুরু/বন্ধ পরিচালনা। */
    fun onCallStateChanged(call: Call, state: Int) {
        if (call !== activeCall) return
        val ctx = appCtx ?: return
        when (state) {
            Call.STATE_ACTIVE -> {
                if (pendingStartOnActive && !active) {
                    schedulePostAnswerStart(ctx, call, CallTiming.POST_ANSWER_GREETING_DELAY_MS)
                }
            }
            Call.STATE_DISCONNECTED -> {
                cancelAutoAnswer()
                cancelPendingStart()
                if (active) stopInternal(saveLog = true, reason = "কল শেষ")
                else {
                    releaseWakeLock()
                    setPhase(Phase.IDLE, "")
                }
                activeCall = null
            }
        }
    }

    fun onCallDetached(call: Call) {
        if (call !== activeCall) return
        cancelAutoAnswer()
        cancelPendingStart()
        if (active) stopInternal(saveLog = true, reason = "কল বিচ্ছিন্ন")
        else {
            releaseWakeLock()
            setPhase(Phase.IDLE, "")
        }
        activeCall = null
    }

    /** ব্যবহারকারী "AI বন্ধ করুন / নিজে কথা বলুন" চাপলে সাথে সাথে বন্ধ হয়। */
    fun stop(ctx: Context, reason: String = "ব্যবহারকারী AI বন্ধ করেছেন") {
        cancelAutoAnswer()
        cancelPendingStart()
        if (active) {
            AppLog.add(ctx, "ইনকামিং AI বন্ধ: $reason")
            stopInternal(saveLog = true, reason = reason)
        } else {
            setPhase(Phase.IDLE, "")
        }
    }

    private fun cancelPendingStart() {
        pendingStartRunnable?.let { handler.removeCallbacks(it) }
        pendingStartRunnable = null
        pendingStartOnActive = false
    }

    private fun cancelAutoAnswer() {
        autoAnswerRunnable?.let { handler.removeCallbacks(it) }
        autoAnswerRunnable = null
        if (phase == Phase.AUTO_COUNTDOWN) {
            if (!active && !pendingStartOnActive) releaseWakeLock()
            setPhase(Phase.IDLE, "")
        }
    }

    private fun speakThen(ctx: Context, myRun: Long, rawText: String, endCallAfter: Boolean) {
        if (!active || myRun != runId) return
        destroyRecognizer()
        val text = rawText.trim()
        if (text.isEmpty()) {
            if (endCallAfter) finishCallGracefully()
            else scheduleListen(ctx, myRun, 350L)
            return
        }
        if (Prefs.getBool(ctx, Prefs.AI_AUTO_SPEAKER, true)) {
            CallEngine.applyAutoRoute(ctx)
            CallEngine.raiseMediaVolume(ctx)
            handler.postDelayed({
                if (active && myRun == runId) CallEngine.applyAutoRoute(ctx)
            }, 450L)
        }
        if (phase != Phase.GREETING) setPhase(Phase.SPEAKING, "Gemini বলছে…")

        val onSpoken: () -> Unit = {
            handler.post {
                if (!active || myRun != runId) return@post
                if (endCallAfter) {
                    finishCallGracefully()
                } else {
                    // স্পিকার ইকো থামার জন্য কাস্টম গ্যাপ (৩০০–১০০০ms)
                    val echoGap = Prefs.getInt(ctx, Prefs.AI_ECHO_GAP_MS, 450).toLong().coerceIn(250L, 1200L)
                    scheduleListen(ctx, myRun, echoGap)
                }
            }
        }

        val voiceMode = Prefs.getString(ctx, Prefs.AI_VOICE_MODE, "DEVICE_TTS")
        if (voiceMode == "ELEVENLABS") {
            val elevenKey = SecureStore.elevenKey(ctx)
            val voiceId = Prefs.getString(ctx, Prefs.ELEVEN_VOICE_ID, "").trim()
            val modelId = Prefs.getString(ctx, Prefs.ELEVEN_MODEL_ID, ElevenLabsClient.MODELS[0].first)
            val stability = Prefs.getInt(ctx, Prefs.ELEVEN_STABILITY, 50) / 100f
            val similarity = Prefs.getInt(ctx, Prefs.ELEVEN_SIMILARITY, 78) / 100f
            if (elevenKey.isNotEmpty() && voiceId.isNotEmpty() && isOnline(ctx)) {
                io.execute {
                    try {
                        val mp3File = File(ctx.cacheDir, "ai_clone_${System.currentTimeMillis()}.mp3")
                        ElevenLabsClient.synthesizeToFile(
                            elevenKey, voiceId, modelId, text, stability, similarity, mp3File
                        )
                        handler.post {
                            if (!active || myRun != runId) {
                                try { mp3File.delete() } catch (e: Exception) {}
                                return@post
                            }
                            VoicePlayer.play(
                                ctx,
                                VoiceSource.Rec(mp3File, "CLONE"),
                                1,
                                boost = AudioRouter.effectiveCallBoost(ctx, true),
                                done = {
                                    try { mp3File.delete() } catch (e: Exception) {}
                                    onSpoken()
                                },
                                error = {
                                    try { mp3File.delete() } catch (e: Exception) {}
                                    speakWithDeviceTts(ctx, myRun, text, onSpoken)
                                })
                        }
                    } catch (e: Exception) {
                        handler.post {
                            if (!active || myRun != runId) return@post
                            AppLog.add(ctx, "ElevenLabs ক্লোন ব্যর্থ (${e.message}), বাংলা TTS ব্যবহার হচ্ছে")
                            speakWithDeviceTts(ctx, myRun, text, onSpoken)
                        }
                    }
                }
                return
            }
        }
        val inGender = VoiceGenderLogic.fromPref(
            Prefs.getString(ctx, Prefs.INCOMING_VOICE_GENDER, "FEMALE")
        )
        if (voiceMode == "GEMINI_TTS") {
            val ttsModel = Prefs.getString(ctx, Prefs.GEMINI_TTS_MODEL, GeminiClient.FALLBACK_TTS_MODELS[0])
            val savedVoice = Prefs.getString(ctx, Prefs.GEMINI_VOICE, "Kore")
            val voiceName = GeminiVoiceCatalog.resolveVoiceForGender(savedVoice, inGender)
            if (GeminiKeyPoolStore.hasAnyEnabledKey(ctx) && !GeminiClient.isProModel(ttsModel) && isOnline(ctx)) {
                io.execute {
                    try {
                        val wavFile = File(ctx.cacheDir, "ai_reply_${System.currentTimeMillis()}.wav")
                        GeminiClient.synthesizeTtsWithFailover(ctx, ttsModel, text, voiceName, wavFile)
                        handler.post {
                            if (!active || myRun != runId) {
                                try { wavFile.delete() } catch (e: Exception) {}
                                return@post
                            }
                            VoicePlayer.play(
                                ctx,
                                VoiceSource.Rec(wavFile, "AI"),
                                1,
                                boost = AudioRouter.effectiveCallBoost(ctx, true),
                                done = {
                                    try { wavFile.delete() } catch (e: Exception) {}
                                    onSpoken()
                                },
                                error = {
                                    try { wavFile.delete() } catch (e: Exception) {}
                                    speakWithDeviceTts(ctx, myRun, text, onSpoken, inGender)
                                })
                        }
                    } catch (e: Exception) {
                        handler.post {
                            if (!active || myRun != runId) return@post
                            AppLog.add(ctx, "Gemini TTS ব্যর্থ, ফোনের বাংলা TTS ব্যবহার হচ্ছে")
                            speakWithDeviceTts(ctx, myRun, text, onSpoken, inGender)
                        }
                    }
                }
                return
            }
        }
        speakWithDeviceTts(ctx, myRun, text, onSpoken, inGender)
    }

    private fun isOnline(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val nw = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(nw)
        caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Exception) { true }

    private fun lookupCallerContext(ctx: Context, rawPhone: String): String {
        val tail = rawPhone.filter { it.isDigit() }.takeLast(11)
        if (tail.isEmpty()) return ""
        val match = QueueStore.load(ctx).firstOrNull {
            it.phone.filter { c -> c.isDigit() }.takeLast(11) == tail
        } ?: return ""
        return buildString {
            append("\nজানা কলারের তথ্য (আগের কিউ থেকে): ")
            if (match.name.isNotBlank()) append("নাম=${match.name}, ")
            append("স্ট্যাটাস=${match.status.name.lowercase()}")
            if (match.note.isNotBlank()) append(", নোট=${match.note}")
        }
    }

    private fun speakWithDeviceTts(
        ctx: Context,
        myRun: Long,
        text: String,
        onSpoken: () -> Unit,
        gender: VoiceGender = VoiceGenderLogic.fromPref(
            Prefs.getString(ctx, Prefs.INCOMING_VOICE_GENDER, "FEMALE")
        )
    ) {
        if (!active || myRun != runId) return
        VoicePlayer.play(
            ctx,
            VoiceSource.Tts(text),
            1,
            boost = AudioRouter.effectiveCallBoost(ctx, true),
            done = { onSpoken() },
            error = { err ->
                handler.post {
                    if (!active || myRun != runId) return@post
                    AppLog.add(ctx, "AI TTS সমস্যা: $err")
                    onSpoken()
                }
            },
            gender = gender)
    }

    private fun scheduleListen(ctx: Context, myRun: Long, delayMs: Long) {
        handler.postDelayed({
            if (!active || myRun != runId) return@postDelayed
            startListening(ctx, myRun)
        }, delayMs)
    }

    private fun startListening(ctx: Context, myRun: Long) {
        if (!active || myRun != runId) return
        val maxTurns = Prefs.getInt(ctx, Prefs.AI_MAX_TURNS, 8).coerceIn(2, 20)
        if (userTurns >= maxTurns) {
            speakThen(ctx, myRun, "আপনার তথ্য নোট করা হয়েছে। দ্রুত যোগাযোগ করা হবে, ধন্যবাদ।", endCallAfter = true)
            return
        }
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED) {
            setPhase(Phase.SPEAKING, "মাইক অনুমতি (RECORD_AUDIO) নেই")
            AppLog.add(ctx, "ইনকামিং AI: কলারের কথা শুনতে মাইক অনুমতি (RECORD_AUDIO) দিন")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            setPhase(Phase.SPEAKING, "এই ফোনে স্পিচ রিকগনিশন নেই")
            AppLog.add(ctx, "ইনকামিং AI: এই ফোনে SpeechRecognizer পাওয়া যায়নি")
            return
        }
        destroyRecognizer()
        partialText = ""
        setPhase(Phase.LISTENING, "কলারের কথা শুনছি…")
        try {
            val sr = SpeechRecognizer.createSpeechRecognizer(ctx.applicationContext)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    if (active && myRun == runId && phase == Phase.LISTENING) {
                        setPhase(Phase.THINKING, "কথা বোঝা হচ্ছে…")
                    }
                }
                override fun onError(error: Int) {
                    if (!active || myRun != runId) return
                    destroyRecognizer()
                    val isSilence = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    if (isSilence) {
                        silentRetries++
                        if (silentRetries == 1) {
                            speakThen(ctx, myRun, "জি, আপনি কি কিছু বলতে চাচ্ছেন?", endCallAfter = false)
                        } else if (silentRetries == 2) {
                            scheduleListen(ctx, myRun, 400L)
                        } else {
                            speakThen(ctx, myRun, "কোনো সাড়া পাওয়া যায়নি, ধন্যবাদ। ভালো থাকবেন।", endCallAfter = true)
                        }
                    } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_AUDIO) {
                        scheduleListen(ctx, myRun, 900L)
                    } else {
                        AppLog.add(ctx, "SpeechRecognizer সমস্যা (কোড $error)")
                        scheduleListen(ctx, myRun, 1200L)
                    }
                }
                override fun onResults(results: Bundle?) {
                    if (!active || myRun != runId) return
                    destroyRecognizer()
                    val heard = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    partialText = ""
                    if (heard.isEmpty()) {
                        silentRetries++
                        if (silentRetries <= 2) scheduleListen(ctx, myRun, 400L)
                        else speakThen(ctx, myRun, "ধন্যবাদ, কলটি শেষ করছি।", endCallAfter = true)
                        return
                    }
                    silentRetries = 0
                    handleUserUtterance(ctx, myRun, heard)
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    if (!active || myRun != runId) return
                    val p = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (p.isNotEmpty()) {
                        partialText = p
                        notifyListeners()
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
            sr.startListening(intent)
        } catch (e: Exception) {
            AppLog.add(ctx, "শোনা শুরু করা যায়নি: ${e.message}")
            scheduleListen(ctx, myRun, 1200L)
        }
    }

    private fun handleUserUtterance(ctx: Context, myRun: Long, heard: String) {
        userTurns++
        synchronized(history) { history.add(GeminiClient.ChatMessage("user", heard)) }
        setPhase(Phase.THINKING, "Gemini উত্তর তৈরি করছে…")
        AppLog.add(ctx, "কলার: $heard")

        val offlineMsg = Prefs.getString(
            ctx, Prefs.AI_OFFLINE_MESSAGE,
            "দুঃখিত, এই মুহূর্তে ইন্টারনেট বা সার্ভার ধীর থাকায় উত্তর দিতে পারছি না। আপনার নম্বরটি রেখে দিলাম, দ্রুত কল ব্যাক করা হবে। ধন্যবাদ।"
        ).ifBlank { "দুঃখিত, এই মুহূর্তে ইন্টারনেট সমস্যা হচ্ছে। দ্রুত কল ব্যাক করা হবে।" }

        if (!isOnline(ctx)) {
            AppLog.add(ctx, "ইন্টারনেট নেই — অফলাইন ফলব্যাক বার্তা বাজছে")
            synchronized(history) { history.add(GeminiClient.ChatMessage("model", offlineMsg)) }
            speakThen(ctx, myRun, offlineMsg, endCallAfter = true)
            return
        }

        if (!GeminiKeyPoolStore.hasAnyEnabledKey(ctx)) {
            speakThen(ctx, myRun, offlineMsg, endCallAfter = true)
            return
        }

        val model = Prefs.getString(ctx, Prefs.GEMINI_TEXT_MODEL, GeminiClient.FALLBACK_TEXT_MODELS[0])
        val basePrompt = Prefs.getString(ctx, Prefs.AI_SYSTEM_PROMPT, GeminiClient.DEFAULT_INCOMING_SYSTEM_PROMPT)
            .ifBlank { GeminiClient.DEFAULT_INCOMING_SYSTEM_PROMPT }
        val knownCtx = lookupCallerContext(ctx, callerNumber)
        val systemPrompt = "$basePrompt\nকলারের নম্বর: $callerNumber$knownCtx"
        val snapshot = transcriptSnapshot()

        val timeoutSec = Prefs.getInt(ctx, Prefs.AI_TIMEOUT_SEC, 8).coerceIn(4, 20)
        var responded = false
        slowHintRunnable?.let { handler.removeCallbacks(it) }
        slowHintRunnable = Runnable {
            if (!responded && active && myRun == runId) {
                responded = true
                AppLog.add(ctx, "Gemini উত্তর ধীর (${timeoutSec}সে.) — অফলাইন ফলব্যাক বাজছে")
                synchronized(history) { history.add(GeminiClient.ChatMessage("model", offlineMsg)) }
                speakThen(ctx, myRun, offlineMsg, endCallAfter = true)
            }
        }.also { handler.postDelayed(it, timeoutSec * 1000L) }

        io.execute {
            try {
                val res = GeminiClient.generateChatReplyWithFailover(
                    ctx, model, systemPrompt, snapshot,
                    onSwitch = { msg -> handler.post { AppLog.add(ctx, msg) } }
                )
                lastKeyLabel = res.keyLabel
                lastModelUsed = res.modelUsed
                val (cleanReply, shouldEnd) = GeminiClient.cleanReplyForSpeech(res.value)
                val spoken = cleanReply.ifBlank { "জি, বুঝতে পেরেছি। আর কিছু বলার আছে?" }
                handler.post {
                    slowHintRunnable?.let { handler.removeCallbacks(it) }
                    slowHintRunnable = null
                    if (responded || !active || myRun != runId) return@post
                    responded = true
                    synchronized(history) { history.add(GeminiClient.ChatMessage("model", spoken)) }
                    AppLog.add(ctx, "Gemini [${res.keyLabel}/${res.modelUsed}]: $spoken")
                    speakThen(ctx, myRun, spoken, endCallAfter = shouldEnd)
                }
            } catch (e: Exception) {
                handler.post {
                    slowHintRunnable?.let { handler.removeCallbacks(it) }
                    slowHintRunnable = null
                    if (responded || !active || myRun != runId) return@post
                    responded = true
                    AppLog.add(ctx, "Gemini সব key/মডেল সমস্যা: ${e.message}")
                    synchronized(history) { history.add(GeminiClient.ChatMessage("model", offlineMsg)) }
                    speakThen(ctx, myRun, offlineMsg, endCallAfter = true)
                }
            }
        }
    }

    private fun finishCallGracefully() {
        val call = activeCall
        stopInternal(saveLog = true, reason = "কথোপকথন শেষ")
        handler.postDelayed({
            try { call?.disconnect() } catch (e: Exception) {}
        }, 700L)
    }

    private fun destroyRecognizer() {
        val sr = recognizer
        recognizer = null
        if (sr != null) {
            try { sr.cancel() } catch (e: Exception) {}
            try { sr.destroy() } catch (e: Exception) {}
        }
    }

    private fun raiseMediaVolume(ctx: Context) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        try {
            if (savedMusicVolume < 0) savedMusicVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val targetRoute = AudioRouter.currentTargetRoute(ctx)
            val pct = AudioRouteLogic.effectiveMediaPercent(
                targetRoute,
                AudioRouter.effectiveLoopbackVolumePct(ctx)
            )
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val targetVol = if (maxVol <= 0) 0 else ((maxVol * pct + 50) / 100).coerceIn(1, maxVol)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
        } catch (e: Exception) {}
    }

    private fun restoreMediaVolume(ctx: Context) {
        if (savedMusicVolume < 0) return
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        try { am.setStreamVolume(AudioManager.STREAM_MUSIC, savedMusicVolume, 0) } catch (e: Exception) {}
        savedMusicVolume = -1
    }

    private fun stopInternal(saveLog: Boolean, reason: String) {
        val ctx = appCtx
        val wasActive = active
        val snapshot = transcriptSnapshot()
        val number = callerNumber.ifBlank { "অজানা নম্বর" }
        val started = startedAtMs
        val turns = userTurns

        runId++
        active = false
        partialText = ""
        maxCallRunnable?.let { handler.removeCallbacks(it) }
        maxCallRunnable = null
        slowHintRunnable?.let { handler.removeCallbacks(it) }
        slowHintRunnable = null
        destroyRecognizer()
        VoicePlayer.stop()
        if (ctx != null) restoreMediaVolume(ctx)
        releaseWakeLock()
        setPhase(Phase.IDLE, "")

        if (saveLog && wasActive && ctx != null && turns > 0) {
            val durSec = if (started > 0L) ((System.currentTimeMillis() - started) / 1000L).coerceAtLeast(0L) else 0L
            val recId = "ai_${System.currentTimeMillis()}"
            val model = Prefs.getString(ctx, Prefs.GEMINI_TEXT_MODEL, GeminiClient.FALLBACK_TEXT_MODELS[0])
            val usedKeyLbl = lastKeyLabel
            val usedMdl = lastModelUsed
            io.execute {
                val structured = if (GeminiKeyPoolStore.hasAnyEnabledKey(ctx) && isOnline(ctx)) {
                    try {
                        GeminiClient.summarizeCallStructured(ctx, model, number, snapshot)
                    } catch (e: Exception) {
                        StructuredCallSummary(
                            summary = snapshot.filter { it.role == "user" }.joinToString(" / ") { it.text }.take(180),
                            callbackNeeded = true
                        )
                    }
                } else {
                    StructuredCallSummary(
                        summary = snapshot.filter { it.role == "user" }.joinToString(" / ") { it.text }.take(180),
                        callbackNeeded = true
                    )
                }
                AiCallLogStore.add(
                    ctx,
                    AiCallRecord(
                        id = recId,
                        callerNumber = number,
                        startedAtMs = started,
                        durationSec = durSec,
                        turns = turns,
                        summary = structured.summary.ifBlank { reason },
                        transcript = snapshot,
                        callerName = structured.callerName,
                        orderOrTopic = structured.orderOrTopic,
                        callbackNeeded = structured.callbackNeeded,
                        apiKeyLabel = usedKeyLbl,
                        modelUsed = usedMdl
                    )
                )
                handler.post {
                    AppLog.add(ctx, "AI কল সারাংশ সেভ হয়েছে: $number (${turns}টি কথা)")
                    if (structured.callbackNeeded) {
                        notifyCallbackNeeded(
                            ctx,
                            number,
                            structured.callerName,
                            structured.orderOrTopic,
                            structured.summary.ifBlank { reason }
                        )
                    }
                    notifyListeners()
                }
            }
        }
    }

    private fun notifyCallbackNeeded(
        ctx: Context,
        number: String,
        callerName: String,
        topic: String,
        summary: String
    ) {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java) ?: return
        val chId = "ai_callback"
        nm.createNotificationChannel(
            android.app.NotificationChannel(
                chId,
                "AI কলব্যাক সতর্কতা",
                android.app.NotificationManager.IMPORTANCE_HIGH
            )
        )
        val openPi = android.app.PendingIntent.getActivity(
            ctx, 41,
            android.content.Intent(ctx, MainActivity::class.java),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (callerName.isNotBlank()) "🔔 কলব্যাক দরকার: $callerName ($number)"
        else "🔔 কলব্যাক দরকার: $number"
        val body = buildString {
            if (topic.isNotBlank()) append("বিষয়: $topic · ")
            append(summary)
        }
        val builder = android.app.Notification.Builder(ctx, chId)
            .setSmallIcon(android.R.drawable.sym_call_missed)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(android.app.Notification.BigTextStyle().bigText(body))
            .setContentIntent(openPi)
            .setAutoCancel(true)
        if (number.any { it.isDigit() }) {
            val dialIntent = android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$number"))
            val dialPi = android.app.PendingIntent.getActivity(
                ctx, 42, dialIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.app.Notification.Action.Builder(null, "কল ব্যাক", dialPi).build())

            val smsIntent = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:$number"))
            val smsPi = android.app.PendingIntent.getActivity(
                ctx, 43, smsIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.app.Notification.Action.Builder(null, "SMS", smsPi).build())
        }
        try {
            nm.notify((System.currentTimeMillis() and 0xFFFF).toInt() + 4000, builder.build())
        } catch (e: Exception) {}
    }
}
