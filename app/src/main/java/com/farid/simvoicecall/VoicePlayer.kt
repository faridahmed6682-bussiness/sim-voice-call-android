package com.farid.simvoicecall

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

sealed class VoiceSource {
    data class Tts(val text: String) : VoiceSource()
    data class Rec(val file: File, val label: String) : VoiceSource()
    data class Hybrid(val greetingTts: String, val file: File, val label: String) : VoiceSource()
}

/**
 * ভয়েস বাজানো: বাংলা TTS অথবা রেকর্ড করা অডিও।
 * Android সেলুলার কলের ভিতরে সরাসরি অডিও ঢোকাতে দেয় না — লাউডস্পিকার থেকে
 * বাজিয়ে মাইক দিয়ে শোনানোই (acoustic speaker→mic) একমাত্র পথ।
 * তাই USAGE_MEDIA + স্পিকার রুট + মিডিয়া ভলিউম বাড়ানো।
 */
object VoicePlayer {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var banglaOk = false
    private var player: MediaPlayer? = null
    private var enhancer: LoudnessEnhancer? = null
    private var ttsEnhancer: LoudnessEnhancer? = null
    private var mediaEq: Equalizer? = null
    private var ttsEq: Equalizer? = null
    private var mediaDynamics: DynamicsProcessing? = null
    private var ttsDynamics: DynamicsProcessing? = null
    private val handler = Handler(Looper.getMainLooper())

    private var remainingRepeats = 0
    private var onDone: (() -> Unit)? = null
    private var onError: ((String) -> Unit)? = null
    private var currentSource: VoiceSource? = null
    private var pendingHybridFile: File? = null
    private var boostOn = false
    private var activeGender: VoiceGender = VoiceGender.FEMALE
    @Volatile var playing = false
        private set
    /** কল চলাকালীন ভয়েস বাজছে কিনা — preview তখন বন্ধ থাকবে। */
    @Volatile var callPlaying = false
        private set
    private var watchdog: Runnable? = null

    private var lastCtx: Context? = null

    fun initTts(ctx: Context, ready: (Boolean) -> Unit = {}) {
        lastCtx = ctx.applicationContext
        if (tts != null) { ready(banglaOk); return }
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                banglaOk = setBangla()
            }
            handler.post { ready(banglaOk) }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                handler.post {
                    when {
                        utteranceId?.startsWith("synth_") == true -> {
                            val cb = synthCallback; synthCallback = null
                            cb?.invoke(true, "AI ভয়েস সেভ হয়েছে")
                        }
                        utteranceId?.startsWith("simvc_hybrid_") == true -> {
                            val f = pendingHybridFile
                            pendingHybridFile = null
                            if (callPlaying) lastCtx?.let { AppLog.add(it, "হাইব্রিড সালাম শেষ → রেকর্ডিং শুরু হচ্ছে") }
                            if (playing && f != null && f.exists()) {
                                handler.postDelayed({ if (playing) playFileOnce(f) }, 50)
                            } else if (playing) {
                                nextRepeat()
                            }
                        }
                        utteranceId?.startsWith("simvc_part_") == true ||
                            utteranceId?.startsWith("simvc_pause_") == true -> {
                            // পরের বাক্য বা বিরতি কিউতে আছে — অপেক্ষা করি
                        }
                        else -> {
                            if (callPlaying) lastCtx?.let { AppLog.add(it, "TTS পুরো মেসেজ শেষ") }
                            nextRepeat()
                        }
                    }
                }
            }
            @Deprecated("deprecated")
            override fun onError(utteranceId: String?) {
                handler.post {
                    if (utteranceId?.startsWith("synth_") == true) {
                        val cb = synthCallback; synthCallback = null
                        cb?.invoke(false, "AI ভয়েস বানাতে সমস্যা হয়েছে")
                    } else if (utteranceId?.startsWith("simvc_hybrid_") == true) {
                        val f = pendingHybridFile
                        pendingHybridFile = null
                        if (playing && f != null && f.exists()) playFileOnce(f)
                        else fail("হাইব্রিড ভয়েস বাজাতে সমস্যা হয়েছে")
                    } else {
                        if (callPlaying) lastCtx?.let { AppLog.add(it, "TTS এরর ($utteranceId)") }
                        fail("TTS বাজাতে সমস্যা হয়েছে")
                    }
                }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                handler.post {
                    if (utteranceId?.startsWith("synth_") == true) {
                        val cb = synthCallback; synthCallback = null
                        cb?.invoke(false, "AI ভয়েস বানাতে সমস্যা হয়েছে (কোড $errorCode)")
                    } else if (utteranceId?.startsWith("simvc_hybrid_") == true) {
                        val f = pendingHybridFile
                        pendingHybridFile = null
                        if (playing && f != null && f.exists()) playFileOnce(f)
                        else fail("হাইব্রিড ভয়েস বাজাতে সমস্যা হয়েছে (কোড $errorCode)")
                    } else {
                        if (callPlaying) lastCtx?.let { AppLog.add(it, "TTS এরর ($utteranceId, কোড $errorCode)") }
                        fail("TTS বাজাতে সমস্যা হয়েছে (কোড $errorCode)")
                    }
                }
            }
        })
    }

    private fun setBangla(): Boolean {
        val t = tts ?: return false
        for (loc in listOf(Locale("bn", "BD"), Locale("bn"), Locale("bn", "IN"))) {
            val r = t.setLanguage(loc)
            if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) {
                return true
            }
        }
        return false
    }

    fun isBanglaReady(): Boolean = ttsReady && banglaOk
    fun isReady(): Boolean = ttsReady

    // ------------------------------------------------ TTS স্টুডিও

    data class VoiceInfo(val name: String, val lang: String, val gender: String,
                         val quality: Int, val network: Boolean)

    /** ফোনের TTS ইঞ্জিনে থাকা ভয়েসের তালিকা (ইঞ্জিনভেদে বদলায়)। */
    fun listVoices(): List<VoiceInfo> {
        val t = tts ?: return emptyList()
        return try {
            (t.voices ?: emptySet()).map { v ->
                val features = v.features ?: emptySet()
                val gender = when (VoiceGenderLogic.detectDeviceVoiceGender(v.name, features)) {
                    VoiceGender.FEMALE -> "মেয়ে কণ্ঠ"
                    VoiceGender.MALE -> "ছেলে কণ্ঠ"
                    null -> "ডিফল্ট"
                }
                VoiceInfo(
                    name = v.name,
                    lang = v.locale?.toLanguageTag() ?: "?",
                    gender = gender,
                    quality = v.quality,
                    network = v.isNetworkConnectionRequired
                )
            }.sortedWith(compareBy({ !it.lang.startsWith("bn") }, { it.lang }, { it.name }))
        } catch (e: Exception) { emptyList() }
    }

    /** বাছা ভয়েস + মেয়ে/ছেলে কণ্ঠ + গতি + পিচ প্রয়োগ করে। voiceName খালি হলে বাংলা ডিফল্ট। */
    fun applyVoiceSettings(
        ctx: Context,
        targetGender: VoiceGender = VoiceGenderLogic.fromPref(
            Prefs.getString(ctx, Prefs.OUTGOING_VOICE_GENDER, "FEMALE")
        )
    ) {
        val t = tts ?: return
        val voiceName = Prefs.getString(ctx, Prefs.TTS_VOICE, "")
        val allVoices = try { t.voices ?: emptySet() } catch (_: Exception) { emptySet() }
        var pickedVoice: android.speech.tts.Voice? = null
        if (voiceName.isNotEmpty()) {
            try {
                pickedVoice = allVoices.firstOrNull { it.name == voiceName }
            } catch (_: Exception) {}
        }
        if (pickedVoice == null) {
            val bnVoices = allVoices.filter { it.locale?.language?.startsWith("bn") == true }
            pickedVoice = bnVoices
                .filter { VoiceGenderLogic.detectDeviceVoiceGender(it.name, it.features ?: emptySet()) == targetGender }
                .minByOrNull { if (it.isNetworkConnectionRequired) 1 else 0 }
        }
        if (pickedVoice != null) {
            try { t.voice = pickedVoice } catch (_: Exception) { setBangla() }
        } else {
            setBangla()
        }
        val activeVoice = pickedVoice ?: try { t.voice } catch (_: Exception) { null }
        val detectedGender = activeVoice?.let {
            VoiceGenderLogic.detectDeviceVoiceGender(it.name, it.features ?: emptySet())
        }
        val basePitch = Prefs.getInt(ctx, Prefs.TTS_PITCH, 100) / 100f
        t.setSpeechRate(Prefs.getInt(ctx, Prefs.TTS_SPEED, 105) / 100f)
        t.setPitch(VoiceGenderLogic.effectivePitch(basePitch, targetGender, detectedGender))
    }

    private var synthCallback: ((Boolean, String) -> Unit)? = null

    /** লেখা থেকে AI ভয়েস ফাইল (WAV) বানিয়ে সেভ করে। */
    fun synthesizeToFile(
        ctx: Context,
        text: String,
        outFile: File,
        gender: VoiceGender? = null,
        done: (Boolean, String) -> Unit
    ) {
        if (callPlaying || CallEngine.busy) {
            done(false, "কল চলছে — কল শেষ হলে AI ভয়েস বানান")
            return
        }
        if (text.length > 600) {
            done(false, "লেখা বেশি লম্বা (সর্বোচ্চ ৬০০ অক্ষর) — ছোট করে লিখুন")
            return
        }
        val resolvedGender = gender ?: VoiceGenderLogic.fromPref(
            Prefs.getString(ctx, Prefs.OUTGOING_VOICE_GENDER, "FEMALE")
        )
        val run = {
            val t = tts
            if (t == null || !ttsReady) {
                done(false, "TTS তৈরি নয় — একটু পরে আবার চেষ্টা করুন")
            } else {
                applyVoiceSettings(ctx, resolvedGender)
                synthCallback = done
                val spoken = if (Prefs.getBool(ctx, Prefs.TTS_NATURAL_NORMALIZE, true)) {
                    BanglaTtsNormalizer.normalize(text)
                } else text
                val params = Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
                }
                val r = t.synthesizeToFile(spoken, params, outFile, "synth_${System.nanoTime()}")
                if (r == TextToSpeech.ERROR) {
                    synthCallback = null
                    done(false, "AI ভয়েস বানানো শুরু করা যায়নি")
                }
            }
        }
        if (tts == null) initTts(ctx) { handler.post { run() } } else run()
    }

    fun durationMs(source: VoiceSource): Long = when (source) {
        is VoiceSource.Tts -> (source.text.length * 90L).coerceIn(4_000, 60_000)
        is VoiceSource.Rec -> try {
            val r = MediaMetadataRetriever()
            r.setDataSource(source.file.absolutePath)
            val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 15_000L
            r.release()
            d.coerceAtMost(60_000L)
        } catch (e: Exception) { 15_000L }
        is VoiceSource.Hybrid -> {
            val greetMs = (source.greetingTts.length * 90L).coerceIn(1_500, 12_000)
            (greetMs + durationMs(VoiceSource.Rec(source.file, source.label))).coerceAtMost(60_000L)
        }
    }

    /** Preview: কল চললে বাজবে না, কল ভয়েসকে মারবে না। */
    fun playPreview(
        ctx: Context,
        source: VoiceSource,
        boost: Boolean,
        done: () -> Unit,
        error: (String) -> Unit,
        gender: VoiceGender? = null
    ) {
        if (callPlaying || CallEngine.busy) {
            error("কল চলছে — preview এখন বাজানো যাবে না")
            return
        }
        playInternal(ctx, source, 1, boost, done, error, isCall = false, gender = gender)
    }

    /** repeat বার বাজায় (১ বা ২), শেষে onDone। এটি কল ভয়েস। */
    fun play(
        ctx: Context,
        source: VoiceSource,
        repeat: Int,
        boost: Boolean,
        done: () -> Unit,
        error: (String) -> Unit,
        gender: VoiceGender? = null
    ) {
        playInternal(ctx, source, repeat, boost, done, error, isCall = true, gender = gender)
    }

    private fun playInternal(
        ctx: Context,
        source: VoiceSource,
        repeat: Int,
        boost: Boolean,
        done: () -> Unit,
        error: (String) -> Unit,
        isCall: Boolean,
        gender: VoiceGender?
    ) {
        lastCtx = ctx.applicationContext
        stopInternal()
        callPlaying = isCall
        activeGender = gender ?: VoiceGenderLogic.fromPref(
            Prefs.getString(ctx, Prefs.OUTGOING_VOICE_GENDER, "FEMALE")
        )
        // Watchdog: একবার বাজানো সর্বোচ্চ ৬৫ সেকেন্ড (লম্বা অডিওতে মিনিট বাঁচাতে)
        watchdog = Runnable {
            if (playing) {
                val d = onDone
                stopInternal()
                d?.invoke()
            }
        }.also { handler.postDelayed(it, 65_000L * repeat.coerceIn(1, 2)) }
        currentSource = source
        remainingRepeats = repeat.coerceIn(1, 3)
        boostOn = boost
        onDone = done
        onError = error
        playing = true
        when (source) {
            is VoiceSource.Tts -> {
                if (tts == null) {
                    initTts(ctx) { ok ->
                        if (ok) speakOnce(source.text, isHybridGreeting = false)
                        else fail("ফোনে বাংলা TTS ভয়েস পাওয়া যায়নি। সেটিংস → ভাষা → টেক্সট-টু-স্পিচে বাংলা নামান, অথবা রেকর্ড করা ভয়েস ব্যবহার করুন।")
                    }
                } else if (!ttsReady || !banglaOk) {
                    // init শেষ হওয়ার আগেই কল ধরতে পারে — একটু অপেক্ষা করে আবার দেখি
                    handler.postDelayed({
                        if (isBanglaReady()) speakOnce(source.text, isHybridGreeting = false)
                        else fail("বাংলা TTS তৈরি নয়। অ্যাপ খুলে 'ভয়েস টেস্ট' বাটনে আগে শুনে নিন।")
                    }, 1500)
                } else speakOnce(source.text, isHybridGreeting = false)
            }
            is VoiceSource.Rec -> playFileOnce(source.file)
            is VoiceSource.Hybrid -> startHybridOnce(ctx, source)
        }
    }

    private fun startHybridOnce(ctx: Context, source: VoiceSource.Hybrid) {
        if (source.greetingTts.isBlank()) {
            playFileOnce(source.file)
            return
        }
        if (tts == null) {
            initTts(ctx) { ok ->
                if (!playing) return@initTts
                if (ok) {
                    pendingHybridFile = source.file
                    speakOnce(source.greetingTts, isHybridGreeting = true)
                } else {
                    playFileOnce(source.file)
                }
            }
        } else if (isBanglaReady()) {
            pendingHybridFile = source.file
            speakOnce(source.greetingTts, isHybridGreeting = true)
        } else {
            playFileOnce(source.file)
        }
    }

    private fun speakOnce(rawText: String, isHybridGreeting: Boolean) {
        val t = tts ?: return fail("TTS চালু হয়নি")
        val ctx = lastCtx
        ctx?.let { applyVoiceSettings(it, activeGender) } ?: setBangla()
        t.setAudioAttributes(buildPlaybackAttributes(ctx))
        if (callPlaying && ctx != null) {
            val ch = if (AudioRouter.useAccessibilityStreamForLoopback(ctx)) "ACCESSIBILITY" else "MEDIA"
            AppLog.add(ctx, if (isHybridGreeting) "ভয়েস প্লে: হাইব্রিড সালাম ($ch)" else "ভয়েস প্লে: TTS শুরু ($ch)")
        }
        val useNormalize = ctx?.let { Prefs.getBool(it, Prefs.TTS_NATURAL_NORMALIZE, true) } ?: true
        val normalized = if (useNormalize) BanglaTtsNormalizer.normalize(rawText) else rawText
        val isLoopbackCall = callPlaying && ctx != null && AudioRouter.isWiredLoopbackTarget(ctx)
        val usePause = !isHybridGreeting && !isLoopbackCall &&
            (ctx?.let { Prefs.getBool(it, Prefs.TTS_SENTENCE_PAUSE, true) } ?: true)
        val pauseMs = (ctx?.let { Prefs.getInt(it, Prefs.TTS_PAUSE_MS, 250) } ?: 250)
            .toLong().coerceIn(150L, 1200L)
        val useClarityEq = ctx != null &&
            (AudioRouter.isWiredLoopbackTarget(ctx) || callPlaying) &&
            Prefs.getBool(ctx, Prefs.LOOPBACK_CLARITY_EQ, true)
        val useLimiter = ctx != null &&
            AudioRouter.isWiredLoopbackTarget(ctx) &&
            AudioRouter.isLoopbackLimiterEnabled(ctx)
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f) }
        try { ttsEnhancer?.release() } catch (_: Exception) {}
        ttsEnhancer = null
        try { ttsEq?.release() } catch (_: Exception) {}
        ttsEq = null
        try { ttsDynamics?.release() } catch (_: Exception) {}
        ttsDynamics = null
        val gainMb = if (boostOn && ctx != null) {
            AudioRouteLogic.effectiveBoostGainMb(
                route = AudioRouter.currentTargetRoute(ctx),
                speakerGainMb = if (callPlaying) 1100 else 800,
                loopbackBoostDb = AudioRouter.effectiveLoopbackBoostDb(ctx)
            )
        } else 0
        val needSession = (gainMb > 0 || useClarityEq || useLimiter) && ctx != null
        if (needSession && ctx != null) {
            try {
                val am = ctx.getSystemService(AudioManager::class.java)
                val sid = am?.generateAudioSessionId() ?: AudioManager.ERROR
                if (sid != AudioManager.ERROR) {
                    params.putInt(TextToSpeech.Engine.KEY_PARAM_SESSION_ID, sid)
                    if (gainMb > 0) {
                        ttsEnhancer = LoudnessEnhancer(sid).apply {
                            setTargetGain(gainMb)
                            enabled = true
                        }
                    }
                    if (useClarityEq) {
                        applyClarityEqualizer(sid) { ttsEq = it }
                    }
                    if (useLimiter) {
                        applyAntiClipLimiter(sid) { ttsDynamics = it }
                    }
                }
            } catch (_: Exception) {}
        }

        if (usePause) {
            val parts = BanglaTtsNormalizer.splitSentences(normalized)
            if (parts.size > 1) {
                val baseId = System.nanoTime()
                var startedAny = false
                for (i in parts.indices) {
                    val isLast = i == parts.lastIndex
                    val qMode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                    val uid = if (isLast) "simvc_final_${baseId}_$i" else "simvc_part_${baseId}_$i"
                    val r = t.speak(parts[i], qMode, params, uid)
                    if (r == TextToSpeech.ERROR) {
                        if (!startedAny) { fail("TTS বাজানো শুরু করা যায়নি"); return }
                        break
                    }
                    startedAny = true
                    if (!isLast) {
                        t.playSilentUtterance(pauseMs, TextToSpeech.QUEUE_ADD, "simvc_pause_${baseId}_$i")
                    }
                }
                return
            }
        }
        val uid = if (isHybridGreeting) "simvc_hybrid_${System.nanoTime()}"
                  else "simvc_final_${System.nanoTime()}"
        val r = t.speak(normalized, TextToSpeech.QUEUE_FLUSH, params, uid)
        if (r == TextToSpeech.ERROR) {
            if (isHybridGreeting) {
                val f = pendingHybridFile; pendingHybridFile = null
                if (f != null && f.exists()) playFileOnce(f)
                else fail("TTS বাজানো শুরু করা যায়নি")
            } else {
                fail("TTS বাজানো শুরু করা যায়নি")
            }
        }
    }

    private fun playFileOnce(file: File) {
        try {
            val mp = MediaPlayer()
            player = mp
            mp.setAudioAttributes(buildPlaybackAttributes(lastCtx))
            if (callPlaying) {
                lastCtx?.let {
                    val ch = if (AudioRouter.useAccessibilityStreamForLoopback(it)) "ACCESSIBILITY" else "MEDIA"
                    AppLog.add(it, "ভয়েস প্লে: রেকর্ডিং/অডিও ফাইল ($ch)")
                }
            }
            mp.setDataSource(file.absolutePath)
            mp.setVolume(1.0f, 1.0f)
            mp.setOnPreparedListener { p ->
                if (boostOn) {
                    try {
                        val ctxNow = lastCtx
                        val route = ctxNow?.let { AudioRouter.currentTargetRoute(it) }
                            ?: TargetCallRoute.SPEAKER
                        val loopbackDb = ctxNow?.let { AudioRouter.effectiveLoopbackBoostDb(it) } ?: 11
                        val spkGain = if (callPlaying) 1100 else 700
                        val gainMb = AudioRouteLogic.effectiveBoostGainMb(route, spkGain, loopbackDb)
                        if (gainMb > 0) {
                            try { enhancer?.release() } catch (_: Exception) {}
                            enhancer = null
                            enhancer = LoudnessEnhancer(p.audioSessionId).apply {
                                setTargetGain(gainMb)
                                enabled = true
                            }
                        }
                    } catch (e: Exception) { /* বুস্ট না হলেও চলবে */ }
                }
                val useClarityEq = lastCtx?.let {
                    (AudioRouter.isWiredLoopbackTarget(it) || callPlaying) &&
                        Prefs.getBool(it, Prefs.LOOPBACK_CLARITY_EQ, true)
                } == true
                if (useClarityEq) {
                    try { mediaEq?.release() } catch (_: Exception) {}
                    mediaEq = null
                    applyClarityEqualizer(p.audioSessionId) { mediaEq = it }
                }
                val useLimiter = lastCtx?.let {
                    AudioRouter.isWiredLoopbackTarget(it) &&
                        AudioRouter.isLoopbackLimiterEnabled(it)
                } == true
                if (useLimiter) {
                    try { mediaDynamics?.release() } catch (_: Exception) {}
                    mediaDynamics = null
                    applyAntiClipLimiter(p.audioSessionId) { mediaDynamics = it }
                }
                if (callPlaying) {
                    val durSec = (p.duration.coerceAtLeast(0)) / 1000
                    lastCtx?.let { AppLog.add(it, "রেকর্ডিং প্লে শুরু (${durSec} সেকেন্ড)") }
                }
                p.start()
            }
            mp.setOnCompletionListener {
                if (callPlaying) lastCtx?.let { AppLog.add(it, "রেকর্ডিং প্লে শেষ") }
                handler.post { nextRepeat() }
            }
            mp.setOnErrorListener { _, what, extra ->
                handler.post { fail("রেকর্ডিং বাজাতে সমস্যা (কোড $what/$extra)") }
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            fail("রেকর্ডিং ফাইল খোলা যায়নি: ${e.message}")
        }
    }

    private fun nextRepeat() {
        if (!playing) return
        remainingRepeats--
        if (remainingRepeats <= 0) {
            val d = onDone
            stopInternal()
            d?.invoke()
            return
        }
        when (val s = currentSource) {
            is VoiceSource.Tts -> handler.postDelayed({ if (playing) speakOnce(s.text, isHybridGreeting = false) }, 700)
            is VoiceSource.Rec -> {
                releasePlayer()
                handler.postDelayed({ if (playing) playFileOnce(s.file) }, 700)
            }
            is VoiceSource.Hybrid -> {
                releasePlayer()
                handler.postDelayed({ if (playing && lastCtx != null) startHybridOnce(lastCtx!!, s) }, 700)
            }
            null -> {}
        }
    }

    private fun fail(msg: String) {
        val e = onError
        stopInternal()
        e?.invoke(msg)
    }

    private fun buildPlaybackAttributes(ctx: Context?): AudioAttributes {
        val usage = if (ctx != null && AudioRouter.useAccessibilityStreamForLoopback(ctx)) {
            AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY
        } else {
            AudioAttributes.USAGE_MEDIA
        }
        return AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    private fun applyClarityEqualizer(sessionId: Int, assign: (Equalizer?) -> Unit) {
        try {
            val eq = Equalizer(0, sessionId)
            val range = eq.bandLevelRange
            val minMb = range?.getOrNull(0)?.toInt() ?: -1500
            val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
            val bands = eq.numberOfBands.toInt()
            for (b in 0 until bands) {
                val band = b.toShort()
                val centerHz = eq.getCenterFreq(band) / 1000
                val targetMb = AudioRouteLogic.clarityBandGainMb(centerHz).coerceIn(minMb, maxMb)
                eq.setBandLevel(band, targetMb.toShort())
            }
            eq.enabled = true
            assign(eq)
        } catch (_: Exception) {
            assign(null)
        }
    }

    private fun applyAntiClipLimiter(sessionId: Int, assign: (DynamicsProcessing?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            assign(null)
            return
        }
        try {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                false, 0,
                false, 0,
                false, 0,
                true
            ).build()
            val dp = DynamicsProcessing(0, sessionId, cfg)
            val limiter = DynamicsProcessing.Limiter(
                true,   // inUse
                true,   // enabled
                0,      // linkGroup
                2.0f,   // attackTime ms
                60.0f,  // releaseTime ms
                8.0f,   // ratio
                -1.0f,  // threshold dB
                0.0f    // postGain dB
            )
            dp.setLimiterAllChannelsTo(limiter)
            dp.enabled = true
            assign(dp)
        } catch (_: Exception) {
            assign(null)
        }
    }

    private fun releasePlayer() {
        try { ttsDynamics?.release() } catch (_: Exception) {}
        ttsDynamics = null
        try { mediaDynamics?.release() } catch (_: Exception) {}
        mediaDynamics = null
        try { ttsEq?.release() } catch (_: Exception) {}
        ttsEq = null
        try { mediaEq?.release() } catch (_: Exception) {}
        mediaEq = null
        try { ttsEnhancer?.release() } catch (_: Exception) {}
        ttsEnhancer = null
        try { enhancer?.release() } catch (_: Exception) {}
        enhancer = null
        try { player?.release() } catch (_: Exception) {}
        player = null
    }

    private fun stopInternal() {
        watchdog?.let { handler.removeCallbacks(it) }
        watchdog = null
        callPlaying = false
        playing = false
        remainingRepeats = 0
        pendingHybridFile = null
        onDone = null
        onError = null
        currentSource = null
        try { tts?.stop() } catch (e: Exception) {}
        releasePlayer()
    }

    fun stop() = stopInternal()
}
