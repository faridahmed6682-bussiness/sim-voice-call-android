package com.farid.simvoicecall

import android.Manifest
import android.annotation.TargetApi
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.OutcomeReceiver
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import java.util.concurrent.Executors

/** UNKNOWN = টাইমার মোডে মেসেজ বেজেছে কিন্তু উত্তর ধরেছে কিনা নিশ্চিত নয়। */
enum class CallResult { ANSWERED, NO_ANSWER, BUSY, REJECTED, FAILED, CANCELLED, UNKNOWN }

data class CallOutcome(
    val result: CallResult,
    val note: String,
    val startedAtMs: Long = 0,
    val answeredAtMs: Long = 0,
    val durationSec: Long = 0,
    val disconnectCause: String = ""
)

data class CallSession(
    val phone: String,
    val displayName: String,
    val voice: VoiceSource,
    val repeat: Int,
    val boost: Boolean,
    val tag: String,
    val onResult: (CallOutcome) -> Unit
)

/**
 * একবারে একটি অটো SIM কল। নিরাপত্তা নিয়ম:
 * - শুধু session-এর নিজের outgoing কল (নম্বর মিলিয়ে bind করা) ভয়েস বাজায়/কাটে;
 *   incoming বা হাতে করা কল কখনো bulk session দখল করে না।
 * - ডিফল্ট ডায়ালার হলে STATE_ACTIVE = সত্যিকারের উত্তর।
 * - টাইমার মোডে ফলাফল UNKNOWN (ভুয়া ANSWERED নয়), ফলে ফলো-আপ schedule হয়।
 * - পরের নম্বরে যাওয়ার আগে DISCONNECTED দেখা পর্যন্ত অপেক্ষা (timeout+retry সহ)।
 */
object CallEngine {
    private val handler = Handler(Looper.getMainLooper())
    var session: CallSession? = null
        private set
    var inCallService: SimInCallService? = null
    var statusText: String = "কোনো কল চলছে না"
        private set
    var timerMode: Boolean = false
        private set

    private val calls = ArrayList<Call>()
    private val callbacks = HashMap<Call, Call.Callback>()
    private val callActiveAtMs = HashMap<Call, Long>()
    private var boundCall: Call? = null
    private var sessionId = 0L
    private var expectedDigits = ""
    private var answered = false       // সত্যিকারের STATE_ACTIVE
    private var assumed = false        // টাইমার মোডে ধরে নেওয়া
    private var voiceStarted = false
    private var finished = true
    private var sawOffhook = false
    private var startedAtMs = 0L
    private var answeredAtMs = 0L
    private var disconnectCauseText = ""
    private var pendingResult: CallResult? = null
    private var pendingNote = ""
    private var savedMusicVolume = -1
    private var phoneListener: PhoneStateListener? = null
    private var appCtx: Context? = null
    private val listeners = ArrayList<() -> Unit>()
    private var noAnswerRunnable: Runnable? = null
    private var maxRunnable: Runnable? = null
    private var timerRunnable: Runnable? = null
    private var voiceRunnable: Runnable? = null
    private var hangupTimeoutRunnable: Runnable? = null
    private var hangupRetryRunnable: Runnable? = null
    private var lastSpeakerRetryMs = 0L
    @Volatile private var lastVolumeCheckMs = 0L
    @Volatile private var manualRouteOverride: Boolean? = null

    fun addListener(l: () -> Unit) { if (!listeners.contains(l)) listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    private fun notifyListeners() { listeners.toList().forEach { try { it() } catch (e: Exception) {} } }
    private fun setStatus(s: String) { statusText = s; notifyListeners() }

    val busy: Boolean get() = session != null && !finished

    /** UI-তে দেখানোর কল: ringing incoming আগে, তারপর session কল, তারপর অন্য কল। */
    val currentCall: Call?
        get() = calls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: boundCall
            ?: calls.firstOrNull { it.state != Call.STATE_DISCONNECTED }
            ?: calls.firstOrNull()

    fun isSessionCall(call: Call?): Boolean = call != null && call === boundCall

    fun activeAtMs(call: Call?): Long = if (call == null) 0L else (callActiveAtMs[call] ?: 0L)

    fun isDefaultDialer(ctx: Context): Boolean {
        val tm = ctx.getSystemService(TelecomManager::class.java) ?: return false
        return tm.defaultDialerPackage == ctx.packageName
    }

    private fun digits(s: String?): String = (s ?: "").filter { it.isDigit() }

    private fun numberMatches(call: Call): Boolean {
        val handle = call.details?.handle?.schemeSpecificPart
        return BdPhone.sameNumber(handle, expectedDigits)
    }

    private fun isIncoming(call: Call): Boolean {
        if (call.state == Call.STATE_RINGING) return true
        if (Build.VERSION.SDK_INT >= 29) {
            return call.details?.callDirection == Call.Details.DIRECTION_INCOMING
        }
        return false
    }

    /** SIM আছে/প্রস্তুত কিনা। না থাকলে FAILED, কখনো ANSWERED নয়। */
    private fun simReady(ctx: Context): String? {
        val tm = ctx.getSystemService(TelephonyManager::class.java)
            ?: return "ফোনে টেলিফোনি সার্ভিস নেই"
        return try {
            when (tm.simState) {
                TelephonyManager.SIM_STATE_READY -> null
                TelephonyManager.SIM_STATE_ABSENT -> "SIM নেই — কল করা যাবে না"
                TelephonyManager.SIM_STATE_PIN_REQUIRED,
                TelephonyManager.SIM_STATE_PUK_REQUIRED -> "SIM PIN/PUK লক আছে"
                else -> "SIM প্রস্তুত নয় (অবস্থা ${tm.simState})"
            }
        } catch (e: Exception) { null }
    }

    fun start(ctx: Context, s: CallSession): Boolean {
        if (busy) {
            AppLog.add(ctx, "আগের কল চলছে, নতুন কল শুরু করা হয়নি")
            return false
        }
        // bulk/manual অটো কলে শুধু BD মোবাইল; জরুরি/যেকোনো নম্বর ডায়ালপ্যাডে (placeManualCall)
        val valid = BdPhone.validate(s.phone)
        if (valid !is PhoneResult.Ok) {
            s.onResult(CallOutcome(CallResult.FAILED, (valid as PhoneResult.Bad).reasonBn))
            return false
        }
        if (ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            s.onResult(CallOutcome(CallResult.FAILED, "কল করার অনুমতি (CALL_PHONE) দেওয়া হয়নি"))
            return false
        }
        simReady(ctx)?.let {
            s.onResult(CallOutcome(CallResult.FAILED, it))
            return false
        }
        appCtx = ctx.applicationContext
        session = s
        sessionId++
        expectedDigits = digits(valid.e164)
        boundCall = null
        answered = false
        assumed = false
        voiceStarted = false
        finished = false
        sawOffhook = false
        startedAtMs = System.currentTimeMillis()
        answeredAtMs = 0L
        disconnectCauseText = ""
        pendingResult = null
        pendingNote = ""
        manualRouteOverride = null
        lastVolumeCheckMs = 0L
        timerMode = !isDefaultDialer(ctx)
        VoicePlayer.initTts(ctx)

        // অডিও দৈর্ঘ্যের ক্যাপ: প্রতি বার সর্বোচ্চ ৬০ সেকেন্ড, মোট কল সর্বোচ্চ ৩ মিনিট
        val playMs = (VoicePlayer.durationMs(s.voice).coerceAtMost(60_000) *
            s.repeat.coerceIn(1, 2) + 5_000).coerceAtMost(125_000)
        val maxMs = maxOf(90_000L, 40_000L + playMs).coerceAtMost(180_000L)

        setStatus("কল যাচ্ছে: ${s.displayName} ${valid.local}" +
            if (timerMode) " (টাইমার মোড)" else "")
        AppLog.add(ctx, "কল শুরু: ${s.displayName} ${valid.e164} [${s.tag}]" +
            if (timerMode) " — টাইমার মোড (উত্তর নিশ্চিত বোঝা যাবে না, ফলাফল UNKNOWN হবে)" else "")

        registerPhoneListener(ctx)
        val mySession = sessionId
        noAnswerRunnable = Runnable {
            if (mySession == sessionId && !finished && !answered && !assumed) {
                AppLog.add(ctx, "৩৫ সেকেন্ডেও উত্তর নেই — কল কাটা হচ্ছে")
                hangupAndFinish(CallResult.NO_ANSWER, "উত্তর পাওয়া যায়নি (৩৫ সেকেন্ড)")
            }
        }.also { handler.postDelayed(it, 35_000) }
        maxRunnable = Runnable {
            if (mySession == sessionId && !finished) {
                AppLog.add(ctx, "সর্বোচ্চ সময় শেষ — কল কাটা হচ্ছে")
                hangupAndFinish(
                    when {
                        answered -> CallResult.ANSWERED
                        assumed -> CallResult.UNKNOWN
                        else -> CallResult.NO_ANSWER
                    },
                    "সর্বোচ্চ সময়সীমায় কল কাটা হয়েছে"
                )
            }
        }.also { handler.postDelayed(it, maxMs) }
        timerRunnable = Runnable {
            if (mySession == sessionId && !finished && !answered && !voiceStarted) {
                if (timerMode || boundCall == null) {
                    if (calls.any { it !== boundCall && it.state == Call.STATE_RINGING }) {
                        finish(CallResult.UNKNOWN,
                            "Incoming কল এসেছে — টাইমার মোডে ভয়েস বাজানো হয়নি, ফলো-আপ হবে")
                    } else if (!sawOffhook && boundCall == null) {
                        // কলই শুরু হয়নি (সার্ভিস নেই/SIM সমস্যা) — ভয়েস বাজানো/ANSWERED নয়
                        hangupAndFinish(CallResult.FAILED,
                            "কল শুরু হয়নি (নেটওয়ার্ক/SIM সার্ভিস পাওয়া যায়নি)")
                    } else {
                        timerMode = true
                        onAssumedAnswered(ctx)
                    }
                }
            }
        }.also { handler.postDelayed(it, 12_000) }

        val placed = placeCall(ctx, valid.e164)
        if (!placed && !finished) {
            finish(CallResult.FAILED, "কল শুরু করা যায়নি")
        }
        return placed
    }

    private fun placeCall(ctx: Context, e164: String): Boolean {
        val tm = ctx.getSystemService(TelecomManager::class.java)
        val uri = Uri.fromParts("tel", e164, null)
        try {
            val useSpeakerStart = !AudioRouter.isWiredLoopbackTarget(ctx)
            val extras = Bundle().apply {
                putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, useSpeakerStart)
                phoneAccountHandle(ctx)?.let {
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it)
                }
            }
            tm?.placeCall(uri, extras)
            return true
        } catch (e: SecurityException) {
            AppLog.add(ctx, "placeCall অনুমতি সমস্যা: ${e.message}")
        } catch (e: Exception) {
            AppLog.add(ctx, "placeCall হয়নি (${e.message}), ACTION_CALL দিয়ে চেষ্টা")
        }
        return try {
            val intent = Intent(Intent.ACTION_CALL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            true
        } catch (e: Exception) {
            AppLog.add(ctx, "ACTION_CALL হয়নি: ${e.message}")
            false
        }
    }

    /**
     * ডায়ালপ্যাড থেকে যেকোনো নম্বরে হাতে কল — 999/112 জরুরি, শর্টকোড, ল্যান্ডলাইন সব।
     * bulk validation এখানে প্রযোজ্য নয়। অটো session চললে আগে বন্ধ করতে হবে।
     */
    val EMERGENCY_NUMBERS = setOf("999", "112", "911")

    fun isEmergency(rawNumber: String): Boolean =
        rawNumber.trim().replace(" ", "").replace("-", "") in EMERGENCY_NUMBERS

    fun placeManualCall(ctx: Context, rawNumber: String): Boolean {
        val number = rawNumber.trim().replace(" ", "").replace("-", "")
        if (number.isEmpty() || !number.all { it.isDigit() || it == '+' || it == '*' || it == '#' }) {
            AppLog.add(ctx, "ডায়ালপ্যাড: নম্বর ঠিক নেই")
            return false
        }
        if (isEmergency(number)) {
            // জরুরি কল কখনো আটকাবে না: bulk/অটো কল থামিয়ে সরাসরি কল
            AppLog.add(ctx, "জরুরি কল $number — অটো কিউ থামানো হচ্ছে")
            try { AutoCallService.sendAction(ctx, AutoCallService.ACTION_STOP) } catch (e: Exception) {}
            if (busy) hangupAndFinish(CallResult.CANCELLED, "জরুরি কলের জন্য থামানো হয়েছে")
            if (ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                val tm = ctx.getSystemService(TelecomManager::class.java)
                try {
                    tm?.placeCall(Uri.fromParts("tel", number, null), Bundle())
                    return true
                } catch (e: Exception) {
                    AppLog.add(ctx, "জরুরি placeCall হয়নি (${e.message}), ACTION_CALL চেষ্টা")
                }
            }
            return try {
                ctx.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (e: Exception) {
                AppLog.add(ctx, "জরুরি কল হয়নি: ${e.message}")
                false
            }
        }
        if (busy) {
            AppLog.add(ctx, "অটো কল চলছে — ডায়ালপ্যাড কল আগে অটো বন্ধ করুন")
            return false
        }
        return try {
            val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            AppLog.add(ctx, "ডায়ালপ্যাড কল: $number")
            true
        } catch (e: Exception) {
            AppLog.add(ctx, "ডায়ালপ্যাড কল হয়নি: ${e.message}")
            false
        }
    }

    fun phoneAccountHandle(ctx: Context): PhoneAccountHandle? {
        val id = Prefs.getString(ctx, Prefs.SIM_ID, "")
        val comp = Prefs.getString(ctx, Prefs.SIM_COMPONENT, "")
        if (id.isEmpty() || comp.isEmpty()) return null
        val cn = ComponentName.unflattenFromString(comp) ?: return null
        return PhoneAccountHandle(cn, id)
    }

    fun simAccounts(ctx: Context): List<Pair<PhoneAccountHandle, String>> {
        val tm = ctx.getSystemService(TelecomManager::class.java) ?: return emptyList()
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED) return emptyList()
        return try {
            tm.callCapablePhoneAccounts.mapNotNull { handle ->
                val account = tm.getPhoneAccount(handle) ?: return@mapNotNull null
                handle to (account.label?.toString() ?: handle.id)
            }
        } catch (e: Exception) { emptyList() }
    }

    // ------------------------------------------------ InCallService থেকে

    private fun tryBindSessionCall(call: Call): Boolean {
        if (!busy || boundCall != null || isIncoming(call) || !numberMatches(call)) return false
        boundCall = call
        sawOffhook = true
        timerMode = false
        appCtx?.let { AppLog.add(it, "Session কল bind হয়েছে (নম্বর মিলেছে)") }
        if (call.state == Call.STATE_ACTIVE && !answered) {
            appCtx?.let { onAnswered(it) }
        }
        return true
    }

    fun attachCall(call: Call) {
        if (!calls.contains(call)) calls.add(call)
        val cb = object : Call.Callback() {
            override fun onStateChanged(c: Call, state: Int) {
                handler.post { onCallState(c, state) }
            }
            override fun onDetailsChanged(c: Call, details: Call.Details) {
                handler.post {
                    tryBindSessionCall(c)
                    notifyListeners()
                }
            }
        }
        callbacks[call] = cb
        try { call.registerCallback(cb) } catch (e: Exception) {}
        // Session bind: শুধু outgoing + নম্বর মিললে। Incoming কখনো bind নয়।
        if (!tryBindSessionCall(call) && isIncoming(call)) {
            appCtx?.let { ctx ->
                AppLog.add(ctx, "Incoming কল — bulk session থেকে আলাদা")
                IncomingAiAgent.onIncomingCallAdded(ctx, call)
            } ?: run {
                // প্রথম কল অ্যাপ খোলার আগেই এলে InCallService context ব্যবহার করি
                inCallService?.let { svc ->
                    appCtx = svc.applicationContext
                    IncomingAiAgent.onIncomingCallAdded(svc.applicationContext, call)
                }
            }
        }
        notifyListeners()
    }

    fun detachCall(call: Call) {
        callbacks.remove(call)?.let {
            try { call.unregisterCallback(it) } catch (e: Exception) {}
        }
        callActiveAtMs.remove(call)
        calls.remove(call)
        if (calls.isEmpty()) manualRouteOverride = null
        IncomingAiAgent.onCallDetached(call)
        if (boundCall === call) {
            // DISCONNECTED ইভেন্ট আগেই finish করেছে সাধারণত; না হলে এখানে শেষ করি
            if (!finished && busy) {
                val r = pendingResult ?: when {
                    answered -> CallResult.ANSWERED
                    assumed -> CallResult.UNKNOWN
                    else -> CallResult.NO_ANSWER
                }
                finish(r, pendingNote.ifBlank { "কল শেষ হয়েছে" })
            }
            boundCall = null
        }
        notifyListeners()
    }

    private fun onCallState(call: Call, state: Int) {
        tryBindSessionCall(call)
        if (state == Call.STATE_ACTIVE && !callActiveAtMs.containsKey(call)) {
            callActiveAtMs[call] = System.currentTimeMillis()
        }
        try { inCallService?.onCallStateUpdated(call, state) } catch (_: Exception) {}
        notifyListeners()
        IncomingAiAgent.onCallStateChanged(call, state)
        if (call !== boundCall) return  // অন্য/incoming কল session-কে ছোঁবে না
        val ctx = appCtx ?: return
        when (state) {
            Call.STATE_ACTIVE -> if (busy && !answered) onAnswered(ctx)
            Call.STATE_DISCONNECTED -> {
                VoicePlayer.stop()
                if (!finished) {
                    val dc = call.details?.disconnectCause
                    val cause = dc?.code
                    disconnectCauseText = causeLabel(cause)
                    val pr = pendingResult
                    when {
                        pr != null -> finish(pr, pendingNote)
                        answered -> finish(CallResult.ANSWERED, "কল শেষ (অপর পক্ষ/সিস্টেম কেটেছে)")
                        assumed -> finish(CallResult.UNKNOWN, "টাইমার মোডে কল কেটেছে (উত্তর নিশ্চিত নয়)")
                        cause == android.telecom.DisconnectCause.BUSY ->
                            finish(CallResult.BUSY, "ব্যস্ত (busy)")
                        cause == android.telecom.DisconnectCause.REJECTED ->
                            finish(CallResult.REJECTED, "কল কেটে দিয়েছে (rejected)")
                        cause == android.telecom.DisconnectCause.ERROR ->
                            finish(CallResult.FAILED, "কল ব্যর্থ (network/service error)")
                        else -> finish(CallResult.NO_ANSWER, "উত্তর পাওয়া যায়নি")
                    }
                }
            }
        }
    }

    // ------------------------------------------------ টাইমার ফলব্যাক (phone state)

    @Suppress("DEPRECATION")
    private fun registerPhoneListener(ctx: Context) {
        val tm = ctx.getSystemService(TelephonyManager::class.java) ?: return
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED) return
        val listener = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                handler.post {
                    when (state) {
                        TelephonyManager.CALL_STATE_OFFHOOK -> sawOffhook = true
                        TelephonyManager.CALL_STATE_IDLE -> {
                            if (finished || !busy) return@post
                            val pr = pendingResult
                            if (pr != null) {
                                finish(pr, pendingNote)
                            } else if (timerMode && sawOffhook) {
                                if (!voiceStarted) {
                                    finish(CallResult.NO_ANSWER, "ভয়েস বাজার আগেই কল কেটে গেছে")
                                } else if (!answered) {
                                    finish(CallResult.UNKNOWN,
                                        "টাইমার মোডে কল কেটেছে (উত্তর নিশ্চিত নয়)")
                                }
                            }
                        }
                    }
                }
            }
        }
        phoneListener = listener
        try { tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE) } catch (e: Exception) {}
    }

    @Suppress("DEPRECATION")
    private fun unregisterPhoneListener(ctx: Context) {
        val tm = ctx.getSystemService(TelephonyManager::class.java) ?: return
        phoneListener?.let {
            try { tm.listen(it, PhoneStateListener.LISTEN_NONE) } catch (e: Exception) {}
        }
        phoneListener = null
    }

    // ------------------------------------------------ উত্তর পেলে ভয়েস

    private fun onAnswered(ctx: Context) {
        if (finished || voiceStarted) return
        answered = true
        answeredAtMs = System.currentTimeMillis()
        noAnswerRunnable?.let { handler.removeCallbacks(it) }; noAnswerRunnable = null
        timerRunnable?.let { handler.removeCallbacks(it) }; timerRunnable = null
        startVoice(ctx, assumedAnswer = false)
    }

    private fun onAssumedAnswered(ctx: Context) {
        if (finished || voiceStarted) return
        assumed = true
        startVoice(ctx, assumedAnswer = true)
    }

    private fun startVoice(ctx: Context, assumedAnswer: Boolean) {
        voiceStarted = true
        val wiredTarget = AudioRouter.isWiredLoopbackTarget(ctx)
        val routeLabel = if (wiredTarget) "লুপব্যাক কেবল" else "স্পিকার"
        setStatus(if (assumedAnswer) "টাইমার মোডে ভয়েস বাজছে (উত্তর নিশ্চিত নয়)…"
                  else "উত্তর পাওয়া গেছে — ২ সেকেন্ড পর $routeLabel-এ সালাম শুরু হচ্ছে…")
        AppLog.add(ctx, if (assumedAnswer)
            "টাইমার মোড ($routeLabel): ১২ সেকেন্ড পর ভয়েস (ফলাফল UNKNOWN, ফলো-আপ হবে)"
            else "উত্তর পাওয়া গেছে ($routeLabel) — ২ সেকেন্ড পর সালাম শুরু")
        assertSpeaker(ctx)
        raiseMediaVolume(ctx)
        val s = session ?: return
        val mySession = sessionId
        voiceRunnable?.let { handler.removeCallbacks(it) }
        voiceRunnable = Runnable {
            voiceRunnable = null
            if (finished || mySession != sessionId) return@Runnable
            if (answered) setStatus("উত্তর পাওয়া গেছে — $routeLabel-এ সালাম ও ভয়েস বাজছে…")
            assertSpeaker(ctx)
            raiseMediaVolume(ctx)
            val effectiveBoost = AudioRouter.effectiveCallBoost(ctx, s.boost)
            VoicePlayer.play(ctx, s.voice, s.repeat.coerceIn(1, 2), effectiveBoost,
                done = {
                    if (mySession != sessionId) return@play
                    AppLog.add(ctx, "মেসেজ বাজানো শেষ, কল কাটা হচ্ছে")
                    handler.postDelayed({
                        if (mySession != sessionId) return@postDelayed
                        hangupAndFinish(
                            if (answered) CallResult.ANSWERED else CallResult.UNKNOWN,
                            if (answered) "মেসেজ বাজানো হয়েছে"
                            else "মেসেজ বাজানো হয়েছে (টাইমার মোড, উত্তর নিশ্চিত নয় — ফলো-আপ হবে)"
                        )
                    }, 800)
                },
                error = { msg ->
                    if (mySession != sessionId) return@play
                    AppLog.add(ctx, "ভয়েস সমস্যা: $msg")
                    hangupAndFinish(CallResult.FAILED, msg)
                })
            handler.postDelayed({
                if (!finished && mySession == sessionId && voiceStarted) {
                    val svc = inCallService
                    if (svc == null || !isPreferredRouteActive(ctx, svc)) {
                        assertSpeaker(ctx)
                    }
                    raiseMediaVolume(ctx)
                }
            }, 500L)
        }.also { handler.postDelayed(it, CallTiming.POST_ANSWER_GREETING_DELAY_MS) }
    }

    fun wantsSpeaker(): Boolean = (busy && voiceStarted) || IncomingAiAgent.active

    fun onAudioRoutingUpdated(svc: SimInCallService) {
        if (wantsSpeaker()) {
            if (svc.callMuted) {
                try { svc.setMuted(false) } catch (_: Exception) {}
            }
            val ctx = appCtx ?: svc.applicationContext
            val now = System.currentTimeMillis()
            if (!isPreferredRouteActive(ctx, svc) && now - lastSpeakerRetryMs > 450L) {
                lastSpeakerRetryMs = now
                ensurePreferredAudioRoute(ctx, svc)
            }
            if (now - lastVolumeCheckMs > 1000L) {
                lastVolumeCheckMs = now
                raiseMediaVolume(ctx)
            }
        }
        notifyListeners()
    }

    fun assertSpeaker(ctx: Context) {
        ensurePreferredAudioRoute(ctx, inCallService)
    }

    fun applyAutoRoute(ctx: Context) {
        ensurePreferredAudioRoute(ctx, inCallService)
    }

    private fun isPreferredRouteActive(ctx: Context, svc: SimInCallService): Boolean {
        val ov = manualRouteOverride
        val wantWired = if (ov != null) !ov else AudioRouter.isWiredLoopbackTarget(ctx)
        if (wantWired) {
            return if (svc.hasWiredEndpoint()) svc.isWiredRouteActive() else !svc.isSpeakerActive()
        }
        return svc.isSpeakerActive()
    }

    private fun ensurePreferredAudioRoute(ctx: Context, svc: SimInCallService?) {
        val ov = manualRouteOverride
        val wantWired = if (ov != null) !ov else AudioRouter.isWiredLoopbackTarget(ctx)
        if (wantWired) {
            routeToWiredOrEarpiece(ctx, svc)
        } else {
            routeToSpeaker(ctx, svc)
        }
    }

    private fun routeToSpeaker(ctx: Context, svc: SimInCallService?) {
        try { svc?.setMuted(false) } catch (_: Exception) {}
        val am = ctx.getSystemService(AudioManager::class.java)
        try { am?.isMicrophoneMute = false } catch (_: Exception) {}
        if (svc != null) {
            if (Build.VERSION.SDK_INT >= 34) {
                val switched = requestEndpointType(svc, CallEndpoint.TYPE_SPEAKER)
                if (!switched) {
                    @Suppress("DEPRECATION")
                    try { svc.setAudioRoute(CallAudioState.ROUTE_SPEAKER) } catch (_: Exception) {}
                }
            } else {
                @Suppress("DEPRECATION")
                try { svc.setAudioRoute(CallAudioState.ROUTE_SPEAKER) } catch (_: Exception) {}
            }
            return
        }
        if (Build.VERSION.SDK_INT >= 31 && am != null) {
            try {
                val speaker = am.availableCommunicationDevices
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                if (speaker != null) am.setCommunicationDevice(speaker)
            } catch (_: Exception) {}
        } else {
            @Suppress("DEPRECATION")
            try { am?.isSpeakerphoneOn = true } catch (_: Exception) {}
        }
    }

    private fun routeToWiredOrEarpiece(ctx: Context, svc: SimInCallService?) {
        try { svc?.setMuted(false) } catch (_: Exception) {}
        val am = ctx.getSystemService(AudioManager::class.java)
        try { am?.isMicrophoneMute = false } catch (_: Exception) {}
        if (svc != null) {
            if (Build.VERSION.SDK_INT >= 34) {
                if (!requestEndpointType(svc, CallEndpoint.TYPE_WIRED_HEADSET)) {
                    if (!requestEndpointType(svc, CallEndpoint.TYPE_EARPIECE)) {
                        @Suppress("DEPRECATION")
                        val fallbackRoute = if (svc.hasWiredEndpoint()) CallAudioState.ROUTE_WIRED_HEADSET
                        else CallAudioState.ROUTE_EARPIECE
                        @Suppress("DEPRECATION")
                        try { svc.setAudioRoute(fallbackRoute) } catch (_: Exception) {}
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val route = if (svc.hasWiredEndpoint()) CallAudioState.ROUTE_WIRED_HEADSET
                else CallAudioState.ROUTE_EARPIECE
                @Suppress("DEPRECATION")
                try { svc.setAudioRoute(route) } catch (_: Exception) {}
            }
            return
        }
        if (Build.VERSION.SDK_INT >= 31 && am != null) {
            try {
                val wired = am.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                }
                if (wired != null) am.setCommunicationDevice(wired)
                else am.clearCommunicationDevice()
            } catch (_: Exception) {}
        } else {
            @Suppress("DEPRECATION")
            try { am?.isSpeakerphoneOn = false } catch (_: Exception) {}
        }
    }

    @TargetApi(34)
    private fun requestEndpointType(svc: SimInCallService, endpointType: Int): Boolean {
        return try {
            val target = svc.availableEndpoints
                .firstOrNull { it.endpointType == endpointType } ?: return false
            if (svc.currentEndpoint?.endpointType == endpointType) return true
            svc.requestCallEndpointChange(
                target, Executors.newSingleThreadExecutor(),
                object : OutcomeReceiver<Void, CallEndpointException> {
                    override fun onResult(result: Void?) {}
                    override fun onError(error: CallEndpointException) {
                        appCtx?.let { AppLog.add(it, "অডিও রুট বদলানো যায়নি: ${error.message}") }
                    }
                }
            )
            true
        } catch (e: Exception) {
            appCtx?.let { AppLog.add(it, "অডিও রুট সমস্যা: ${e.message}") }
            false
        }
    }

    fun isSpeakerActuallyOn(ctx: Context): Boolean {
        val svc = inCallService
        if (svc != null) return svc.isSpeakerActive()
        val am = ctx.getSystemService(AudioManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= 31) {
            return am.communicationDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        }
        @Suppress("DEPRECATION")
        return am.isSpeakerphoneOn
    }

    fun isWiredRouteActuallyOn(ctx: Context): Boolean {
        val svc = inCallService
        if (svc != null) {
            return svc.isWiredRouteActive() ||
                (AudioRouter.isWiredLoopbackTarget(ctx) && !svc.isSpeakerActive())
        }
        val am = ctx.getSystemService(AudioManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= 31) {
            val devType = am.communicationDevice?.type
            if (devType == AudioDeviceInfo.TYPE_USB_HEADSET ||
                devType == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                devType == AudioDeviceInfo.TYPE_WIRED_HEADPHONES) {
                return true
            }
        }
        return AudioRouter.isWiredLoopbackTarget(ctx) && !isSpeakerActuallyOn(ctx)
    }

    fun setSpeaker(ctx: Context, on: Boolean) {
        manualRouteOverride = on
        val svc = inCallService
        if (on) { routeToSpeaker(ctx, svc); return }
        routeToWiredOrEarpiece(ctx, svc)
    }

    /** নির্দিষ্ট কলের (যেমন ইনকামিং AI কল) জন্য স্পিকার চালু/বন্ধ করে। */
    fun setCallSpeaker(ctx: Context, call: Call?, on: Boolean) {
        setSpeaker(ctx, on)
    }

    private var savedAccessibilityVolume = -1

    fun raiseMediaVolume(ctx: Context) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        try {
            val targetRoute = AudioRouter.currentTargetRoute(ctx)
            val pct = AudioRouteLogic.effectiveMediaPercent(
                targetRoute,
                AudioRouter.effectiveLoopbackVolumePct(ctx)
            )
            if (savedMusicVolume < 0) {
                savedMusicVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            }
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val targetVol = if (maxVol <= 0) 0 else ((maxVol * pct + 50) / 100).coerceIn(1, maxVol)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
            if (AudioRouter.useAccessibilityStreamForLoopback(ctx)) {
                if (savedAccessibilityVolume < 0) {
                    savedAccessibilityVolume = am.getStreamVolume(AudioManager.STREAM_ACCESSIBILITY)
                }
                val maxAcc = am.getStreamMaxVolume(AudioManager.STREAM_ACCESSIBILITY)
                val targetAcc = if (maxAcc <= 0) 0 else ((maxAcc * pct + 50) / 100).coerceIn(1, maxAcc)
                am.setStreamVolume(AudioManager.STREAM_ACCESSIBILITY, targetAcc, 0)
            }
        } catch (e: Exception) {}
    }

    private fun restoreMediaVolume(ctx: Context) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        if (savedMusicVolume >= 0) {
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, savedMusicVolume, 0) }
            catch (e: Exception) {}
            savedMusicVolume = -1
        }
        if (savedAccessibilityVolume >= 0) {
            try { am.setStreamVolume(AudioManager.STREAM_ACCESSIBILITY, savedAccessibilityVolume, 0) }
            catch (e: Exception) {}
            savedAccessibilityVolume = -1
        }
    }

    // ------------------------------------------------ শেষ করা (hangup যাচাই সহ)

    fun hangupByUser(ctx: Context) {
        if (!busy) {
            // session নেই: UI কল (incoming/manual) কাটা InCallActivity করে
            return
        }
        AppLog.add(ctx, "ব্যবহারকারী কল কেটেছেন")
        hangupAndFinish(CallResult.CANCELLED, "ব্যবহারকারী কেটেছেন")
    }

    /**
     * কল কেটে DISCONNECTED (বা টাইমার মোডে phone IDLE) দেখা পর্যন্ত অপেক্ষা করে,
     * তারপরই finish — যাতে queue পরের নম্বরে যাওয়ার আগে মিনিট না পোড়ে।
     * ৪ সেকেন্ডে না কাটলে আবার চেষ্টা, ৮ সেকেন্ডে timeout note সহ finish।
     */
    private fun hangupAndFinish(result: CallResult, note: String) {
        if (finished) return
        if (pendingResult != null) return
        pendingResult = result
        pendingNote = note
        voiceRunnable?.let { handler.removeCallbacks(it) }; voiceRunnable = null
        VoicePlayer.stop()
        val call = boundCall
        if (call == null || call.state == Call.STATE_DISCONNECTED) {
            if (timerMode && sawOffhook && call == null) {
                // টাইমার মোড: endCall করে IDLE-র অপেক্ষা, সর্বোচ্চ ৫ সেকেন্ড
                disconnectInternal()
                val mySession = sessionId
                hangupTimeoutRunnable = Runnable {
                    if (mySession == sessionId && !finished) {
                        finish(result, "$note (কল কাটা যাচাই timeout)")
                    }
                }.also { handler.postDelayed(it, 5_000) }
                return
            }
            finish(result, note)
            return
        }
        disconnectInternal()
        val mySession = sessionId
        hangupRetryRunnable = Runnable {
            if (mySession == sessionId && !finished &&
                boundCall?.state != Call.STATE_DISCONNECTED) {
                appCtx?.let { AppLog.add(it, "কল এখনো কাটেনি — আবার কাটার চেষ্টা") }
                disconnectInternal()
            }
        }.also { handler.postDelayed(it, 4_000) }
        hangupTimeoutRunnable = Runnable {
            if (mySession == sessionId && !finished) {
                finish(result, "$note (কল কাটা যাচাই timeout — পরের কল সাবধানে)")
            }
        }.also { handler.postDelayed(it, 8_000) }
    }

    private fun disconnectInternal() {
        val call = boundCall
        if (call != null) {
            try { call.disconnect(); return } catch (e: Exception) {}
        }
        val ctx = appCtx ?: return
        if (Build.VERSION.SDK_INT >= 28 &&
            ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED) {
            try {
                @Suppress("DEPRECATION")
                ctx.getSystemService(TelecomManager::class.java)?.endCall()
            } catch (e: Exception) {}
        }
    }

    private fun causeLabel(code: Int?): String = when (code) {
        android.telecom.DisconnectCause.LOCAL -> "LOCAL"
        android.telecom.DisconnectCause.REMOTE -> "REMOTE"
        android.telecom.DisconnectCause.BUSY -> "BUSY"
        android.telecom.DisconnectCause.REJECTED -> "REJECTED"
        android.telecom.DisconnectCause.MISSED -> "MISSED"
        android.telecom.DisconnectCause.ERROR -> "ERROR"
        android.telecom.DisconnectCause.CANCELED -> "CANCELED"
        android.telecom.DisconnectCause.ANSWERED_ELSEWHERE -> "ANSWERED_ELSEWHERE"
        null -> ""
        else -> "CODE_$code"
    }

    private fun finish(result: CallResult, note: String) {
        if (finished) return
        finished = true
        val s = session
        session = null
        pendingResult = null
        manualRouteOverride = null
        listOf(noAnswerRunnable, maxRunnable, timerRunnable, voiceRunnable,
            hangupTimeoutRunnable, hangupRetryRunnable)
            .forEach { it?.let { r -> handler.removeCallbacks(r) } }
        noAnswerRunnable = null
        maxRunnable = null
        timerRunnable = null
        voiceRunnable = null
        hangupTimeoutRunnable = null
        hangupRetryRunnable = null
        VoicePlayer.stop()
        appCtx?.let {
            restoreMediaVolume(it)
            unregisterPhoneListener(it)
            AppLog.add(it, "কল শেষ: ${s?.displayName ?: ""} ${s?.phone ?: ""} → $result ($note)")
        }
        setStatus("কোনো কল চলছে না")
        s?.onResult?.invoke(CallOutcome(
            result = result, note = note,
            startedAtMs = startedAtMs, answeredAtMs = answeredAtMs,
            durationSec = if (answeredAtMs > 0)
                ((System.currentTimeMillis() - answeredAtMs) / 1000).coerceAtLeast(0) else 0,
            disconnectCause = disconnectCauseText
        ))
        notifyListeners()
    }
}
