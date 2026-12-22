package com.farid.simvoicecall

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.VideoProfile
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView

import android.widget.Toast

/** চলমান/ইনকামিং কলের প্রফেশনাল স্ক্রিন: নম্বর, স্ট্যাটাস ব্যাজ, Gemini AI কথোপকথন প্যানেল, ধরুন/কাটুন/স্পিকার ও DTMF কীপ্যাড। */
class InCallActivity : Activity() {
    private lateinit var numberText: TextView
    private lateinit var stateText: TextView
    private lateinit var avatarText: TextView
    private lateinit var pad: GridLayout
    private lateinit var aiPanel: LinearLayout
    private lateinit var aiPhaseText: TextView
    private lateinit var aiTranscriptText: TextView
    private lateinit var aiAnswerBtn: Button
    private lateinit var aiToggleBtn: Button
    private lateinit var answerBtn: Button
    private lateinit var speakerBtn: Button
    private val handler = Handler(Looper.getMainLooper())
    private var speakerOn = true
    private val listener: () -> Unit = { handler.post { refresh() } }
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val silentAutoCall = Prefs.getBool(this, Prefs.SCREEN_OFF_AUTO_CALL, false) &&
            CallEngine.isSessionCall(CallEngine.currentCall)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(!silentAutoCall)
        } else {
            @Suppress("DEPRECATION")
            val flags = if (silentAutoCall) {
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
            } else {
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            }
            window.addFlags(flags)
        }
        window.statusBarColor = UiKit.BRAND_DARK
        window.navigationBarColor = Color.parseColor("#0B301B")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            fitsSystemWindows = true
            setPadding(UiKit.dp(this@InCallActivity, 24), UiKit.dp(this@InCallActivity, 32),
                UiKit.dp(this@InCallActivity, 24), UiKit.dp(this@InCallActivity, 24))
            background = UiKit.gradient(
                UiKit.BRAND_DARK,
                UiKit.BRAND,
                orientation = GradientDrawable.Orientation.TOP_BOTTOM
            )
        }

        // Caller avatar badge
        avatarText = TextView(this).apply {
            text = "☎"
            textSize = 36f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2AFFFFFF"))
                setStroke(UiKit.dp(this@InCallActivity, 2), Color.parseColor("#44BBF7D0"))
            }
            layoutParams = LinearLayout.LayoutParams(
                UiKit.dp(this@InCallActivity, 84),
                UiKit.dp(this@InCallActivity, 84)
            ).apply {
                setMargins(0, UiKit.dp(this@InCallActivity, 8), 0, UiKit.dp(this@InCallActivity, 16))
            }
        }
        root.addView(avatarText)

        numberText = TextView(this).apply {
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(numberText)

        stateText = TextView(this).apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#DCFCE7"))
            gravity = Gravity.CENTER
            background = UiKit.rounded(
                Color.parseColor("#24FFFFFF"),
                UiKit.dp(this@InCallActivity, 20).toFloat(),
                Color.parseColor("#38BBF7D0"),
                UiKit.dp(this@InCallActivity, 1)
            )
            setPadding(
                UiKit.dp(this@InCallActivity, 16),
                UiKit.dp(this@InCallActivity, 6),
                UiKit.dp(this@InCallActivity, 16),
                UiKit.dp(this@InCallActivity, 6)
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, UiKit.dp(this@InCallActivity, 10), 0, UiKit.dp(this@InCallActivity, 20))
            }
        }
        root.addView(stateText)

        // Live Gemini AI conversation card (shown while AI is active or counting down)
        aiPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = UiKit.rounded(
                Color.parseColor("#28062916"),
                UiKit.dp(this@InCallActivity, 20).toFloat(),
                Color.parseColor("#55BBF7D0"),
                UiKit.dp(this@InCallActivity, 1)
            )
            setPadding(
                UiKit.dp(this@InCallActivity, 16),
                UiKit.dp(this@InCallActivity, 14),
                UiKit.dp(this@InCallActivity, 16),
                UiKit.dp(this@InCallActivity, 14)
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, UiKit.dp(this@InCallActivity, 4), 0, UiKit.dp(this@InCallActivity, 16))
            }
        }
        aiPhaseText = TextView(this).apply {
            text = "🤖 Gemini প্রস্তুত"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#BBF7D0"))
            setPadding(0, 0, 0, UiKit.dp(this@InCallActivity, 8))
        }
        aiTranscriptText = TextView(this).apply {
            text = ""
            textSize = 14f
            setTextColor(Color.WHITE)
            setLineSpacing(UiKit.dp(this@InCallActivity, 4).toFloat(), 1f)
        }
        aiPanel.addView(aiPhaseText)
        aiPanel.addView(aiTranscriptText)
        root.addView(aiPanel)

        // DTMF keypad
        pad = GridLayout(this).apply {
            columnCount = 3
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, UiKit.dp(this@InCallActivity, 8), 0, UiKit.dp(this@InCallActivity, 20))
            }
        }
        for (key in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")) {
            val b = Button(this).apply {
                text = key
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                stateListAnimator = null
                background = UiKit.rippleButton(
                    Color.parseColor("#22FFFFFF"),
                    Color.parseColor("#44FFFFFF"),
                    UiKit.dp(this@InCallActivity, 28).toFloat(),
                    Color.parseColor("#30FFFFFF"),
                    UiKit.dp(this@InCallActivity, 1)
                )
                setOnClickListener {
                    val call = CallEngine.currentCall
                    if (call != null && call.state == Call.STATE_ACTIVE) {
                        try {
                            call.playDtmfTone(key[0])
                            handler.postDelayed({ try { call.stopDtmfTone() } catch (e: Exception) {} }, 200)
                        } catch (e: Exception) {}
                        stateText.text = "চাপা হয়েছে: $key"
                    }
                }
            }
            pad.addView(b, GridLayout.LayoutParams().apply {
                width = 0
                height = UiKit.dp(this@InCallActivity, 56)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(
                    UiKit.dp(this@InCallActivity, 6),
                    UiKit.dp(this@InCallActivity, 6),
                    UiKit.dp(this@InCallActivity, 6),
                    UiKit.dp(this@InCallActivity, 6)
                )
            })
        }
        root.addView(pad)

        // Spacer pushes call controls nicely toward bottom thumb zone
        root.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        })

        speakerBtn = pillButton("🔊  স্পিকার: চালু", "#26FFFFFF", "#38FFFFFF") {
            speakerOn = !speakerOn
            CallEngine.setCallSpeaker(this, CallEngine.currentCall, speakerOn)
            refresh()
        }
        aiAnswerBtn = pillButton("🤖  Gemini দিয়ে উত্তর দিন", "#0D9488", "#0F766E") {
            val call = CallEngine.currentCall ?: return@pillButton
            if (!IncomingAiAgent.answerAndStart(this, call)) {
                Toast.makeText(
                    this,
                    "Gemini API key সেভ করা নেই — অ্যাপের 'আরও' ট্যাবে key সেভ করুন",
                    Toast.LENGTH_LONG
                ).show()
            }
            refresh()
        }
        aiToggleBtn = pillButton("🤖  Gemini কথোপকথন চালু করুন", "#0D9488", "#0F766E") {
            val call = CallEngine.currentCall ?: return@pillButton
            if (IncomingAiAgent.active) {
                IncomingAiAgent.stop(this, "ব্যবহারকারী নিজে কথা বলছেন")
            } else if (!IncomingAiAgent.startForCall(this, call)) {
                Toast.makeText(
                    this,
                    "Gemini API key সেভ করা নেই — অ্যাপের 'আরও' ট্যাবে key সেভ করুন",
                    Toast.LENGTH_LONG
                ).show()
            }
            refresh()
        }
        answerBtn = pillButton("📞  কল ধরুন", "#22C55E", "#16A34A") {
            CallEngine.currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
        }
        val endBtn = pillButton("✕  কল কাটুন", "#DC2626", "#B91C1C") {
            val call = CallEngine.currentCall
            IncomingAiAgent.stop(this, "কল কাটা হয়েছে")
            when {
                call != null && call.state == Call.STATE_RINGING ->
                    try { call.reject(false, null) } catch (e: Exception) { call.disconnect() }
                CallEngine.isSessionCall(call) -> CallEngine.hangupByUser(this)
                else -> call?.disconnect()
            }
        }
        root.addView(speakerBtn)
        root.addView(aiToggleBtn)
        root.addView(aiAnswerBtn)
        root.addView(answerBtn)
        root.addView(endBtn)
        setContentView(root)
    }

    private fun pillButton(text: String, fillHex: String, rippleHex: String, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 17f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            stateListAnimator = null
            background = UiKit.rippleButton(
                Color.parseColor(fillHex),
                Color.parseColor(rippleHex),
                UiKit.dp(this@InCallActivity, 28).toFloat()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiKit.dp(this@InCallActivity, 54)
            ).apply {
                setMargins(0, UiKit.dp(this@InCallActivity, 6), 0, UiKit.dp(this@InCallActivity, 6))
            }
            setOnClickListener { onClick() }
        }

    override fun onResume() {
        super.onResume()
        CallEngine.addListener(listener)
        IncomingAiAgent.addListener(listener)
        handler.post(ticker)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        CallEngine.removeListener(listener)
        IncomingAiAgent.removeListener(listener)
        handler.removeCallbacks(ticker)
    }

    private fun refresh() {
        val call = CallEngine.currentCall
        if (call == null) {
            numberText.text = "কল শেষ"
            stateText.text = "সংযোগ বিচ্ছিন্ন"
            answerBtn.visibility = View.GONE
            aiAnswerBtn.visibility = View.GONE
            aiToggleBtn.visibility = View.GONE
            aiPanel.visibility = View.GONE
            pad.visibility = View.GONE
            handler.postDelayed({ if (!isFinishing) finish() }, 800)
            return
        }
        val num = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
        numberText.text = num
        val stateBn = when (call.state) {
            Call.STATE_RINGING -> if (IncomingAiAgent.phase == IncomingAiAgent.Phase.AUTO_COUNTDOWN) {
                IncomingAiAgent.statusBn
            } else {
                "ইনকামিং কল আসছে…"
            }
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "কল যাচ্ছে…"
            Call.STATE_ACTIVE -> when {
                IncomingAiAgent.active -> IncomingAiAgent.statusBn.ifBlank { "Gemini কথা বলছে…" }
                CallEngine.busy -> "কথা চলছে · ${CallEngine.statusText}"
                else -> "কথা চলছে"
            }
            Call.STATE_HOLDING -> "হোল্ডে আছে"
            Call.STATE_DISCONNECTED -> "কল শেষ"
            else -> "অবস্থা: ${call.state}"
        }
        stateText.text = stateBn

        val ringing = call.state == Call.STATE_RINGING
        val activeNonBulk = call.state == Call.STATE_ACTIVE && !CallEngine.isSessionCall(call)
        val silentAutoCall = Prefs.getBool(this, Prefs.SCREEN_OFF_AUTO_CALL, false) &&
            CallEngine.isSessionCall(call)
        val keepAwake = ringing ||
            IncomingAiAgent.active ||
            IncomingAiAgent.phase == IncomingAiAgent.Phase.AUTO_COUNTDOWN ||
            (CallEngine.busy && !silentAutoCall)
        if (keepAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        answerBtn.visibility = if (ringing) View.VISIBLE else View.GONE
        aiAnswerBtn.visibility = if (ringing) View.VISIBLE else View.GONE
        aiToggleBtn.visibility = if (activeNonBulk) View.VISIBLE else View.GONE

        if (IncomingAiAgent.active) {
            aiToggleBtn.text = "🙋  AI বন্ধ করে নিজে কথা বলুন"
            aiToggleBtn.background = UiKit.rippleButton(
                Color.parseColor("#B45309"),
                Color.parseColor("#92400E"),
                UiKit.dp(this, 28).toFloat()
            )
            aiPanel.visibility = View.VISIBLE
            pad.visibility = View.GONE
            val voiceTag = when (Prefs.getString(this, Prefs.AI_VOICE_MODE, "DEVICE_TTS")) {
                "ELEVENLABS" -> " · 🧬 ক্লোন কণ্ঠ"
                "GEMINI_TTS" -> " · ✦ Gemini কণ্ঠ"
                else -> ""
            }
            aiPhaseText.text = "🤖 ${IncomingAiAgent.statusBn}$voiceTag"
            val recent = IncomingAiAgent.transcriptSnapshot().takeLast(4)
            val lines = recent.map { m ->
                if (m.role == "model") "Gemini: ${m.text}" else "কলার: ${m.text}"
            }.toMutableList()
            if (IncomingAiAgent.partialText.isNotBlank()) {
                lines.add("শুনছি: ${IncomingAiAgent.partialText}…")
            }
            aiTranscriptText.text = lines.joinToString("\n\n").ifBlank { "কথোপকথন শুরু হচ্ছে…" }
        } else {
            aiToggleBtn.text = "🤖  Gemini কথোপকথন চালু করুন"
            aiToggleBtn.background = UiKit.rippleButton(
                Color.parseColor("#0D9488"),
                Color.parseColor("#0F766E"),
                UiKit.dp(this, 28).toFloat()
            )
            aiPanel.visibility = if (IncomingAiAgent.phase == IncomingAiAgent.Phase.AUTO_COUNTDOWN) {
                aiPhaseText.text = "🤖 ${IncomingAiAgent.statusBn}"
                aiTranscriptText.text = "চাইলে 'কল ধরুন' চেপে আপনি নিজেই কথা বলতে পারেন।"
                View.VISIBLE
            } else {
                View.GONE
            }
            pad.visibility = View.VISIBLE
        }

        val am = getSystemService(AudioManager::class.java)
        @Suppress("DEPRECATION")
        val spk = speakerOn || (am?.isSpeakerphoneOn == true)
        speakerBtn.text = if (spk) "🔊  স্পিকার: চালু" else "🔈  স্পিকার: বন্ধ"
        if (call.state == Call.STATE_DISCONNECTED) {
            handler.postDelayed({ if (!isFinishing) finish() }, 800)
        }
    }
}
