package com.farid.simvoicecall

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.telecom.TelecomManager
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import android.graphics.Typeface
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ProgressBar

/**
 * SIM Voice Call — নিজের SIM মিনিটে কল করে লাউডস্পিকারে ভয়েস শোনানো।
 * ম্যানুয়াল টেস্ট, bulk কিউ (৫০০–১০০০ নম্বর), রেকর্ড/AI/হাইব্রিড ভয়েস, সার্ভার অটো।
 */
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var statusText: TextView
    private lateinit var headerServicePill: TextView
    private lateinit var pillDialer: TextView
    private lateinit var pillTts: TextView
    private lateinit var pillPerms: TextView
    private lateinit var kpiCalls: TextView
    private lateinit var kpiAnswered: TextView
    private lateinit var kpiMinutes: TextView
    private lateinit var kpiRemaining: TextView
    private lateinit var bulkProgressBar: ProgressBar
    private val tabScrolls = ArrayList<ScrollView>()
    private val tabButtons = ArrayList<TextView>()
    private var currentTab = 0

    private lateinit var progressText: TextView
    private lateinit var queueText: TextView
    private lateinit var logText: TextView
    private lateinit var recordingsBox: LinearLayout
    private lateinit var manualPhone: EditText
    private lateinit var dialpadField: EditText
    private lateinit var updateText: TextView
    private lateinit var homeUpdateBanner: LinearLayout
    private lateinit var homeUpdateTitle: TextView
    private lateinit var homeUpdateBody: TextView
    private lateinit var homeUpdatePrimaryBtn: Button
    private var pendingUpdate: UpdateInfo? = null
    private var shownDialogVersionCode = -1
    private var lastUpdateCheckMs = 0L
    private var lastUpdateCheckFailed = false
    private var updateChecking = false
    private var queueFilter: EntryStatus? = null
    private lateinit var manualMessage: EditText
    private lateinit var templateField: EditText
    private lateinit var pasteField: EditText
    private lateinit var importInfo: TextView
    private lateinit var recordNameField: EditText
    private lateinit var recordBtn: Button
    private lateinit var studioText: EditText
    private lateinit var voiceSpinner: Spinner
    private lateinit var speedLabel: TextView
    private lateinit var pitchLabel: TextView
    private lateinit var hybridGreetingField: EditText
    private lateinit var templateSpinner: Spinner
    private lateinit var dailyStatsText: TextView
    private lateinit var dncPasteField: EditText
    private lateinit var dncStatusText: TextView
    private lateinit var smsTemplateField: EditText
    private lateinit var apiKeyField: EditText
    private lateinit var serverUrlField: EditText
    private lateinit var simSpinner: Spinner
    private lateinit var geminiKeyField: EditText
    private lateinit var geminiKeysBox: LinearLayout
    private lateinit var geminiTopicField: EditText
    private lateinit var geminiTextModelSpinner: Spinner
    private lateinit var geminiTtsModelSpinner: Spinner
    private lateinit var aiGreetingField: EditText
    private lateinit var aiPromptField: EditText
    private lateinit var aiDelayField: EditText
    private lateinit var aiMaxTurnsField: EditText
    private lateinit var aiEchoLabel: TextView
    private lateinit var aiTimeoutField: EditText
    private lateinit var aiOfflineField: EditText
    private lateinit var aiSchedStartField: EditText
    private lateinit var aiSchedEndField: EditText
    private lateinit var vipPasteField: EditText
    private lateinit var vipStatusText: TextView
    private lateinit var aiLogsBox: LinearLayout
    private lateinit var diagBox: LinearLayout
    private lateinit var profileSpinner: Spinner
    private lateinit var elevenKeyField: EditText
    private lateinit var elevenKeyStatus: TextView
    private lateinit var elevenVoiceIdField: EditText
    private lateinit var elevenVoiceSpinner: Spinner
    private lateinit var elevenStabilityLabel: TextView
    private lateinit var elevenSimilarityLabel: TextView
    private var elevenVoices: List<ElevenLabsClient.VoiceItem> = emptyList()
    private var elevenSpinnerReady = false
    private var geminiTextModels: List<String> = GeminiClient.FALLBACK_TEXT_MODELS
    private var geminiTtsModels: List<String> = GeminiClient.FALLBACK_TTS_MODELS
    private var simHandles: List<Pair<android.telecom.PhoneAccountHandle, String>> = emptyList()

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingStartedAt = 0L

    private val logListener: () -> Unit = { handler.post { refreshLog(); refreshProgress() } }
    private val aiLogListener: () -> Unit = { handler.post { refreshAiCallLogs() } }
    private val ticker = object : Runnable {
        override fun run() {
            refreshStatus(); refreshProgress()
            handler.postDelayed(this, 2000)
        }
    }

    companion object {
        private const val REQ_PERMS = 101
        private const val REQ_RECORD_AUDIO = 102
        private const val REQ_DIALER_ROLE = 103
        private const val REQ_AI_RECORD_AUDIO = 104
        private const val REQ_IMPORT_FILE = 201
        private const val REQ_IMPORT_AUDIO = 202
        private const val REQ_EXPORT_CSV = 203
    }

    // ------------------------------------------------ UI সাহায্য (UiKit wrappers)

    private fun dp(v: Int): Int = UiKit.dp(this, v)

    private fun card(parent: LinearLayout, title: String? = null, subtitle: String? = null): LinearLayout {
        val c = UiKit.card(this, parent)
        if (title != null) UiKit.cardTitle(this, c, title, subtitle)
        return c
    }

    private fun cardIcon(
        parent: LinearLayout,
        icon: String,
        title: String,
        subtitle: String? = null,
        badgeBg: Int = UiKit.PRIMARY_SOFT,
        badgeFg: Int = UiKit.BRAND
    ): LinearLayout {
        val c = UiKit.card(this, parent)
        UiKit.cardHeader(this, c, icon, title, subtitle, badgeBg, badgeFg)
        return c
    }

    private fun section(parent: LinearLayout, title: String) = UiKit.cardTitle(this, parent, title)

    private fun label(parent: LinearLayout, text: String, size: Float = 14f, color: Int = UiKit.TEXT_SECONDARY): TextView =
        UiKit.bodyText(this, parent, text, size, color)

    private fun field(parent: LinearLayout, hint: String, initial: String = "",
                      multiline: Boolean = false, password: Boolean = false, weight: Float = 0f): EditText =
        UiKit.field(this, parent, hint, initial, multiline, password, weight)

    private fun btn(parent: LinearLayout, text: String,
                    style: UiKit.BtnStyle = UiKit.BtnStyle.TONAL,
                    weight: Float = 0f,
                    onClick: () -> Unit): Button =
        UiKit.button(this, parent, text, style, weight, onClick)

    private fun check(parent: LinearLayout, text: String, key: String, def: Boolean,
                      onChange: (Boolean) -> Unit = {}): CheckBox =
        UiKit.check(this, parent, text, key, def, onChange)

    private fun spinner(parent: LinearLayout, items: List<String>, selected: Int,
                        onSelect: (Int) -> Unit): Spinner =
        UiKit.spinner(this, parent, items, selected, onSelect)

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun makeTabContainer(): Pair<ScrollView, LinearLayout> {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(24))
        }
        val sv = ScrollView(this).apply {
            setBackgroundColor(UiKit.BG_CANVAS)
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(content)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        return sv to content
    }

    private fun selectTab(index: Int) {
        currentTab = index.coerceIn(0, tabScrolls.lastIndex)
        for (i in tabScrolls.indices) {
            val active = i == currentTab
            tabScrolls[i].visibility = if (active) View.VISIBLE else View.GONE
            tabButtons.getOrNull(i)?.apply {
                setTextColor(if (active) UiKit.BRAND else UiKit.TEXT_MUTED)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                background = if (active) UiKit.rounded(UiKit.PRIMARY_SOFT, dp(16).toFloat())
                             else null
            }
        }
    }

    // ------------------------------------------------ জীবনচক্র

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VoicePlayer.initTts(this) { refreshStatus() }

        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiKit.BG_CANVAS)
            fitsSystemWindows = true
        }

        // ---------- Gradient Header Bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiKit.gradient(UiKit.BRAND_DARK, UiKit.BRAND_MID)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            elevation = dp(4).toFloat()
        }
        val brandEmblem = TextView(this).apply {
            text = "☎"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = UiKit.rounded(
                Color.parseColor("#2AFFFFFF"),
                dp(14).toFloat(),
                Color.parseColor("#44BBF7D0"),
                dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                setMargins(0, 0, dp(12), 0)
            }
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "SIM Voice Call"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(this).apply {
            text = "বাংলা অটো কল · Gemini AI ও ভয়েস ক্লোন"
            textSize = 12f
            setTextColor(Color.parseColor("#BBF7D0"))
        })
        headerServicePill = UiKit.pill(
            this, "● বন্ধ",
            bgColor = Color.parseColor("#2AFFFFFF"),
            textColor = Color.WHITE
        )
        header.addView(brandEmblem)
        header.addView(titleCol)
        header.addView(headerServicePill)
        shell.addView(header)

        // ---------- Tab Content Area
        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        shell.addView(frame)

        val (svHome, tabHome) = makeTabContainer()
        val (svVoice, tabVoice) = makeTabContainer()
        val (svQueue, tabQueue) = makeTabContainer()
        val (svDial, tabDial) = makeTabContainer()
        val (svMore, tabMore) = makeTabContainer()
        tabScrolls.clear()
        tabScrolls.addAll(listOf(svHome, svVoice, svQueue, svDial, svMore))
        tabScrolls.forEach { frame.addView(it) }

        // ============================================================ TAB 1: হোম
        homeUpdateBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = UiKit.rounded(UiKit.INFO_BG, dp(16).toFloat(), UiKit.INFO_TEXT, dp(1))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(12)) }
        }
        homeUpdateTitle = TextView(this).apply {
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.INFO_TEXT)
        }
        homeUpdateBody = TextView(this).apply {
            textSize = 13f
            setTextColor(UiKit.TEXT_SECONDARY)
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(3), 0, dp(6))
        }
        homeUpdateBanner.addView(homeUpdateTitle)
        homeUpdateBanner.addView(homeUpdateBody)
        val homeUpdRow = UiKit.buttonRow(this, homeUpdateBanner)
        homeUpdatePrimaryBtn = btn(homeUpdRow, "⬇ আপডেট করুন", UiKit.BtnStyle.PRIMARY, weight = 1f) {
            val info = pendingUpdate
            if (info != null) downloadUpdate(info) else checkUpdate(manual = true)
        }
        btn(homeUpdRow, "GitHub পেজ", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            Updater.openReleasesPage(this)
        }
        tabHome.addView(homeUpdateBanner)

        val statusCard = cardIcon(
            tabHome, "✓", "সিস্টেম অবস্থা",
            "ডায়ালার, ভয়েস, অনুমতি ও API প্রস্তুতি",
            UiKit.PRIMARY_SOFT, UiKit.BRAND
        )
        val pillRow = UiKit.flowRow(this, statusCard)
        pillDialer = UiKit.pill(this, "ডায়ালার: চেক…").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, dp(6), 0) }
        }
        pillTts = UiKit.pill(this, "TTS: চেক…").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, dp(6), 0) }
        }
        pillPerms = UiKit.pill(this, "অনুমতি: চেক…")
        pillRow.addView(pillDialer)
        pillRow.addView(pillTts)
        pillRow.addView(pillPerms)
        statusText = label(statusCard, "", 13f, UiKit.TEXT_MUTED)
        UiKit.divider(this, statusCard)
        label(statusCard, "সিস্টেম রেডিনেস চেক (ফোন প্রস্তুত কি?):", 13f, UiKit.BRAND).apply {
            typeface = Typeface.DEFAULT_BOLD
        }
        diagBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        statusCard.addView(diagBox)

        // 2x2 KPI grid
        val kpiRow1 = UiKit.buttonRow(this, tabHome)
        val (tileCalls, tvCalls) = UiKit.kpiTile(this, "আজকের কল", "০", UiKit.PRIMARY)
        val (tileAns, tvAns) = UiKit.kpiTile(this, "আজকের উত্তর", "০", UiKit.TEAL)
        kpiCalls = tvCalls; kpiAnswered = tvAns
        kpiRow1.addView(tileCalls); kpiRow1.addView(tileAns)
        val kpiRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(12)) }
        }
        val (tileMin, tvMin) = UiKit.kpiTile(this, "আনুমানিক মিনিট", "০", UiKit.INFO_TEXT)
        val (tileRem, tvRem) = UiKit.kpiTile(this, "কিউতে বাকি", "০", UiKit.CLONE_ACCENT)
        kpiMinutes = tvMin; kpiRemaining = tvRem
        kpiRow2.addView(tileMin); kpiRow2.addView(tileRem)
        tabHome.addView(kpiRow2)

        // Manual quick test call card
        val quickCard = cardIcon(
            tabHome, "📞",
            "দ্রুত টেস্ট কল",
            "নিজের SIM থেকে একটি নম্বরে কল করে লাউডস্পিকারে ভয়েস টেস্ট করুন।",
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        manualPhone = field(quickCard, "মোবাইল নম্বর (01XXXXXXXXX)")
        manualPhone.inputType = InputType.TYPE_CLASS_PHONE
        manualMessage = field(quickCard, "মেসেজ", Scripts.DEFAULT_MANUAL, multiline = true)
        val qRow1 = UiKit.buttonRow(this, quickCard)
        btn(qRow1, "▶ প্রিভিউ শুনুন", UiKit.BtnStyle.TONAL, weight = 1f) {
            previewVoice(manualMessage.text.toString())
        }
        btn(qRow1, "📞 টেস্ট কল", UiKit.BtnStyle.PRIMARY, weight = 1f) { manualCall() }
        val qRow2 = UiKit.buttonRow(this, quickCard)
        btn(qRow2, "✕ কল কাটুন", UiKit.BtnStyle.DANGER_SOFT, weight = 1f) {
            CallEngine.hangupByUser(this)
        }
        btn(qRow2, "💬 SMS পাঠান", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            openSmsApp(manualPhone.text.toString().trim(), "")
        }

        // Collapsible warnings banner
        UiKit.collapsibleBanner(
            this, tabHome,
            "⚠ আগে পড়ুন — গুরুত্বপূর্ণ নির্দেশনা",
            "• প্রতিটি কলে আপনার SIM-এর মিনিট/টাকা কাটবে। ৫০০ নম্বরে গড়ে ৪৫ সেকেন্ড করে প্রায় ৬ ঘণ্টা+ সময় লাগে।\n" +
                "• Android কলের ভিতরে সরাসরি অডিও ঢোকাতে দেয় না — ফোন খোলা জায়গায়, স্পিকার উপরের দিকে রাখুন।\n" +
                "• একসাথে অনেক কল করলে অপারেটর SIM সীমিত করতে পারে। সকাল ৯টা–রাত ৯টার মধ্যে কল করা ভালো।\n" +
                "• ডিফল্ট ডায়ালার করলে Samsung Phone-এর কিছু সুবিধা বন্ধ থাকবে (পরে ফেরানো যায়)।\n" +
                "• Samsung ব্যাটারি সেটিংসে এই অ্যাপকে 'Sleeping apps' থেকে বাদ দিন এবং চার্জারে রাখুন।"
        )

        // Setup checklist card
        val setupCard = cardIcon(
            tabHome, "⚙",
            "সেটআপ ও অনুমতি",
            "সঠিক উত্তর-ধরা (STATE_ACTIVE) ও ব্যাকগ্রাউন্ড কিউ চালু রাখার জন্য নিচের সেটিংসগুলো দিন।",
            UiKit.INFO_BG, UiKit.INFO_TEXT
        )
        btn(setupCard, "ডিফল্ট ডায়ালার করুন (সুপারিশ)", UiKit.BtnStyle.PRIMARY) { requestDialerRole() }
        val sRow1 = UiKit.buttonRow(this, setupCard)
        btn(sRow1, "মূল অনুমতি দিন", UiKit.BtnStyle.TONAL, weight = 1f) { requestCorePermissions() }
        btn(sRow1, "ব্যাটারি ছাড় (Samsung)", UiKit.BtnStyle.OUTLINE, weight = 1f) { requestBatteryExemption() }
        val sRow2 = UiKit.buttonRow(this, setupCard)
        btn(sRow2, "Exact Alarm অনুমতি", UiKit.BtnStyle.OUTLINE, weight = 1f) { requestExactAlarm() }
        btn(sRow2, "পুরো স্ক্রিন কল UI", UiKit.BtnStyle.OUTLINE, weight = 1f) { requestFullScreenIntent() }
        label(setupCard, "কোন SIM দিয়ে কল যাবে (ডুয়াল SIM):", 13f, UiKit.TEXT_MUTED)
        simSpinner = spinner(setupCard, listOf("অটো (সিস্টেম বাছবে)"), 0) { pos ->
            if (pos == 0) {
                Prefs.putString(this, Prefs.SIM_ID, "")
                Prefs.putString(this, Prefs.SIM_COMPONENT, "")
            } else {
                val handle = simHandles.getOrNull(pos - 1)?.first ?: return@spinner
                Prefs.putString(this, Prefs.SIM_ID, handle.id)
                Prefs.putString(this, Prefs.SIM_COMPONENT,
                    handle.componentName.flattenToString())
            }
        }

        // ============================================================ TAB 2: ভয়েস
        val voiceModeCard = cardIcon(
            tabVoice, "♪",
            "ভয়েস মোড বাছাই",
            "সব কলের জন্য কোন ধরনের ভয়েস বাজবে তা এখান থেকে নির্ধারণ করুন।",
            UiKit.PRIMARY_SOFT, UiKit.BRAND
        )
        val sourceGroup = RadioGroup(this)
        fun styledRadio(id: Int, text: String) = RadioButton(this).apply {
            this.id = id
            this.text = text
            textSize = 14f
            setTextColor(UiKit.TEXT_PRIMARY)
            buttonTintList = android.content.res.ColorStateList.valueOf(UiKit.PRIMARY)
            minHeight = dp(44)
        }
        val rbTts = styledRadio(1, "লাইভ বাংলা TTS (লেখা থেকে)")
        val rbRec = styledRadio(2, "রেকর্ড করা / ইমপোর্ট করা ভয়েস")
        val rbAi = styledRadio(3, "সেভ করা AI ভয়েস (TTS স্টুডিও)")
        val rbHybrid = styledRadio(4, "হাইব্রিড (লাইভ নাম TTS + রেকর্ড করা অডিও)")
        sourceGroup.addView(rbTts); sourceGroup.addView(rbRec)
        sourceGroup.addView(rbAi); sourceGroup.addView(rbHybrid)
        when (Prefs.getString(this, Prefs.VOICE_SOURCE, "TTS")) {
            "REC" -> rbRec.isChecked = true
            "AI" -> rbAi.isChecked = true
            "HYBRID" -> rbHybrid.isChecked = true
            else -> rbTts.isChecked = true
        }
        sourceGroup.setOnCheckedChangeListener { _, id ->
            Prefs.putString(this, Prefs.VOICE_SOURCE,
                when (id) { 2 -> "REC"; 3 -> "AI"; 4 -> "HYBRID"; else -> "TTS" })
        }
        voiceModeCard.addView(sourceGroup)
        UiKit.divider(this, voiceModeCard)
        label(voiceModeCard, "হাইব্রিড শুরুর লাইভ TTS সম্ভাষণ ({greeting} ও {name}):", 13f, UiKit.TEXT_MUTED)
        hybridGreetingField = field(voiceModeCard, "{greeting} {name}।",
            Prefs.getString(this, Prefs.HYBRID_GREETING, "{greeting} {name}।"))
        btn(voiceModeCard, "হাইব্রিড সম্ভাষণ সেভ", UiKit.BtnStyle.TONAL) {
            Prefs.putString(this, Prefs.HYBRID_GREETING, hybridGreetingField.text.toString().trim())
            toast("হাইব্রিড সম্ভাষণ সেভ হয়েছে")
        }
        label(voiceModeCard, "মেসেজ কয়বার বাজবে:", 13f, UiKit.TEXT_MUTED)
        spinner(voiceModeCard, listOf("১ বার", "২ বার"),
            Prefs.getInt(this, Prefs.REPEAT, 2) - 1) { pos ->
            Prefs.putInt(this, Prefs.REPEAT, pos + 1)
        }
        check(voiceModeCard, "ভলিউম বুস্ট (রেকর্ডিং/AI ভয়েস +7dB জোরে)", Prefs.BOOST, false)

        val recCard = cardIcon(
            tabVoice, "🎙",
            "নিজের ভয়েস রেকর্ড ও লাইব্রেরি",
            "মাইক অনুমতি শুধু নিজের গলা রেকর্ড করতে লাগে; কলের কথা রেকর্ড হয় না।",
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        recordNameField = field(recCard, "রেকর্ডিংয়ের নাম (যেমন: অর্ডার কনফার্ম)")
        val recRow = UiKit.buttonRow(this, recCard)
        recordBtn = btn(recRow, "🎙 রেকর্ড শুরু", UiKit.BtnStyle.PRIMARY, weight = 1f) { toggleRecording() }
        btn(recRow, "📁 অডিও ইমপোর্ট", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_IMPORT_AUDIO)
        }
        UiKit.divider(this, recCard)
        recordingsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        recCard.addView(recordingsBox)

        val studioCard = cardIcon(
            tabVoice, "✨",
            "লাইভ বাংলা TTS ও AI ভয়েস স্টুডিও",
            "স্বয়ংক্রিয় উচ্চারণ, স্বাভাবিক বিরতি, গতি ও পিচ ঠিক করে প্রিভিউ শুনুন বা WAV হিসেবে সেভ করুন।",
            UiKit.INFO_BG, UiKit.INFO_TEXT
        )
        studioText = field(studioCard, "বাংলা/English লেখা", Scripts.DEFAULT_MANUAL, multiline = true)
        label(studioCard, "TTS ভয়েস:", 13f, UiKit.TEXT_MUTED)
        voiceSpinner = spinner(studioCard, listOf("ডিফল্ট বাংলা ভয়েস"), 0) { pos ->
            val voices = VoicePlayer.listVoices()
            if (pos == 0) Prefs.putString(this, Prefs.TTS_VOICE, "")
            else voices.getOrNull(pos - 1)?.let {
                Prefs.putString(this, Prefs.TTS_VOICE, it.name)
            }
        }
        val vRow = UiKit.buttonRow(this, studioCard)
        btn(vRow, "↻ ভয়েস রিফ্রেশ", UiKit.BtnStyle.OUTLINE, weight = 1f) { refreshVoiceList() }
        btn(vRow, "⚙ TTS ডেটা সেটিংস", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            try {
                startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
            } catch (e: Exception) {
                try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                catch (e2: Exception) { toast("TTS সেটিংস খোলা যায়নি") }
            }
        }
        speedLabel = label(studioCard, "", 13f, UiKit.TEXT_PRIMARY)
        studioCard.addView(SeekBar(this).apply {
            max = 100
            progress = Prefs.getInt(this@MainActivity, Prefs.TTS_SPEED, 95) - 50
            progressTintList = android.content.res.ColorStateList.valueOf(UiKit.PRIMARY)
            thumbTintList = android.content.res.ColorStateList.valueOf(UiKit.PRIMARY)
            setOnSeekBarChangeListener(seekListener { v ->
                Prefs.putInt(this@MainActivity, Prefs.TTS_SPEED, v + 50)
                refreshSpeedPitchLabels()
            })
        })
        pitchLabel = label(studioCard, "", 13f, UiKit.TEXT_PRIMARY)
        studioCard.addView(SeekBar(this).apply {
            max = 100
            progress = Prefs.getInt(this@MainActivity, Prefs.TTS_PITCH, 100) - 50
            progressTintList = android.content.res.ColorStateList.valueOf(UiKit.PRIMARY)
            thumbTintList = android.content.res.ColorStateList.valueOf(UiKit.PRIMARY)
            setOnSeekBarChangeListener(seekListener { v ->
                Prefs.putInt(this@MainActivity, Prefs.TTS_PITCH, v + 50)
                refreshSpeedPitchLabels()
            })
        })
        UiKit.divider(this, studioCard)
        check(studioCard, "স্বয়ংক্রিয় উচ্চারণ (COD, Tk/৳, kg, bKash বাংলায়)",
            Prefs.TTS_NATURAL_NORMALIZE, true)
        check(studioCard, "বাক্যের মাঝে স্বাভাবিক বিরতি (দাঁড়ি/প্রশ্ন/বিস্ময়ে)",
            Prefs.TTS_SENTENCE_PAUSE, true)
        label(studioCard, "বিরতির সময়:", 13f, UiKit.TEXT_MUTED)
        val pauseOptions = listOf(250, 350, 500)
        spinner(studioCard, pauseOptions.map { "${it} ms" },
            pauseOptions.indexOf(Prefs.getInt(this, Prefs.TTS_PAUSE_MS, 350)).coerceAtLeast(1)) { pos ->
            Prefs.putInt(this, Prefs.TTS_PAUSE_MS, pauseOptions[pos])
        }
        val stRow = UiKit.buttonRow(this, studioCard)
        btn(stRow, "▶ প্রিভিউ শুনুন", UiKit.BtnStyle.TONAL, weight = 1f) {
            previewVoice(studioText.text.toString())
        }
        btn(stRow, "👁 পাঠ্য যাচাই", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            val raw = Scripts.render(studioText.text.toString(), name = "রহিম")
            val norm = BanglaTtsNormalizer.normalize(raw)
            AlertDialog.Builder(this)
                .setTitle("TTS যা পড়বে")
                .setMessage(norm)
                .setPositiveButton("ঠিক আছে", null)
                .show()
        }
        btn(studioCard, "✨ AI ভয়েস বানিয়ে সেভ করুন (WAV)", UiKit.BtnStyle.PRIMARY) { generateAiVoice() }

        // ---------- Custom Voice Clone Studio (ElevenLabs)
        val cloneCard = cardIcon(
            tabVoice, "🧬",
            "কাস্টম ভয়েস ক্লোন (ElevenLabs)",
            "নিজের পরিষ্কার রেকর্ডিং ক্লোন করুন অথবা Voice ID দিয়ে প্রায় হুবহু কণ্ঠে বাংলা অডিও বানান। Key Android Keystore-এ এনক্রিপ্টেড থাকে।",
            UiKit.CLONE_SOFT, UiKit.CLONE_TEXT
        )
        cloneCard.addView(UiKit.pill(
            this, "ℹ শুধু নিজের অথবা স্পষ্ট অনুমতিপ্রাপ্ত কণ্ঠই ক্লোন করুন",
            bgColor = UiKit.CLONE_SOFT, textColor = UiKit.CLONE_TEXT
        ).apply {
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(6)) }
        })
        elevenKeyStatus = label(cloneCard, "", 12f, UiKit.CLONE_TEXT)
        elevenKeyField = field(cloneCard, "ElevenLabs API key (xi-api-key)", password = true)
        val elKeyRow = UiKit.buttonRow(this, cloneCard)
        btn(elKeyRow, "key সেভ", UiKit.BtnStyle.PRIMARY, weight = 1f) {
            val k = elevenKeyField.text.toString().trim()
            if (k.length < 10) { toast("সঠিক ElevenLabs API key লিখুন"); return@btn }
            SecureStore.saveElevenKey(this, k)
            elevenKeyField.setText("")
            refreshElevenStatus()
            toast("ElevenLabs API key সেভ হয়েছে (এনক্রিপ্টেড)")
            AppLog.add(this, "ElevenLabs API key সেভ করা হয়েছে")
        }
        btn(elKeyRow, "key মুছুন", UiKit.BtnStyle.DANGER_SOFT, weight = 1f) {
            SecureStore.removeElevenKey(this)
            elevenVoices = emptyList()
            refreshElevenStatus()
            toast("ElevenLabs API key মুছে ফেলা হয়েছে")
        }
        UiKit.divider(this, cloneCard)
        btn(cloneCard, "↻ ভয়েস তালিকা আনুন (ক্লোন + প্রিমড)", UiKit.BtnStyle.TONAL) {
            fetchElevenVoices()
        }
        val savedVoiceName = Prefs.getString(this, Prefs.ELEVEN_VOICE_NAME, "")
        val initialSpinnerItems = if (savedVoiceName.isNotBlank()) {
            listOf("বর্তমান: $savedVoiceName")
        } else listOf("আগে ভয়েস তালিকা আনুন অথবা নিচে Voice ID দিন")
        elevenVoiceSpinner = spinner(cloneCard, initialSpinnerItems, 0) { pos ->
            if (!elevenSpinnerReady || pos <= 0) return@spinner
            val v = elevenVoices.getOrNull(pos - 1) ?: return@spinner
            elevenVoiceIdField.setText(v.voiceId)
            Prefs.putString(this, Prefs.ELEVEN_VOICE_ID, v.voiceId)
            Prefs.putString(this, Prefs.ELEVEN_VOICE_NAME, v.name)
            refreshElevenStatus()
            toast("বাছা ভয়েস: ${v.name}")
        }
        label(cloneCard, "Voice ID (সরাসরি পেস্ট করা যায়):", 13f, UiKit.TEXT_MUTED)
        val elIdRow = UiKit.buttonRow(this, cloneCard)
        elevenVoiceIdField = field(
            elIdRow, "Voice ID",
            Prefs.getString(this, Prefs.ELEVEN_VOICE_ID, ""),
            weight = 1f
        )
        btn(elIdRow, "সেভ", UiKit.BtnStyle.OUTLINE) {
            val id = elevenVoiceIdField.text.toString().trim()
            Prefs.putString(this, Prefs.ELEVEN_VOICE_ID, id)
            if (id.isNotEmpty() && elevenVoices.none { it.voiceId == id }) {
                Prefs.putString(this, Prefs.ELEVEN_VOICE_NAME, "Custom ID")
            }
            refreshElevenStatus()
            toast(if (id.isEmpty()) "Voice ID খালি করা হয়েছে" else "Voice ID সেভ হয়েছে")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(76), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(4), dp(4), 0, dp(6))
            }
        }
        label(cloneCard, "ভয়েস ক্লোন মডেল:", 13f, UiKit.TEXT_MUTED)
        val savedElModel = Prefs.getString(this, Prefs.ELEVEN_MODEL_ID, ElevenLabsClient.MODELS[0].first)
        val elModelIdx = ElevenLabsClient.MODELS.indexOfFirst { it.first == savedElModel }.coerceAtLeast(0)
        spinner(cloneCard, ElevenLabsClient.MODELS.map { it.second }, elModelIdx) { pos ->
            Prefs.putString(this, Prefs.ELEVEN_MODEL_ID, ElevenLabsClient.MODELS[pos].first)
        }
        elevenStabilityLabel = label(cloneCard, "", 13f, UiKit.TEXT_PRIMARY)
        cloneCard.addView(SeekBar(this).apply {
            max = 100
            progress = Prefs.getInt(this@MainActivity, Prefs.ELEVEN_STABILITY, 50).coerceIn(0, 100)
            progressTintList = android.content.res.ColorStateList.valueOf(UiKit.CLONE_ACCENT)
            thumbTintList = android.content.res.ColorStateList.valueOf(UiKit.CLONE_ACCENT)
            setOnSeekBarChangeListener(seekListener { v ->
                Prefs.putInt(this@MainActivity, Prefs.ELEVEN_STABILITY, v)
                refreshElevenToneLabels()
            })
        })
        elevenSimilarityLabel = label(cloneCard, "", 13f, UiKit.TEXT_PRIMARY)
        cloneCard.addView(SeekBar(this).apply {
            max = 100
            progress = Prefs.getInt(this@MainActivity, Prefs.ELEVEN_SIMILARITY, 78).coerceIn(0, 100)
            progressTintList = android.content.res.ColorStateList.valueOf(UiKit.CLONE_ACCENT)
            thumbTintList = android.content.res.ColorStateList.valueOf(UiKit.CLONE_ACCENT)
            setOnSeekBarChangeListener(seekListener { v ->
                Prefs.putInt(this@MainActivity, Prefs.ELEVEN_SIMILARITY, v)
                refreshElevenToneLabels()
            })
        })
        btn(cloneCard, "🎙 স্যাম্পল আপলোড করে ক্লোন বানান", UiKit.BtnStyle.OUTLINE) {
            openVoiceCloneDialog()
        }
        btn(cloneCard, "✨ ক্লোন কণ্ঠে ভয়েস বানিয়ে সেভ (MP3)", UiKit.BtnStyle.PRIMARY) {
            generateElevenLabsVoice()
        }.apply {
            background = UiKit.rippleButton(
                UiKit.CLONE_ACCENT, Color.parseColor("#33FFFFFF"), dp(12).toFloat()
            )
        }

        // ============================================================ TAB 3: কিউ
        val qControlCard = cardIcon(tabQueue, "≡", "Bulk কিউ কন্ট্রোল ও প্রগ্রেস", null, UiKit.PRIMARY_SOFT, UiKit.BRAND)
        bulkProgressBar = UiKit.progressBar(this, qControlCard)
        progressText = label(qControlCard, "", 13f, UiKit.TEXT_PRIMARY)
        dailyStatsText = label(qControlCard, "", 13f, UiKit.BRAND)
        btn(qControlCard, "▶ কিউ / ফলো-আপ শুরু করুন", UiKit.BtnStyle.PRIMARY) {
            if (!ensureCallPermissions()) return@btn
            if (!CallEngine.isDefaultDialer(this)) {
                AlertDialog.Builder(this)
                    .setTitle("সঠিক mark-এর জন্য ডিফল্ট ডায়ালার লাগবে")
                    .setMessage("ডিফল্ট ডায়ালার না হলে কে উত্তর ধরলো, কে ব্যস্ত, কে কেটে দিলো — " +
                        "সঠিকভাবে বোঝা যাবে না। টাইমার মোডে সব ফলাফল 'জানা যায়নি' mark হবে।\n\n" +
                        "সঠিক হিসাব চাইলে আগে ডিফল্ট ডায়ালার করুন।")
                    .setPositiveButton("ডিফল্ট ডায়ালার করুন") { _, _ -> requestDialerRole() }
                    .setNegativeButton("তবু টাইমার মোডে শুরু") { _, _ ->
                        AutoCallService.start(this, serverMode = false)
                        refreshProgress()
                    }
                    .show()
                return@btn
            }
            AutoCallService.start(this, serverMode = false)
            refreshProgress()
        }
        val ctrlRow = UiKit.buttonRow(this, qControlCard)
        btn(ctrlRow, "⏸ বিরতি", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            AutoCallService.sendAction(this, AutoCallService.ACTION_PAUSE)
        }
        btn(ctrlRow, "▶ Resume", UiKit.BtnStyle.TONAL, weight = 1f) {
            AutoCallService.sendAction(this, AutoCallService.ACTION_RESUME)
        }
        btn(ctrlRow, "⏹ STOP", UiKit.BtnStyle.DANGER, weight = 1f) {
            AutoCallService.sendAction(this, AutoCallService.ACTION_STOP)
        }

        val importCard = cardIcon(
            tabQueue, "+",
            "নম্বর যোগ করুন (৫০০–১০০০+)",
            "শুধু বাংলাদেশি মোবাইল (01[3-9]…) গ্রহণ করা হয়। ডুপ্লিকেট ও ব্লক লিস্টের নম্বর বাদ যাবে।",
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        pasteField = field(importCard, "প্রতি লাইনে একটি নম্বর, অথবা CSV: নাম,নম্বর", multiline = true)
        pasteField.minLines = 4
        val impRow = UiKit.buttonRow(this, importCard)
        btn(impRow, "কিউতে যোগ", UiKit.BtnStyle.PRIMARY, weight = 1f) {
            importText(pasteField.text.toString())
        }
        btn(impRow, "CSV/TXT ফাইল", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES,
                    arrayOf("text/csv", "text/plain", "text/comma-separated-values"))
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_IMPORT_FILE)
        }
        importInfo = label(importCard, "", 13f, UiKit.BRAND)

        val tplCard = cardIcon(
            tabQueue, "✎",
            "স্ক্রিপ্ট টেমপ্লেট লাইব্রেরি",
            "{greeting} সময় অনুযায়ী সম্ভাষণ ও {name} গ্রাহকের নাম বসাবে।",
            UiKit.INFO_BG, UiKit.INFO_TEXT
        )
        templateSpinner = spinner(tplCard, listOf("টেমপ্লেট বাছুন"), 0) { pos ->
            val all = TemplateStore.all(this)
            all.getOrNull(pos - 1)?.let { tpl ->
                templateField.setText(tpl.body)
                manualMessage.setText(Scripts.render(tpl.body, name = ""))
                studioText.setText(tpl.body)
                Prefs.putString(this, Prefs.TEMPLATE, tpl.body)
                toast("টেমপ্লেট বসানো হয়েছে: ${tpl.title}")
            }
        }
        templateField = field(tplCard, "টেমপ্লেট",
            Prefs.getString(this, Prefs.TEMPLATE, Scripts.DEFAULT_TEMPLATE), multiline = true)
        val tRow = UiKit.buttonRow(this, tplCard)
        btn(tRow, "সেভ করুন", UiKit.BtnStyle.PRIMARY, weight = 1f) {
            Prefs.putString(this, Prefs.TEMPLATE, templateField.text.toString())
            toast("টেমপ্লেট সেভ হয়েছে")
        }
        btn(tRow, "+ কাস্টম", UiKit.BtnStyle.TONAL, weight = 1f) { saveCustomTemplateDialog() }
        btn(tRow, "মুছুন", UiKit.BtnStyle.DANGER_SOFT, weight = 1f) { deleteCustomTemplateDialog() }

        val profileCard = cardIcon(
            tabQueue, "❖",
            "ক্যাম্পেইন প্রোফাইল",
            "ভিন্ন ব্যবসার জন্য স্ক্রিপ্ট, ডিলে, রিপিট ও AI নির্দেশনা এক ট্যাপে বদলান।",
            UiKit.CLONE_SOFT, UiKit.CLONE_TEXT
        )
        profileSpinner = spinner(profileCard, listOf("প্রোফাইল বাছুন"), 0) { pos ->
            val list = CampaignProfileStore.list(this)
            list.getOrNull(pos - 1)?.let { p -> applyCampaignProfile(p) }
        }
        val profRow = UiKit.buttonRow(this, profileCard)
        btn(profRow, "+ বর্তমান সেভ", UiKit.BtnStyle.TONAL, weight = 1f) { saveCampaignProfileDialog() }
        btn(profRow, "মুছুন", UiKit.BtnStyle.DANGER_SOFT, weight = 1f) { deleteCampaignProfileDialog() }

        val paceCard = cardIcon(tabQueue, "⏱", "কল বিরতি, সীমা ও ফলো-আপ", null, UiKit.WARN_BG, UiKit.WARN_TEXT)
        label(paceCard, "দুই কলের মাঝে বিরতি:", 13f, UiKit.TEXT_MUTED)
        val delayOptions = listOf(5, 10, 15, 30, 60)
        spinner(paceCard, delayOptions.map { "$it সেকেন্ড" },
            delayOptions.indexOf(Prefs.getInt(this, Prefs.DELAY_SEC, 10)).coerceAtLeast(0)) { pos ->
            Prefs.putInt(this, Prefs.DELAY_SEC, delayOptions[pos])
            refreshProgress()
        }
        check(paceCard, "র‍্যান্ডম বিরতি (SIM ব্লক ঝুঁকি কমাতে)", Prefs.RANDOM_DELAY_ENABLED, false)
        val randRow = UiKit.buttonRow(this, paceCard)
        val minDelayField = field(randRow, "সর্বনিম্ন (সে.)",
            Prefs.getInt(this, Prefs.RANDOM_DELAY_MIN, 15).toString(), weight = 1f)
        minDelayField.inputType = InputType.TYPE_CLASS_NUMBER
        val maxDelayField = field(randRow, "সর্বোচ্চ (সে.)",
            Prefs.getInt(this, Prefs.RANDOM_DELAY_MAX, 40).toString(), weight = 1f)
        maxDelayField.inputType = InputType.TYPE_CLASS_NUMBER
        val limitField = field(paceCard, "দৈনিক সর্বোচ্চ কল সীমা (0 = সীমাহীন)",
            Prefs.getInt(this, Prefs.DAILY_CALL_LIMIT, 0).toString())
        limitField.inputType = InputType.TYPE_CLASS_NUMBER
        btn(paceCard, "বিরতি ও কল সীমা সেভ করুন", UiKit.BtnStyle.TONAL) {
            val lo = (minDelayField.text.toString().toIntOrNull() ?: 15).coerceIn(3, 300)
            val hi = maxOf(lo, (maxDelayField.text.toString().toIntOrNull() ?: 40).coerceIn(3, 300))
            val lim = (limitField.text.toString().toIntOrNull() ?: 0).coerceIn(0, 5000)
            Prefs.putInt(this, Prefs.RANDOM_DELAY_MIN, lo)
            Prefs.putInt(this, Prefs.RANDOM_DELAY_MAX, hi)
            Prefs.putInt(this, Prefs.DAILY_CALL_LIMIT, lim)
            toast("সেভ হয়েছে: বিরতি ${lo}–${hi}s · সীমা ${if (lim == 0) "সীমাহীন" else lim}")
            refreshProgress()
        }
        UiKit.divider(this, paceCard)
        check(paceCard, "উত্তর না পেলে ফলো-আপ কল (১–২ ঘণ্টা পর)", Prefs.FOLLOWUP_ENABLED, true) {
            FollowUpScheduler.scheduleNext(this)
        }
        val followDelayField = field(paceCard, "কাস্টম ফলো-আপ মিনিট",
            Prefs.getInt(this, Prefs.FOLLOWUP_DELAY_MIN, 60).toString())
        followDelayField.inputType = InputType.TYPE_CLASS_NUMBER
        spinner(paceCard, listOf("১ ঘণ্টা পর", "২ ঘণ্টা পর", "কাস্টম মিনিট"),
            when (Prefs.getInt(this, Prefs.FOLLOWUP_DELAY_MIN, 60)) {
                60 -> 0; 120 -> 1; else -> 2
            }) { pos ->
            when (pos) {
                0 -> Prefs.putInt(this, Prefs.FOLLOWUP_DELAY_MIN, 60)
                1 -> Prefs.putInt(this, Prefs.FOLLOWUP_DELAY_MIN, 120)
                2 -> {
                    val mins = followDelayField.text.toString().toIntOrNull() ?: 60
                    Prefs.putInt(this, Prefs.FOLLOWUP_DELAY_MIN, mins.coerceIn(5, 1440))
                    toast("ফলো-আপ ${mins.coerceIn(5, 1440)} মিনিট পর")
                }
            }
        }
        label(paceCard, "ফলো-আপ সর্বোচ্চ রাউন্ড:", 13f, UiKit.TEXT_MUTED)
        spinner(paceCard, listOf("০ (বন্ধ)", "১ রাউন্ড", "২ রাউন্ড", "৩ রাউন্ড"),
            Prefs.getInt(this, Prefs.FOLLOWUP_ROUNDS, 1)) { pos ->
            Prefs.putInt(this, Prefs.FOLLOWUP_ROUNDS, pos)
        }
        check(paceCard, "ফলো-আপ বিরতি (pause)", Prefs.FOLLOWUP_PAUSED, false) {
            FollowUpScheduler.scheduleNext(this)
        }
        check(paceCard, "কলিং-আওয়ার গার্ড (সকাল ৯টা–রাত ৯টা)", Prefs.CALLING_HOURS_GUARD, false)
        check(paceCard, "Wake lock (লম্বা কিউতে ফোন জাগিয়ে রাখা)", Prefs.WAKE_LOCK, false)
        btn(paceCard, "সব ফলো-আপ বাতিল করুন", UiKit.BtnStyle.DANGER_SOFT) {
            if (queueEditBlocked()) return@btn
            confirm("সব নির্ধারিত ফলো-আপ বাতিল হবে। নিশ্চিত?") {
                val entries = QueueStore.load(this)
                entries.forEach { it.followUpAtMs = 0 }
                QueueStore.save(this)
                FollowUpScheduler.scheduleNext(this)
                AppLog.add(this, "সব ফলো-আপ বাতিল করা হয়েছে")
                refreshProgress()
            }
        }

        val listCard = cardIcon(tabQueue, "▤", "কিউ তালিকা ও রিপোর্ট", null, UiKit.PRIMARY_SOFT, UiKit.BRAND)
        label(listCard, "ফিল্টার (mark অনুযায়ী):", 13f, UiKit.TEXT_MUTED)
        spinner(listCard, listOf("সব", "উত্তর পেয়েছে", "উত্তর নেই", "ব্যস্ত",
            "কেটে দিয়েছে", "ব্যর্থ", "জানা যায়নি (টাইমার)"), 0) { pos ->
            queueFilter = when (pos) {
                1 -> EntryStatus.ANSWERED
                2 -> EntryStatus.NO_ANSWER
                3 -> EntryStatus.BUSY
                4 -> EntryStatus.REJECTED
                5 -> EntryStatus.FAILED
                6 -> EntryStatus.UNKNOWN
                else -> null
            }
            refreshProgress()
        }
        val expRow = UiKit.buttonRow(this, listCard)
        btn(expRow, "💾 CSV সেভ", UiKit.BtnStyle.TONAL, weight = 1f) {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_TITLE, "sim-voice-call-results.csv")
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_EXPORT_CSV)
        }
        btn(expRow, "📤 CSV শেয়ার", UiKit.BtnStyle.OUTLINE, weight = 1f) { shareCsv() }
        btn(listCard, "📊 একীভূত রিপোর্ট শেয়ার (কিউ + AI সারাংশ)", UiKit.BtnStyle.OUTLINE) { shareUnifiedCsv() }
        btn(listCard, "💬 উত্তর না পাওয়া নম্বরে SMS পাঠান", UiKit.BtnStyle.TONAL) { pickUnansweredForSms() }
        val resetRow = UiKit.buttonRow(this, listCard)
        btn(resetRow, "উত্তর পাওয়া re-queue", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            if (queueEditBlocked()) return@btn
            confirm("উত্তর পাওয়া সব নম্বর আবার pending হবে, আবার কল যাবে। নিশ্চিত?") {
                val entries = QueueStore.load(this)
                var n = 0
                entries.forEach {
                    if (it.status == EntryStatus.ANSWERED) {
                        it.status = EntryStatus.PENDING; it.followUpAtMs = 0; n++
                    }
                }
                QueueStore.save(this)
                AppLog.add(this, "${n}টি উত্তর-পাওয়া নম্বর আবার কিউতে দেওয়া হয়েছে")
                refreshProgress()
            }
        }
        btn(resetRow, "সব রিসেট", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            if (queueEditBlocked()) return@btn
            confirm("সব নম্বর আবার pending হবে। নিশ্চিত?") {
                val entries = QueueStore.load(this)
                entries.forEach {
                    it.status = EntryStatus.PENDING
                    it.attempts = 0; it.followUpAtMs = 0; it.followUpRoundsDone = 0; it.note = ""
                }
                QueueStore.save(this)
                FollowUpScheduler.scheduleNext(this)
                refreshProgress()
            }
        }
        btn(listCard, "কিউ মুছে ফেলুন", UiKit.BtnStyle.DANGER_SOFT) {
            if (queueEditBlocked()) return@btn
            confirm("পুরো কিউ মুছে যাবে। নিশ্চিত?") {
                QueueStore.clear(this)
                FollowUpScheduler.scheduleNext(this)
                refreshProgress()
            }
        }
        UiKit.divider(this, listCard)
        queueText = label(listCard, "", 13f, UiKit.TEXT_PRIMARY)

        // ============================================================ TAB 4: ডায়াল
        val dialCard = cardIcon(
            tabDial, "☎",
            "ডায়ালপ্যাড",
            "999/112 জরুরি, শর্টকোড, ল্যান্ডলাইন ও মোবাইল — যেকোনো নম্বরে কল যাবে।",
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        val displayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(4), 0, dp(12)) }
        }
        dialpadField = EditText(this).apply {
            hint = "নম্বর লিখুন…"
            setHintTextColor(UiKit.TEXT_MUTED)
            setTextColor(UiKit.TEXT_PRIMARY)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            inputType = InputType.TYPE_CLASS_PHONE
            background = UiKit.inputBackground(this@MainActivity)
            setPadding(dp(12), dp(14), dp(12), dp(14))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val backBtn = Button(this).apply {
            text = "⌫"
            textSize = 20f
            setTextColor(UiKit.TEXT_PRIMARY)
            stateListAnimator = null
            background = UiKit.rippleButton(
                UiKit.SURFACE_SUBTLE, Color.parseColor("#22000000"), dp(12).toFloat(),
                UiKit.BORDER, dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                setMargins(dp(8), 0, 0, 0)
            }
            setOnClickListener {
                val t = dialpadField.text.toString()
                if (t.isNotEmpty()) dialpadField.setText(t.dropLast(1))
            }
            setOnLongClickListener { dialpadField.setText(""); true }
        }
        displayRow.addView(dialpadField)
        displayRow.addView(backBtn)
        dialCard.addView(displayRow)

        val padRows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"),
            listOf("7", "8", "9"), listOf("*", "0", "#"))
        for (rowKeys in padRows) {
            val row = UiKit.buttonRow(this, dialCard)
            for (key in rowKeys) {
                val kBtn = Button(this).apply {
                    text = key
                    textSize = 22f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(UiKit.TEXT_PRIMARY)
                    stateListAnimator = null
                    background = UiKit.rippleButton(
                        UiKit.SURFACE_SUBTLE,
                        Color.parseColor("#2215803D"),
                        dp(16).toFloat(),
                        UiKit.BORDER,
                        dp(1)
                    )
                    layoutParams = LinearLayout.LayoutParams(0, dp(58), 1f).apply {
                        setMargins(dp(5), dp(5), dp(5), dp(5))
                    }
                    setOnClickListener { dialpadField.append(key) }
                }
                row.addView(kBtn)
            }
        }
        val callBtn = btn(dialCard, "📞   কল করুন", UiKit.BtnStyle.PRIMARY) {
            val dialNumber = dialpadField.text.toString()
            if (CallEngine.isEmergency(dialNumber)) {
                if (!CallEngine.placeManualCall(this, dialNumber)) {
                    toast("জরুরি কল শুরু করা যায়নি")
                }
                return@btn
            }
            if (!ensureCallPermissions()) return@btn
            if (ServiceState.running || CallEngine.busy) {
                toast("অটো কল চলছে — আগে বন্ধ করুন, তারপর ডায়াল করুন")
                return@btn
            }
            if (!CallEngine.placeManualCall(this, dialpadField.text.toString())) {
                toast("কল শুরু করা যায়নি — নম্বর দেখুন")
            }
        }
        (callBtn.layoutParams as LinearLayout.LayoutParams).apply {
            height = dp(54)
            setMargins(0, dp(12), 0, dp(4))
        }

        // ============================================================ TAB 5: আরও
        val serverCard = cardIcon(
            tabMore, "⇄",
            "সার্ভার অর্ডার অটো মোড",
            "pending/no_response অর্ডার এনে কল করে। অটো-কনফার্ম হয় না — শুধু ম্যানুয়াল বাটনে কনফার্ম।",
            UiKit.INFO_BG, UiKit.INFO_TEXT
        )
        serverUrlField = field(serverCard, "সার্ভার URL",
            Prefs.getString(this, Prefs.SERVER_URL, ServerClient.DEFAULT_BASE))
        apiKeyField = field(serverCard,
            if (SecureStore.hasApiKey(this)) "API key সেভ আছে (বদলাতে নতুনটা লিখুন)"
            else "API key (x-api-key)", password = true)
        btn(serverCard, "API key সেভ (এনক্রিপ্টেড)", UiKit.BtnStyle.TONAL) {
            ServerClient.validateBase(serverUrlField.text.toString().trim())?.let {
                toast(it); return@btn
            }
            val key = apiKeyField.text.toString().trim()
            if (key.isEmpty()) { toast("API key লিখুন"); return@btn }
            SecureStore.saveApiKey(this, key)
            Prefs.putString(this, Prefs.SERVER_URL, serverUrlField.text.toString().trim())
            apiKeyField.setText("")
            toast("API key সেভ হয়েছে")
            AppLog.add(this, "API key সেভ করা হয়েছে (এনক্রিপ্টেড)")
        }
        val srvRow = UiKit.buttonRow(this, serverCard)
        btn(srvRow, "▶ অটো শুরু", UiKit.BtnStyle.PRIMARY, weight = 1f) {
            if (!ensureCallPermissions()) return@btn
            if (!SecureStore.hasApiKey(this)) { toast("আগে API key সেভ করুন"); return@btn }
            Prefs.putString(this, Prefs.SERVER_URL, serverUrlField.text.toString().trim())
            AutoCallService.start(this, serverMode = true)
        }
        btn(srvRow, "⏹ বন্ধ", UiKit.BtnStyle.DANGER_SOFT, weight = 1f) {
            AutoCallService.sendAction(this, AutoCallService.ACTION_STOP)
        }
        btn(serverCard, "শেষ অর্ডার ম্যানুয়াল কনফার্ম", UiKit.BtnStyle.OUTLINE) { manualConfirm() }

        val geminiCard = cardIcon(
            tabMore, "✦",
            "Gemini AI ও বাল্ক API Key পুল",
            "একাধিক API key দিন — কোনোটিতে কোটা শেষ/429 হলে স্বয়ংক্রিয়ভাবে পরের key ও flash মডেলে চলে যাবে। সব key Keystore-এ এনক্রিপ্টেড থাকে।",
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        geminiKeyField = field(
            geminiCard,
            "এক বা একাধিক Gemini API key দিন\n(প্রতি লাইনে/কমায় ১টি; নামসহ: শপ১:AIza...)",
            multiline = true
        )
        geminiKeyField.minLines = 3
        val gKeyRow = UiKit.buttonRow(this, geminiCard)
        btn(gKeyRow, "+ পুলে যোগ করুন", UiKit.BtnStyle.PRIMARY, weight = 1f) {
            val raw = geminiKeyField.text.toString().trim()
            if (raw.isEmpty()) { toast("আগে এক বা একাধিক key লিখুন/পেস্ট করুন"); return@btn }
            val (added, invalid) = GeminiKeyPoolStore.addBulk(this, raw)
            geminiKeyField.setText("")
            toast("পুলে যোগ হয়েছে: ${added}টি · ভুল/ছোট: ${invalid}টি")
            AppLog.add(this, "Gemini বাল্ক key পুল: যোগ ${added}টি, বাদ ${invalid}টি")
            refreshGeminiKeys()
            refreshStatus()
        }
        btn(gKeyRow, "কুলডাউন রিসেট", UiKit.BtnStyle.TONAL, weight = 1f) {
            GeminiKeyPoolStore.resetCooldowns(this)
            refreshGeminiKeys()
            toast("সব key-এর cooldown রিসেট হয়েছে")
        }
        btn(geminiCard, "সব Gemini key মুছুন", UiKit.BtnStyle.DANGER_SOFT) {
            confirm("পুলে সেভ করা সব Gemini API key মুছে যাবে। নিশ্চিত?") {
                GeminiKeyPoolStore.clear(this)
                refreshGeminiKeys()
                refreshStatus()
                toast("সব Gemini key মুছে ফেলা হয়েছে")
            }
        }
        geminiKeysBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        geminiCard.addView(geminiKeysBox)
        UiKit.divider(this, geminiCard)
        btn(geminiCard, "↻ মডেলের তালিকা আনুন", UiKit.BtnStyle.OUTLINE) { fetchGeminiModels() }
        label(geminiCard, "স্ক্রিপ্ট / কথোপকথন মডেল:", 13f, UiKit.TEXT_MUTED)
        geminiTextModelSpinner = spinner(geminiCard, geminiTextModels, 0) { pos ->
            geminiTextModels.getOrNull(pos)?.let { Prefs.putString(this, Prefs.GEMINI_TEXT_MODEL, it) }
        }
        label(geminiCard, "Gemini TTS মডেল:", 13f, UiKit.TEXT_MUTED)
        geminiTtsModelSpinner = spinner(geminiCard, geminiTtsModels, 0) { pos ->
            geminiTtsModels.getOrNull(pos)?.let { Prefs.putString(this, Prefs.GEMINI_TTS_MODEL, it) }
        }
        label(geminiCard, "Gemini TTS ভয়েস:", 13f, UiKit.TEXT_MUTED)
        spinner(geminiCard, GeminiClient.TTS_VOICES,
            GeminiClient.TTS_VOICES.indexOf(
                Prefs.getString(this, Prefs.GEMINI_VOICE, "Kore")).coerceAtLeast(0)) { pos ->
            Prefs.putString(this, Prefs.GEMINI_VOICE, GeminiClient.TTS_VOICES[pos])
        }
        geminiTopicField = field(geminiCard, "স্ক্রিপ্টের বিষয় (যেমন: ঈদের অফার)")
        val gActRow = UiKit.buttonRow(this, geminiCard)
        btn(gActRow, "স্ক্রিপ্ট লিখুন", UiKit.BtnStyle.PRIMARY, weight = 1f) { geminiScript(improve = false) }
        btn(gActRow, "লেখা সুন্দর করুন", UiKit.BtnStyle.TONAL, weight = 1f) { geminiScript(improve = true) }
        btn(geminiCard, "✨ Gemini TTS ভয়েস বানিয়ে সেভ", UiKit.BtnStyle.PRIMARY) { geminiTts() }

        val aiIncomingCard = cardIcon(
            tabMore, "🤖",
            "ইনকামিং কল AI অ্যাসিস্ট্যান্ট (Gemini)",
            "কেউ কল করলে Gemini নিজে বাংলায় কথা বলবে ও সারাংশ রাখবে। (স্পিকার→মাইক ব্রিজ; ডিফল্ট ডায়ালার ও মাইক অনুমতি লাগবে।)",
            UiKit.CLONE_SOFT, UiKit.CLONE_TEXT
        )
        check(aiIncomingCard, "ইনকামিং কলে Gemini অ্যাসিস্ট্যান্ট চালু", Prefs.AI_INCOMING_ENABLED, false) { on ->
            if (on) {
                if (!GeminiKeyPoolStore.hasAnyEnabledKey(this)) {
                    toast("আগে উপরের Gemini কার্ডে API key যোগ করুন")
                }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AI_RECORD_AUDIO)
                }
            }
        }
        check(aiIncomingCard, "অটো-রিসিভ (অপেক্ষার পর AI নিজেই কল ধরবে)", Prefs.AI_AUTO_ANSWER, false)
        check(aiIncomingCard, "স্বয়ংক্রিয়ভাবে স্পিকার চালু রাখুন", Prefs.AI_AUTO_SPEAKER, true)
        check(aiIncomingCard, "শুধু নির্ধারিত সময়ে অটো-রিসিভ (Schedule)", Prefs.AI_SCHEDULE_ENABLED, false)
        val aiSchedRow = UiKit.buttonRow(this, aiIncomingCard)
        aiSchedStartField = field(
            aiSchedRow, "শুরু ঘণ্টা (0–23)",
            Prefs.getInt(this, Prefs.AI_SCHEDULE_START_HOUR, 21).toString(), weight = 1f
        ).apply { inputType = InputType.TYPE_CLASS_NUMBER }
        aiSchedEndField = field(
            aiSchedRow, "শেষ ঘণ্টা (0–23)",
            Prefs.getInt(this, Prefs.AI_SCHEDULE_END_HOUR, 9).toString(), weight = 1f
        ).apply { inputType = InputType.TYPE_CLASS_NUMBER }
        label(aiIncomingCard, "উদাহরণ: ২১ থেকে ৯ দিলে শুধু রাত ৯টা–সকাল ৯টা AI কল ধরবে।", 12f, UiKit.TEXT_MUTED)

        val aiNumRow = UiKit.buttonRow(this, aiIncomingCard)
        aiDelayField = field(
            aiNumRow, "অটো-রিসিভ (সে.)",
            Prefs.getInt(this, Prefs.AI_AUTO_ANSWER_DELAY_SEC, 3).toString(), weight = 1f
        ).apply { inputType = InputType.TYPE_CLASS_NUMBER }
        aiMaxTurnsField = field(
            aiNumRow, "সর্বোচ্চ টার্ন",
            Prefs.getInt(this, Prefs.AI_MAX_TURNS, 8).toString(), weight = 1f
        ).apply { inputType = InputType.TYPE_CLASS_NUMBER }
        aiTimeoutField = field(
            aiNumRow, "টাইমআউট (সে.)",
            Prefs.getInt(this, Prefs.AI_TIMEOUT_SEC, 8).toString(), weight = 1f
        ).apply { inputType = InputType.TYPE_CLASS_NUMBER }

        val initGap = Prefs.getInt(this, Prefs.AI_ECHO_GAP_MS, 450).coerceIn(250, 1000)
        aiEchoLabel = label(aiIncomingCard, "স্পিকার→মাইক ইকো বিরতি: ${initGap}ms", 13f, UiKit.TEXT_MUTED)
        aiIncomingCard.addView(SeekBar(this).apply {
            max = 750 // 250..1000
            progress = initGap - 250
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val ms = 250 + p
                    aiEchoLabel.text = "স্পিকার→মাইক ইকো বিরতি: ${ms}ms"
                    if (fromUser) Prefs.putInt(this@MainActivity, Prefs.AI_ECHO_GAP_MS, ms)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        val aiVoiceModes = listOf(
            "দ্রুত ফোনের বাংলা TTS (প্রস্তাবিত)",
            "Gemini AI ভয়েস (ফলাফল ধীর হতে পারে)",
            "ElevenLabs ক্লোন ভয়েস (ফলাফল ধীর হতে পারে)"
        )
        label(aiIncomingCard, "AI উত্তর দেওয়ার কণ্ঠ:", 13f, UiKit.TEXT_MUTED)
        val savedAiVoiceMode = Prefs.getString(this, Prefs.AI_VOICE_MODE, "DEVICE_TTS")
        val aiVoiceIdx = when (savedAiVoiceMode) {
            "GEMINI_TTS" -> 1
            "ELEVENLABS" -> 2
            else -> 0
        }
        spinner(aiIncomingCard, aiVoiceModes, aiVoiceIdx) { pos ->
            val mode = when (pos) {
                1 -> "GEMINI_TTS"
                2 -> "ELEVENLABS"
                else -> "DEVICE_TTS"
            }
            Prefs.putString(this, Prefs.AI_VOICE_MODE, mode)
            if (mode == "ELEVENLABS" &&
                (!SecureStore.hasElevenKey(this) || Prefs.getString(this, Prefs.ELEVEN_VOICE_ID, "").isBlank())) {
                toast("ElevenLabs কণ্ঠ চালু করতে 'ভয়েস' ট্যাবে API key ও Voice ID সেভ করুন")
            }
        }
        label(aiIncomingCard, "কল ধরেই যে স্বাগত কথা বলবে:", 13f, UiKit.TEXT_MUTED)
        aiGreetingField = field(
            aiIncomingCard, "স্বাগত বক্তব্য",
            Prefs.getString(this, Prefs.AI_GREETING, GeminiClient.DEFAULT_INCOMING_GREETING),
            multiline = true
        )
        label(aiIncomingCard, "Gemini-এর ভূমিকা ও নির্দেশনা:", 13f, UiKit.TEXT_MUTED)
        aiPromptField = field(
            aiIncomingCard, "যেমন: তুমি আমার দোকানের সহকারী...",
            Prefs.getString(this, Prefs.AI_SYSTEM_PROMPT, GeminiClient.DEFAULT_INCOMING_SYSTEM_PROMPT),
            multiline = true
        )
        label(aiIncomingCard, "নেট না থাকলে / ধীর হলে অফলাইন বার্তা:", 13f, UiKit.TEXT_MUTED)
        aiOfflineField = field(
            aiIncomingCard, "অফলাইন ফলব্যাক বার্তা",
            Prefs.getString(
                this, Prefs.AI_OFFLINE_MESSAGE,
                "দুঃখিত, এই মুহূর্তে ইন্টারনেট বা সার্ভার ধীর থাকায় উত্তর দিতে পারছি না। আপনার নম্বরটি রেখে দিলাম, দ্রুত কল ব্যাক করা হবে। ধন্যবাদ।"
            ),
            multiline = true
        )
        val aiBtnRow = UiKit.buttonRow(this, aiIncomingCard)
        btn(aiBtnRow, "সেটিংস সেভ", UiKit.BtnStyle.PRIMARY, weight = 1f) {
            val dSec = aiDelayField.text.toString().toIntOrNull()?.coerceIn(1, 20) ?: 3
            val mTurns = aiMaxTurnsField.text.toString().toIntOrNull()?.coerceIn(2, 20) ?: 8
            val tSec = aiTimeoutField.text.toString().toIntOrNull()?.coerceIn(4, 20) ?: 8
            val sHr = aiSchedStartField.text.toString().toIntOrNull()?.coerceIn(0, 23) ?: 21
            val eHr = aiSchedEndField.text.toString().toIntOrNull()?.coerceIn(0, 23) ?: 9
            Prefs.putInt(this, Prefs.AI_AUTO_ANSWER_DELAY_SEC, dSec)
            Prefs.putInt(this, Prefs.AI_MAX_TURNS, mTurns)
            Prefs.putInt(this, Prefs.AI_TIMEOUT_SEC, tSec)
            Prefs.putInt(this, Prefs.AI_SCHEDULE_START_HOUR, sHr)
            Prefs.putInt(this, Prefs.AI_SCHEDULE_END_HOUR, eHr)
            Prefs.putString(this, Prefs.AI_GREETING,
                aiGreetingField.text.toString().trim().ifBlank { GeminiClient.DEFAULT_INCOMING_GREETING })
            Prefs.putString(this, Prefs.AI_SYSTEM_PROMPT,
                aiPromptField.text.toString().trim().ifBlank { GeminiClient.DEFAULT_INCOMING_SYSTEM_PROMPT })
            Prefs.putString(this, Prefs.AI_OFFLINE_MESSAGE, aiOfflineField.text.toString().trim())
            aiDelayField.setText(dSec.toString())
            aiMaxTurnsField.setText(mTurns.toString())
            aiTimeoutField.setText(tSec.toString())
            aiSchedStartField.setText(sHr.toString())
            aiSchedEndField.setText(eHr.toString())
            toast("ইনকামিং AI সেটিংস সেভ হয়েছে")
            AppLog.add(this, "AI সেটিংস সেভ: অটো ${dSec}সে., টার্ন $mTurns, সময় $sHr–$eHr")
        }
        btn(aiBtnRow, "মাইক অনুমতি", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                toast("মাইক অনুমতি ইতিমধ্যেই দেওয়া আছে ✓")
            } else {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AI_RECORD_AUDIO)
            }
        }
        UiKit.divider(this, aiIncomingCard)
        label(aiIncomingCard, "VIP / জরুরি বাইপাস নম্বর (AI ধরবে না, সরাসরি রিং হবে):", 13f, UiKit.TEXT_MUTED)
        vipPasteField = field(aiIncomingCard, "VIP নম্বর (লাইন/কমা)")
        vipPasteField.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        val vipRow = UiKit.buttonRow(this, aiIncomingCard)
        btn(vipRow, "VIP যোগ", UiKit.BtnStyle.TONAL, weight = 1f) {
            val txt = vipPasteField.text.toString()
            if (txt.isBlank()) { toast("নম্বর লিখুন"); return@btn }
            val added = VipStore.addText(this, txt)
            vipPasteField.setText("")
            toast("VIP লিস্টে যোগ: ${added}টি")
            refreshVipStatus()
        }
        btn(vipRow, "দেখুন / মুছুন", UiKit.BtnStyle.OUTLINE, weight = 1f) { manageVipDialog() }
        vipStatusText = label(aiIncomingCard, "", 13f, UiKit.TEXT_MUTED)

        UiKit.divider(this, aiIncomingCard)
        val aiLogHead = UiKit.buttonRow(this, aiIncomingCard)
        label(aiLogHead, "সাম্প্রতিক AI কল সারাংশ:", 14f, UiKit.BRAND).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            typeface = Typeface.DEFAULT_BOLD
        }
        btn(aiLogHead, "মুছুন", UiKit.BtnStyle.DANGER_SOFT) {
            AiCallLogStore.clear(this)
            refreshAiCallLogs()
            toast("AI কল সারাংশ মুছে ফেলা হয়েছে")
        }
        aiLogsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        aiIncomingCard.addView(aiLogsBox)

        val dncCard = cardIcon(
            tabMore, "⊘",
            "Do Not Call (ব্লক লিস্ট) ও SMS",
            "ব্লক লিস্টের নম্বরে Bulk কিউ বা সার্ভার অটো কল যাবে না।",
            UiKit.DANGER_SOFT, UiKit.DANGER_TEXT
        )
        dncPasteField = field(dncCard, "ব্লক করার নম্বর (লাইন/কমা)")
        dncPasteField.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        val dncRow = UiKit.buttonRow(this, dncCard)
        btn(dncRow, "ব্লক লিস্টে যোগ", UiKit.BtnStyle.TONAL, weight = 1f) {
            val txt = dncPasteField.text.toString()
            if (txt.isBlank()) { toast("নম্বর লিখুন"); return@btn }
            val (added, invalid) = DncStore.addText(this, txt)
            dncPasteField.setText("")
            toast("ব্লক লিস্টে যোগ: ${added}টি · ভুল: ${invalid}টি")
            refreshDncStatus()
        }
        btn(dncRow, "দেখুন / মুছুন", UiKit.BtnStyle.OUTLINE, weight = 1f) { manageDncDialog() }
        dncStatusText = label(dncCard, "", 13f, UiKit.TEXT_MUTED)
        UiKit.divider(this, dncCard)
        label(dncCard, "এক-ট্যাপ বাংলা SMS ফলো-আপ টেমপ্লেট:", 13f, UiKit.TEXT_MUTED)
        smsTemplateField = field(dncCard, "SMS লেখা",
            Prefs.getString(this, Prefs.SMS_TEMPLATE,
                "আসসালামু আলাইকুম {name}। মুনসি স্টোর থেকে আপনার অর্ডার সম্পর্কে কল করেছিলাম। অনুগ্রহ করে সুবিধামতো এই নম্বরে কল করুন। ধন্যবাদ।"),
            multiline = true)
        btn(dncCard, "SMS টেমপ্লেট সেভ", UiKit.BtnStyle.TONAL) {
            Prefs.putString(this, Prefs.SMS_TEMPLATE, smsTemplateField.text.toString().trim())
            toast("SMS টেমপ্লেট সেভ হয়েছে")
        }

        val updCard = cardIcon(tabMore, "↻", "অটো আপডেট", null, UiKit.INFO_BG, UiKit.INFO_TEXT)
        updateText = label(
            updCard,
            "বর্তমান সংস্করণ: v${Updater.currentVersionName(this)} (code ${Updater.currentVersionCode(this)})" +
                " · আপডেট চেক হচ্ছে…",
            13f, UiKit.TEXT_SECONDARY
        )
        val updBtnRow = UiKit.buttonRow(this, updCard)
        btn(updBtnRow, "↻ আপডেট চেক", UiKit.BtnStyle.PRIMARY, weight = 1f) { checkUpdate(manual = true) }
        btn(updBtnRow, "GitHub রিলিজ পেজ", UiKit.BtnStyle.OUTLINE, weight = 1f) { Updater.openReleasesPage(this) }

        val logCard = cardIcon(tabMore, ">_", "লাইভ লগ", null, UiKit.PRIMARY_SOFT, UiKit.BRAND)
        val consoleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.rounded(UiKit.CONSOLE_BG, dp(12).toFloat())
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        logText = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(UiKit.CONSOLE_TEXT)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        consoleBox.addView(logText)
        logCard.addView(consoleBox)

        // ---------- Bottom Navigation Bar
        val navDivider = View(this).apply {
            setBackgroundColor(UiKit.BORDER)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
            )
        }
        shell.addView(navDivider)

        val bottomNav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(UiKit.SURFACE)
            setPadding(dp(6), dp(6), dp(6), dp(8))
            gravity = Gravity.CENTER_VERTICAL
            elevation = dp(4).toFloat()
        }
        val navSpecs = listOf("⌂\nহোম", "♪\nভয়েস", "≡\nকিউ", "☎\nডায়াল", "⋯\nআরও")
        tabButtons.clear()
        navSpecs.forEachIndexed { idx, labelTxt ->
            val tv = TextView(this).apply {
                text = labelTxt
                textSize = 12f
                gravity = Gravity.CENTER
                minHeight = dp(52)
                setPadding(dp(4), dp(7), dp(4), dp(7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                setOnClickListener { selectTab(idx) }
            }
            tabButtons.add(tv)
            bottomNav.addView(tv)
        }
        shell.addView(bottomNav)

        setContentView(shell)
        selectTab(0)
        handleDialIntent(intent)
        refreshRecordings()
        refreshVoiceList()
        refreshSpeedPitchLabels()
        refreshElevenStatus()
        refreshElevenToneLabels()
        refreshTemplateSpinner()
        refreshCampaignSpinner()
        refreshDncStatus()
        refreshVipStatus()
        refreshGeminiKeys()
        refreshSimList()
        refreshStatus()
        refreshProgress()
        refreshLog()
        refreshAiCallLogs()
        FollowUpScheduler.scheduleNext(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDialIntent(intent)
    }

    private fun handleDialIntent(intent: Intent?) {
        val data = intent?.data
        if (data != null && data.scheme == "tel") {
            val number = Uri.decode(data.schemeSpecificPart ?: "")
            handler.post {
                if (BdPhone.isValid(number)) {
                    if (::manualPhone.isInitialized) manualPhone.setText(number)
                } else {
                    // 999/শর্টকোড/ল্যান্ডলাইন: ডায়ালপ্যাডে বসে, bulk validation আটকাবে না
                    if (::dialpadField.isInitialized) {
                        dialpadField.setText(number)
                        selectTab(3)
                        toast("নম্বর ডায়ালপ্যাডে বসানো হয়েছে — কল বাটন চাপুন")
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppLog.addListener(logListener)
        IncomingAiAgent.addListener(aiLogListener)
        handler.post(ticker)
        refreshRecordings()
        refreshAiCallLogs()
        refreshSimList()
        val now = System.currentTimeMillis()
        val stale = lastUpdateCheckMs == 0L || lastUpdateCheckFailed || (now - lastUpdateCheckMs) > 10 * 60_000L
        val pending = pendingUpdate
        if (pending != null && !CallEngine.busy && !ServiceState.running &&
            shownDialogVersionCode != pending.versionCode) {
            handler.postDelayed({ showUpdateDialog(pending) }, 600)
        } else if (stale && !updateChecking) {
            handler.postDelayed({ checkUpdate(manual = false) }, 1_500)
        }
    }

    override fun onPause() {
        super.onPause()
        AppLog.removeListener(logListener)
        IncomingAiAgent.removeListener(aiLogListener)
        handler.removeCallbacks(ticker)
        Prefs.putString(this, Prefs.TEMPLATE, templateField.text.toString())
    }

    // ------------------------------------------------ অবস্থা/প্রগ্রেস

    private fun refreshStatus() {
        if (!::statusText.isInitialized) return
        val dialer = CallEngine.isDefaultDialer(this)
        val ttsOk = VoicePlayer.isBanglaReady()
        val tts = when {
            ttsOk -> "বাংলা TTS তৈরি"
            VoicePlayer.isReady() -> "বাংলা TTS ডেটা নেই"
            else -> "TTS তৈরি হচ্ছে…"
        }
        val perms = corePermissionsGranted()
        if (::pillDialer.isInitialized) {
            pillDialer.text = if (dialer) "ডায়ালার ✓" else "টাইমার মোড"
            pillDialer.background = UiKit.rounded(
                if (dialer) UiKit.PRIMARY_SOFT else UiKit.WARN_BG, dp(20).toFloat()
            )
            pillDialer.setTextColor(if (dialer) UiKit.PRIMARY_SOFT_TEXT else UiKit.WARN_TEXT)
        }
        if (::pillTts.isInitialized) {
            pillTts.text = if (ttsOk) "বাংলা TTS ✓" else "TTS ⚠"
            pillTts.background = UiKit.rounded(
                if (ttsOk) UiKit.PRIMARY_SOFT else UiKit.WARN_BG, dp(20).toFloat()
            )
            pillTts.setTextColor(if (ttsOk) UiKit.PRIMARY_SOFT_TEXT else UiKit.WARN_TEXT)
        }
        if (::pillPerms.isInitialized) {
            pillPerms.text = if (perms) "অনুমতি ✓" else "অনুমতি বাকি"
            pillPerms.background = UiKit.rounded(
                if (perms) UiKit.PRIMARY_SOFT else UiKit.DANGER_SOFT, dp(20).toFloat()
            )
            pillPerms.setTextColor(if (perms) UiKit.PRIMARY_SOFT_TEXT else UiKit.DANGER_TEXT)
        }
        if (::headerServicePill.isInitialized) {
            val (labelTxt, bg) = when {
                ServiceState.running && ServiceState.paused -> "● বিরতি" to Color.parseColor("#66F59E0B")
                ServiceState.running -> "● চলছে" to Color.parseColor("#6622C55E")
                else -> "● বন্ধ" to Color.parseColor("#2AFFFFFF")
            }
            headerServicePill.text = labelTxt
            headerServicePill.background = UiKit.rounded(bg, dp(20).toFloat())
        }
        statusText.text = "$tts · কল অবস্থা: ${CallEngine.statusText}"
        refreshDiagnostics()
    }

    private fun refreshDiagnostics() {
        if (!::diagBox.isInitialized) return
        diagBox.removeAllViews()
        val dialerOk = CallEngine.isDefaultDialer(this)
        val micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val nm = getSystemService(NotificationManager::class.java)
        val fsiOk = Build.VERSION.SDK_INT < 34 || nm?.canUseFullScreenIntent() == true
        val pm = getSystemService(PowerManager::class.java)
        val batOk = pm?.isIgnoringBatteryOptimizations(packageName) == true
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val netOk = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val keyCount = GeminiKeyPoolStore.list(this).count { it.enabled }

        fun row(ok: Boolean, text: String, fixLabel: String? = null, onFix: (() -> Unit)? = null) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, dp(4))
            }
            r.addView(TextView(this).apply {
                this.text = if (ok) "✓" else "!"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (ok) UiKit.PRIMARY_SOFT_TEXT else UiKit.WARN_TEXT)
                background = UiKit.rounded(
                    if (ok) UiKit.PRIMARY_SOFT else UiKit.WARN_BG,
                    dp(12).toFloat(),
                    if (ok) Color.TRANSPARENT else UiKit.WARN_BORDER,
                    if (ok) 0 else dp(1)
                )
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                    setMargins(0, 0, dp(10), 0)
                }
            })
            r.addView(TextView(this).apply {
                this.text = text
                textSize = 13f
                setTextColor(if (ok) UiKit.TEXT_PRIMARY else UiKit.WARN_TEXT)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (!ok && fixLabel != null && onFix != null) {
                btn(r, fixLabel, UiKit.BtnStyle.OUTLINE) { onFix() }.apply {
                    textSize = 11f
                    minHeight = dp(38)
                    minimumHeight = dp(38)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                }
            }
            diagBox.addView(r)
        }
        row(dialerOk, if (dialerOk) "ডিফল্ট ডায়ালার সেট আছে" else "ডিফল্ট ডায়ালার সেট নেই", "সেট করুন") { requestDialerRole() }
        row(micOk, if (micOk) "মাইক অনুমতি চালু আছে" else "মাইক অনুমতি নেই (AI শুনতে পারবে না)", "অনুমতি") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AI_RECORD_AUDIO)
        }
        row(fsiOk, if (fsiOk) "লক-স্ক্রিন কল UI চালু" else "ফুল-স্ক্রিন কল UI বন্ধ", "চালু করুন") { requestFullScreenIntent() }
        row(batOk, if (batOk) "ব্যাটারি ছাড় চালু আছে" else "ব্যাটারি সীমাবদ্ধ (লক অবস্থায় বন্ধ হতে পারে)", "ছাড় দিন") { requestBatteryExemption() }
        row(netOk, if (netOk) "ইন্টারনেট সংযোগ ঠিক আছে" else "ইন্টারনেট নেই (AI অফলাইন ফলব্যাক চলবে)")
        row(keyCount > 0, if (keyCount > 0) "Gemini API Key সক্রিয়: ${keyCount}টি" else "Gemini API Key নেই (পুলে যোগ করুন)", "যোগ") { selectTab(4) }
    }

    private fun refreshProgress() {
        if (!::progressText.isInitialized) return
        val entries = QueueStore.load(this)
        val st = QueueStats.of(entries)
        val snap = DailyStats.snapshot(this)
        val maxRounds = Prefs.getInt(this, Prefs.FOLLOWUP_ROUNDS, 1)
        val scheduled = entries.filter {
            it.followUpAtMs > 0 && it.followUpRoundsDone < maxRounds
        }
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        val nextDue = FollowUp.nextDueMs(entries, maxRounds)
        val service = when {
            ServiceState.running && ServiceState.paused -> "বিরতিতে"
            ServiceState.running -> "চলছে (${ServiceState.mode})"
            else -> "বন্ধ"
        }
        if (::kpiCalls.isInitialized) {
            kpiCalls.text = Scripts.banglaDigits(snap.calls.toString())
            kpiAnswered.text = Scripts.banglaDigits(snap.answered.toString())
            kpiMinutes.text = Scripts.banglaDigits(((snap.durationSec + 59) / 60).toString())
            kpiRemaining.text = Scripts.banglaDigits(st.remaining.toString())
        }
        if (::bulkProgressBar.isInitialized) {
            bulkProgressBar.progress = if (st.total > 0) (st.done * 100 / st.total).coerceIn(0, 100) else 0
        }
        if (::dailyStatsText.isInitialized) {
            dailyStatsText.text = DailyStats.summaryBn(this)
        }
        progressText.text =
            "মোট ${st.total} · হয়েছে ${st.done} · উত্তর ${st.answered} · " +
            "নেই ${st.noAnswer} · ব্যস্ত ${st.busy} · কেটেছে ${st.rejected} · " +
            "ব্যর্থ ${st.failed} · বাকি ${st.remaining}\n" +
            QueueStats.estimateText(st.remaining, Prefs.getInt(this, Prefs.DELAY_SEC, 10)) +
            " · সার্ভিস: $service\n" +
            "ফলো-আপ নির্ধারিত: ${scheduled.size}টি" +
            if (nextDue != null) " · পরেরটা ${fmt.format(Date(nextDue))}" else ""
        val shown = if (queueFilter == null) entries
                    else entries.filter { it.status == queueFilter }
        val lines = shown.take(100).map { e ->
            val follow = if (e.followUpAtMs > 0 && e.followUpRoundsDone < maxRounds)
                " · আবার ${fmt.format(Date(e.followUpAtMs))}" else ""
            val dur = if (e.durationSec > 0) " · ${e.durationSec}s" else ""
            val last = if (e.lastCallAtMs > 0) " · ${fmt.format(Date(e.lastCallAtMs))}" else ""
            "• ${e.name.ifBlank { "-" }}  ${e.phone} — ${statusBn(e.status)}" +
                " (${e.attempts})$dur$last$follow"
        }
        queueText.text = when {
            entries.isEmpty() -> "কিউ খালি — উপরে নম্বর পেস্ট করুন বা CSV যোগ করুন"
            shown.isEmpty() -> "এই ফিল্টারে কোনো নম্বর নেই"
            else -> lines.joinToString("\n") +
                if (shown.size > 100) "\n… আরও ${shown.size - 100}টি" else ""
        }
    }

    private fun statusBn(s: EntryStatus): String = when (s) {
        EntryStatus.PENDING -> "বাকি"
        EntryStatus.CALLING -> "কল চলছে"
        EntryStatus.ANSWERED -> "উত্তর পেয়েছে"
        EntryStatus.NO_ANSWER -> "উত্তর নেই"
        EntryStatus.FAILED -> "ব্যর্থ"
        EntryStatus.BUSY -> "ব্যস্ত"
        EntryStatus.REJECTED -> "কেটে দিয়েছে"
        EntryStatus.UNKNOWN -> "জানা যায়নি (টাইমার মোড, নিশ্চিত নয়)"
    }

    private fun refreshLog() {
        if (::logText.isInitialized) logText.text = AppLog.text()
    }

    private fun refreshSpeedPitchLabels() {
        if (::speedLabel.isInitialized) {
            speedLabel.text = "গতি (speed): ${Prefs.getInt(this, Prefs.TTS_SPEED, 95)}%"
        }
        if (::pitchLabel.isInitialized) {
            pitchLabel.text = "পিচ (pitch): ${Prefs.getInt(this, Prefs.TTS_PITCH, 100)}%"
        }
    }

    private fun seekListener(onChange: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
            onChange(progress)
        }
        override fun onStartTrackingTouch(sb: SeekBar?) {}
        override fun onStopTrackingTouch(sb: SeekBar?) {}
    }

    // ------------------------------------------------ অনুমতি/সেটআপ

    private fun corePermissions(): List<String> {
        val list = mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS
        )
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        return list
    }

    private fun corePermissionsGranted(): Boolean =
        corePermissions().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun requestCorePermissions() {
        requestPermissions(corePermissions().toTypedArray(), REQ_PERMS)
    }

    private fun ensureCallPermissions(): Boolean {
        if (corePermissionsGranted()) return true
        toast("আগে অনুমতি দিন")
        requestCorePermissions()
        return false
    }

    private fun requestDialerRole() {
        if (CallEngine.isDefaultDialer(this)) {
            toast("ইতিমধ্যে এই অ্যাপই ডিফল্ট ডায়ালার")
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val rm = getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                    startActivityForResult(
                        rm.createRequestRoleIntent(RoleManager.ROLE_DIALER), REQ_DIALER_ROLE)
                    return
                }
            }
            val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
            startActivity(intent)
        } catch (e: Exception) {
            toast("ডিফল্ট ডায়ালার সেটিংস খোলা যায়নি: ${e.message}")
        }
    }

    private fun requestBatteryExemption() {
        try {
            val pm = getSystemService(PowerManager::class.java)
            if (pm?.isIgnoringBatteryOptimizations(packageName) == true) {
                toast("ইতিমধ্যে ব্যাটারি স্লিপ থেকে বাদ আছে")
                return
            }
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            toast("সেটিংস খোলা যায়নি। Samsung: সেটিংস → ব্যাটারি → ব্যাকগ্রাউন্ড ব্যবহারের সীমা → " +
                "Sleeping apps থেকে এই অ্যাপ বাদ দিন")
        }
    }

    private fun requestExactAlarm() {
        if (Build.VERSION.SDK_INT >= 31) {
            val am = getSystemService(android.app.AlarmManager::class.java)
            if (am?.canScheduleExactAlarms() == true) {
                toast("exact alarm অনুমতি ইতিমধ্যে আছে")
                return
            }
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) { toast("সেটিংস খোলা যায়নি") }
        } else toast("এই Android-এ exact alarm অনুমতি লাগে না")
    }

    private fun requestFullScreenIntent() {
        if (Build.VERSION.SDK_INT >= 34) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm?.canUseFullScreenIntent() == true) {
                toast("পুরো স্ক্রিন অনুমতি ইতিমধ্যে আছে")
                return
            }
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) { toast("সেটিংস খোলা যায়নি") }
        } else toast("এই Android-এ আলাদা অনুমতি লাগে না")
    }

    private fun refreshSimList() {
        if (!::simSpinner.isInitialized) return
        val accounts = CallEngine.simAccounts(this)
        if (accounts.map { it.second } == simHandles.map { it.second }) return
        simHandles = accounts
        val items = listOf("অটো (সিস্টেম বাছবে)") + accounts.map { it.second }
        simSpinner.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        val savedId = Prefs.getString(this, Prefs.SIM_ID, "")
        val idx = accounts.indexOfFirst { it.first.id == savedId }
        simSpinner.setSelection(if (idx >= 0) idx + 1 else 0)
    }

    // ------------------------------------------------ ম্যানুয়াল কল/প্রিভিউ

    private fun currentVoice(textForTts: String): VoiceSource {
        val source = Prefs.getString(this, Prefs.VOICE_SOURCE, "TTS")
        if (source == "HYBRID") {
            val rec = Recordings.selected(this)
            if (rec != null) {
                val greetTpl = Prefs.getString(this, Prefs.HYBRID_GREETING, "{greeting} {name}।")
                val greeting = Scripts.render(greetTpl, name = "")
                return VoiceSource.Hybrid(greeting, Recordings.file(this, rec), rec.name)
            }
            toast("হাইব্রিডের জন্য রেকর্ডিং বাছা নেই — TTS দিয়ে চলবে")
        }
        if (source == "REC" || source == "AI") {
            val rec = Recordings.selected(this)
            if (rec != null) return VoiceSource.Rec(Recordings.file(this, rec), rec.name)
            toast("রেকর্ডিং বাছা নেই — TTS দিয়ে চলবে")
        }
        return VoiceSource.Tts(textForTts)
    }

    private fun previewVoice(text: String) {
        if (CallEngine.busy || VoicePlayer.callPlaying) {
            toast("কল চলছে — preview এখন বাজানো যাবে না")
            return
        }
        if (text.length > 600) { toast("লেখা বেশি লম্বা (সর্বোচ্চ ৬০০ অক্ষর)"); return }
        val voice = currentVoice(Scripts.render(text, name = ""))
        VoicePlayer.playPreview(this, voice, Prefs.getBool(this, Prefs.BOOST, false),
            done = { toast("প্রিভিউ শেষ") },
            error = { toast(it) })
    }

    private fun manualCall() {
        if (!ensureCallPermissions()) return
        val phone = manualPhone.text.toString().trim()
        when (val r = BdPhone.validate(phone)) {
            is PhoneResult.Bad -> { toast(r.reasonBn); return }
            is PhoneResult.Ok -> {}
        }
        if (CallEngine.busy || ServiceState.running) {
            toast("অটো কিউ/আগের কল চলছে — আগে বন্ধ করুন")
            return
        }
        CallEngine.start(
            this,
            CallSession(
                phone = phone,
                displayName = phone,
                voice = currentVoice(Scripts.render(manualMessage.text.toString(), name = "")),
                repeat = Prefs.getInt(this, Prefs.REPEAT, 2),
                boost = Prefs.getBool(this, Prefs.BOOST, false),
                tag = "manual"
            ) { outcome ->
                handler.post {
                    if (outcome.result != CallResult.CANCELLED) {
                        DailyStats.record(this, outcome.result == CallResult.ANSWERED, outcome.durationSec)
                    }
                    toast("টেস্ট কল: ${outcome.result} — ${outcome.note}" +
                        if (outcome.durationSec > 0) " (${outcome.durationSec} সেকেন্ড)" else "")
                    refreshStatus()
                    refreshProgress()
                }
            }
        )
    }

    // ------------------------------------------------ রেকর্ডিং

    private fun toggleRecording() {
        if (recorder != null) { stopRecording(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
            return
        }
        startRecording()
    }

    private fun startRecording() {
        val id = "rec_${System.currentTimeMillis()}"
        val file = File(Recordings.dir(this), "$id.m4a")
        try {
            val mr = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(96_000)
            mr.setAudioSamplingRate(44_100)
            mr.setOutputFile(file.absolutePath)
            mr.setMaxDuration(60_000)
            mr.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    handler.post {
                        toast("রেকর্ডিং ৬০ সেকেন্ডে থামানো হয়েছে (সীমা)")
                        stopRecording()
                    }
                }
            }
            mr.prepare()
            mr.start()
            recorder = mr
            recordingFile = file
            recordingStartedAt = System.currentTimeMillis()
            recordBtn.text = "⏹ রেকর্ড বন্ধ করুন"
            AppLog.add(this, "রেকর্ডিং শুরু")
        } catch (e: Exception) {
            toast("রেকর্ড শুরু করা যায়নি: ${e.message}")
            recorder = null
        }
    }

    private fun stopRecording() {
        val mr = recorder ?: return
        recorder = null
        recordBtn.text = "🎙 রেকর্ড শুরু"
        val file = recordingFile
        try {
            mr.stop()
        } catch (e: Exception) {
            toast("রেকর্ডিং খুব ছোট ছিল, সেভ হয়নি")
            file?.delete()
            try { mr.release() } catch (e2: Exception) {}
            return
        }
        try { mr.release() } catch (e: Exception) {}
        if (file == null || !file.exists() || file.length() == 0L) {
            toast("রেকর্ডিং সেভ হয়নি")
            return
        }
        val secs = (System.currentTimeMillis() - recordingStartedAt) / 1000
        val name = recordNameField.text.toString().trim()
            .ifBlank { "রেকর্ডিং ${SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())}" }
        val rec = Recording(
            id = file.nameWithoutExtension, name = name, fileName = file.name,
            source = "recorded", createdAtMs = System.currentTimeMillis()
        )
        Recordings.add(this, rec)
        Prefs.putString(this, Prefs.RECORDING_ID, rec.id)
        AppLog.add(this, "রেকর্ডিং সেভ: $name (${secs} সেকেন্ড)")
        toast("রেকর্ডিং সেভ হয়েছে")
        refreshRecordings()
    }

    private fun refreshRecordings() {
        if (!::recordingsBox.isInitialized) return
        recordingsBox.removeAllViews()
        val items = Recordings.list(this)
        if (items.isEmpty()) {
            label(recordingsBox, "কোনো রেকর্ডিং/AI ভয়েস সেভ নেই — উপরে রেকর্ড বা ইমপোর্ট করুন।", 13f, UiKit.TEXT_MUTED)
            return
        }
        val selectedId = Prefs.getString(this, Prefs.RECORDING_ID, "")
        for (rec in items) {
            val isSelected = rec.id == selectedId
            val durSec = VoicePlayer.durationMs(
                VoiceSource.Rec(Recordings.file(this, rec), rec.name)) / 1000
            val (sourceBn, badgeBg, badgeFg) = when (rec.source) {
                "elevenlabs" -> Triple("ক্লোন AI", UiKit.CLONE_SOFT, UiKit.CLONE_TEXT)
                "gemini-tts" -> Triple("Gemini AI", UiKit.TEAL_SOFT, UiKit.TEAL)
                "ai-tts" -> Triple("AI ভয়েস", UiKit.INFO_BG, UiKit.INFO_TEXT)
                "imported" -> Triple("ইমপোর্ট", UiKit.PRIMARY_SOFT, UiKit.PRIMARY_SOFT_TEXT)
                else -> Triple("রেকর্ড", UiKit.PRIMARY_SOFT, UiKit.PRIMARY_SOFT_TEXT)
            }
            val itemBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = UiKit.rounded(
                    if (isSelected) UiKit.PRIMARY_SOFT else UiKit.SURFACE_SUBTLE,
                    dp(14).toFloat(),
                    if (isSelected) UiKit.PRIMARY else UiKit.BORDER,
                    dp(1)
                )
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dp(4), 0, dp(6)) }
            }
            val titleRow = UiKit.flowRow(this, itemBox)
            titleRow.addView(TextView(this).apply {
                text = (if (isSelected) "✓ " else "") + rec.name
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isSelected) UiKit.BRAND else UiKit.TEXT_PRIMARY)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            titleRow.addView(UiKit.pill(this, "$sourceBn · ${durSec}s",
                bgColor = if (isSelected) UiKit.SURFACE else badgeBg,
                textColor = badgeFg))
            if (rec.text.isNotBlank()) {
                label(itemBox, rec.text.take(120), 12f, UiKit.TEXT_MUTED)
            }
            val row = UiKit.buttonRow(this, itemBox)
            btn(row, "▶ শুনুন", UiKit.BtnStyle.OUTLINE, weight = 1f) {
                VoicePlayer.playPreview(this,
                    VoiceSource.Rec(Recordings.file(this, rec), rec.name),
                    Prefs.getBool(this, Prefs.BOOST, false),
                    done = {}, error = { toast(it) })
            }
            btn(row, if (isSelected) "বাছা আছে" else "ব্যবহার",
                if (isSelected) UiKit.BtnStyle.PRIMARY else UiKit.BtnStyle.TONAL, weight = 1f) {
                Prefs.putString(this, Prefs.RECORDING_ID, rec.id)
                Prefs.putString(this, Prefs.VOICE_SOURCE,
                    if (rec.source == "ai-tts" || rec.source == "gemini-tts" || rec.source == "elevenlabs") "AI" else "REC")
                toast("বাছা হয়েছে: ${rec.name}")
                refreshRecordings()
            }
            btn(row, "মুছুন", UiKit.BtnStyle.DANGER_SOFT, weight = 1f) {
                confirm("'${rec.name}' মুছে যাবে। নিশ্চিত?") {
                    Recordings.delete(this, rec)
                    refreshRecordings()
                }
            }
            if ((rec.source == "ai-tts" || rec.source == "gemini-tts" || rec.source == "elevenlabs") && rec.text.isNotBlank()) {
                btn(itemBox, "✎ লেখা স্টুডিওতে আবার ব্যবহার", UiKit.BtnStyle.OUTLINE) {
                    studioText.setText(rec.text)
                    toast("লেখা স্টুডিওতে বসানো হয়েছে")
                }
            }
            recordingsBox.addView(itemBox)
        }
    }

    // ------------------------------------------------ TTS স্টুডিও

    private fun refreshVoiceList() {
        if (!::voiceSpinner.isInitialized) return
        VoicePlayer.initTts(this) {
            handler.post {
                val voices = VoicePlayer.listVoices()
                val items = listOf("ডিফল্ট বাংলা ভয়েস") + voices.map {
                    "${it.name} · ${it.lang} · ${it.gender}" +
                        if (it.network) " · নেট লাগবে" else ""
                }
                voiceSpinner.adapter =
                    ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
                val saved = Prefs.getString(this, Prefs.TTS_VOICE, "")
                val idx = voices.indexOfFirst { it.name == saved }
                voiceSpinner.setSelection(if (idx >= 0) idx + 1 else 0)
                if (voices.none { it.lang.startsWith("bn") }) {
                    AppLog.add(this, "ফোনের TTS-এ বাংলা ভয়েস পাওয়া যায়নি — বাংলা ডেটা নামান")
                }
                refreshStatus()
            }
        }
    }

    private fun generateAiVoice() {
        val text = studioText.text.toString().trim()
        if (text.isEmpty()) { toast("আগে লেখা লিখুন"); return }
        val id = "ai_${System.currentTimeMillis()}"
        val file = File(Recordings.dir(this), "$id.wav")
        toast("AI ভয়েস বানানো হচ্ছে…")
        VoicePlayer.synthesizeToFile(this, text, file) { ok, msg ->
            handler.post {
                if (!ok || !file.exists() || file.length() == 0L) {
                    toast(msg)
                    file.delete()
                    return@post
                }
                val rec = Recording(
                    id = id,
                    name = text.take(40),
                    fileName = file.name,
                    source = "ai-tts",
                    createdAtMs = System.currentTimeMillis(),
                    text = text,
                    voiceName = Prefs.getString(this, Prefs.TTS_VOICE, ""),
                    speed = Prefs.getInt(this, Prefs.TTS_SPEED, 95) / 100f,
                    pitch = Prefs.getInt(this, Prefs.TTS_PITCH, 100) / 100f
                )
                Recordings.add(this, rec)
                Prefs.putString(this, Prefs.RECORDING_ID, rec.id)
                Prefs.putString(this, Prefs.VOICE_SOURCE, "AI")
                AppLog.add(this, "AI ভয়েস সেভ হয়েছে: ${rec.name}")
                toast("AI ভয়েস সেভ হয়েছে — কলে ব্যবহারের জন্য বাছা হয়েছে")
                refreshRecordings()
            }
        }
    }

    // ------------------------------------------------ ইমপোর্ট/এক্সপোর্ট

    private fun queueEditBlocked(): Boolean {
        if (ServiceState.running) {
            toast("কিউ চলছে — আগে বিরতি/বন্ধ করুন, তারপর বদলান")
            return true
        }
        return false
    }

    private fun importText(text: String) {
        if (queueEditBlocked()) return
        if (text.isBlank()) { toast("তালিকা খালি"); return }
        val entries = QueueStore.load(this)
        val existing = entries.map { it.phone }.toSet()
        val result = Importer.parse(text, existing)
        val (kept, dncSkipped) = DncLogic.filterOut(result.entries, DncStore.load(this))
        entries.addAll(kept)
        QueueStore.save(this)
        val invalidPreview = result.invalid.take(10).joinToString("\n")
        importInfo.text = "যোগ হয়েছে: ${kept.size}টি · " +
            "ডুপ্লিকেট বাদ: ${result.duplicates}টি · " +
            (if (dncSkipped > 0) "ব্লক লিস্ট বাদ: ${dncSkipped}টি · " else "") +
            "ভুল: ${result.invalid.size}টি" +
            if (invalidPreview.isNotEmpty()) "\nভুলগুলো:\n$invalidPreview" else ""
        AppLog.add(this, "ইমপোর্ট: ${kept.size}টি যোগ, " +
            "${result.duplicates} ডুপ্লিকেট, $dncSkipped DNC বাদ, ${result.invalid.size} ভুল")
        refreshProgress()
    }

    // ------------------------------------------------ টেমপ্লেট, DNC ও SMS সাহায্য

    private fun refreshTemplateSpinner() {
        if (!::templateSpinner.isInitialized) return
        val items = listOf("টেমপ্লেট বাছুন") + TemplateStore.all(this).map {
            (if (it.builtIn) "★ " else "✎ ") + it.title
        }
        templateSpinner.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        templateSpinner.setSelection(0, false)
    }

    private fun saveCustomTemplateDialog() {
        val body = templateField.text.toString().trim()
        if (body.isEmpty()) { toast("আগে টেমপ্লেটের লেখা লিখুন"); return }
        val input = EditText(this).apply { hint = "টেমপ্লেটের নাম (যেমন: ঈদ অফার)" }
        AlertDialog.Builder(this)
            .setTitle("কাস্টম টেমপ্লেট সংরক্ষণ")
            .setView(input)
            .setPositiveButton("সেভ") { _, _ ->
                val title = input.text.toString().trim()
                if (title.isEmpty()) { toast("নাম লিখুন"); return@setPositiveButton }
                TemplateStore.addCustom(this, title, body)
                refreshTemplateSpinner()
                toast("টেমপ্লেট সংরক্ষিত: $title")
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun deleteCustomTemplateDialog() {
        val customs = TemplateStore.customList(this)
        if (customs.isEmpty()) { toast("কোনো কাস্টম টেমপ্লেট নেই"); return }
        val titles = customs.map { it.title }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("কোন টেমপ্লেট মুছবেন?")
            .setItems(titles) { _, which ->
                val tpl = customs[which]
                TemplateStore.deleteCustom(this, tpl.id)
                refreshTemplateSpinner()
                toast("মুছে ফেলা হয়েছে: ${tpl.title}")
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun refreshDncStatus() {
        if (!::dncStatusText.isInitialized) return
        val list = DncStore.load(this)
        dncStatusText.text = if (list.isEmpty()) "ব্লক লিস্ট খালি"
        else "ব্লক লিস্টে মোট ${list.size}টি নম্বর আছে"
    }

    private fun manageDncDialog() {
        val list = DncStore.load(this).toList()
        if (list.isEmpty()) { toast("ব্লক লিস্ট খালি"); return }
        AlertDialog.Builder(this)
            .setTitle("ব্লক লিস্ট (${list.size}টি) — বাদ দিতে ট্যাপ করুন")
            .setItems(list.toTypedArray()) { _, which ->
                val phone = list[which]
                DncStore.remove(this, phone)
                refreshDncStatus()
                toast("ব্লক লিস্ট থেকে বাদ: $phone")
            }
            .setNeutralButton("সব মুছুন") { _, _ ->
                DncStore.clear(this)
                refreshDncStatus()
                toast("ব্লক লিস্ট পরিষ্কার করা হয়েছে")
            }
            .setNegativeButton("বন্ধ", null)
            .show()
    }

    private fun openSmsApp(rawPhone: String, name: String) {
        val phoneOk = BdPhone.validate(rawPhone) as? PhoneResult.Ok
        if (phoneOk == null) { toast("সঠিক বাংলাদেশি মোবাইল নম্বর দিন"); return }
        val tpl = Prefs.getString(
            this, Prefs.SMS_TEMPLATE,
            "আসসালামু আলাইকুম {name}। মুনসি স্টোর থেকে আপনার অর্ডার সম্পর্কে কল করেছিলাম। অনুগ্রহ করে সুবিধামতো এই নম্বরে কল করুন। ধন্যবাদ।"
        )
        val body = Scripts.render(tpl, name = name, number = phoneOk.local)
        try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${phoneOk.local}")).apply {
                putExtra("sms_body", body)
            }
            startActivity(intent)
        } catch (e: Exception) {
            toast("SMS অ্যাপ খোলা যায়নি: ${e.message}")
        }
    }

    private fun pickUnansweredForSms() {
        val targets = QueueStore.load(this).filter {
            it.status == EntryStatus.NO_ANSWER || it.status == EntryStatus.BUSY ||
                it.status == EntryStatus.REJECTED || it.status == EntryStatus.FAILED
        }
        if (targets.isEmpty()) { toast("উত্তর না পাওয়া/ব্যস্ত নম্বর নেই"); return }
        val shown = targets.take(50)
        val labels = shown.map { "${it.name.ifBlank { "-" }} · ${it.phone} (${statusBn(it.status)})" }
            .toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("SMS পাঠাতে নম্বর বাছুন")
            .setItems(labels) { _, which ->
                val e = shown[which]
                openSmsApp(e.phone, e.name)
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun shareCsv() {
        val entries = QueueStore.load(this)
        if (entries.isEmpty()) { toast("কিউ খালি"); return }
        try {
            val dir = File(cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "sim-voice-call-results.csv")
            file.writeText(QueueStats.toCsv(entries), Charsets.UTF_8)
            val uri = Uri.parse("content://com.farid.simvoicecall.share/${file.name}")
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "রেজাল্ট CSV শেয়ার"))
        } catch (e: Exception) {
            toast("শেয়ার করা যায়নি: ${e.message}")
        }
    }

    private fun manualConfirm() {
        val orderId = Prefs.getString(this, Prefs.LAST_ORDER_ID, "")
        if (orderId.isEmpty()) { toast("শেষ অর্ডার নেই"); return }
        val answered = Prefs.getBool(this, Prefs.LAST_ORDER_ANSWERED, false)
        confirm("অর্ডার #$orderId সার্ভারে কনফার্ম করা হবে" +
            if (!answered) " (শেষ কল উত্তর পায়নি — তবু কনফার্ম করবেন?)" else "") {
            Thread {
                try {
                    ServerClient.confirmOrder(
                        Prefs.getString(this, Prefs.SERVER_URL, ServerClient.DEFAULT_BASE),
                        SecureStore.apiKey(this), orderId)
                    handler.post {
                        toast("অর্ডার #$orderId কনফার্ম হয়েছে")
                        AppLog.add(this, "ম্যানুয়াল কনফার্ম: অর্ডার #$orderId")
                    }
                } catch (e: Exception) {
                    handler.post { toast("কনফার্ম হয়নি: ${e.message}") }
                }
            }.start()
        }
    }

    private fun shareUnifiedCsv() {
        val outgoing = QueueStore.load(this)
        val aiRows = AiCallLogStore.list(this).map {
            UnifiedAiRow(
                callerName = it.callerName,
                callerNumber = it.callerNumber,
                durationSec = it.durationSec,
                turns = it.turns,
                orderOrTopic = it.orderOrTopic,
                callbackNeeded = it.callbackNeeded,
                startedAtMs = it.startedAtMs,
                summary = it.summary
            )
        }
        if (outgoing.isEmpty() && aiRows.isEmpty()) {
            toast("এক্সপোর্ট করার মতো কোনো কল রেকর্ড নেই")
            return
        }
        try {
            val dir = File(cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "sim-voice-call-unified-report.csv")
            file.writeText(UnifiedReportCsv.build(outgoing, aiRows), Charsets.UTF_8)
            val uri = Uri.parse("content://com.farid.simvoicecall.share/${file.name}")
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "একীভূত রিপোর্ট CSV শেয়ার"))
        } catch (e: Exception) {
            toast("শেয়ার করা যায়নি: ${e.message}")
        }
    }

    // ------------------------------------------------ Gemini (বাল্ক key পুল + ফলব্যাক)

    private fun refreshGeminiKeys() {
        if (!::geminiKeysBox.isInitialized) return
        geminiKeysBox.removeAllViews()
        val items = GeminiKeyPoolStore.list(this)
        if (items.isEmpty()) {
            label(geminiKeysBox, "পুলে কোনো Gemini API key নেই। উপরে এক বা একাধিক key যোগ করুন।", 13f, UiKit.TEXT_MUTED)
            return
        }
        val now = System.currentTimeMillis()
        label(geminiKeysBox, "সংরক্ষিত API key সমূহ (${items.size}টি · সক্রিয় ${items.count { it.enabled }}টি):", 13f, UiKit.BRAND)
        items.forEach { item ->
            val cooling = item.cooldownUntilMs > now
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = UiKit.rounded(
                    if (cooling) UiKit.WARN_BG else UiKit.SURFACE_SUBTLE,
                    dp(10).toFloat(), UiKit.BORDER, dp(1)
                )
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dp(3), 0, dp(3)) }
            }
            val cb = CheckBox(this).apply {
                isChecked = item.enabled
                setOnCheckedChangeListener { _, checked ->
                    GeminiKeyPoolStore.toggle(this@MainActivity, item.id, checked)
                    refreshStatus()
                }
            }
            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            infoCol.addView(TextView(this).apply {
                text = "${item.label}  (${ApiKeyPoolLogic.maskKey(item.key)})"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(UiKit.TEXT_PRIMARY)
            })
            val sub = when {
                !item.enabled -> "বন্ধ আছে"
                cooling -> "কুলডাউন (${((item.cooldownUntilMs - now) / 1000).coerceAtLeast(1)}সে.)"
                item.lastError.isNotEmpty() -> item.lastError
                else -> "প্রস্তুত ✓"
            }
            infoCol.addView(TextView(this).apply {
                text = sub
                textSize = 11f
                setTextColor(if (cooling) UiKit.WARN_TEXT else UiKit.TEXT_MUTED)
            })
            row.addView(cb)
            row.addView(infoCol)
            btn(row, "✕", UiKit.BtnStyle.DANGER_SOFT) {
                GeminiKeyPoolStore.remove(this, item.id)
                refreshGeminiKeys()
                refreshStatus()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(40))
                setPadding(0, 0, 0, 0)
            }
            geminiKeysBox.addView(row)
        }
    }

    private fun geminiKeyOrWarn(): String? {
        val candidate = GeminiKeyPoolStore.nextCandidates(this).firstOrNull()?.key
            ?: SecureStore.geminiKey(this)
        if (candidate.isEmpty()) {
            toast("Gemini key দেওয়া হয়নি — ফোনের TTS ব্যবহার করুন, অথবা উপরে key যোগ করুন")
            return null
        }
        return candidate
    }

    private fun fetchGeminiModels() {
        val key = geminiKeyOrWarn() ?: return
        toast("মডেলের তালিকা আনা হচ্ছে…")
        Thread {
            try {
                val models = GeminiClient.listModels(key)
                handler.post {
                    if (models.isEmpty()) {
                        toast("মডেল পাওয়া যায়নি, আগের তালিকাই থাকলো")
                        return@post
                    }
                    val textModels = models.filter { !it.name.contains("tts") }
                    val ttsModels = models.filter { it.name.contains("tts") }
                    if (textModels.isNotEmpty()) {
                        geminiTextModels = textModels.map { it.name }
                        geminiTextModelSpinner.adapter = ArrayAdapter(this,
                            android.R.layout.simple_spinner_dropdown_item,
                            textModels.map { GeminiClient.modelLabel(it) })
                    }
                    if (ttsModels.isNotEmpty()) {
                        geminiTtsModels = ttsModels.map { it.name }
                        geminiTtsModelSpinner.adapter = ArrayAdapter(this,
                            android.R.layout.simple_spinner_dropdown_item,
                            ttsModels.map { GeminiClient.modelLabel(it) })
                    }
                    AppLog.add(this, "Gemini মডেল তালিকা: ${models.size}টি (TTS ${ttsModels.size}টি)")
                    toast("মডেলের তালিকা এসেছে")
                }
            } catch (e: Exception) {
                handler.post {
                    toast("${e.message} — আগের (fallback) তালিকাই থাকলো")
                    AppLog.add(this, "Gemini মডেল তালিকা আনা যায়নি: ${e.message}")
                }
            }
        }.start()
    }

    private fun geminiScript(improve: Boolean) {
        val model0 = Prefs.getString(this, Prefs.GEMINI_TEXT_MODEL,
            GeminiClient.FALLBACK_TEXT_MODELS[0])
        if (GeminiClient.isProModel(model0)) {
            confirm("বাছা মডেলটি pro ($model0) — এটি ফ্রি নয়, খরচ হতে পারে। তবু চালাবেন?") {
                geminiScriptConfirmed(improve)
            }
            return
        }
        geminiScriptConfirmed(improve)
    }

    private fun geminiScriptConfirmed(improve: Boolean) {
        if (!GeminiKeyPoolStore.hasAnyEnabledKey(this)) {
            toast("আগে বাল্ক key পুলে অন্তত ১টি Gemini API key যোগ করুন")
            return
        }
        val topic = geminiTopicField.text.toString().trim()
        val current = if (improve) studioText.text.toString().trim() else ""
        if (!improve && topic.isEmpty()) { toast("স্ক্রিপ্টের বিষয় লিখুন"); return }
        if (improve && current.isEmpty()) { toast("স্টুডিওতে আগে লেখা লিখুন"); return }
        val model = Prefs.getString(this, Prefs.GEMINI_TEXT_MODEL,
            GeminiClient.FALLBACK_TEXT_MODELS[0])
        toast("Gemini স্ক্রিপ্ট লিখছে (অটো ফলব্যাক সহ)…")
        Thread {
            try {
                val res = GeminiClient.generateTextWithFailover(
                    this, model, GeminiClient.scriptPrompt(topic, current))
                handler.post {
                    studioText.setText(res.value)
                    refreshGeminiKeys()
                    toast("স্ক্রিপ্ট তৈরি (${res.keyLabel} · ${res.modelUsed})")
                    AppLog.add(this, "Gemini স্ক্রিপ্ট তৈরি [${res.keyLabel}/${res.modelUsed}]")
                }
            } catch (e: Exception) {
                handler.post {
                    refreshGeminiKeys()
                    toast("${e.message}")
                    AppLog.add(this, "Gemini স্ক্রিপ্ট হয়নি: ${e.message}")
                }
            }
        }.start()
    }

    private fun geminiTts() {
        val model0 = Prefs.getString(this, Prefs.GEMINI_TTS_MODEL,
            GeminiClient.FALLBACK_TTS_MODELS[0])
        if (GeminiClient.isProModel(model0)) {
            confirm("বাছা TTS মডেলটি pro ($model0) — এটি ফ্রি নয়, খরচ হতে পারে। তবু চালাবেন?") {
                geminiTtsConfirmed()
            }
            return
        }
        geminiTtsConfirmed()
    }

    private fun geminiTtsConfirmed() {
        if (!GeminiKeyPoolStore.hasAnyEnabledKey(this)) {
            toast("Gemini key নেই — ফোনের TTS দিয়ে বানাতে পারেন")
            return
        }
        val text = studioText.text.toString().trim()
        if (text.isEmpty()) { toast("স্টুডিওতে আগে লেখা লিখুন"); return }
        val model = Prefs.getString(this, Prefs.GEMINI_TTS_MODEL,
            GeminiClient.FALLBACK_TTS_MODELS[0])
        val voice = Prefs.getString(this, Prefs.GEMINI_VOICE, "Kore")
        val id = "gem_${System.currentTimeMillis()}"
        val file = File(Recordings.dir(this), "$id.wav")
        toast("Gemini TTS ভয়েস বানাচ্ছে (পুল ফলব্যাক সহ)…")
        Thread {
            try {
                val usedKey = GeminiClient.synthesizeTtsWithFailover(this, model, text, voice, file)
                handler.post {
                    if (!file.exists() || file.length() == 0L) {
                        toast("Gemini TTS অডিও দেয়নি — ফোনের TTS ব্যবহার করুন")
                        file.delete()
                        return@post
                    }
                    val rec = Recording(
                        id = id, name = text.take(40), fileName = file.name,
                        source = "gemini-tts", createdAtMs = System.currentTimeMillis(),
                        text = text, voiceName = "$model / $voice"
                    )
                    Recordings.add(this, rec)
                    Prefs.putString(this, Prefs.RECORDING_ID, rec.id)
                    Prefs.putString(this, Prefs.VOICE_SOURCE, "AI")
                    refreshGeminiKeys()
                    AppLog.add(this, "Gemini TTS সেভ হয়েছে [$usedKey · $model, $voice]")
                    toast("Gemini ভয়েস সেভ হয়েছে — কলে ব্যবহারের জন্য বাছা হয়েছে")
                    refreshRecordings()
                }
            } catch (e: Exception) {
                handler.post {
                    file.delete()
                    refreshGeminiKeys()
                    toast("${e.message} — ফোনের TTS দিয়ে বানাতে পারেন")
                    AppLog.add(this, "Gemini TTS হয়নি: ${e.message}")
                }
            }
        }.start()
    }

    // ------------------------------------------------ অটো আপডেট

    private fun checkUpdate(manual: Boolean) {
        if (updateChecking) {
            if (manual) toast("আপডেট চেক চলছে…")
            return
        }
        if (CallEngine.busy || ServiceState.running) {
            if (manual) toast("কল/কিউ চলছে — শেষ হলে আপডেট দেখা হবে")
            else AppLog.add(this, "আপডেট চেক পরে হবে (কল/কিউ চলছে)")
            return
        }
        updateChecking = true
        lastUpdateCheckMs = System.currentTimeMillis()
        if (manual) toast("GitHub-এ নতুন আপডেট দেখা হচ্ছে…")
        if (::updateText.isInitialized) {
            updateText.text = "বর্তমান সংস্করণ: v${Updater.currentVersionName(this)} (code ${Updater.currentVersionCode(this)}) · GitHub চেক হচ্ছে…"
        }
        Thread {
            val result = try {
                Updater.checkLatestResult(this)
            } catch (e: Exception) {
                UpdateCheckResult.Error(e.message ?: "নেটওয়ার্ক সমস্যা — ইন্টারনেট চেক করুন")
            }
            handler.post {
                updateChecking = false
                when (result) {
                    is UpdateCheckResult.UpToDate -> {
                        lastUpdateCheckFailed = false
                        pendingUpdate = null
                        if (::homeUpdateBanner.isInitialized) homeUpdateBanner.visibility = View.GONE
                        if (::updateText.isInitialized) {
                            updateText.text = "বর্তমান সংস্করণ: v${result.currentVersion} (code ${Updater.currentVersionCode(this)})" +
                                " · GitHub সর্বশেষ: v${result.remoteVersion} — এটাই সর্বশেষ ✓"
                            updateText.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
                        }
                        if (manual) toast("সর্বশেষ সংস্করণই আছে (v${result.remoteVersion})")
                    }
                    is UpdateCheckResult.Available -> {
                        val info = result.info
                        lastUpdateCheckFailed = false
                        pendingUpdate = info
                        val sizeMb = if (info.apkSize > 0) "%.1f MB".format(info.apkSize / 1048576.0) else "?"
                        if (::updateText.isInitialized) {
                            updateText.text = "🎉 নতুন সংস্করণ v${info.versionName} পাওয়া গেছে ($sizeMb)!" +
                                " · বর্তমান: v${Updater.currentVersionName(this)}"
                            updateText.setTextColor(UiKit.BRAND)
                        }
                        showHomeUpdateAvailable(info, sizeMb)
                        AppLog.add(this, "নতুন আপডেট পাওয়া গেছে: v${info.versionName} ($sizeMb)")
                        if (manual || shownDialogVersionCode != info.versionCode) {
                            showUpdateDialog(info)
                        }
                    }
                    is UpdateCheckResult.Error -> {
                        lastUpdateCheckFailed = true
                        pendingUpdate = null
                        if (::updateText.isInitialized) {
                            updateText.text = "বর্তমান: v${Updater.currentVersionName(this)} (code ${Updater.currentVersionCode(this)})\n" +
                                "⚠ আপডেট চেক হয়নি: ${result.reasonBn}"
                            updateText.setTextColor(UiKit.WARN_TEXT)
                        }
                        showHomeUpdateWarning(result.reasonBn)
                        AppLog.add(this, "আপডেট চেক হয়নি: ${result.reasonBn}")
                        if (manual) toast("আপডেট চেক হয়নি: ${result.reasonBn}")
                    }
                }
            }
        }.start()
    }

    private fun showHomeUpdateAvailable(info: UpdateInfo, sizeMb: String) {
        if (!::homeUpdateBanner.isInitialized) return
        homeUpdateBanner.visibility = View.VISIBLE
        homeUpdateBanner.background = UiKit.rounded(UiKit.PRIMARY_SOFT, dp(16).toFloat(), UiKit.PRIMARY, dp(1))
        homeUpdateTitle.text = "🎉 নতুন আপডেট এসেছে: v${info.versionName} ($sizeMb)"
        homeUpdateTitle.setTextColor(UiKit.BRAND)
        homeUpdateBody.text = info.notes.lineSequence().firstOrNull { it.isNotBlank() }?.take(140)
            ?: "নতুন সংস্করণ ডাউনলোড করে আগের অ্যাপের উপরেই install করুন — ডেটা থাকবে।"
        homeUpdatePrimaryBtn.text = "⬇ ডাউনলোড ও আপডেট"
    }

    private fun showHomeUpdateWarning(reason: String) {
        if (!::homeUpdateBanner.isInitialized) return
        homeUpdateBanner.visibility = View.VISIBLE
        homeUpdateBanner.background = UiKit.rounded(UiKit.WARN_BG, dp(16).toFloat(), UiKit.WARN_BORDER, dp(1))
        homeUpdateTitle.text = "⚠ অটো আপডেট চেক হয়নি"
        homeUpdateTitle.setTextColor(UiKit.WARN_TEXT)
        homeUpdateBody.text = reason
        homeUpdatePrimaryBtn.text = "↻ আবার চেষ্টা"
    }

    private fun showUpdateDialog(info: UpdateInfo) {
        if (isFinishing || isDestroyed) return
        if (CallEngine.busy || ServiceState.running) {
            AppLog.add(this, "নতুন সংস্করণ v${info.versionName} আছে — কল শেষ হলে আপডেট করুন")
            return
        }
        shownDialogVersionCode = info.versionCode
        val sizeMb = if (info.apkSize > 0) "%.1f MB".format(info.apkSize / 1048576.0) else "?"
        AlertDialog.Builder(this)
            .setTitle("নতুন সংস্করণ v${info.versionName} এসেছে")
            .setMessage("বর্তমান: v${Updater.currentVersionName(this)} → নতুন: v${info.versionName}\n" +
                "আকার: $sizeMb\n\n${info.notes.take(600)}\n\n" +
                "ডাউনলোডের পর Android Install চাপতে বলবে। " +
                "ডেটা (কিউ, রেকর্ডিং, key) মুছবে না।")
            .setPositiveButton("ডাউনলোড করে আপডেট") { _, _ -> downloadUpdate(info) }
            .setNeutralButton("GitHub পেজ") { _, _ -> Updater.openReleasesPage(this) }
            .setNegativeButton("পরে", null)
            .show()
    }

    private fun downloadUpdate(info: UpdateInfo) {
        if (CallEngine.busy || ServiceState.running) {
            toast("কল/কিউ চলছে — শেষ হলে আপডেট করুন")
            return
        }
        if (!Updater.canInstall(this)) {
            confirm("আপডেট install করতে এই অ্যাপকে 'অজানা অ্যাপ install' অনুমতি দিতে হবে। " +
                "সেটিংস খুলবো? অনুমতি দিয়ে ফিরে এসে আবার আপডেট বাটন চাপুন।") {
                Updater.openInstallPermissionSettings(this)
            }
            return
        }
        toast("আপডেট ডাউনলোড হচ্ছে…")
        Thread {
            try {
                val apk = Updater.download(this, info) { pct ->
                    handler.post {
                        if (::updateText.isInitialized) {
                            updateText.text = if (pct >= 0)
                                "আপডেট ডাউনলোড হচ্ছে… $pct%" else "আপডেট ডাউনলোড হচ্ছে…"
                        }
                    }
                }
                handler.post {
                    if (CallEngine.busy || ServiceState.running) {
                        toast("ডাউনলোড শেষ, কিন্তু কল চলছে — শেষ হলে আবার আপডেট চাপুন")
                        return@post
                    }
                    AppLog.add(this, "আপডেট ডাউনলোড শেষ, installer খোলা হচ্ছে")
                    try {
                        Updater.launchInstaller(this, apk)
                    } catch (e: Exception) {
                        toast("Installer খোলা যায়নি: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                handler.post {
                    toast("আপডেট ডাউনলোড হয়নি: ${e.message}")
                    AppLog.add(this, "আপডেট ডাউনলোড হয়নি: ${e.message}")
                }
            }
        }.start()
    }

    private fun confirm(msg: String, action: () -> Unit) {
        AlertDialog.Builder(this)
            .setMessage(msg)
            .setPositiveButton("হ্যাঁ") { _, _ -> action() }
            .setNegativeButton("না", null)
            .show()
    }

    // ------------------------------------------------ ফলাফল

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_DIALER_ROLE) { refreshStatus(); return }
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            REQ_IMPORT_FILE -> {
                try {
                    val text = contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                    importText(text)
                } catch (e: Exception) {
                    toast("ফাইল পড়া যায়নি: ${e.message}")
                }
            }
            REQ_IMPORT_AUDIO -> importAudio(uri)
            REQ_EXPORT_CSV -> {
                try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(QueueStats.toCsv(QueueStore.load(this))
                            .toByteArray(Charsets.UTF_8))
                    }
                    toast("রেজাল্ট CSV সেভ হয়েছে")
                } catch (e: Exception) {
                    toast("সেভ হয়নি: ${e.message}")
                }
            }
        }
    }

    private fun importAudio(uri: Uri) {
        try {
            var displayName = "ইমপোর্ট করা অডিও"
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx) ?: displayName
                }
            }
            val ext = displayName.substringAfterLast('.', "mp3").lowercase()
                .takeIf { it in listOf("mp3", "wav", "m4a", "aac", "ogg") } ?: "mp3"
            val id = "imp_${System.currentTimeMillis()}"
            val file = File(Recordings.dir(this), "$id.$ext")
            contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: throw Exception("ফাইল খোলা যায়নি")
            if (file.length() > 20L * 1024 * 1024) {
                file.delete()
                toast("অডিও ফাইল বেশি বড় (সর্বোচ্চ ২০ MB)")
                return
            }
            val durMs = VoicePlayer.durationMs(VoiceSource.Rec(file, displayName))
            // durationMs ৬০ সেকেন্ডে cap করা, তাই আসল দৈর্ঘ্য আলাদা করে দেখি
            val realDur = try {
                val r = android.media.MediaMetadataRetriever()
                r.setDataSource(file.absolutePath)
                val d = r.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                r.release(); d
            } catch (e: Exception) { 0L }
            if (realDur > 90_000) {
                file.delete()
                toast("অডিও বেশি লম্বা (${realDur / 1000} সেকেন্ড) — সর্বোচ্চ ৯০ সেকেন্ডের ফাইল দিন")
                return
            }
            val rec = Recording(
                id = id, name = displayName, fileName = file.name,
                source = "imported", createdAtMs = System.currentTimeMillis()
            )
            Recordings.add(this, rec)
            Prefs.putString(this, Prefs.RECORDING_ID, rec.id)
            Prefs.putString(this, Prefs.VOICE_SOURCE, "REC")
            AppLog.add(this, "অডিও ইমপোর্ট: $displayName")
            toast("অডিও ইমপোর্ট হয়েছে")
            refreshRecordings()
        } catch (e: Exception) {
            toast("ইমপোর্ট হয়নি: ${e.message}")
        }
    }

    private fun refreshCampaignSpinner() {
        if (!::profileSpinner.isInitialized) return
        val items = listOf("প্রোফাইল বাছুন") + CampaignProfileStore.list(this).map { it.name }
        profileSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
    }

    private fun applyCampaignProfile(p: CampaignProfile) {
        templateField.setText(p.template)
        Prefs.putString(this, Prefs.TEMPLATE, p.template)
        Prefs.putString(this, Prefs.VOICE_SOURCE, p.voiceSource)
        Prefs.putInt(this, Prefs.REPEAT, p.repeat)
        Prefs.putInt(this, Prefs.DELAY_SEC, p.delaySec)
        Prefs.putString(this, Prefs.AI_GREETING, p.aiGreeting)
        Prefs.putString(this, Prefs.AI_SYSTEM_PROMPT, p.aiSystemPrompt)
        if (::aiGreetingField.isInitialized) aiGreetingField.setText(p.aiGreeting)
        if (::aiPromptField.isInitialized) aiPromptField.setText(p.aiSystemPrompt)
        toast("প্রোফাইল চালু হয়েছে: ${p.name}")
    }

    private fun saveCampaignProfileDialog() {
        val input = EditText(this).apply { hint = "প্রোফাইলের নাম (যেমন: ঈদের সেল)" }
        AlertDialog.Builder(this)
            .setTitle("নতুন ক্যাম্পেইন প্রোফাইল সেভ")
            .setView(input)
            .setPositiveButton("সেভ") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) { toast("প্রোফাইলের নাম লিখুন"); return@setPositiveButton }
                val prof = CampaignProfile(
                    id = "camp_${System.currentTimeMillis()}",
                    name = name,
                    template = templateField.text.toString().ifBlank { Scripts.DEFAULT_TEMPLATE },
                    voiceSource = Prefs.getString(this, Prefs.VOICE_SOURCE, "TTS"),
                    repeat = Prefs.getInt(this, Prefs.REPEAT, 1),
                    delaySec = Prefs.getInt(this, Prefs.DELAY_SEC, 10),
                    aiGreeting = Prefs.getString(this, Prefs.AI_GREETING, GeminiClient.DEFAULT_INCOMING_GREETING),
                    aiSystemPrompt = Prefs.getString(this, Prefs.AI_SYSTEM_PROMPT, GeminiClient.DEFAULT_INCOMING_SYSTEM_PROMPT)
                )
                CampaignProfileStore.saveProfile(this, prof)
                refreshCampaignSpinner()
                toast("প্রোফাইল সেভ হয়েছে: $name")
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun deleteCampaignProfileDialog() {
        val list = CampaignProfileStore.list(this)
        if (list.isEmpty()) { toast("কোনো সেভ করা প্রোফাইল নেই"); return }
        AlertDialog.Builder(this)
            .setTitle("প্রোফাইল মুছুন")
            .setItems(list.map { it.name }.toTypedArray()) { _, which ->
                val item = list[which]
                CampaignProfileStore.delete(this, item.id)
                refreshCampaignSpinner()
                toast("মুছে ফেলা হয়েছে: ${item.name}")
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun refreshVipStatus() {
        if (!::vipStatusText.isInitialized) return
        val count = VipStore.load(this).size
        vipStatusText.text = "VIP বাইপাস তালিকায়: ${count}টি নম্বর"
    }

    private fun manageVipDialog() {
        val items = VipStore.load(this).toList().sorted()
        if (items.isEmpty()) { toast("VIP তালিকা খালি"); return }
        AlertDialog.Builder(this)
            .setTitle("VIP নম্বর (ট্যাপ করলে মুছবে)")
            .setItems(items.toTypedArray()) { _, which ->
                VipStore.remove(this, items[which])
                refreshVipStatus()
                toast("মুছে ফেলা হয়েছে: ${items[which]}")
            }
            .setNeutralButton("সব মুছুন") { _, _ ->
                VipStore.clear(this)
                refreshVipStatus()
                toast("VIP তালিকা পরিষ্কার হয়েছে")
            }
            .setNegativeButton("বন্ধ", null)
            .show()
    }

    private fun refreshAiCallLogs() {
        if (!::aiLogsBox.isInitialized) return
        aiLogsBox.removeAllViews()
        val logs = AiCallLogStore.list(this)
        if (logs.isEmpty()) {
            label(aiLogsBox, "এখনো কোনো ইনকামিং AI কলের সারাংশ নেই।", 13f, UiKit.TEXT_MUTED)
            return
        }
        val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        logs.take(10).forEach { rec ->
            val outer = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                background = UiKit.rounded(
                    if (rec.callbackNeeded) UiKit.WARN_BG else UiKit.SURFACE_SUBTLE,
                    dp(14).toFloat(),
                    if (rec.callbackNeeded) UiKit.WARN_BORDER else UiKit.BORDER,
                    dp(1)
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dp(5), 0, dp(5)) }
            }
            outer.addView(View(this).apply {
                background = UiKit.rounded(
                    if (rec.callbackNeeded) Color.parseColor("#D97706") else UiKit.PRIMARY,
                    dp(2).toFloat()
                )
                layoutParams = LinearLayout.LayoutParams(dp(4), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                    setMargins(dp(8), dp(10), 0, dp(10))
                }
            })
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    val full = rec.transcript.joinToString("\n\n") { m ->
                        val who = if (m.role == "model") "🤖 Gemini" else "📞 কলার"
                        "$who: ${m.text}"
                    }.ifBlank { rec.summary }
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("${rec.callerName.ifBlank { rec.callerNumber }} (${rec.turns}টি কথা)")
                        .setMessage(full)
                        .setPositiveButton("ঠিক আছে", null)
                        .show()
                }
            }
            val whenStr = if (rec.startedAtMs > 0L) fmt.format(Date(rec.startedAtMs)) else ""
            val titleTxt = if (rec.callerName.isNotBlank()) {
                "${rec.callerName} · ${rec.callerNumber}"
            } else rec.callerNumber
            item.addView(TextView(this).apply {
                text = "$titleTxt  ·  ${rec.durationSec}সে."
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(UiKit.TEXT_PRIMARY)
            })
            val metaParts = ArrayList<String>()
            if (whenStr.isNotEmpty()) metaParts.add(whenStr)
            if (rec.callbackNeeded) metaParts.add("🔔 কলব্যাক দরকার")
            if (rec.apiKeyLabel.isNotBlank()) metaParts.add(rec.apiKeyLabel)
            if (metaParts.isNotEmpty()) {
                item.addView(TextView(this).apply {
                    text = metaParts.joinToString(" · ")
                    textSize = 12f
                    setTextColor(if (rec.callbackNeeded) UiKit.WARN_TEXT else UiKit.TEXT_MUTED)
                })
            }
            if (rec.orderOrTopic.isNotBlank()) {
                item.addView(TextView(this).apply {
                    text = "বিষয়/অর্ডার: ${rec.orderOrTopic}"
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(UiKit.INFO_TEXT)
                    setPadding(0, dp(3), 0, 0)
                })
            }
            item.addView(TextView(this).apply {
                text = rec.summary
                textSize = 13f
                setTextColor(UiKit.TEXT_SECONDARY)
                setPadding(0, dp(4), 0, 4)
            })
            btn(item, "💬 SMS ফলো-আপ পাঠান", UiKit.BtnStyle.TONAL) {
                openSmsApp(rec.callerNumber, rec.callerName)
            }
            outer.addView(item)
            aiLogsBox.addView(outer)
        }
    }

    // ------------------------------------------------ ElevenLabs কাস্টম ভয়েস ক্লোন

    private fun refreshElevenStatus() {
        if (!::elevenKeyStatus.isInitialized) return
        val hasKey = SecureStore.hasElevenKey(this)
        val vid = Prefs.getString(this, Prefs.ELEVEN_VOICE_ID, "")
        val vName = Prefs.getString(this, Prefs.ELEVEN_VOICE_NAME, "")
        elevenKeyStatus.text = when {
            !hasKey -> "অবস্থা: API key সেভ করা নেই (ঐচ্ছিক — নিজস্ব key লাগবে)"
            vid.isBlank() -> "অবস্থা: Key সেভ ✓ · এখন ভয়েস তালিকা আনুন বা Voice ID দিন"
            vName.isNotBlank() -> "অবস্থা: প্রস্তুত ✓ · সক্রিয় ভয়েস: $vName"
            else -> "অবস্থা: প্রস্তুত ✓ · Voice ID সেভ করা আছে"
        }
        if (::elevenVoiceIdField.isInitialized && elevenVoiceIdField.text.toString().isBlank() && vid.isNotBlank()) {
            elevenVoiceIdField.setText(vid)
        }
    }

    private fun refreshElevenToneLabels() {
        if (::elevenStabilityLabel.isInitialized) {
            val st = Prefs.getInt(this, Prefs.ELEVEN_STABILITY, 50).coerceIn(0, 100)
            elevenStabilityLabel.text = "স্থিরতা (Stability): ${st}%"
        }
        if (::elevenSimilarityLabel.isInitialized) {
            val sim = Prefs.getInt(this, Prefs.ELEVEN_SIMILARITY, 78).coerceIn(0, 100)
            elevenSimilarityLabel.text = "কণ্ঠের মিল (Similarity): ${sim}%"
        }
    }

    private fun fetchElevenVoices() {
        val key = SecureStore.elevenKey(this)
        if (key.isEmpty()) {
            toast("আগে ElevenLabs API key সেভ করুন")
            return
        }
        toast("ElevenLabs ভয়েস তালিকা আনা হচ্ছে…")
        Thread {
            try {
                val list = ElevenLabsClient.listVoices(key)
                handler.post {
                    elevenVoices = list
                    elevenSpinnerReady = false
                    val labels = listOf("ভয়েস বাছুন (${list.size}টি)") + list.map { it.displayLabel() }
                    elevenVoiceSpinner.adapter = ArrayAdapter(
                        this, android.R.layout.simple_spinner_dropdown_item, labels
                    )
                    val savedId = Prefs.getString(this, Prefs.ELEVEN_VOICE_ID, "")
                    val idx = list.indexOfFirst { it.voiceId == savedId }
                    elevenVoiceSpinner.setSelection(if (idx >= 0) idx + 1 else 0)
                    elevenSpinnerReady = true
                    refreshElevenStatus()
                    toast("পাওয়া গেছে: ${list.size}টি ভয়েস (ক্লোন করা: ${list.count { it.isCloned }}টি)")
                    AppLog.add(this, "ElevenLabs ভয়েস তালিকা: ${list.size}টি")
                }
            } catch (e: Exception) {
                handler.post {
                    toast(e.message ?: "ভয়েস তালিকা আনা যায়নি")
                    AppLog.add(this, "ElevenLabs তালিকা ব্যর্থ: ${e.message}")
                }
            }
        }.start()
    }

    private fun openVoiceCloneDialog() {
        val key = SecureStore.elevenKey(this)
        if (key.isEmpty()) {
            toast("আগে ElevenLabs API key সেভ করুন")
            return
        }
        val candidates = Recordings.list(this).filter {
            it.source == "recorded" || it.source == "imported"
        }.filter { Recordings.file(this, it).exists() }
        if (candidates.isEmpty()) {
            toast("আগে উপরে 'নিজের ভয়েস রেকর্ড' বা 'অডিও ইমপোর্ট' থেকে একটি পরিষ্কার ৩০–৬০ সেকেন্ডের স্যাম্পল রাখুন")
            return
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        val nameInput = EditText(this).apply {
            hint = "ক্লোন ভয়েসের নাম (যেমন: আমার কণ্ঠ)"
            minHeight = dp(48)
        }
        wrap.addView(nameInput)
        val fileLabel = TextView(this).apply {
            text = "স্যাম্পল অডিও ফাইল বাছুন:"
            textSize = 13f
            setTextColor(UiKit.TEXT_MUTED)
            setPadding(0, dp(10), 0, dp(4))
        }
        wrap.addView(fileLabel)
        var pickedIdx = 0
        val fileSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                candidates.map { "${it.name} (${it.source})" }
            )
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    pickedIdx = pos
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        wrap.addView(fileSpinner)
        val consentCb = CheckBox(this).apply {
            text = "এটি আমার নিজের কণ্ঠ অথবা সংশ্লিষ্ট ব্যক্তির স্পষ্ট অনুমতি আছে"
            textSize = 13f
            setTextColor(UiKit.TEXT_PRIMARY)
            buttonTintList = android.content.res.ColorStateList.valueOf(UiKit.CLONE_ACCENT)
            setPadding(0, dp(10), 0, dp(4))
        }
        wrap.addView(consentCb)
        AlertDialog.Builder(this)
            .setTitle("ইনস্ট্যান্ট ভয়েস ক্লোন তৈরি")
            .setView(wrap)
            .setPositiveButton("ক্লোন তৈরি করুন") { _, _ ->
                if (!consentCb.isChecked) {
                    toast("ভয়েস ক্লোন করতে আগে সম্মতি টিক চিহ্ন দিতে হবে")
                    return@setPositiveButton
                }
                val voiceName = nameInput.text.toString().trim().ifBlank { "My Cloned Voice" }
                val sampleRec = candidates.getOrNull(pickedIdx) ?: return@setPositiveButton
                val sampleFile = Recordings.file(this, sampleRec)
                toast("ক্লোন ভয়েস তৈরি হচ্ছে (একটু সময় লাগবে)…")
                Thread {
                    try {
                        val voiceId = ElevenLabsClient.createVoiceClone(
                            apiKey = key,
                            voiceName = voiceName,
                            sampleFile = sampleFile
                        )
                        handler.post {
                            Prefs.putString(this, Prefs.ELEVEN_VOICE_ID, voiceId)
                            Prefs.putString(this, Prefs.ELEVEN_VOICE_NAME, voiceName)
                            if (::elevenVoiceIdField.isInitialized) elevenVoiceIdField.setText(voiceId)
                            refreshElevenStatus()
                            toast("ক্লোন ভয়েস তৈরি ✓ ($voiceName)")
                            AppLog.add(this, "ElevenLabs ক্লোন তৈরি হয়েছে: $voiceName")
                        }
                    } catch (e: Exception) {
                        handler.post {
                            toast(e.message ?: "ক্লোন তৈরি হয়নি")
                            AppLog.add(this, "ElevenLabs ক্লোন ব্যর্থ: ${e.message}")
                        }
                    }
                }.start()
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun generateElevenLabsVoice() {
        val key = SecureStore.elevenKey(this)
        if (key.isEmpty()) {
            toast("আগে ElevenLabs API key সেভ করুন")
            return
        }
        val voiceId = elevenVoiceIdField.text.toString().trim()
            .ifBlank { Prefs.getString(this, Prefs.ELEVEN_VOICE_ID, "") }
        if (voiceId.isEmpty()) {
            toast("আগে Voice ID বসান বা ভয়েস তালিকা থেকে বাছুন")
            return
        }
        val rawText = studioText.text.toString().trim()
        if (rawText.isEmpty()) {
            toast("উপরের স্টুডিওতে আগে বাংলা/English লেখা লিখুন")
            return
        }
        val normText = if (Prefs.getBool(this, Prefs.TTS_NATURAL_NORMALIZE, true)) {
            BanglaTtsNormalizer.normalize(Scripts.render(rawText, name = ""))
        } else Scripts.render(rawText, name = "")
        val modelId = Prefs.getString(this, Prefs.ELEVEN_MODEL_ID, ElevenLabsClient.MODELS[0].first)
        val stability = Prefs.getInt(this, Prefs.ELEVEN_STABILITY, 50).coerceIn(0, 100) / 100f
        val similarity = Prefs.getInt(this, Prefs.ELEVEN_SIMILARITY, 78).coerceIn(0, 100) / 100f
        val id = "el_${System.currentTimeMillis()}"
        val file = File(Recordings.dir(this), "$id.mp3")
        toast("ক্লোন কণ্ঠে অডিও বানানো হচ্ছে…")
        Thread {
            try {
                ElevenLabsClient.synthesizeToFile(
                    apiKey = key,
                    voiceId = voiceId,
                    modelId = modelId,
                    text = normText,
                    stability = stability,
                    similarityBoost = similarity,
                    outFile = file
                )
                handler.post {
                    val vName = Prefs.getString(this, Prefs.ELEVEN_VOICE_NAME, "ElevenLabs")
                    val rec = Recording(
                        id = id,
                        name = rawText.take(40),
                        fileName = file.name,
                        source = "elevenlabs",
                        createdAtMs = System.currentTimeMillis(),
                        text = rawText,
                        voiceName = vName
                    )
                    Recordings.add(this, rec)
                    Prefs.putString(this, Prefs.RECORDING_ID, rec.id)
                    Prefs.putString(this, Prefs.VOICE_SOURCE, "AI")
                    AppLog.add(this, "ElevenLabs ক্লোন অডিও সেভ: ${rec.name}")
                    toast("ক্লোন অডিও সেভ হয়েছে — কলে ব্যবহারের জন্য বাছা হয়েছে ✓")
                    refreshRecordings()
                }
            } catch (e: Exception) {
                handler.post {
                    file.delete()
                    toast(e.message ?: "ক্লোন অডিও বানানো যায়নি")
                    AppLog.add(this, "ElevenLabs TTS ব্যর্থ: ${e.message}")
                }
            }
        }.start()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>,
                                            grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
        refreshSimList()
        if (requestCode == REQ_RECORD_AUDIO &&
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else if (requestCode == REQ_AI_RECORD_AUDIO) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                toast("মাইক অনুমতি পাওয়া গেছে — এখন Gemini কলারের কথা শুনতে পারবে ✓")
            } else {
                toast("মাইক অনুমতি না দিলে Gemini কলারের কথা শুনতে পারবে না")
            }
        }
    }
}
