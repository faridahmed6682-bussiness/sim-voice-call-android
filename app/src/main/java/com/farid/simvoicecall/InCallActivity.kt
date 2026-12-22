package com.farid.simvoicecall

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.VideoProfile
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView

/** চলমান/ইনকামিং কলের প্রফেশনাল স্ক্রিন: নম্বর, স্ট্যাটাস ব্যাজ, ধরুন/কাটুন/স্পিকার ও DTMF কীপ্যাড। */
class InCallActivity : Activity() {
    private lateinit var numberText: TextView
    private lateinit var stateText: TextView
    private lateinit var avatarText: TextView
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
        window.statusBarColor = Color.parseColor("#082917")
        window.navigationBarColor = Color.parseColor("#0E3B21")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            fitsSystemWindows = true
            setPadding(UiKit.dp(this@InCallActivity, 24), UiKit.dp(this@InCallActivity, 32),
                UiKit.dp(this@InCallActivity, 24), UiKit.dp(this@InCallActivity, 24))
            background = UiKit.gradient(
                Color.parseColor("#082917"),
                Color.parseColor("#14532D"),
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
                Color.parseColor("#26FFFFFF"),
                UiKit.dp(this@InCallActivity, 20).toFloat()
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

        // DTMF keypad
        val pad = GridLayout(this).apply {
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
            CallEngine.setSpeaker(this, speakerOn)
            refresh()
        }
        answerBtn = pillButton("📞  কল ধরুন", "#22C55E", "#16A34A") {
            CallEngine.currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
        }
        val endBtn = pillButton("✕  কল কাটুন", "#DC2626", "#B91C1C") {
            val call = CallEngine.currentCall
            when {
                call != null && call.state == Call.STATE_RINGING ->
                    try { call.reject(false, null) } catch (e: Exception) { call.disconnect() }
                CallEngine.isSessionCall(call) -> CallEngine.hangupByUser(this)
                else -> call?.disconnect()
            }
        }
        root.addView(speakerBtn)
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
        handler.post(ticker)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        CallEngine.removeListener(listener)
        handler.removeCallbacks(ticker)
    }

    private fun refresh() {
        val call = CallEngine.currentCall
        if (call == null) {
            numberText.text = "কল শেষ"
            stateText.text = "সংযোগ বিচ্ছিন্ন"
            answerBtn.visibility = View.GONE
            handler.postDelayed({ if (!isFinishing) finish() }, 800)
            return
        }
        val num = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
        numberText.text = num
        val stateBn = when (call.state) {
            Call.STATE_RINGING -> "ইনকামিং কল আসছে…"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "কল যাচ্ছে…"
            Call.STATE_ACTIVE -> "কথা চলছে" +
                if (CallEngine.busy) " · ${CallEngine.statusText}" else ""
            Call.STATE_HOLDING -> "হোল্ডে আছে"
            Call.STATE_DISCONNECTED -> "কল শেষ"
            else -> "অবস্থা: ${call.state}"
        }
        stateText.text = stateBn
        answerBtn.visibility = if (call.state == Call.STATE_RINGING) View.VISIBLE else View.GONE
        val am = getSystemService(AudioManager::class.java)
        @Suppress("DEPRECATION")
        val spk = speakerOn || (am?.isSpeakerphoneOn == true)
        speakerBtn.text = if (spk) "🔊  স্পিকার: চালু" else "🔈  স্পিকার: বন্ধ"
        if (call.state == Call.STATE_DISCONNECTED) {
            handler.postDelayed({ if (!isFinishing) finish() }, 800)
        }
    }
}
