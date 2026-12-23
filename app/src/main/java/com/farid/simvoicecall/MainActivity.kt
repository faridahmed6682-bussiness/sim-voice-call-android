package com.farid.simvoicecall

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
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
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import java.io.FileOutputStream
import java.io.RandomAccessFile
import android.view.ViewGroup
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
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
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
    private val tabNavItems = ArrayList<Triple<LinearLayout, ImageView, TextView>>()
    private val subPageScrolls = LinkedHashMap<SubPage, ScrollView>()
    private var currentTab = 0
    private var activeSubPage: SubPage? = null
    private var drawerOpen = false
    private var backCallback: android.window.OnBackInvokedCallback? = null
    private var backCallbackRegistered = false

    private lateinit var drawerOverlay: FrameLayout
    private lateinit var drawerScrim: View
    private lateinit var drawerPanel: LinearLayout
    private lateinit var drawerVoiceSub: TextView
    private lateinit var subPageBar: LinearLayout
    private lateinit var subPageTitle: TextView
    private lateinit var activeVoicePill: TextView
    private lateinit var historyChart: UiKit.MiniBarChartView

    private lateinit var progressText: TextView
    private lateinit var queueText: TextView
    private lateinit var queueCardsBox: LinearLayout
    private lateinit var queueChipRow: LinearLayout
    private var queueSearchQuery = ""
    private lateinit var aiChipRow: LinearLayout
    private var aiSearchQuery = ""
    private var aiLogFilter = 0 // 0=সব, 1=কলব্যাক দরকার, 2=সম্পন্ন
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
    private lateinit var geminiVoiceSpinner: Spinner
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
    private lateinit var infobipBaseUrlField: EditText
    private lateinit var infobipApiKeyField: EditText
    private lateinit var infobipKeyStatus: TextView
    private lateinit var infobipFromField: EditText
    private lateinit var infobipFromWarningText: TextView
    private lateinit var infobipToField: EditText
    private lateinit var infobipLangSpinner: Spinner
    private lateinit var infobipAudioUrlField: EditText
    private lateinit var infobipMsgField: EditText
    private lateinit var infobipResultText: TextView
    private lateinit var infobipTestBtn: Button
    private lateinit var infobipVoiceFilterRow: LinearLayout
    private lateinit var infobipVoiceListBox: LinearLayout
    private lateinit var infobipVoiceInfoText: TextView
    private lateinit var infobipUploadSendBtn: Button
    private lateinit var infobipQueueStatusText: TextView
    private lateinit var infobipBulkAudioBtn: Button
    private lateinit var infobipBulkTtsBtn: Button
    private lateinit var infobipBulkStopBtn: Button
    private lateinit var infobipSyncLogsBtn: Button
    private lateinit var infobipFollowUpBtn: Button
    private lateinit var infobipTemplateSpinner: Spinner
    private lateinit var providerHub: CloudProviderHub
    private lateinit var serverFetchToQueueBtn: Button
    private var infobipVoiceItems: List<Recording> = emptyList()
    private val infobipSelectedVoiceIds = LinkedHashSet<String>()
    private var infobipVoiceFilter: String = "ALL"
    private var infobipPreviewVoiceId: String? = null
    private var infobipTemplates: List<ScriptTemplate> = emptyList()
    private var syncingInfobipTpl = false
    private val infobipPollToken = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile private var infobipPreviewPlaying = false
    @Volatile private var infobipBulkRunning = false
    @Volatile private var infobipBulkStopFlag = false
    private var elevenVoices: List<ElevenLabsClient.VoiceItem> = emptyList()
    private var elevenSpinnerReady = false
    private var geminiTextModels: List<String> = GeminiClient.FALLBACK_TEXT_MODELS
    private var geminiTtsModels: List<String> = GeminiClient.FALLBACK_TTS_MODELS
    private var simHandles: List<Pair<android.telecom.PhoneAccountHandle, String>> = emptyList()
    private val voiceGenderRefreshers = ArrayList<() -> Unit>()
    private var syncingGeminiVoiceSpinner = false

    private var recorder: MediaRecorder? = null
    private var wavAudioRecord: AudioRecord? = null
    private var wavRecordThread: Thread? = null
    @Volatile private var wavRecordingRunning = false
    @Volatile private var wavBytesWritten: Long = 0L
    private var wavSampleRate: Int = 16_000
    private var recordingFile: File? = null
    private var recordingStartedAt = 0L

    private lateinit var loopbackHwPill: TextView
    private lateinit var loopbackVolLabel: TextView
    private lateinit var loopbackBoostLabel: TextView
    private lateinit var loopbackBoostSeek: SeekBar
    private lateinit var loopbackBoostHint: TextView
    private lateinit var loopbackMeterBar: ProgressBar
    private lateinit var loopbackTestResult: TextView
    private lateinit var loopbackTestBtn: Button
    private lateinit var loopbackPlayBtn: Button
    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            handler.post { refreshLoopbackHardwareUi() }
        }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            handler.post { refreshLoopbackHardwareUi() }
        }
    }

    private val logListener: () -> Unit = { handler.post { refreshLog(); refreshProgress() } }
    private val aiLogListener: () -> Unit = { handler.post { refreshAiCallLogs() } }
    private val ticker = object : Runnable {
        override fun run() {
            refreshStatus(); refreshProgress()
            handler.postDelayed(this, 2000)
        }
    }

    enum class SubPage(val titleBn: String, val subtitleBn: String, val iconRes: Int) {
        GEMINI_KEYS("Gemini API পুল ও স্ক্রিপ্ট", "API key ও AI স্ক্রিপ্ট", R.drawable.ic_ai),
        INCOMING_AI("ইনকামিং AI সেটিংস", "অটো-রিসিভ ও কণ্ঠ", R.drawable.ic_voice),
        AI_LOGS("AI কল সারাংশ", "সারাংশ ও SMS", R.drawable.ic_log),
        VIP_DNC("VIP ও ব্লক লিস্ট", "বাইপাস, ব্লক ও SMS", R.drawable.ic_shield),
        SERVER_MODE("সার্ভার ও Infobip API", "অর্ডার অটো কল ও টেস্ট API", R.drawable.ic_server),
        BACKUP_SAFETY("ব্যাকআপ, সেফটি ও থিম", "থিম, সেফটি ও ব্যাকআপ", R.drawable.ic_backup),
        AUTO_UPDATE("অটো আপডেট", "সংস্করণ যাচাই", R.drawable.ic_update),
        LIVE_LOG("লাইভ লগ", "সিস্টেম ইভেন্ট", R.drawable.ic_log)
    }

    companion object {
        private const val REQ_PERMS = 101
        private const val REQ_RECORD_AUDIO = 102
        private const val REQ_DIALER_ROLE = 103
        private const val REQ_AI_RECORD_AUDIO = 104
        private const val REQ_LOOPBACK_TEST_AUDIO = 105
        private const val REQ_IMPORT_FILE = 201
        private const val REQ_IMPORT_AUDIO = 202
        private const val REQ_EXPORT_CSV = 203
        private const val REQ_EXPORT_BACKUP = 204
        private const val REQ_IMPORT_BACKUP = 205
        private const val STATE_TAB = "state_tab"
        private const val STATE_SUB = "state_sub"
    }

    // ------------------------------------------------ UI সাহায্য (UiKit wrappers)

    private fun dp(v: Int): Int = UiKit.dp(this, v)

    private fun cardVecIcon(
        parent: LinearLayout,
        iconRes: Int,
        title: String,
        subtitle: String? = null,
        badgeBg: Int = UiKit.PRIMARY_SOFT,
        badgeFg: Int = UiKit.BRAND
    ): LinearLayout {
        val c = UiKit.card(this, parent)
        UiKit.cardHeaderIcon(this, c, iconRes, title, subtitle, badgeBg, badgeFg)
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

    private fun genderPicker(
        parent: LinearLayout,
        title: String,
        prefKey: String,
        onChanged: (VoiceGender) -> Unit = {}
    ) {
        label(parent, title, 13f, UiKit.TEXT_MUTED)
        val row = UiKit.flowRow(this, parent)
        fun rebuild() {
            row.removeAllViews()
            val cur = VoiceGenderLogic.fromPref(Prefs.getString(this, prefKey, "FEMALE"))
            listOf(
                VoiceGender.FEMALE to "👩 মেয়ে কণ্ঠ",
                VoiceGender.MALE to "👨 ছেলে কণ্ঠ"
            ).forEach { (g, labelTxt) ->
                row.addView(UiKit.filterChip(this, labelTxt, cur == g) {
                    Prefs.putString(this, prefKey, g.name)
                    onChanged(g)
                    voiceGenderRefreshers.forEach { it() }
                    updateActiveVoiceBadge()
                }.apply {
                    minHeight = dp(48)
                })
            }
        }
        voiceGenderRefreshers.add(::rebuild)
        rebuild()
    }

    private fun syncGeminiVoiceToGender(g: VoiceGender) {
        val current = Prefs.getString(this, Prefs.GEMINI_VOICE, "Kore")
        val targetVoice = GeminiVoiceCatalog.resolveVoiceForGender(current, g)
        Prefs.putString(this, Prefs.GEMINI_VOICE, targetVoice)
        if (::geminiVoiceSpinner.isInitialized) {
            val idx = GeminiClient.TTS_VOICES.indexOf(targetVoice).coerceAtLeast(0)
            if (geminiVoiceSpinner.selectedItemPosition != idx) {
                syncingGeminiVoiceSpinner = true
                geminiVoiceSpinner.setSelection(idx)
            }
        }
    }

    private fun previewIncomingAiVoice() {
        if (CallEngine.busy || VoicePlayer.callPlaying) {
            toast("কল চলছে — preview এখন বাজানো যাবে না")
            return
        }
        val inGender = VoiceGenderLogic.fromPref(
            Prefs.getString(this, Prefs.INCOMING_VOICE_GENDER, "FEMALE")
        )
        val greet = Prefs.getString(this, Prefs.AI_GREETING, GeminiClient.DEFAULT_INCOMING_GREETING)
            .ifBlank { GeminiClient.DEFAULT_INCOMING_GREETING }
        val mode = Prefs.getString(this, Prefs.AI_VOICE_MODE, "DEVICE_TTS")
        if (mode == "GEMINI_TTS" && GeminiKeyPoolStore.hasAnyEnabledKey(this)) {
            val ttsModel = Prefs.getString(this, Prefs.GEMINI_TTS_MODEL, GeminiClient.FALLBACK_TTS_MODELS[0])
            val voiceName = GeminiVoiceCatalog.resolveVoiceForGender(
                Prefs.getString(this, Prefs.GEMINI_VOICE, "Kore"), inGender
            )
            toast("Gemini ইনকামিং (${VoiceGenderLogic.labelBn(inGender)} · $voiceName) তৈরি হচ্ছে…")
            Thread {
                val f = File(cacheDir, "ai_prev_${System.currentTimeMillis()}.wav")
                try {
                    GeminiClient.synthesizeTtsWithFailover(this, ttsModel, greet, voiceName, f)
                    handler.post {
                        VoicePlayer.playPreview(this, VoiceSource.Rec(f, "AI Preview"), true,
                            done = { try { f.delete() } catch (_: Exception) {} },
                            error = {
                                try { f.delete() } catch (_: Exception) {}
                                VoicePlayer.playPreview(this, VoiceSource.Tts(greet), true,
                                    done = {}, error = { msg -> toast(msg) }, gender = inGender)
                            })
                    }
                } catch (_: Exception) {
                    try { f.delete() } catch (_: Exception) {}
                    handler.post {
                        VoicePlayer.playPreview(this, VoiceSource.Tts(greet), true,
                            done = {}, error = { msg -> toast(msg) }, gender = inGender)
                    }
                }
            }.start()
            return
        }
        toast("ইনকামিং (${VoiceGenderLogic.labelBn(inGender)}) শোনানো হচ্ছে…")
        VoicePlayer.playPreview(this, VoiceSource.Tts(greet), true,
            done = { toast("প্রিভিউ শেষ") },
            error = { toast(it) },
            gender = inGender)
    }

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
        activeSubPage = null
        if (::subPageBar.isInitialized) subPageBar.visibility = View.GONE
        subPageScrolls.values.forEach { it.visibility = View.GONE }
        for (i in tabScrolls.indices) {
            val active = i == currentTab
            tabScrolls[i].visibility = if (active) View.VISIBLE else View.GONE
            tabNavItems.getOrNull(i)?.let { (wrap, iv, tv) ->
                val tint = if (active) UiKit.BRAND else UiKit.TEXT_MUTED
                iv.imageTintList = android.content.res.ColorStateList.valueOf(tint)
                tv.setTextColor(tint)
                tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                wrap.background = if (active) UiKit.rounded(UiKit.PRIMARY_SOFT, dp(16).toFloat())
                                  else null
            }
        }
        syncBackCallback()
    }

    private fun openSubPage(page: SubPage) {
        closeDrawer()
        activeSubPage = page
        tabScrolls.forEach { it.visibility = View.GONE }
        subPageScrolls.forEach { (p, sv) ->
            sv.visibility = if (p == page) View.VISIBLE else View.GONE
        }
        if (::subPageBar.isInitialized) {
            subPageBar.visibility = View.VISIBLE
            subPageTitle.text = page.titleBn
        }
        // Subtle dim on bottom tabs while inside a drawer sub-page
        tabNavItems.forEach { (wrap, iv, tv) ->
            iv.imageTintList = android.content.res.ColorStateList.valueOf(UiKit.TEXT_MUTED)
            tv.setTextColor(UiKit.TEXT_MUTED)
            tv.typeface = Typeface.DEFAULT
            wrap.background = null
        }
        when (page) {
            SubPage.AI_LOGS -> refreshAiCallLogs()
            SubPage.GEMINI_KEYS -> refreshGeminiKeys()
            SubPage.VIP_DNC -> { refreshVipStatus(); refreshDncStatus() }
            SubPage.LIVE_LOG -> refreshLog()
            SubPage.SERVER_MODE -> {
                Prefs.clearLegacyInfobipCallsConfig(this)
                refreshInfobipVoices()
                refreshInfobipTemplateSpinner()
                refreshInfobipQueueStatus()
                restoreInfobipLastCallStatus(resumePoll = true)
                if (::providerHub.isInitialized) providerHub.refresh()
            }
            else -> {}
        }
        syncBackCallback()
    }

    private fun openDrawer() {
        if (!::drawerOverlay.isInitialized || drawerOpen) return
        drawerOpen = true
        syncBackCallback()
        updateActiveVoiceBadge()
        drawerOverlay.visibility = View.VISIBLE
        drawerScrim.alpha = 0f
        drawerScrim.animate().alpha(1f).setDuration(200).start()
        val w = dp(292).toFloat()
        drawerPanel.translationX = -w
        drawerPanel.animate().translationX(0f).setDuration(220).start()
    }

    private fun closeDrawer() {
        if (!::drawerOverlay.isInitialized || !drawerOpen) return
        drawerOpen = false
        syncBackCallback()
        val w = dp(292).toFloat()
        drawerScrim.animate().alpha(0f).setDuration(170).start()
        drawerPanel.animate().translationX(-w).setDuration(190).withEndAction {
            if (!drawerOpen) drawerOverlay.visibility = View.GONE
        }.start()
    }

    private fun syncBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return
        val need = drawerOpen || activeSubPage != null
        try {
            if (need && !backCallbackRegistered) {
                val cb = backCallback ?: android.window.OnBackInvokedCallback {
                    when {
                        drawerOpen -> closeDrawer()
                        activeSubPage != null -> selectTab(currentTab)
                    }
                }.also { backCallback = it }
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb
                )
                backCallbackRegistered = true
            } else if (!need && backCallbackRegistered) {
                backCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
                backCallbackRegistered = false
            }
        } catch (_: Exception) {}
    }

    private fun toggleDarkMode() {
        val next = !Prefs.getBool(this, Prefs.DARK_MODE, false)
        Prefs.putBool(this, Prefs.DARK_MODE, next)
        recreate()
    }

    @Suppress("DEPRECATION")
    private fun applySystemBars(dark: Boolean) {
        window.statusBarColor = UiKit.BRAND_DARK
        window.navigationBarColor = UiKit.SURFACE
        if (Build.VERSION.SDK_INT >= 30) {
            val decor = window.peekDecorView() ?: return
            decor.post {
                try {
                    val ctrl = window.insetsController ?: return@post
                    ctrl.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)
                    ctrl.setSystemBarsAppearance(
                        if (dark) 0 else WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    )
                } catch (_: Exception) {}
            }
        }
    }

    @SuppressLint("GestureBackNavigation")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            drawerOpen -> closeDrawer()
            activeSubPage != null -> selectTab(currentTab)
            else -> super.onBackPressed()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TAB, currentTab)
        outState.putString(STATE_SUB, activeSubPage?.name)
    }

    // ------------------------------------------------ জীবনচক্র

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = Prefs.getBool(this, Prefs.DARK_MODE, false)
        setTheme(if (dark) R.style.Theme_SimVoiceCall_Dark else R.style.Theme_SimVoiceCall)
        UiKit.applyTheme(dark)
        super.onCreate(savedInstanceState)
        VoicePlayer.initTts(this) { refreshStatus() }

        currentTab = savedInstanceState?.getInt(STATE_TAB, 0) ?: 0
        val restoredSub = savedInstanceState?.getString(STATE_SUB)
            ?.let { runCatching { SubPage.valueOf(it) }.getOrNull() }

        val rootFrame = FrameLayout(this).apply {
            setBackgroundColor(UiKit.BG_CANVAS)
        }

        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiKit.BG_CANVAS)
            fitsSystemWindows = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // ---------- Gradient Header Bar with Hamburger & Theme Toggle
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiKit.gradient(UiKit.BRAND_DARK, UiKit.BRAND_MID)
            setPadding(dp(6), dp(10), dp(12), dp(10))
            elevation = dp(4).toFloat()
        }
        val menuBtn = FrameLayout(this).apply {
            contentDescription = "মেনু খুলুন"
            background = UiKit.rippleButton(Color.TRANSPARENT, Color.parseColor("#33FFFFFF"), dp(24).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                setMargins(0, 0, dp(2), 0)
            }
            addView(UiKit.iconView(this@MainActivity, R.drawable.ic_menu, 24, Color.WHITE).apply {
                layoutParams = FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
            })
            setOnClickListener { openDrawer() }
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(4), 0, dp(6), 0)
            }
        }
        titleCol.addView(TextView(this).apply {
            text = "SIM Voice Call"
            textSize = 18.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(this).apply {
            text = "বাংলা অটো কল ও AI"
            textSize = 11.5f
            setTextColor(Color.parseColor("#BBF7D0"))
        })
        val themeBtn = FrameLayout(this).apply {
            contentDescription = if (dark) "লাইট মোড চালু করুন" else "ডার্ক মোড চালু করুন"
            background = UiKit.rippleButton(Color.TRANSPARENT, Color.parseColor("#33FFFFFF"), dp(24).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            addView(UiKit.iconView(
                this@MainActivity,
                if (dark) R.drawable.ic_sun else R.drawable.ic_theme,
                21, Color.WHITE
            ).apply {
                layoutParams = FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER)
            })
            setOnClickListener { toggleDarkMode() }
        }
        headerServicePill = UiKit.pill(
            this, "● বন্ধ",
            bgColor = Color.parseColor("#2AFFFFFF"),
            textColor = Color.WHITE
        ).apply {
            textSize = 11f
            setPadding(dp(9), dp(4), dp(9), dp(4))
        }
        header.addView(menuBtn)
        header.addView(titleCol)
        header.addView(themeBtn)
        header.addView(headerServicePill)
        shell.addView(header)

        // ---------- Sub-page Back Header Bar (shown when inside a drawer page)
        subPageBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setBackgroundColor(UiKit.SURFACE)
            setPadding(dp(6), dp(4), dp(14), dp(4))
            elevation = dp(2).toFloat()
        }
        val backWrap = FrameLayout(this).apply {
            contentDescription = "পিছনে যান"
            background = UiKit.rippleButton(Color.TRANSPARENT, Color.parseColor("#2215803D"), dp(24).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            addView(UiKit.iconView(this@MainActivity, R.drawable.ic_back, 22, UiKit.TEXT_PRIMARY).apply {
                layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            })
            setOnClickListener { selectTab(currentTab) }
        }
        subPageTitle = TextView(this).apply {
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(4), 0, 0, 0)
            }
        }
        subPageBar.addView(backWrap)
        subPageBar.addView(subPageTitle)
        shell.addView(subPageBar)

        // ---------- Tab & Sub-page Content Area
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
        tabScrolls.clear()
        tabScrolls.addAll(listOf(svHome, svVoice, svQueue, svDial))
        tabScrolls.forEach { frame.addView(it) }

        subPageScrolls.clear()
        val subContents = LinkedHashMap<SubPage, LinearLayout>()
        for (page in SubPage.values()) {
            val (sv, body) = makeTabContainer()
            sv.visibility = View.GONE
            subPageScrolls[page] = sv
            subContents[page] = body
            frame.addView(sv)
        }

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

        // Tappable Active Voice Status Strip
        activeVoicePill = TextView(this).apply {
            text = "♪ সক্রিয় ভয়েস: বাংলা TTS  ·  AI: ফোনের TTS   ›"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.PRIMARY_SOFT_TEXT)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(44)
            background = UiKit.rippleButton(
                UiKit.PRIMARY_SOFT, Color.parseColor("#2215803D"),
                dp(14).toFloat(), UiKit.PRIMARY, dp(1)
            )
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(12)) }
            setOnClickListener { selectTab(1) }
        }
        tabHome.addView(activeVoicePill)

        val statusCard = cardVecIcon(
            tabHome, R.drawable.ic_shield, "সিস্টেম অবস্থা",
            null,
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
        label(statusCard, "রেডিনেস চেক:", 13f, UiKit.BRAND).apply {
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

        // 7-Day Call Activity Chart Card
        val chartCard = cardVecIcon(
            tabHome, R.drawable.ic_log,
            "গত ৭ দিনের কল ও উত্তর",
            null,
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        val legendRow = UiKit.flowRow(this, chartCard)
        fun legendDot(color: Int, text: String) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, dp(14), 0) }
            }
            item.addView(View(this).apply {
                background = UiKit.rounded(color, dp(5).toFloat())
                layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                    setMargins(0, 0, dp(5), 0)
                }
            })
            item.addView(TextView(this).apply {
                this.text = text
                textSize = 11.5f
                setTextColor(UiKit.TEXT_MUTED)
            })
            legendRow.addView(item)
        }
        legendDot(UiKit.PRIMARY, "কল")
        legendDot(UiKit.TEAL, "উত্তর")
        legendDot(UiKit.CLONE_ACCENT, "AI কল")
        historyChart = UiKit.MiniBarChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(148)
            ).apply { setMargins(0, dp(6), 0, 0) }
        }
        chartCard.addView(historyChart)

        // Manual quick test call card
        val quickCard = cardIcon(
            tabHome, "📞",
            "দ্রুত টেস্ট কল",
            null,
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        manualPhone = field(quickCard, "মোবাইল নম্বর (01XXXXXXXXX)")
        manualPhone.inputType = InputType.TYPE_CLASS_PHONE
        manualMessage = field(quickCard, "মেসেজ", Scripts.DEFAULT_MANUAL, multiline = true)
        genderPicker(quickCard, "কণ্ঠ বাছাই:", Prefs.OUTGOING_VOICE_GENDER)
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

        // Setup checklist card
        val setupCard = cardIcon(
            tabHome, "⚙",
            "সেটআপ ও অনুমতি",
            null,
            UiKit.INFO_BG, UiKit.INFO_TEXT
        )
        btn(setupCard, "ডিফল্ট ডায়ালার করুন", UiKit.BtnStyle.PRIMARY) { requestDialerRole() }
        val sRow1 = UiKit.buttonRow(this, setupCard)
        btn(sRow1, "মূল অনুমতি দিন", UiKit.BtnStyle.TONAL, weight = 1f) { requestCorePermissions() }
        btn(sRow1, "ব্যাটারি ছাড়", UiKit.BtnStyle.OUTLINE, weight = 1f) { requestBatteryExemption() }
        val sRow2 = UiKit.buttonRow(this, setupCard)
        btn(sRow2, "Exact Alarm অনুমতি", UiKit.BtnStyle.OUTLINE, weight = 1f) { requestExactAlarm() }
        btn(sRow2, "পুরো স্ক্রিন কল UI", UiKit.BtnStyle.OUTLINE, weight = 1f) { requestFullScreenIntent() }
        label(setupCard, "কোন SIM দিয়ে কল যাবে:", 13f, UiKit.TEXT_MUTED)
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
        val voiceModeCard = cardVecIcon(
            tabVoice, R.drawable.ic_voice,
            "ভয়েস মোড",
            null,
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
            updateActiveVoiceBadge()
        }
        voiceModeCard.addView(sourceGroup)
        UiKit.divider(this, voiceModeCard)
        genderPicker(voiceModeCard, "আউটগোয়িং কণ্ঠ:", Prefs.OUTGOING_VOICE_GENDER)
        label(voiceModeCard, "হাইব্রিড শুরুর সম্ভাষণ ({greeting} ও {name}):", 13f, UiKit.TEXT_MUTED)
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
        check(voiceModeCard, "ভলিউম বুস্ট (+7dB)", Prefs.BOOST, true)

        val loopbackCard = cardIcon(
            tabVoice, "🎧",
            "USB-C / 3.5mm লুপব্যাক কেবল",
            null,
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        loopbackHwPill = UiKit.pill(this, "কেবল যাচাই হচ্ছে…", UiKit.SURFACE_SUBTLE, UiKit.TEXT_SECONDARY)
        loopbackCard.addView(loopbackHwPill)
        label(
            loopbackCard,
            "লুপব্যাক কেবল বা স্প্লিটার যুক্ত থাকলে অ্যাপ ফোনের স্পিকার বন্ধ রেখে সরাসরি কেবলে ভয়েস পাঠাবে।",
            12f,
            UiKit.TEXT_MUTED
        )
        label(loopbackCard, "অডিও আউটপুট মোড:", 13f, UiKit.TEXT_MUTED)
        val outModes = listOf(
            "স্মার্ট অটো (কেবল থাকলে লুপব্যাক, নইলে স্পিকার)",
            "লুপব্যাক কেবল (USB-C / 3.5mm)",
            "শুধু ফোনের স্পিকার"
        )
        val outModeIdx = when (AudioRouter.currentMode(this)) {
            AudioOutputMode.LOOPBACK -> 1
            AudioOutputMode.SPEAKER -> 2
            AudioOutputMode.AUTO -> 0
        }
        spinner(loopbackCard, outModes, outModeIdx) { pos ->
            val mode = when (pos) {
                1 -> AudioOutputMode.LOOPBACK.name
                2 -> AudioOutputMode.SPEAKER.name
                else -> AudioOutputMode.AUTO.name
            }
            Prefs.putString(this, Prefs.AUDIO_OUTPUT_MODE, mode)
            refreshLoopbackHardwareUi()
        }
        val initLoopVol = Prefs.getInt(this, Prefs.LOOPBACK_VOLUME_PCT, 95).coerceIn(25, 100)
        loopbackVolLabel = label(loopbackCard, "লুপব্যাক ভলিউম লেভেল: ${initLoopVol}%", 13f, UiKit.TEXT_MUTED)
        loopbackCard.addView(SeekBar(this).apply {
            max = 75 // 25..100
            progress = initLoopVol - 25
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val pct = 25 + p
                    loopbackVolLabel.text = "লুপব্যাক ভলিউম লেভেল: ${pct}%"
                    if (fromUser) Prefs.putInt(this@MainActivity, Prefs.LOOPBACK_VOLUME_PCT, pct)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        val initBoostDb = AudioRouter.effectiveLoopbackBoostDb(this)
        val initBoostOn = Prefs.getBool(this, Prefs.LOOPBACK_BOOST, true)
        check(loopbackCard, "লুপব্যাক অবস্থায় ভলিউম বুস্ট চালু রাখুন", Prefs.LOOPBACK_BOOST, true) { on ->
            if (::loopbackBoostSeek.isInitialized) {
                loopbackBoostSeek.isEnabled = on
                loopbackBoostSeek.alpha = if (on) 1f else 0.45f
            }
            if (::loopbackBoostHint.isInitialized) {
                loopbackBoostHint.text = if (on) {
                    AudioRouteLogic.boostLevelWarningBn(AudioRouter.effectiveLoopbackBoostDb(this))
                } else {
                    "বুস্ট বন্ধ — শুধু লুপব্যাক ভলিউম লেভেল কাজ করবে"
                }
            }
        }
        loopbackBoostLabel = label(loopbackCard, "লুপব্যাক বুস্ট লেভেল: +${initBoostDb}dB", 13f, UiKit.TEXT_MUTED)
        loopbackBoostSeek = SeekBar(this).apply {
            max = 15 // 0..15 dB
            progress = initBoostDb
            isEnabled = initBoostOn
            alpha = if (initBoostOn) 1f else 0.45f
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val db = AudioRouteLogic.clampLoopbackBoostDb(p)
                    loopbackBoostLabel.text = "লুপব্যাক বুস্ট লেভেল: +${db}dB"
                    if (::loopbackBoostHint.isInitialized) {
                        loopbackBoostHint.text = AudioRouteLogic.boostLevelWarningBn(db)
                    }
                    if (fromUser) Prefs.putInt(this@MainActivity, Prefs.LOOPBACK_BOOST_DB, db)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        loopbackCard.addView(loopbackBoostSeek)
        loopbackBoostHint = label(
            loopbackCard,
            if (initBoostOn) AudioRouteLogic.boostLevelWarningBn(initBoostDb)
            else "বুস্ট বন্ধ — শুধু লুপব্যাক ভলিউম লেভেল কাজ করবে",
            11f,
            UiKit.TEXT_MUTED
        )
        check(loopbackCard, "কণ্ঠ স্পষ্টতা ইকুয়ালাইজার (ভয়েস EQ)", Prefs.LOOPBACK_CLARITY_EQ, true)
        check(loopbackCard, "শব্দ ফাটা রোধ (অডিও লিমিটার, ঐচ্ছিক)", Prefs.LOOPBACK_LIMITER, false)
        check(loopbackCard, "কলে সাউন্ড কমানো রোধ (অ্যাক্সেসিবিলিটি চ্যানেল)", Prefs.LOOPBACK_ACCESSIBILITY_STREAM, false)
        label(
            loopbackCard,
            "স্পিকার বা লুপব্যাক — দুই মোডেই কলে সাউন্ড খুব আস্তে শোনা গেলে এটি চালু করে টেস্ট কল দিন (কিছু Samsung ফোনে কলে মিডিয়া সাউন্ড কমিয়ে দেয়)।",
            11f,
            UiKit.TEXT_MUTED
        )
        loopbackTestBtn = btn(loopbackCard, "🎙 লুপব্যাক কেবল টেস্ট (মাইক যাচাই)", UiKit.BtnStyle.TONAL) {
            startLoopbackTest()
        }
        btn(loopbackCard, "☁️ Infobip ডিজিটাল টেস্ট কল (API)", UiKit.BtnStyle.OUTLINE) {
            openSubPage(SubPage.SERVER_MODE)
        }
        loopbackMeterBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(8)
            ).apply { setMargins(0, dp(6), 0, dp(4)) }
        }
        loopbackCard.addView(loopbackMeterBar)
        loopbackTestResult = label(loopbackCard, "", 12f, UiKit.TEXT_MUTED).apply {
            visibility = View.GONE
        }
        loopbackPlayBtn = btn(
            loopbackCard,
            "▶ মাইকের রেকর্ড শুনুন (ইয়ারফোন খুলে শুনুন)",
            UiKit.BtnStyle.OUTLINE
        ) {
            playLoopbackRecording()
        }.apply {
            visibility = if (AudioRouter.lastTestWavFile(this@MainActivity).exists()) View.VISIBLE else View.GONE
        }

        val recCard = cardIcon(
            tabVoice, "🎙",
            "ভয়েস রেকর্ড ও লাইব্রেরি",
            null,
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        recordNameField = field(recCard, "রেকর্ডিংয়ের নাম")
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
            "TTS ও AI ভয়েস স্টুডিও",
            null,
            UiKit.INFO_BG, UiKit.INFO_TEXT
        )
        studioText = field(studioCard, "বাংলা/English লেখা", Scripts.DEFAULT_MANUAL, multiline = true)
        genderPicker(studioCard, "কণ্ঠের ধরন:", Prefs.OUTGOING_VOICE_GENDER)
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
            progress = Prefs.getInt(this@MainActivity, Prefs.TTS_SPEED, 105) - 50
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
        check(studioCard, "স্বয়ংক্রিয় বাংলা উচ্চারণ",
            Prefs.TTS_NATURAL_NORMALIZE, true)
        check(studioCard, "বাক্যের মাঝে স্বাভাবিক বিরতি",
            Prefs.TTS_SENTENCE_PAUSE, true)
        label(studioCard, "বিরতির সময়:", 13f, UiKit.TEXT_MUTED)
        val pauseOptions = listOf(250, 350, 500)
        spinner(studioCard, pauseOptions.map { "${it} ms" },
            pauseOptions.indexOf(Prefs.getInt(this, Prefs.TTS_PAUSE_MS, 250)).coerceAtLeast(0)) { pos ->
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
            null,
            UiKit.CLONE_SOFT, UiKit.CLONE_TEXT
        )
        elevenKeyStatus = label(cloneCard, "", 12f, UiKit.CLONE_TEXT)
        elevenKeyField = field(cloneCard, "ElevenLabs API key", password = true)
        val elKeyRow = UiKit.buttonRow(this, cloneCard)
        btn(elKeyRow, "key সেভ", UiKit.BtnStyle.PRIMARY, weight = 1f) {
            val k = elevenKeyField.text.toString().trim()
            if (k.length < 10) { toast("সঠিক ElevenLabs API key লিখুন"); return@btn }
            SecureStore.saveElevenKey(this, k)
            elevenKeyField.setText("")
            refreshElevenStatus()
            toast("ElevenLabs API key সেভ হয়েছে")
            AppLog.add(this, "ElevenLabs API key সেভ করা হয়েছে")
        }
        btn(elKeyRow, "key মুছুন", UiKit.BtnStyle.DANGER_SOFT, weight = 1f) {
            SecureStore.removeElevenKey(this)
            elevenVoices = emptyList()
            refreshElevenStatus()
            toast("ElevenLabs API key মুছে ফেলা হয়েছে")
        }
        UiKit.divider(this, cloneCard)
        btn(cloneCard, "↻ ভয়েস তালিকা আনুন", UiKit.BtnStyle.TONAL) {
            fetchElevenVoices()
        }
        val savedVoiceName = Prefs.getString(this, Prefs.ELEVEN_VOICE_NAME, "")
        val initialSpinnerItems = if (savedVoiceName.isNotBlank()) {
            listOf("বর্তমান: $savedVoiceName")
        } else listOf("ভয়েস বাছুন বা নিচে ID দিন")
        elevenVoiceSpinner = spinner(cloneCard, initialSpinnerItems, 0) { pos ->
            if (!elevenSpinnerReady || pos <= 0) return@spinner
            val v = elevenVoices.getOrNull(pos - 1) ?: return@spinner
            elevenVoiceIdField.setText(v.voiceId)
            Prefs.putString(this, Prefs.ELEVEN_VOICE_ID, v.voiceId)
            Prefs.putString(this, Prefs.ELEVEN_VOICE_NAME, v.name)
            refreshElevenStatus()
            toast("বাছা ভয়েস: ${v.name}")
        }
        label(cloneCard, "Voice ID:", 13f, UiKit.TEXT_MUTED)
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
        val qControlCard = cardVecIcon(tabQueue, R.drawable.ic_queue, "কিউ কন্ট্রোল", null, UiKit.PRIMARY_SOFT, UiKit.BRAND)
        bulkProgressBar = UiKit.progressBar(this, qControlCard)
        progressText = label(qControlCard, "", 13f, UiKit.TEXT_PRIMARY)
        dailyStatsText = label(qControlCard, "", 13f, UiKit.BRAND)
        btn(qControlCard, "▶ কিউ / ফলো-আপ শুরু করুন", UiKit.BtnStyle.PRIMARY) {
            if (!ensureCallPermissions()) return@btn
            if (!CallEngine.isDefaultDialer(this)) {
                AlertDialog.Builder(this)
                    .setTitle("ডিফল্ট ডায়ালার প্রয়োজন")
                    .setMessage("ডিফল্ট ডায়ালার না হলে কল ধরা বা কাটা ঠিকমতো বোঝা যাবে না। টাইমার মোডে চালাতে চান?")
                    .setPositiveButton("ডিফল্ট ডায়ালার করুন") { _, _ -> requestDialerRole() }
                    .setNegativeButton("টাইমার মোডে শুরু") { _, _ ->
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
            "নম্বর যোগ করুন",
            "শুধু 01[3-9]… মোবাইল নম্বর যোগ হবে",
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
            "স্ক্রিপ্ট টেমপ্লেট",
            "{greeting} ও {name} ব্যবহার করতে পারেন",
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
            null,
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
        check(paceCard, "র‍্যান্ডম বিরতি", Prefs.RANDOM_DELAY_ENABLED, false)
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
        check(paceCard, "উত্তর না পেলে ফলো-আপ কল", Prefs.FOLLOWUP_ENABLED, true) {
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
        check(paceCard, "কিউ চলাকালে ফোন জাগিয়ে রাখা", Prefs.WAKE_LOCK, false)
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

        val listCard = cardVecIcon(tabQueue, R.drawable.ic_queue, "কিউ তালিকা ও রিপোর্ট", null, UiKit.PRIMARY_SOFT, UiKit.BRAND)
        UiKit.searchBox(this, listCard, "নাম বা নম্বর খুঁজুন…") { q ->
            queueSearchQuery = q.trim()
            refreshProgress()
        }
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(2), 0, dp(6)) }
        }
        queueChipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        chipScroll.addView(queueChipRow)
        listCard.addView(chipScroll)
        rebuildQueueChips()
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
        queueCardsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listCard.addView(queueCardsBox)
        queueText = label(listCard, "", 12.5f, UiKit.TEXT_MUTED)

        // ============================================================ TAB 4: ডায়াল
        val dialCard = cardVecIcon(
            tabDial, R.drawable.ic_dial,
            "ডায়ালপ্যাড",
            null,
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

        // ============================================================ DRAWER SUB-PAGES
        val serverCard = cardVecIcon(
            subContents.getValue(SubPage.SERVER_MODE), R.drawable.ic_server,
            "সার্ভার অর্ডার অটো মোড",
            null,
            UiKit.INFO_BG, UiKit.INFO_TEXT
        )
        serverUrlField = field(serverCard, "সার্ভার URL",
            Prefs.getString(this, Prefs.SERVER_URL, ServerClient.DEFAULT_BASE))
        apiKeyField = field(serverCard,
            if (SecureStore.hasApiKey(this)) "API key সেভ আছে (বদলাতে নতুনটা লিখুন)"
            else "API key", password = true)
        btn(serverCard, "API key সেভ", UiKit.BtnStyle.TONAL) {
            ServerClient.validateBase(serverUrlField.text.toString().trim())?.let {
                toast(it); return@btn
            }
            val key = apiKeyField.text.toString().trim()
            if (key.isEmpty()) { toast("API key লিখুন"); return@btn }
            SecureStore.saveApiKey(this, key)
            Prefs.putString(this, Prefs.SERVER_URL, serverUrlField.text.toString().trim())
            apiKeyField.setText("")
            toast("API key সেভ হয়েছে")
            AppLog.add(this, "API key সেভ করা হয়েছে")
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
        serverFetchToQueueBtn = btn(
            serverCard,
            "📥 সার্ভারের অর্ডার কিউতে আনুন (pending + no_response)",
            UiKit.BtnStyle.TONAL
        ) {
            fetchServerOrdersToQueue()
        }

        providerHub = CloudProviderHub(
            ctx = this,
            handler = handler,
            parent = subContents.getValue(SubPage.SERVER_MODE),
            toast = { toast(it) },
            confirm = { msg, yes -> confirm(msg, yes) },
            getSelectedVoices = { getSelectedInfobipVoices() },
            openVoiceTab = { stopInfobipPreview(); selectTab(1) },
            onQueueUpdated = { refreshProgress(); refreshInfobipQueueStatus() }
        )
        providerHub.attachHubHeader()

        val infobipCard = cardVecIcon(
            subContents.getValue(SubPage.SERVER_MODE), R.drawable.ic_voice,
            "Infobip Voice API (ডিজিটাল টেস্ট কল)",
            "ফ্রি ট্রায়ালে ১৫টি কল (শুধু ভেরিফাই করা নম্বরে) — ১০০% ক্লিয়ার ডিজিটাল ভয়েস",
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        infobipKeyStatus = label(
            infobipCard,
            if (SecureStore.hasInfobipKey(this)) "✅ Infobip API key সেভ আছে (এনক্রিপ্টেড)"
            else "Infobip API key সেভ নেই — পোর্টাল থেকে Base URL ও API key বসান",
            12f,
            if (SecureStore.hasInfobipKey(this)) UiKit.PRIMARY_SOFT_TEXT else UiKit.TEXT_MUTED
        )
        btn(infobipCard, "⚡ সব ঠিক করে দাও (এক ট্যাপ সেটআপ)", UiKit.BtnStyle.TONAL) {
            infobipBaseUrlField.setText("https://4kp1l8.api.infobip.com")
            infobipFromField.setText("")
            infobipToField.setText("8801636410157")
            infobipLangSpinner.setSelection(0)
            Prefs.putString(this, Prefs.INFOBIP_LANG, "bn")
            toast("URL, To ও বাংলা সেট হয়েছে — এবার API key পেস্ট করে টেস্ট কল দিন")
        }
        fun copyInfobipText(labelBn: String, text: String) {
            val clean = text.trim()
            if (clean.isEmpty()) { toast("$labelBn খালি আছে"); return }
            val cm = getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText(labelBn, clean))
            toast("$labelBn কপি হয়েছে")
        }
        infobipBaseUrlField = field(
            infobipCard,
            "Infobip Base URL (শুধু https://xxxx.api.infobip.com)",
            Prefs.getString(this, Prefs.INFOBIP_BASE_URL, "")
        )
        val ibUrlRow = UiKit.buttonRow(this, infobipCard)
        btn(ibUrlRow, "📋 URL কপি", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            copyInfobipText("Base URL", infobipBaseUrlField.text.toString())
        }
        infobipApiKeyField = field(
            infobipCard,
            if (SecureStore.hasInfobipKey(this)) "নতুন Infobip API key (বদলাতে লিখুন)"
            else "Infobip API key",
            password = true
        )
        btn(infobipCard, "📋 ক্লিপবোর্ড থেকে API key পেস্ট ও সেভ", UiKit.BtnStyle.OUTLINE) {
            val cm = getSystemService(ClipboardManager::class.java)
            val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
            if (pasted.isEmpty()) {
                toast("ক্লিপবোর্ডে কোনো API key পাওয়া যায়নি")
                return@btn
            }
            if (pasted.length < 8 || pasted.any { it.isWhitespace() }) {
                toast("ক্লিপবোর্ডের লেখাটি বৈধ API key মনে হচ্ছে না (কোনো স্পেস ছাড়া শুধু key কপি করুন)")
                return@btn
            }
            SecureStore.saveInfobipKey(this, pasted)
            infobipApiKeyField.setText("")
            val tail = if (pasted.length >= 4) pasted.takeLast(4) else ""
            val maskNote = if (tail.isNotEmpty()) " (••••$tail)" else ""
            infobipKeyStatus.text = "✅ Infobip API key সেভ আছে (এনক্রিপ্টেড)$maskNote"
            infobipKeyStatus.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
            toast("API key এনক্রিপ্টেড সেভ হয়েছে$maskNote")
        }
        val ibKeyRow = UiKit.buttonRow(this, infobipCard)
        btn(ibKeyRow, "API key ও URL সেভ", UiKit.BtnStyle.TONAL, weight = 1f) {
            val baseRaw = infobipBaseUrlField.text.toString().trim()
            val normalizedBase = InfobipClient.normalizeBaseUrl(baseRaw)
            if (normalizedBase == null) {
                toast("ভুল Base URL — শুধু https://xxxx.api.infobip.com অনুমোদিত")
                return@btn
            }
            Prefs.putString(this, Prefs.INFOBIP_BASE_URL, normalizedBase)
            infobipBaseUrlField.setText(normalizedBase)
            val key = infobipApiKeyField.text.toString().trim()
            if (key.isNotEmpty()) {
                SecureStore.saveInfobipKey(this, key)
                infobipApiKeyField.setText("")
            }
            val hasKey = SecureStore.hasInfobipKey(this)
            infobipKeyStatus.text = if (hasKey) "✅ Infobip API key সেভ আছে (এনক্রিপ্টেড)"
            else "Base URL সেভ হয়েছে — এবার API key লিখুন বা পেস্ট করুন"
            infobipKeyStatus.setTextColor(if (hasKey) UiKit.PRIMARY_SOFT_TEXT else UiKit.WARN_TEXT)
            toast(if (hasKey) "Infobip সেটিংস সেভ হয়েছে" else "Base URL সেভ হয়েছে, API key বাকি")
        }
        btn(ibKeyRow, "মুছুন", UiKit.BtnStyle.DANGER_SOFT, weight = 0.6f) {
            SecureStore.removeInfobipKey(this)
            infobipApiKeyField.setText("")
            infobipKeyStatus.text = "Infobip API key মুছে ফেলা হয়েছে"
            infobipKeyStatus.setTextColor(UiKit.TEXT_MUTED)
            toast("Infobip API key মুছে ফেলা হয়েছে")
        }
        infobipFromField = field(
            infobipCard,
            "From নম্বর (ঐচ্ছিক — ট্রায়ালে খালি রাখাই নিরাপদ)",
            Prefs.getString(this, Prefs.INFOBIP_FROM, "")
        )
        infobipFromWarningText = label(infobipCard, "", 11.5f, UiKit.TEXT_MUTED)
        fun updateInfobipFromWarning() {
            val fromVal = infobipFromField.text.toString().trim()
            if (fromVal.isEmpty()) {
                infobipFromWarningText.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
                infobipFromWarningText.text = "✅ ট্রায়ালে From খালি রাখাই নিরাপদ (Infobip ডিফল্ট কলার আইডি দেবে)।"
            } else {
                infobipFromWarningText.setTextColor(UiKit.WARN_TEXT)
                infobipFromWarningText.text = "⚠️ সতর্কতা: নিজের কেনা/ভেরিফাই করা কলার নম্বর না হলে From দিলে কল প্রত্যাখ্যাত হতে পারে — নিশ্চিত না হলে খালি রাখুন।"
            }
        }
        updateInfobipFromWarning()
        infobipFromField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { updateInfobipFromWarning() }
        })
        infobipToField = field(
            infobipCard,
            "To নম্বর (ভেরিফাই করা BD নম্বর, যেমন 017XXXXXXXX)",
            Prefs.getString(this, Prefs.INFOBIP_TO, "")
        )
        val ibToRow = UiKit.buttonRow(this, infobipCard)
        btn(ibToRow, "📋 To কপি", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            copyInfobipText("To নম্বর", infobipToField.text.toString())
        }
        label(infobipCard, "ভয়েস ভাষা (TTS):", 13f, UiKit.TEXT_MUTED)
        val ibLangs = InfobipClient.LANGUAGES
        val savedIbLang = InfobipClient.normalizeLanguage(Prefs.getString(this, Prefs.INFOBIP_LANG, "bn"))
        infobipLangSpinner = spinner(
            infobipCard,
            ibLangs.map { it.second },
            ibLangs.indexOfFirst { it.first == savedIbLang }.coerceAtLeast(0)
        ) { pos ->
            ibLangs.getOrNull(pos)?.let { Prefs.putString(this, Prefs.INFOBIP_LANG, it.first) }
        }
        label(infobipCard, "স্ক্রিপ্ট টেমপ্লেট (বাছলে মেসেজ ঘরে বসবে):", 12.5f, UiKit.TEXT_MUTED)
        infobipTemplateSpinner = spinner(
            infobipCard,
            listOf("— টেমপ্লেট বাছুন —"),
            0
        ) { pos ->
            if (syncingInfobipTpl || pos <= 0) return@spinner
            val tpl = infobipTemplates.getOrNull(pos - 1) ?: return@spinner
            infobipMsgField.setText(tpl.body)
            Prefs.putString(this, Prefs.INFOBIP_MESSAGE, tpl.body)
            toast("টেমপ্লেট বসেছে: ${tpl.title}")
        }
        refreshInfobipTemplateSpinner()
        infobipMsgField = field(
            infobipCard,
            "টেস্ট ভয়েস মেসেজ (বাংলা/English TTS)",
            Prefs.getString(
                this,
                Prefs.INFOBIP_MESSAGE,
                "আসসালামু আলাইকুম। মুনসি স্টোর থেকে আপনার অর্ডার কনফার্ম করার জন্য কল করেছি। ধন্যবাদ।"
            ),
            multiline = true
        )
        val ibMsgRow = UiKit.buttonRow(this, infobipCard)
        btn(ibMsgRow, "📋 মেসেজ কপি", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            copyInfobipText("মেসেজ", infobipMsgField.text.toString())
        }
        infobipAudioUrlField = field(
            infobipCard,
            "অথবা পাবলিক MP3/WAV/M4A URL (ঐচ্ছিক, https://... — দিলে এটাই বাজবে)",
            Prefs.getString(this, Prefs.INFOBIP_AUDIO_URL, "")
        )
        val ibAudioRow = UiKit.buttonRow(this, infobipCard)
        btn(ibAudioRow, "📋 Audio URL কপি", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            copyInfobipText("Audio URL", infobipAudioUrlField.text.toString())
        }
        check(
            infobipCard,
            "রিং না হলে রিট্রাই (২ মিনিট পর পর সর্বোচ্চ ৪ বার; ringTimeout 45s, validity 30m)",
            Prefs.INFOBIP_RETRY_ENABLED,
            false
        )
        label(
            infobipCard,
            "⚠️ ফ্রি ট্রায়ালে প্রতিটি রিট্রাই আপনার ফ্রি কল কোটা খরচ করবে — টেস্টের সময় দরকার না হলে বন্ধ রাখুন।",
            11.5f,
            UiKit.WARN_TEXT
        )
        Prefs.clearLegacyInfobipCallsConfig(this)
        infobipResultText = label(infobipCard, "", 12f, UiKit.TEXT_MUTED).apply {
            visibility = View.GONE
        }
        infobipTestBtn = btn(infobipCard, "📞 Infobip ডিজিটাল টেস্ট কল পাঠান", UiKit.BtnStyle.PRIMARY) {
            val baseInput = infobipBaseUrlField.text.toString().trim()
            val typedKey = infobipApiKeyField.text.toString().trim()
            val candidateKey = if (typedKey.isNotEmpty()) typedKey else SecureStore.infobipKey(this)
            val fromRaw = infobipFromField.text.toString().trim()
            val toRaw = infobipToField.text.toString().trim()
            val msgText = infobipMsgField.text.toString().trim()
            val audioUrl = infobipAudioUrlField.text.toString().trim()
            val lang = InfobipClient.normalizeLanguage(
                ibLangs.getOrNull(infobipLangSpinner.selectedItemPosition)?.first
                    ?: Prefs.getString(this, Prefs.INFOBIP_LANG, "bn")
            )

            // Validate EVERYTHING before persisting any prefs or replacing the saved encrypted API key.
            val req = try {
                InfobipClient.validateRequest(
                    baseUrlRaw = baseInput,
                    apiKeyRaw = candidateKey,
                    fromRaw = fromRaw,
                    toRaw = toRaw,
                    textRaw = msgText,
                    languageRaw = lang,
                    audioFileUrlRaw = audioUrl
                )
            } catch (e: Exception) {
                val errMsg = "❌ ${e.message ?: "তথ্য সঠিক নয়"}"
                infobipResultText.visibility = View.VISIBLE
                infobipResultText.setTextColor(UiKit.WARN_TEXT)
                infobipResultText.text = errMsg
                toast(e.message ?: "তথ্য সঠিক নয়")
                return@btn
            }

            if (typedKey.isNotEmpty()) {
                SecureStore.saveInfobipKey(this, req.apiKey)
                infobipApiKeyField.setText("")
                val tail = if (req.apiKey.length >= 4) req.apiKey.takeLast(4) else ""
                val maskNote = if (tail.isNotEmpty()) " (••••$tail)" else ""
                infobipKeyStatus.text = "✅ Infobip API key সেভ আছে (এনক্রিপ্টেড)$maskNote"
                infobipKeyStatus.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
            }
            val prevCachedUrl = Prefs.getString(this, Prefs.INFOBIP_AUDIO_URL, "")
            val prevCachedExp = Prefs.getLong(this, Prefs.INFOBIP_AUDIO_EXPIRES_AT_MS, 0L)
            val prevCachedSig = Prefs.getString(this, Prefs.INFOBIP_AUDIO_SOURCE_SIG, "")
            if (req.audioFileUrl != prevCachedUrl) {
                Prefs.putLong(this, Prefs.INFOBIP_AUDIO_EXPIRES_AT_MS, 0L)
                Prefs.putString(this, Prefs.INFOBIP_AUDIO_SOURCE_SIG, "")
            }
            Prefs.putString(this, Prefs.INFOBIP_BASE_URL, req.baseUrl)
            Prefs.putString(this, Prefs.INFOBIP_FROM, req.from)
            Prefs.putString(this, Prefs.INFOBIP_TO, req.to)
            Prefs.putString(this, Prefs.INFOBIP_LANG, req.language)
            Prefs.putString(this, Prefs.INFOBIP_MESSAGE, req.text)
            Prefs.putString(this, Prefs.INFOBIP_AUDIO_URL, req.audioFileUrl)
            infobipBaseUrlField.setText(req.baseUrl)
            infobipFromField.setText(req.from)
            infobipToField.setText(req.to)

            infobipTestBtn.isEnabled = false
            infobipUploadSendBtn.isEnabled = false
            infobipTestBtn.text = "⏳ Infobip কল পাঠানো হচ্ছে…"
            infobipResultText.visibility = View.VISIBLE
            infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
            infobipResultText.text = "অনুরোধ পাঠানো হচ্ছে…"

            val retryCfg = InfobipClient.CallRetryConfig(
                retryEnabled = Prefs.getBool(this, Prefs.INFOBIP_RETRY_ENABLED, false)
            )
            val matchingLocalFile = if (req.audioFileUrl.isNotEmpty() && req.audioFileUrl == prevCachedUrl && prevCachedSig.isNotBlank()) {
                Recordings.list(this)
                    .map { Recordings.file(this, it) }
                    .firstOrNull { it.exists() && InfobipClient.fileSignature(it) == prevCachedSig }
            } else null

            Thread {
                try {
                    val expForUrl = if (req.audioFileUrl.isNotEmpty() && req.audioFileUrl == prevCachedUrl) prevCachedExp else 0L
                    var refreshedUrl = ""
                    var refreshedExp = 0L
                    val res = if (
                        req.audioFileUrl.isNotEmpty() &&
                        expForUrl > 0L &&
                        InfobipClient.isAudioUrlExpiredOrExpiring(expForUrl, retryCfg) &&
                        matchingLocalFile != null
                    ) {
                        InfobipClient.validateAudioFile(matchingLocalFile)
                        InfobipClient.uploadAndSendAudioCall(
                            baseUrlRaw = req.baseUrl,
                            apiKey = req.apiKey,
                            fromRaw = req.from,
                            toRaw = req.to,
                            audioFile = matchingLocalFile,
                            retryConfig = retryCfg,
                            audioProber = InfobipClient.defaultRemoteAudioProber,
                            onProgress = { msg ->
                                handler.post {
                                    infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
                                    infobipResultText.text = "⏳ পুরোনো URL মেয়াদোত্তীর্ণ — $msg"
                                }
                            }
                        ).also {
                            refreshedUrl = it.audioFileUrl
                            refreshedExp = it.audioExpiresAtMs
                        }
                    } else {
                        if (req.audioFileUrl.isNotEmpty()) {
                            handler.post {
                                infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
                                infobipResultText.text = "⏳ Audio URL (HEAD, ধরন ও <৪MB) ও মেয়াদ যাচাই হচ্ছে…"
                            }
                        }
                        InfobipClient.sendVoiceCall(
                            baseUrlRaw = req.baseUrl,
                            apiKey = req.apiKey,
                            fromRaw = req.from,
                            toRaw = req.to,
                            text = req.text,
                            language = req.language,
                            audioFileUrl = req.audioFileUrl,
                            retryConfig = retryCfg,
                            audioProber = if (req.audioFileUrl.isNotEmpty()) InfobipClient.defaultRemoteAudioProber else null,
                            audioExpiresAtMs = expForUrl
                        )
                    }
                    val activeAudioUrl = res.audioFileUrl.ifBlank { req.audioFileUrl }
                    val displayText = if (res.isDelivered) {
                        "✅ কল DELIVERED হয়েছে (${res.statusName}): ${res.description}" +
                            if (res.messageId.isNotBlank()) "\nID: ${res.messageId}" else ""
                    } else {
                        InfobipClient.formatSingleCallPendingBn(res.statusName, res.messageId, res.description)
                    }
                    persistInfobipSingleCallState(
                        messageId = res.messageId,
                        to = req.to,
                        groupName = res.groupName.ifBlank { "PENDING" },
                        terminal = res.isTerminal,
                        statusText = displayText
                    )
                    AppLog.add(this, "Infobip কল আপলোড/কিউ: ${res.statusName} (${res.messageId})")
                    handler.post {
                        if (refreshedUrl.isNotBlank() && refreshedExp > 0L) {
                            infobipAudioUrlField.setText(refreshedUrl)
                            Prefs.putString(this, Prefs.INFOBIP_AUDIO_URL, refreshedUrl)
                            Prefs.putLong(this, Prefs.INFOBIP_AUDIO_EXPIRES_AT_MS, refreshedExp)
                            matchingLocalFile?.let {
                                Prefs.putString(this, Prefs.INFOBIP_AUDIO_SOURCE_SIG, InfobipClient.fileSignature(it))
                            }
                        }
                        infobipTestBtn.isEnabled = true
                        infobipUploadSendBtn.isEnabled = true
                        infobipTestBtn.text = "📞 Infobip ডিজিটাল টেস্ট কল পাঠান"
                        infobipResultText.setTextColor(
                            if (res.isDelivered) UiKit.PRIMARY_SOFT_TEXT else UiKit.TEXT_SECONDARY
                        )
                        infobipResultText.text = displayText
                        toast(
                            if (res.isDelivered) "Infobip কল DELIVERED হয়েছে"
                            else "Queue-তে আছে — final status চেক হচ্ছে…"
                        )
                        if (!res.isTerminal && res.messageId.isNotBlank()) {
                            pollSingleInfobipCallStatus(req.baseUrl, req.apiKey, res.messageId, activeAudioUrl, immediate = false)
                        }
                    }
                } catch (e: Exception) {
                    val safeErr = InfobipClient.sanitizeErrorDetail(
                        e.message ?: "কল পাঠানো যায়নি",
                        req.apiKey
                    )
                    val errDisplay = "❌ $safeErr"
                    persistInfobipSingleCallState(
                        messageId = "",
                        to = req.to,
                        groupName = "REJECTED",
                        terminal = true,
                        statusText = errDisplay
                    )
                    AppLog.add(this, "Infobip কল ব্যর্থ: $safeErr")
                    handler.post {
                        infobipTestBtn.isEnabled = true
                        infobipUploadSendBtn.isEnabled = true
                        infobipTestBtn.text = "📞 Infobip ডিজিটাল টেস্ট কল পাঠান"
                        infobipResultText.setTextColor(UiKit.WARN_TEXT)
                        infobipResultText.text = errDisplay
                        toast(safeErr)
                    }
                }
            }.start()
        }

        UiKit.divider(this, infobipCard)
        label(infobipCard, "🎙️ আপলোডের আগে ভয়েস বাছাই ও শুনুন (একাধিক বাছাই সমর্থিত):", 13f, UiKit.TEXT_PRIMARY)
        label(
            infobipCard,
            "কোনো Calls Configuration বা webhook লাগবে না। প্রতিটি ভয়েস ▶ দিয়ে আগে শুনে নিন। একাধিক ভয়েস টিক দিলে বাল্ক কলে পালাক্রমে (A/B) যাবে। ফ্রি টেম্পোরারি হোস্ট (litterbox.catbox.moe, ১ ঘণ্টা পর অটো-ডিলিট) — API key যাবে না। সমর্থিত: M4A/MP3/WAV/AAC/OGG (৪ MB-এর কম)।",
            11.5f,
            UiKit.TEXT_MUTED
        )
        infobipVoiceFilterRow = UiKit.flowRow(this, infobipCard)
        infobipVoiceListBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(this@MainActivity, 4)
                bottomMargin = UiKit.dp(this@MainActivity, 4)
            }
        }
        infobipCard.addView(infobipVoiceListBox)
        infobipVoiceInfoText = label(infobipCard, "ভয়েস লোড হচ্ছে…", 12f, UiKit.TEXT_MUTED)
        val ibVoicePrevRow = UiKit.buttonRow(this, infobipCard)
        btn(ibVoicePrevRow, "📁 ফোন থেকে বাছুন", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_IMPORT_AUDIO)
        }
        btn(ibVoicePrevRow, "🎙️ নতুন ভয়েস বানান", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            stopInfobipPreview()
            selectTab(1)
        }
        btn(infobipCard, "↻ ভয়েস তালিকা রিফ্রেশ", UiKit.BtnStyle.OUTLINE) {
            refreshInfobipVoices()
            toast("ভয়েস তালিকা আপডেট হয়েছে")
        }
        infobipUploadSendBtn = btn(
            infobipCard,
            "📤 বাছাই করা ভয়েস আপলোড ও Infobip কল পাঠান",
            UiKit.BtnStyle.TONAL
        ) {
            stopInfobipPreview()
            val selectedRecs = getSelectedInfobipVoices()
            val selectedRec = selectedRecs.firstOrNull()
            if (selectedRec == null) {
                toast("আগে তালিকা থেকে অন্তত একটি ভয়েস টিক দিন বা নতুন ভয়েস তৈরি করুন")
                return@btn
            }
            val audioFile = Recordings.file(this, selectedRec)
            val baseInput = infobipBaseUrlField.text.toString().trim()
            val typedKey = infobipApiKeyField.text.toString().trim()
            val candidateKey = if (typedKey.isNotEmpty()) typedKey else SecureStore.infobipKey(this)
            val fromRaw = infobipFromField.text.toString().trim()
            val toRaw = infobipToField.text.toString().trim()

            // Validate fields + audio file BEFORE saving prefs or replacing encrypted API key.
            val req = try {
                val r = InfobipClient.validateRequest(
                    baseUrlRaw = baseInput,
                    apiKeyRaw = candidateKey,
                    fromRaw = fromRaw,
                    toRaw = toRaw,
                    textRaw = "audio-file",
                    languageRaw = "bn",
                    audioFileUrlRaw = ""
                )
                InfobipClient.validateAudioFile(audioFile)
                r
            } catch (e: Exception) {
                val errMsg = "❌ ${e.message ?: "ভয়েস বা তথ্য সঠিক নয়"}"
                infobipResultText.visibility = View.VISIBLE
                infobipResultText.setTextColor(UiKit.WARN_TEXT)
                infobipResultText.text = errMsg
                toast(e.message ?: "ভয়েস বা তথ্য সঠিক নয়")
                return@btn
            }

            if (typedKey.isNotEmpty()) {
                SecureStore.saveInfobipKey(this, req.apiKey)
                infobipApiKeyField.setText("")
                val tail = if (req.apiKey.length >= 4) req.apiKey.takeLast(4) else ""
                val maskNote = if (tail.isNotEmpty()) " (••••$tail)" else ""
                infobipKeyStatus.text = "✅ Infobip API key সেভ আছে (এনক্রিপ্টেড)$maskNote"
                infobipKeyStatus.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
            }
            Prefs.putString(this, Prefs.INFOBIP_BASE_URL, req.baseUrl)
            Prefs.putString(this, Prefs.INFOBIP_FROM, req.from)
            Prefs.putString(this, Prefs.INFOBIP_TO, req.to)
            infobipBaseUrlField.setText(req.baseUrl)
            infobipFromField.setText(req.from)
            infobipToField.setText(req.to)
            Prefs.clearLegacyInfobipCallsConfig(this)

            val retryCfg = InfobipClient.CallRetryConfig(
                retryEnabled = Prefs.getBool(this, Prefs.INFOBIP_RETRY_ENABLED, false)
            )
            infobipTestBtn.isEnabled = false
            infobipUploadSendBtn.isEnabled = false
            infobipUploadSendBtn.text = "⏳ ভয়েস আপলোড ও কল চলছে…"
            infobipResultText.visibility = View.VISIBLE
            infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
            infobipResultText.text = "১/৩ অডিও ফাইল আপলোড শুরু হচ্ছে (${selectedRec.name})…"

            val cachedUpload = InfobipClient.AudioUploadState(
                url = Prefs.getString(this, Prefs.INFOBIP_AUDIO_URL, ""),
                expiresAtMs = Prefs.getLong(this, Prefs.INFOBIP_AUDIO_EXPIRES_AT_MS, 0L),
                sourceSig = Prefs.getString(this, Prefs.INFOBIP_AUDIO_SOURCE_SIG, "")
            )
            val audioSig = InfobipClient.fileSignature(audioFile)
            Thread {
                try {
                    val res = InfobipClient.uploadAndSendAudioCall(
                        baseUrlRaw = req.baseUrl,
                        apiKey = req.apiKey,
                        fromRaw = req.from,
                        toRaw = req.to,
                        audioFile = audioFile,
                        retryConfig = retryCfg,
                        existingUpload = cachedUpload,
                        audioProber = InfobipClient.defaultRemoteAudioProber,
                        onProgress = { msg ->
                            handler.post {
                                infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
                                infobipResultText.text = msg
                            }
                        }
                    )
                    val displayText = if (res.isDelivered) {
                        "✅ ভয়েস কল DELIVERED হয়েছে (${res.statusName}): ${res.description}\nভয়েস: ${selectedRec.name}" +
                            (if (res.messageId.isNotBlank()) "\nID: ${res.messageId}" else "")
                    } else {
                        InfobipClient.formatSingleCallPendingBn(res.statusName, res.messageId, res.description) +
                            "\nভয়েস: ${selectedRec.name}" +
                            (if (res.audioFileUrl.isNotBlank()) "\nAudio URL (১ ঘণ্টা): ${res.audioFileUrl}" else "")
                    }
                    persistInfobipSingleCallState(
                        messageId = res.messageId,
                        to = req.to,
                        groupName = res.groupName.ifBlank { "PENDING" },
                        terminal = res.isTerminal,
                        statusText = displayText
                    )
                    AppLog.add(this, "Infobip audioFileUrl কিউ: ${res.statusName} (${res.messageId})")
                    handler.post {
                        if (res.audioFileUrl.isNotBlank()) {
                            infobipAudioUrlField.setText(res.audioFileUrl)
                            Prefs.putString(this, Prefs.INFOBIP_AUDIO_URL, res.audioFileUrl)
                            if (res.audioExpiresAtMs > 0L) {
                                Prefs.putLong(this, Prefs.INFOBIP_AUDIO_EXPIRES_AT_MS, res.audioExpiresAtMs)
                                Prefs.putString(this, Prefs.INFOBIP_AUDIO_SOURCE_SIG, audioSig)
                            }
                        }
                        infobipTestBtn.isEnabled = true
                        infobipUploadSendBtn.isEnabled = true
                        infobipUploadSendBtn.text = "📤 বাছাই করা ভয়েস আপলোড ও Infobip কল পাঠান"
                        infobipResultText.setTextColor(
                            if (res.isDelivered) UiKit.PRIMARY_SOFT_TEXT else UiKit.TEXT_SECONDARY
                        )
                        infobipResultText.text = displayText
                        toast(
                            if (res.isDelivered) "ভয়েস কল DELIVERED হয়েছে"
                            else "Queue-তে আছে — final status চেক হচ্ছে…"
                        )
                        if (!res.isTerminal && res.messageId.isNotBlank()) {
                            pollSingleInfobipCallStatus(req.baseUrl, req.apiKey, res.messageId, res.audioFileUrl, immediate = false)
                        }
                    }
                } catch (e: Exception) {
                    val safeErr = InfobipClient.sanitizeErrorDetail(
                        e.message ?: "ভয়েস ফাইল পাঠানো যায়নি",
                        req.apiKey
                    )
                    val errDisplay = "❌ $safeErr"
                    persistInfobipSingleCallState(
                        messageId = "",
                        to = req.to,
                        groupName = "REJECTED",
                        terminal = true,
                        statusText = errDisplay
                    )
                    AppLog.add(this, "Infobip audioFileUrl কল ব্যর্থ: $safeErr")
                    handler.post {
                        infobipTestBtn.isEnabled = true
                        infobipUploadSendBtn.isEnabled = true
                        infobipUploadSendBtn.text = "📤 বাছাই করা ভয়েস আপলোড ও Infobip কল পাঠান"
                        infobipResultText.setTextColor(UiKit.WARN_TEXT)
                        infobipResultText.text = errDisplay
                        toast(safeErr)
                    }
                }
            }.start()
        }
        refreshInfobipVoices()

        UiKit.divider(this, infobipCard)
        label(infobipCard, "📦 বাল্ক ক্যাম্পেইন সিস্টেম (সার্ভার কিউ / CSV):", 13f, UiKit.TEXT_PRIMARY)
        infobipQueueStatusText = label(infobipCard, "কিউ লোড হচ্ছে…", 12f, UiKit.TEXT_MUTED)
        val ibBulkImpRow = UiKit.buttonRow(this, infobipCard)
        btn(ibBulkImpRow, "📥 CSV/TXT ইমপোর্ট", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                putExtra(
                    Intent.EXTRA_MIME_TYPES,
                    arrayOf("text/csv", "text/plain", "text/comma-separated-values")
                )
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_IMPORT_FILE)
        }
        btn(ibBulkImpRow, "↻ কিউ রিফ্রেশ", UiKit.BtnStyle.OUTLINE, weight = 0.8f) {
            refreshInfobipQueueStatus()
            toast("কিউ স্ট্যাটাস আপডেট হয়েছে")
        }
        infobipBulkAudioBtn = btn(
            infobipCard,
            "📢 কিউয়ের সব নম্বরে বাছাই করা ভয়েস পাঠান (বাল্ক audioFileUrl)",
            UiKit.BtnStyle.PRIMARY
        ) {
            launchInfobipBulkCampaign(useRecordedVoice = true)
        }
        infobipBulkTtsBtn = btn(
            infobipCard,
            "📨 কিউয়ের সব নম্বরে TTS মেসেজ পাঠান (বাল্ক)",
            UiKit.BtnStyle.TONAL
        ) {
            launchInfobipBulkCampaign(useRecordedVoice = false)
        }
        infobipBulkStopBtn = btn(
            infobipCard,
            "⏹ বাল্ক থামান",
            UiKit.BtnStyle.DANGER_SOFT
        ) {
            if (infobipBulkRunning) {
                infobipBulkStopFlag = true
                infobipBulkStopBtn.isEnabled = false
                toast("চলতি ব্যাচ শেষ হলে বাল্ক থামবে…")
            }
        }.apply { isEnabled = false }
        check(
            infobipCard,
            "👑 VIP বাইপাস (VIP নম্বর আগে কল হবে ও সময়ের গার্ড ছাড় পাবে)",
            Prefs.INFOBIP_VIP_BYPASS,
            true
        )
        check(
            infobipCard,
            "🔁 অটো ফলো-আপ (NO_ANSWER/BUSY/FAILED হলে ১ ঘণ্টা পর শিডিউল)",
            Prefs.INFOBIP_AUTO_FOLLOWUP,
            true
        )
        infobipSyncLogsBtn = btn(
            infobipCard,
            "📊 ডেলিভারি রিপোর্ট, দৈর্ঘ্য ও সারাংশ আনুন",
            UiKit.BtnStyle.OUTLINE
        ) {
            syncInfobipDeliveryLogs()
        }
        infobipFollowUpBtn = btn(
            infobipCard,
            "🔁 বকেয়া ফলো-আপ নম্বর কিউতে পুনরায় যোগ করুন",
            UiKit.BtnStyle.TONAL
        ) {
            requeueDueInfobipFollowUps()
        }
        label(
            infobipCard,
            "ℹ️ Infobip TTS লগ (গত ৪৮ ঘণ্টা) থেকে রিসিভ স্ট্যাটাস, কলের দৈর্ঘ্য ও কারণ জানা যায়। কাস্টমারের কথার লাইভ AI ট্রান্সক্রিপ্ট/সারাংশ শুধু SIM লাইভ AI মোডে পাওয়া যায়।",
            12f,
            UiKit.TEXT_MUTED
        )
        refreshInfobipQueueStatus()
        restoreInfobipLastCallStatus(resumePoll = true)
        providerHub.attachAltProviderCard(infobipCard)

        val geminiCard = cardVecIcon(
            subContents.getValue(SubPage.GEMINI_KEYS), R.drawable.ic_ai,
            "Gemini AI ও API Key পুল",
            "একাধিক key দিলে একটি শেষ হলে পরেরটি কাজ করবে",
            UiKit.TEAL_SOFT, UiKit.TEAL
        )
        geminiKeyField = field(
            geminiCard,
            "প্রতি লাইনে বা কমায় Gemini API key দিন",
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
        val geminiVoiceLabels = GeminiClient.TTS_VOICES.map { GeminiVoiceCatalog.displayLabel(it) }
        geminiVoiceSpinner = spinner(geminiCard, geminiVoiceLabels,
            GeminiClient.TTS_VOICES.indexOf(
                Prefs.getString(this, Prefs.GEMINI_VOICE, "Kore")).coerceAtLeast(0)) { pos ->
            val chosen = GeminiClient.TTS_VOICES[pos]
            Prefs.putString(this, Prefs.GEMINI_VOICE, chosen)
            if (syncingGeminiVoiceSpinner) {
                syncingGeminiVoiceSpinner = false
            } else {
                val g = GeminiVoiceCatalog.genderOf(chosen)
                Prefs.putString(this, Prefs.INCOMING_VOICE_GENDER, g.name)
                voiceGenderRefreshers.forEach { it() }
                updateActiveVoiceBadge()
            }
        }
        genderPicker(geminiCard, "দ্রুত কণ্ঠ বাছাই:", Prefs.INCOMING_VOICE_GENDER) { g ->
            syncGeminiVoiceToGender(g)
        }
        geminiTopicField = field(geminiCard, "স্ক্রিপ্টের বিষয় (যেমন: ঈদের অফার)")
        val gActRow = UiKit.buttonRow(this, geminiCard)
        btn(gActRow, "স্ক্রিপ্ট লিখুন", UiKit.BtnStyle.PRIMARY, weight = 1f) { geminiScript(improve = false) }
        btn(gActRow, "লেখা সুন্দর করুন", UiKit.BtnStyle.TONAL, weight = 1f) { geminiScript(improve = true) }
        btn(geminiCard, "✨ Gemini TTS ভয়েস বানিয়ে সেভ", UiKit.BtnStyle.PRIMARY) { geminiTts() }

        val aiIncomingCard = cardVecIcon(
            subContents.getValue(SubPage.INCOMING_AI), R.drawable.ic_voice,
            "ইনকামিং কল AI অ্যাসিস্ট্যান্ট",
            null,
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
        check(aiIncomingCard, "অটো-রিসিভ (AI নিজেই কল ধরবে)", Prefs.AI_AUTO_ANSWER, false)
        check(aiIncomingCard, "স্বয়ংক্রিয়ভাবে স্পিকার চালু রাখুন", Prefs.AI_AUTO_SPEAKER, true)
        check(aiIncomingCard, "নির্ধারিত সময়ে অটো-রিসিভ", Prefs.AI_SCHEDULE_ENABLED, false)
        val aiSchedRow = UiKit.buttonRow(this, aiIncomingCard)
        aiSchedStartField = field(
            aiSchedRow, "শুরু ঘণ্টা (0–23)",
            Prefs.getInt(this, Prefs.AI_SCHEDULE_START_HOUR, 21).toString(), weight = 1f
        ).apply { inputType = InputType.TYPE_CLASS_NUMBER }
        aiSchedEndField = field(
            aiSchedRow, "শেষ ঘণ্টা (0–23)",
            Prefs.getInt(this, Prefs.AI_SCHEDULE_END_HOUR, 9).toString(), weight = 1f
        ).apply { inputType = InputType.TYPE_CLASS_NUMBER }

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
        aiEchoLabel = label(aiIncomingCard, "ইকো বিরতি: ${initGap}ms", 13f, UiKit.TEXT_MUTED)
        aiIncomingCard.addView(SeekBar(this).apply {
            max = 750 // 250..1000
            progress = initGap - 250
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val ms = 250 + p
                    aiEchoLabel.text = "ইকো বিরতি: ${ms}ms"
                    if (fromUser) Prefs.putInt(this@MainActivity, Prefs.AI_ECHO_GAP_MS, ms)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        val aiVoiceModes = listOf(
            "ফোনের বাংলা TTS (দ্রুত)",
            "Gemini AI ভয়েস",
            "ElevenLabs ক্লোন ভয়েস"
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
            updateActiveVoiceBadge()
            if (mode == "ELEVENLABS" &&
                (!SecureStore.hasElevenKey(this) || Prefs.getString(this, Prefs.ELEVEN_VOICE_ID, "").isBlank())) {
                toast("ElevenLabs কণ্ঠ চালু করতে 'ভয়েস' ট্যাবে API key ও Voice ID সেভ করুন")
            }
        }
        genderPicker(aiIncomingCard, "ইনকামিং AI কণ্ঠ:", Prefs.INCOMING_VOICE_GENDER) { g ->
            syncGeminiVoiceToGender(g)
        }
        btn(aiIncomingCard, "▶ ইনকামিং AI কণ্ঠ প্রিভিউ শুনুন", UiKit.BtnStyle.TONAL) {
            previewIncomingAiVoice()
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
        // Quick link buttons from Incoming AI settings to Logs & VIP sub-pages
        UiKit.divider(this, aiIncomingCard)
        val aiShortcutRow = UiKit.buttonRow(this, aiIncomingCard)
        btn(aiShortcutRow, "AI কল সারাংশ দেখুন", UiKit.BtnStyle.TONAL, weight = 1f) {
            openSubPage(SubPage.AI_LOGS)
        }
        btn(aiShortcutRow, "VIP বাইপাস লিস্ট", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            openSubPage(SubPage.VIP_DNC)
        }

        // Dedicated Sub-page: AI_LOGS (with Search + Filter Chips)
        val aiLogsCard = cardVecIcon(
            subContents.getValue(SubPage.AI_LOGS), R.drawable.ic_log,
            "AI কল সারাংশ",
            null,
            UiKit.CLONE_SOFT, UiKit.CLONE_TEXT
        )
        UiKit.searchBox(this, aiLogsCard, "কলার, নম্বর বা বিষয় খুঁজুন…") { q ->
            aiSearchQuery = q.trim()
            refreshAiCallLogs()
        }
        val aiChipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(2), 0, dp(6)) }
        }
        aiChipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        aiChipScroll.addView(aiChipRow)
        aiLogsCard.addView(aiChipScroll)
        rebuildAiChips()
        val aiLogHead = UiKit.buttonRow(this, aiLogsCard)
        label(aiLogHead, "সারাংশ তালিকা:", 13.5f, UiKit.BRAND).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            typeface = Typeface.DEFAULT_BOLD
        }
        btn(aiLogHead, "সব মুছুন", UiKit.BtnStyle.DANGER_SOFT) {
            confirm("সব AI কল সারাংশ মুছে ফেলা হবে। নিশ্চিত?") {
                AiCallLogStore.clear(this)
                refreshAiCallLogs()
                toast("AI কল সারাংশ মুছে ফেলা হয়েছে")
            }
        }
        aiLogsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        aiLogsCard.addView(aiLogsBox)

        // Dedicated Sub-page: VIP_DNC
        val vipCard = cardVecIcon(
            subContents.getValue(SubPage.VIP_DNC), R.drawable.ic_shield,
            "VIP / জরুরি বাইপাস",
            "এই নম্বরে AI ধরবে না — সরাসরি রিং হবে",
            UiKit.PRIMARY_SOFT, UiKit.BRAND
        )
        vipPasteField = field(vipCard, "VIP নম্বর (লাইন/কমা)")
        vipPasteField.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        val vipRow = UiKit.buttonRow(this, vipCard)
        btn(vipRow, "VIP যোগ", UiKit.BtnStyle.TONAL, weight = 1f) {
            val txt = vipPasteField.text.toString()
            if (txt.isBlank()) { toast("নম্বর লিখুন"); return@btn }
            val added = VipStore.addText(this, txt)
            vipPasteField.setText("")
            toast("VIP লিস্টে যোগ: ${added}টি")
            refreshVipStatus()
        }
        btn(vipRow, "দেখুন / মুছুন", UiKit.BtnStyle.OUTLINE, weight = 1f) { manageVipDialog() }
        vipStatusText = label(vipCard, "", 13f, UiKit.TEXT_MUTED)

        val dncCard = cardVecIcon(
            subContents.getValue(SubPage.VIP_DNC), R.drawable.ic_shield,
            "ব্লক লিস্ট (DNC) ও SMS",
            "ব্লক লিস্টের নম্বরে অটো কল যাবে না",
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
        label(dncCard, "SMS ফলো-আপ টেমপ্লেট:", 13f, UiKit.TEXT_MUTED)
        smsTemplateField = field(dncCard, "SMS লেখা",
            Prefs.getString(this, Prefs.SMS_TEMPLATE,
                "আসসালামু আলাইকুম {name}। মুনসি স্টোর থেকে আপনার অর্ডার সম্পর্কে কল করেছিলাম। অনুগ্রহ করে সুবিধামতো এই নম্বরে কল করুন। ধন্যবাদ।"),
            multiline = true)
        btn(dncCard, "SMS টেমপ্লেট সেভ", UiKit.BtnStyle.TONAL) {
            Prefs.putString(this, Prefs.SMS_TEMPLATE, smsTemplateField.text.toString().trim())
            toast("SMS টেমপ্লেট সেভ হয়েছে")
        }

        // Dedicated Sub-page: BACKUP_SAFETY
        val safetyBody = subContents.getValue(SubPage.BACKUP_SAFETY)
        val themeCard = cardVecIcon(
            safetyBody,
            if (dark) R.drawable.ic_sun else R.drawable.ic_theme,
            "থিম ও প্রদর্শন",
            null,
            UiKit.PRIMARY_SOFT, UiKit.BRAND
        )
        btn(
            themeCard,
            if (dark) "লাইট মোডে যান" else "ডার্ক মোড চালু করুন",
            UiKit.BtnStyle.TONAL
        ) { toggleDarkMode() }

        val guardCard = cardVecIcon(
            safetyBody, R.drawable.ic_shield,
            "অটো-পজ ও কল মোড",
            null,
            UiKit.WARN_BG, UiKit.WARN_TEXT
        )
        label(guardCard, "টানা কয়টি ব্যর্থ হলে অটো-বিরতি:", 13f, UiKit.TEXT_MUTED)
        val autoPauseOptions = listOf(0, 3, 5, 10)
        val autoPauseLabels = listOf("বন্ধ", "৩টি ব্যর্থ", "৫টি ব্যর্থ (প্রস্তাবিত)", "১০টি ব্যর্থ")
        val savedLimit = Prefs.getInt(this, Prefs.AUTO_PAUSE_FAIL_LIMIT, 5)
        val savedPauseIdx = autoPauseOptions.indexOf(savedLimit).takeIf { it >= 0 } ?: 2
        spinner(guardCard, autoPauseLabels, savedPauseIdx) { pos ->
            Prefs.putInt(this, Prefs.AUTO_PAUSE_FAIL_LIMIT, autoPauseOptions[pos])
        }
        UiKit.divider(this, guardCard)
        check(
            guardCard,
            "ব্যাকগ্রাউন্ড কল মোড",
            Prefs.BACKGROUND_CALL_MODE,
            false
        )
        label(
            guardCard,
            "আনলক অবস্থায় সাধারণ কল পপ-আপ না হয়ে নোটিফিকেশনে থাকবে।",
            12f, UiKit.TEXT_MUTED
        )
        check(
            guardCard,
            "স্ক্রিন বন্ধ রেখেই অটো আউটগোয়িং কল",
            Prefs.SCREEN_OFF_AUTO_CALL,
            false
        )
        label(
            guardCard,
            "স্ক্রিন না জ্বালিয়েই ব্যাকগ্রাউন্ডে কল ও ভয়েস চলবে।",
            12f, UiKit.TEXT_MUTED
        )

        val backupCard = cardVecIcon(
            safetyBody, R.drawable.ic_backup,
            "ব্যাকআপ ও রিস্টোর",
            "টেমপ্লেট, প্রোফাইল, VIP ও ব্লক লিস্ট (API key ছাড়া)",
            UiKit.INFO_BG, UiKit.INFO_TEXT
        )
        val bkpRow = UiKit.buttonRow(this, backupCard)
        btn(bkpRow, "ব্যাকআপ সেভ (JSON)", UiKit.BtnStyle.PRIMARY, weight = 1f) {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "sim-voice-call-backup.json")
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_EXPORT_BACKUP)
        }
        btn(bkpRow, "ব্যাকআপ রিস্টোর", UiKit.BtnStyle.OUTLINE, weight = 1f) {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain"))
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_IMPORT_BACKUP)
        }

        val updCard = cardVecIcon(subContents.getValue(SubPage.AUTO_UPDATE), R.drawable.ic_update, "অটো আপডেট", null, UiKit.INFO_BG, UiKit.INFO_TEXT)
        updateText = label(
            updCard,
            "বর্তমান সংস্করণ: v${Updater.currentVersionName(this)} (code ${Updater.currentVersionCode(this)})" +
                " · আপডেট চেক হচ্ছে…",
            13f, UiKit.TEXT_SECONDARY
        )
        val updBtnRow = UiKit.buttonRow(this, updCard)
        btn(updBtnRow, "↻ আপডেট চেক", UiKit.BtnStyle.PRIMARY, weight = 1f) { checkUpdate(manual = true) }
        btn(updBtnRow, "GitHub রিলিজ পেজ", UiKit.BtnStyle.OUTLINE, weight = 1f) { Updater.openReleasesPage(this) }

        val logCard = cardVecIcon(subContents.getValue(SubPage.LIVE_LOG), R.drawable.ic_log, "লাইভ লগ", null, UiKit.PRIMARY_SOFT, UiKit.BRAND)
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

        // ---------- 4-Tab Vector Bottom Navigation Bar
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
            setPadding(dp(8), dp(6), dp(8), dp(8))
            gravity = Gravity.CENTER_VERTICAL
            elevation = dp(4).toFloat()
        }
        val navSpecs = listOf(
            "হোম" to R.drawable.ic_home,
            "ভয়েস" to R.drawable.ic_voice,
            "কিউ" to R.drawable.ic_queue,
            "ডায়াল" to R.drawable.ic_dial
        )
        tabNavItems.clear()
        navSpecs.forEachIndexed { idx, (labelTxt, iconRes) ->
            val wrap = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = dp(52)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                contentDescription = labelTxt
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(4), 0, dp(4), 0)
                }
                setOnClickListener { selectTab(idx) }
            }
            val iv = UiKit.iconView(this, iconRes, 21, UiKit.TEXT_MUTED)
            val tv = TextView(this).apply {
                text = labelTxt
                textSize = 11.5f
                gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, 0)
            }
            wrap.addView(iv)
            wrap.addView(tv)
            tabNavItems.add(Triple(wrap, iv, tv))
            bottomNav.addView(wrap)
        }
        shell.addView(bottomNav)
        rootFrame.addView(shell)

        // ---------- Animated Slide-out Hamburger Drawer Overlay
        drawerOverlay = FrameLayout(this).apply {
            visibility = View.GONE
            fitsSystemWindows = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        drawerScrim = View(this).apply {
            setBackgroundColor(Color.parseColor("#88000000"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { closeDrawer() }
        }
        drawerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiKit.SURFACE)
            elevation = dp(12).toFloat()
            layoutParams = FrameLayout.LayoutParams(
                dp(292),
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.START
            )
        }
        // Drawer Header
        val drawerHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.gradient(UiKit.BRAND_DARK, UiKit.BRAND_MID)
            setPadding(dp(18), dp(22), dp(10), dp(16))
        }
        val dhTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dhBrand = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = UiKit.rounded(Color.parseColor("#2AFFFFFF"), dp(12).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                setMargins(0, 0, dp(12), 0)
            }
            addView(UiKit.iconView(this@MainActivity, R.drawable.ic_voice, 22, Color.WHITE))
        }
        val dhTitleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        dhTitleCol.addView(TextView(this).apply {
            text = "SIM Voice Call"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        dhTitleCol.addView(TextView(this).apply {
            text = "সংস্করণ v${Updater.currentVersionName(this@MainActivity)}"
            textSize = 12f
            setTextColor(Color.parseColor("#BBF7D0"))
        })
        val closeWrap = FrameLayout(this).apply {
            contentDescription = "মেনু বন্ধ করুন"
            background = UiKit.rippleButton(Color.TRANSPARENT, Color.parseColor("#33FFFFFF"), dp(24).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            addView(UiKit.iconView(this@MainActivity, R.drawable.ic_close, 20, Color.WHITE).apply {
                layoutParams = FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
            })
            setOnClickListener { closeDrawer() }
        }
        dhTop.addView(dhBrand)
        dhTop.addView(dhTitleCol)
        dhTop.addView(closeWrap)
        drawerHeader.addView(dhTop)
        drawerVoiceSub = TextView(this).apply {
            text = "ভয়েস: বাংলা TTS"
            textSize = 11.5f
            setTextColor(Color.parseColor("#DCFCE7"))
            setPadding(0, dp(12), 0, 0)
        }
        drawerHeader.addView(drawerVoiceSub)
        drawerPanel.addView(drawerHeader)

        // Drawer Scrollable Menu List
        val drawerScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val drawerItemsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        fun addDrawerRow(iconRes: Int, title: String, subtitle: String, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(52)
                background = UiKit.rippleButton(Color.TRANSPARENT, Color.parseColor("#2215803D"), dp(12).toFloat())
                setPadding(dp(12), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dp(1), 0, dp(1)) }
                setOnClickListener { onClick() }
            }
            val iconBg = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                background = UiKit.rounded(UiKit.PRIMARY_SOFT, dp(10).toFloat())
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                    setMargins(0, 0, dp(12), 0)
                }
                addView(UiKit.iconView(this@MainActivity, iconRes, 19, UiKit.BRAND))
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this).apply {
                text = title
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(UiKit.TEXT_PRIMARY)
            })
            col.addView(TextView(this).apply {
                text = subtitle
                textSize = 11f
                setTextColor(UiKit.TEXT_MUTED)
            })
            row.addView(iconBg)
            row.addView(col)
            drawerItemsBox.addView(row)
        }
        for (page in SubPage.values()) {
            addDrawerRow(page.iconRes, page.titleBn, page.subtitleBn) { openSubPage(page) }
        }
        drawerScroll.addView(drawerItemsBox)
        drawerPanel.addView(drawerScroll)

        // Drawer Footer Theme Toggle
        UiKit.divider(this, drawerPanel, marginVerticalDp = 0)
        val drawerThemeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(54)
            background = UiKit.rippleButton(Color.TRANSPARENT, Color.parseColor("#2215803D"), 0f)
            setPadding(dp(18), dp(8), dp(18), dp(12))
            setOnClickListener { toggleDarkMode() }
        }
        drawerThemeRow.addView(UiKit.iconView(
            this, if (dark) R.drawable.ic_sun else R.drawable.ic_theme, 20, UiKit.BRAND
        ))
        drawerThemeRow.addView(TextView(this).apply {
            text = if (dark) "লাইট মোড চালু করুন" else "ডার্ক মোড চালু করুন"
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.TEXT_PRIMARY)
            setPadding(dp(12), 0, 0, 0)
        })
        drawerPanel.addView(drawerThemeRow)

        drawerOverlay.addView(drawerScrim)
        drawerOverlay.addView(drawerPanel)
        rootFrame.addView(drawerOverlay)

        setContentView(rootFrame)
        applySystemBars(dark)
        if (restoredSub != null) openSubPage(restoredSub) else selectTab(currentTab)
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
        updateActiveVoiceBadge()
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
        try {
            getSystemService(AudioManager::class.java)
                ?.registerAudioDeviceCallback(audioDeviceCallback, handler)
        } catch (_: Exception) {}
        handler.post(ticker)
        refreshLoopbackHardwareUi()
        refreshRecordings()
        refreshAiCallLogs()
        refreshSimList()
        updateActiveVoiceBadge()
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
        try {
            getSystemService(AudioManager::class.java)
                ?.unregisterAudioDeviceCallback(audioDeviceCallback)
        } catch (_: Exception) {}
        LoopbackMicTester.stop()
        handler.removeCallbacks(ticker)
        Prefs.putString(this, Prefs.TEMPLATE, templateField.text.toString())
    }

    override fun onDestroy() {
        infobipPollToken.incrementAndGet()
        super.onDestroy()
    }

    private fun refreshLoopbackHardwareUi() {
        if (!::loopbackHwPill.isInitialized) return
        val hw = AudioRouter.inspectHardware(this)
        val mode = AudioRouter.currentMode(this)
        val text = when {
            mode == AudioOutputMode.SPEAKER -> "🔈 মোড: শুধু ফোনের স্পিকার"
            hw.connected -> hw.labelBn
            mode == AudioOutputMode.LOOPBACK -> "⚠ লুপব্যাক কেবল লাগানো নেই (ফোন স্পিকারে চলবে)"
            else -> hw.labelBn
        }
        val activeWired = hw.connected && mode != AudioOutputMode.SPEAKER
        loopbackHwPill.text = text
        loopbackHwPill.background = UiKit.rounded(
            when {
                activeWired -> UiKit.PRIMARY_SOFT
                mode == AudioOutputMode.LOOPBACK && !hw.connected -> UiKit.WARN_BG
                else -> UiKit.SURFACE_SUBTLE
            },
            dp(16).toFloat()
        )
        loopbackHwPill.setTextColor(
            when {
                activeWired -> UiKit.PRIMARY_SOFT_TEXT
                mode == AudioOutputMode.LOOPBACK && !hw.connected -> UiKit.WARN_TEXT
                else -> UiKit.TEXT_SECONDARY
            }
        )
    }

    private fun startLoopbackTest() {
        if (CallEngine.busy || VoicePlayer.callPlaying) {
            toast("কল চলছে — কল শেষ হলে কেবল টেস্ট করুন")
            return
        }
        if (LoopbackMicTester.isRunning()) {
            LoopbackMicTester.stop()
            if (::loopbackTestBtn.isInitialized) {
                loopbackTestBtn.isEnabled = true
                loopbackTestBtn.text = "🎙 লুপব্যাক কেবল টেস্ট (মাইক যাচাই)"
            }
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_LOOPBACK_TEST_AUDIO)
            return
        }
        refreshLoopbackHardwareUi()
        loopbackMeterBar.visibility = View.VISIBLE
        loopbackMeterBar.progress = 0
        loopbackTestResult.visibility = View.VISIBLE
        loopbackTestResult.setTextColor(UiKit.TEXT_SECONDARY)
        loopbackTestResult.text = "টেস্ট চলছে… মাইকের সিগন্যাল মাপা হচ্ছে"
        if (::loopbackPlayBtn.isInitialized) loopbackPlayBtn.visibility = View.GONE
        loopbackTestBtn.isEnabled = false
        loopbackTestBtn.text = "⏳ টেস্ট চলছে…"
        LoopbackMicTester.startTest(
            this,
            onLevelPct = { pct ->
                if (::loopbackMeterBar.isInitialized) loopbackMeterBar.progress = pct
            },
            onFinished = { ok, msg ->
                if (::loopbackTestBtn.isInitialized) {
                    loopbackTestBtn.isEnabled = true
                    loopbackTestBtn.text = "🎙 লুপব্যাক কেবল টেস্ট (মাইক যাচাই)"
                }
                if (::loopbackMeterBar.isInitialized) loopbackMeterBar.progress = 0
                if (::loopbackTestResult.isInitialized) {
                    loopbackTestResult.visibility = View.VISIBLE
                    loopbackTestResult.setTextColor(if (ok) UiKit.PRIMARY_SOFT_TEXT else UiKit.WARN_TEXT)
                    loopbackTestResult.text = msg
                }
                if (::loopbackPlayBtn.isInitialized && AudioRouter.lastTestWavFile(this).exists()) {
                    loopbackPlayBtn.visibility = View.VISIBLE
                }
            }
        )
    }

    private fun playLoopbackRecording() {
        if (CallEngine.busy || VoicePlayer.callPlaying) {
            toast("কল চলছে — কল শেষ হলে শুনুন")
            return
        }
        val f = AudioRouter.lastTestWavFile(this)
        if (!f.exists() || f.length() <= 44L) {
            toast("আগে 'লুপব্যাক কেবল টেস্ট' চালান")
            return
        }
        VoicePlayer.playPreview(
            this,
            VoiceSource.Rec(f, "লুপব্যাক টেস্ট"),
            boost = true,
            done = { toast("মাইক রেকর্ড শোনা শেষ") },
            error = { toast(it) }
        )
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
        row(micOk, if (micOk) "মাইক অনুমতি চালু আছে" else "মাইক অনুমতি নেই", "অনুমতি") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AI_RECORD_AUDIO)
        }
        row(fsiOk, if (fsiOk) "লক-স্ক্রিন কল UI চালু" else "ফুল-স্ক্রিন কল UI বন্ধ", "চালু করুন") { requestFullScreenIntent() }
        row(batOk, if (batOk) "ব্যাটারি ছাড় চালু আছে" else "ব্যাটারি সীমাবদ্ধ", "ছাড় দিন") { requestBatteryExemption() }
        row(netOk, if (netOk) "ইন্টারনেট সংযোগ ঠিক আছে" else "ইন্টারনেট সংযোগ নেই")
        row(keyCount > 0, if (keyCount > 0) "Gemini Key সক্রিয়: ${keyCount}টি" else "Gemini Key নেই", "যোগ") { openSubPage(SubPage.GEMINI_KEYS) }
    }

    private fun updateActiveVoiceBadge() {
        val outGender = VoiceGenderLogic.shortLabelBn(
            VoiceGenderLogic.fromPref(Prefs.getString(this, Prefs.OUTGOING_VOICE_GENDER, "FEMALE"))
        )
        val inGender = VoiceGenderLogic.shortLabelBn(
            VoiceGenderLogic.fromPref(Prefs.getString(this, Prefs.INCOMING_VOICE_GENDER, "FEMALE"))
        )
        val outLabel = when (Prefs.getString(this, Prefs.VOICE_SOURCE, "TTS")) {
            "REC" -> Recordings.selected(this)?.name?.take(16)?.let { "রেকর্ড: $it" } ?: "রেকর্ডিং"
            "AI" -> {
                val sel = Recordings.selected(this)
                when (sel?.source) {
                    "elevenlabs" -> "ক্লোন: ${sel.name.take(12)}"
                    "gemini-tts" -> "Gemini: ${sel.name.take(12)}"
                    else -> "AI ভয়েস"
                }
            }
            "HYBRID" -> "হাইব্রিড ($outGender)"
            else -> "বাংলা TTS ($outGender)"
        }
        val aiLabel = when (Prefs.getString(this, Prefs.AI_VOICE_MODE, "DEVICE_TTS")) {
            "GEMINI_TTS" -> "Gemini ($inGender)"
            "ELEVENLABS" -> "ElevenLabs"
            else -> "ফোনের TTS ($inGender)"
        }
        if (::activeVoicePill.isInitialized) {
            activeVoicePill.text = "♪ আউট: $outLabel  ·  ইনকামিং AI: $aiLabel   ›"
        }
        if (::drawerVoiceSub.isInitialized) {
            drawerVoiceSub.text = "আউট: $outLabel · AI: $aiLabel"
        }
    }

    private fun rebuildQueueChips() {
        if (!::queueChipRow.isInitialized) return
        queueChipRow.removeAllViews()
        val options: List<Pair<String, EntryStatus?>> = listOf(
            "সব" to null,
            "বাকি" to EntryStatus.PENDING,
            "উত্তর" to EntryStatus.ANSWERED,
            "নেই" to EntryStatus.NO_ANSWER,
            "ব্যস্ত" to EntryStatus.BUSY,
            "কেটেছে" to EntryStatus.REJECTED,
            "ব্যর্থ" to EntryStatus.FAILED,
            "অজানা" to EntryStatus.UNKNOWN
        )
        for ((labelTxt, statusVal) in options) {
            queueChipRow.addView(UiKit.filterChip(this, labelTxt, queueFilter == statusVal) {
                queueFilter = statusVal
                rebuildQueueChips()
                refreshProgress()
            })
        }
    }

    private fun rebuildAiChips() {
        if (!::aiChipRow.isInitialized) return
        aiChipRow.removeAllViews()
        val options = listOf("সব" to 0, "কলব্যাক দরকার" to 1, "সম্পন্ন" to 2)
        for ((labelTxt, code) in options) {
            aiChipRow.addView(UiKit.filterChip(this, labelTxt, aiLogFilter == code) {
                aiLogFilter = code
                rebuildAiChips()
                refreshAiCallLogs()
            })
        }
    }

    private fun quickBlockNumber(phone: String) {
        confirm("$phone নম্বরটি ব্লক লিস্টে (DNC) যোগ করবেন?") {
            DncStore.addText(this, phone)
            refreshDncStatus()
            toast("ব্লক লিস্টে যোগ হয়েছে: $phone")
        }
    }

    private fun refreshProgress() {
        if (::infobipQueueStatusText.isInitialized) refreshInfobipQueueStatus()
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
        if (::historyChart.isInitialized) {
            historyChart.setData(DailyHistoryStore.last7Days(this))
        }
        val query = queueSearchQuery.lowercase(Locale.getDefault())
        val shown = entries.filter { e ->
            val matchFilter = queueFilter == null || e.status == queueFilter
            val matchSearch = query.isEmpty() ||
                e.name.lowercase(Locale.getDefault()).contains(query) ||
                e.phone.contains(query)
            matchFilter && matchSearch
        }
        if (::queueCardsBox.isInitialized) {
            queueCardsBox.removeAllViews()
            shown.take(40).forEach { e ->
                val (badgeBg, badgeFg) = when (e.status) {
                    EntryStatus.ANSWERED -> UiKit.PRIMARY_SOFT to UiKit.PRIMARY_SOFT_TEXT
                    EntryStatus.CALLING -> UiKit.INFO_BG to UiKit.INFO_TEXT
                    EntryStatus.NO_ANSWER, EntryStatus.BUSY, EntryStatus.REJECTED -> UiKit.WARN_BG to UiKit.WARN_TEXT
                    EntryStatus.FAILED -> UiKit.DANGER_SOFT to UiKit.DANGER_TEXT
                    else -> UiKit.SURFACE to UiKit.TEXT_MUTED
                }
                val itemCard = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = UiKit.rounded(UiKit.SURFACE_SUBTLE, dp(14).toFloat(), UiKit.BORDER, dp(1))
                    setPadding(dp(12), dp(10), dp(12), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, dp(3), 0, dp(4)) }
                }
                val topRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val nameCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                nameCol.addView(TextView(this).apply {
                    text = e.name.ifBlank { e.phone }
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(UiKit.TEXT_PRIMARY)
                })
                if (e.name.isNotBlank()) {
                    nameCol.addView(TextView(this).apply {
                        text = e.phone
                        textSize = 12f
                        setTextColor(UiKit.TEXT_MUTED)
                    })
                }
                topRow.addView(nameCol)
                topRow.addView(UiKit.pill(this, statusBn(e.status), badgeBg, badgeFg).apply {
                    textSize = 11f
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                })
                itemCard.addView(topRow)

                val meta = ArrayList<String>()
                meta.add("চেষ্টা: ${e.attempts}")
                if (e.durationSec > 0) meta.add("${e.durationSec}সে.")
                if (e.lastCallAtMs > 0) meta.add(fmt.format(Date(e.lastCallAtMs)))
                if (e.followUpAtMs > 0 && e.followUpRoundsDone < maxRounds) {
                    meta.add("ফলো-আপ ${fmt.format(Date(e.followUpAtMs))}")
                }
                itemCard.addView(TextView(this).apply {
                    text = meta.joinToString(" · ")
                    textSize = 11.5f
                    setTextColor(UiKit.TEXT_MUTED)
                    setPadding(0, dp(3), 0, dp(4))
                })

                val actRow = UiKit.buttonRow(this, itemCard)
                btn(actRow, "কল", UiKit.BtnStyle.TONAL, weight = 1f) {
                    if (!ensureCallPermissions()) return@btn
                    if (!CallEngine.placeManualCall(this, e.phone)) {
                        toast("কল শুরু করা যায়নি")
                    }
                }.apply {
                    textSize = 12f
                    minHeight = dp(40)
                    minimumHeight = dp(40)
                    setPadding(dp(6), dp(4), dp(6), dp(4))
                }
                btn(actRow, "SMS", UiKit.BtnStyle.OUTLINE, weight = 1f) {
                    openSmsApp(e.phone, e.name)
                }.apply {
                    textSize = 12f
                    minHeight = dp(40)
                    minimumHeight = dp(40)
                    setPadding(dp(6), dp(4), dp(6), dp(4))
                }
                btn(actRow, "ব্লক", UiKit.BtnStyle.DANGER_SOFT, weight = 1f) {
                    quickBlockNumber(e.phone)
                }.apply {
                    textSize = 12f
                    minHeight = dp(40)
                    minimumHeight = dp(40)
                    setPadding(dp(6), dp(4), dp(6), dp(4))
                }
                queueCardsBox.addView(itemCard)
            }
        }
        queueText.text = when {
            entries.isEmpty() -> "কিউ খালি"
            shown.isEmpty() -> "কোনো নম্বর পাওয়া যায়নি"
            shown.size > 40 -> "প্রথম ৪০টি (মোট ${shown.size}টি)"
            else -> "মোট ${shown.size}টি নম্বর"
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
        EntryStatus.UNKNOWN -> "জানা যায়নি"
    }

    private fun refreshLog() {
        if (::logText.isInitialized) logText.text = AppLog.text()
    }

    private fun refreshSpeedPitchLabels() {
        if (::speedLabel.isInitialized) {
            speedLabel.text = "গতি (speed): ${Prefs.getInt(this, Prefs.TTS_SPEED, 105)}%"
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
            toast("ব্যাটারি সেটিংস খোলা যায়নি — সেটিংস থেকে ব্যাটারি স্লিপ বাদ দিন")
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
        VoicePlayer.playPreview(this, voice,
            AudioRouter.effectiveCallBoost(this, Prefs.getBool(this, Prefs.BOOST, true)),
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
                boost = Prefs.getBool(this, Prefs.BOOST, true),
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
        if (recorder != null || wavRecordingRunning) { stopRecording(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
            return
        }
        startRecording()
    }

    private fun startRecording() {
        LoopbackMicTester.stop()
        val id = "rec_${System.currentTimeMillis()}"
        // Infobip-এর জন্য সবচেয়ে ভালো mono 16kHz/8kHz PCM WAV চেষ্টা করি; না হলে M4A fallback
        val wavFile = File(Recordings.dir(this), "$id.wav")
        val rates = intArrayOf(16_000, 8_000)
        var pickedRate = 16_000
        var audioRec: AudioRecord? = null
        var minBuf = 3200
        for (sr in rates) {
            try {
                val buf = AudioRecord.getMinBufferSize(
                    sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(sr / 5)
                val ar = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    buf
                )
                if (ar.state == AudioRecord.STATE_INITIALIZED) {
                    audioRec = ar
                    pickedRate = sr
                    minBuf = buf
                    break
                } else {
                    try { ar.release() } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        }

        if (audioRec != null) {
            try {
                val fos = FileOutputStream(wavFile)
                fos.write(ByteArray(44)) // placeholder WAV header
                audioRec.startRecording()
                wavAudioRecord = audioRec
                wavSampleRate = pickedRate
                wavBytesWritten = 0L
                wavRecordingRunning = true
                recordingFile = wavFile
                recordingStartedAt = System.currentTimeMillis()
                recordBtn.text = "⏹ রেকর্ড বন্ধ করুন (${pickedRate / 1000}kHz WAV)"
                AppLog.add(this, "রেকর্ডিং শুরু (mono ${pickedRate / 1000}kHz WAV)")

                val thread = Thread {
                    val buf = ShortArray((minBuf / 2).coerceAtLeast(512))
                    val byteBuf = ByteArray(buf.size * 2)
                    val maxDurationMs = 60_000L
                    val maxPcmBytes = InfobipClient.MAX_AUDIO_BYTES - 256L * 1024L
                    try {
                        while (wavRecordingRunning &&
                            (System.currentTimeMillis() - recordingStartedAt) < maxDurationMs &&
                            wavBytesWritten < maxPcmBytes
                        ) {
                            val read = audioRec.read(buf, 0, buf.size)
                            if (read > 0) {
                                var bi = 0
                                for (i in 0 until read) {
                                    val s = buf[i].toInt()
                                    byteBuf[bi++] = (s and 0xFF).toByte()
                                    byteBuf[bi++] = ((s shr 8) and 0xFF).toByte()
                                }
                                fos.write(byteBuf, 0, bi)
                                wavBytesWritten += bi
                            }
                        }
                        val hitLimit = wavRecordingRunning && (
                            (System.currentTimeMillis() - recordingStartedAt) >= maxDurationMs ||
                                wavBytesWritten >= maxPcmBytes
                            )
                        try { fos.flush() } catch (_: Exception) {}
                        try { fos.close() } catch (_: Exception) {}
                        if (hitLimit) {
                            handler.post {
                                toast("রেকর্ডিং সীমায় পৌঁছেছে, সেভ হচ্ছে…")
                                stopRecording()
                            }
                        }
                    } catch (_: Exception) {
                        try { fos.close() } catch (_: Exception) {}
                    }
                }
                wavRecordThread = thread
                thread.start()
                return
            } catch (_: Exception) {
                wavRecordingRunning = false
                try { audioRec.release() } catch (_: Exception) {}
                try { wavFile.delete() } catch (_: Exception) {}
                wavAudioRecord = null
            }
        }

        // Fallback: M4A (AAC)
        val file = File(Recordings.dir(this), "$id.m4a")
        try {
            val mr = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(64_000)
            mr.setAudioSamplingRate(16_000)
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
            AppLog.add(this, "রেকর্ডিং শুরু (M4A fallback)")
        } catch (e: Exception) {
            toast("রেকর্ড শুরু করা যায়নি: ${e.message}")
            recorder = null
        }
    }

    private fun patchMono16WavHeader(file: File, sampleRate: Int, pcmBytes: Long) {
        val totalDataLen = (pcmBytes + 36L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val dataSize = pcmBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val byteRate = sampleRate * 2
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xFF).toByte()
        header[5] = ((totalDataLen shr 8) and 0xFF).toByte()
        header[6] = ((totalDataLen shr 16) and 0xFF).toByte()
        header[7] = ((totalDataLen shr 24) and 0xFF).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16
        header[20] = 1 // PCM
        header[22] = 1 // Mono
        header[24] = (sampleRate and 0xFF).toByte()
        header[25] = ((sampleRate shr 8) and 0xFF).toByte()
        header[26] = ((sampleRate shr 16) and 0xFF).toByte()
        header[27] = ((sampleRate shr 24) and 0xFF).toByte()
        header[28] = (byteRate and 0xFF).toByte()
        header[29] = ((byteRate shr 8) and 0xFF).toByte()
        header[30] = ((byteRate shr 16) and 0xFF).toByte()
        header[31] = ((byteRate shr 24) and 0xFF).toByte()
        header[32] = 2 // block align
        header[34] = 16 // bits per sample
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (dataSize and 0xFF).toByte()
        header[41] = ((dataSize shr 8) and 0xFF).toByte()
        header[42] = ((dataSize shr 16) and 0xFF).toByte()
        header[43] = ((dataSize shr 24) and 0xFF).toByte()
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header)
        }
    }

    private fun stopRecording() {
        val wasWav = wavRecordingRunning || wavAudioRecord != null
        val file = recordingFile
        recordBtn.text = "🎙 রেকর্ড শুরু"
        if (wasWav) {
            wavRecordingRunning = false
            val ar = wavAudioRecord
            wavAudioRecord = null
            try { ar?.stop() } catch (_: Exception) {}
            try { wavRecordThread?.join(1_500) } catch (_: Exception) {}
            wavRecordThread = null
            try { ar?.release() } catch (_: Exception) {}
            val pcmLen = ((file?.length() ?: 0L) - 44L).coerceAtLeast(wavBytesWritten).coerceAtLeast(0L)
            if (file == null || !file.exists() || pcmLen < 3200L) {
                toast("রেকর্ডিং খুব ছোট ছিল, সেভ হয়নি")
                try { file?.delete() } catch (_: Exception) {}
                return
            }
            try {
                patchMono16WavHeader(file, wavSampleRate, pcmLen)
            } catch (e: Exception) {
                toast("WAV ফাইল সেভ করা যায়নি: ${e.message}")
                try { file.delete() } catch (_: Exception) {}
                return
            }
        } else {
            val mr = recorder ?: return
            recorder = null
            try {
                mr.stop()
            } catch (e: Exception) {
                toast("রেকর্ডিং খুব ছোট ছিল, সেভ হয়নি")
                file?.delete()
                try { mr.release() } catch (_: Exception) {}
                return
            }
            try { mr.release() } catch (_: Exception) {}
            if (file == null || !file.exists() || file.length() == 0L) {
                toast("রেকর্ডিং সেভ হয়নি")
                return
            }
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
        toast("রেকর্ডিং সেভ হয়েছে (${file.extension.uppercase()})")
        refreshRecordings()
    }

    private fun refreshRecordings() {
        updateActiveVoiceBadge()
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
                    AudioRouter.effectiveCallBoost(this, Prefs.getBool(this, Prefs.BOOST, true)),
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
            val extraRow = UiKit.buttonRow(this, itemBox)
            btn(extraRow, "📤 শেয়ার / সেভ", UiKit.BtnStyle.OUTLINE, weight = 1f) {
                shareRecording(rec)
            }
            if ((rec.source == "ai-tts" || rec.source == "gemini-tts" || rec.source == "elevenlabs") && rec.text.isNotBlank()) {
                btn(extraRow, "✎ লেখা স্টুডিওতে", UiKit.BtnStyle.OUTLINE, weight = 1f) {
                    studioText.setText(rec.text)
                    toast("লেখা স্টুডিওতে বসানো হয়েছে")
                }
            }
            recordingsBox.addView(itemBox)
        }
        if (::infobipVoiceListBox.isInitialized) refreshInfobipVoices()
    }

    private fun saveInfobipSelectedVoices() {
        Prefs.putString(this, Prefs.INFOBIP_SELECTED_VOICE_IDS, infobipSelectedVoiceIds.joinToString(","))
    }

    private fun getSelectedInfobipVoices(): List<Recording> =
        infobipVoiceItems.filter { it.id in infobipSelectedVoiceIds }

    private fun stopInfobipPreview() {
        if (infobipPreviewPlaying) {
            VoicePlayer.stop()
            infobipPreviewPlaying = false
            infobipPreviewVoiceId = null
            if (::infobipVoiceListBox.isInitialized) renderInfobipVoiceList()
        }
    }

    private fun infobipVoiceSourceGroup(source: String): String = when (source) {
        "recorded" -> "REC"
        "elevenlabs" -> "CLONE"
        "gemini-tts", "ai-tts" -> "AI"
        "imported" -> "IMP"
        else -> "REC"
    }

    private fun infobipVoiceSourceLabel(source: String): String = when (source) {
        "elevenlabs" -> "ক্লোন AI"
        "gemini-tts" -> "Gemini AI"
        "ai-tts" -> "AI ভয়েস"
        "imported" -> "ইমপোর্ট"
        else -> "রেকর্ড"
    }

    private fun refreshInfobipVoices() {
        if (!::infobipVoiceListBox.isInitialized) return
        val items = Recordings.list(this)
        infobipVoiceItems = items
        if (infobipSelectedVoiceIds.isEmpty()) {
            val saved = Prefs.getString(this, Prefs.INFOBIP_SELECTED_VOICE_IDS, "")
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (saved.isNotEmpty()) infobipSelectedVoiceIds.addAll(saved)
        }
        val validIds = items.map { it.id }.toSet()
        infobipSelectedVoiceIds.retainAll(validIds)
        if (infobipSelectedVoiceIds.isEmpty() && items.isNotEmpty()) {
            val fallbackId = Prefs.getString(this, Prefs.RECORDING_ID, "")
            val defaultItem = items.firstOrNull { it.id == fallbackId } ?: items.first()
            infobipSelectedVoiceIds.add(defaultItem.id)
            saveInfobipSelectedVoices()
        }
        renderInfobipVoiceList()
    }

    private fun renderInfobipVoiceList() {
        if (!::infobipVoiceListBox.isInitialized || !::infobipVoiceFilterRow.isInitialized) return
        val items = infobipVoiceItems
        val filters = listOf(
            "ALL" to "সব (${items.size})",
            "REC" to "রেকর্ড (${items.count { infobipVoiceSourceGroup(it.source) == "REC" }})",
            "AI" to "AI (${items.count { infobipVoiceSourceGroup(it.source) == "AI" }})",
            "CLONE" to "ক্লোন (${items.count { infobipVoiceSourceGroup(it.source) == "CLONE" }})",
            "IMP" to "ফোন (${items.count { infobipVoiceSourceGroup(it.source) == "IMP" }})"
        )
        infobipVoiceFilterRow.removeAllViews()
        for ((key, lbl) in filters) {
            val active = infobipVoiceFilter == key
            val chip = TextView(this).apply {
                text = lbl
                textSize = 11.5f
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (active) UiKit.PRIMARY_SOFT_TEXT else UiKit.TEXT_SECONDARY)
                setPadding(UiKit.dp(this@MainActivity, 10), UiKit.dp(this@MainActivity, 6), UiKit.dp(this@MainActivity, 10), UiKit.dp(this@MainActivity, 6))
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = UiKit.dp(this@MainActivity, 16).toFloat()
                    setColor(if (active) UiKit.PRIMARY_SOFT else UiKit.SURFACE_SUBTLE)
                    setStroke(UiKit.dp(this@MainActivity, 1), if (active) UiKit.PRIMARY else UiKit.BORDER)
                }
                minimumHeight = UiKit.dp(this@MainActivity, 36)
                gravity = android.view.Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    rightMargin = UiKit.dp(this@MainActivity, 6)
                    bottomMargin = UiKit.dp(this@MainActivity, 6)
                }
                setOnClickListener {
                    infobipVoiceFilter = key
                    renderInfobipVoiceList()
                }
            }
            infobipVoiceFilterRow.addView(chip)
        }

        infobipVoiceListBox.removeAllViews()
        val shown = if (infobipVoiceFilter == "ALL") items
        else items.filter { infobipVoiceSourceGroup(it.source) == infobipVoiceFilter }

        if (shown.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = if (items.isEmpty()) {
                    "কোনো ভয়েস সেভ নেই — '📁 ফোন থেকে বাছুন' অথবা '🎙️ নতুন ভয়েস বানান' চাপুন।"
                } else {
                    "এই ক্যাটাগরিতে কোনো ভয়েস নেই — উপরে 'সব' বাছুন।"
                }
                textSize = 12f
                setTextColor(UiKit.TEXT_MUTED)
                setPadding(UiKit.dp(this@MainActivity, 12), UiKit.dp(this@MainActivity, 10), UiKit.dp(this@MainActivity, 12), UiKit.dp(this@MainActivity, 10))
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = UiKit.dp(this@MainActivity, 10).toFloat()
                    setColor(UiKit.SURFACE_SUBTLE)
                    setStroke(UiKit.dp(this@MainActivity, 1), UiKit.BORDER)
                }
            }
            infobipVoiceListBox.addView(emptyTv)
        } else {
            for (rec in shown) {
                val f = Recordings.file(this, rec)
                val ext = f.extension.uppercase().ifBlank { "AUDIO" }
                val kb = (f.length() / 1024L).coerceAtLeast(1L)
                val durSec = try {
                    VoicePlayer.durationMs(VoiceSource.Rec(f, rec.name)) / 1000L
                } catch (_: Exception) { 0L }
                val srcBn = infobipVoiceSourceLabel(rec.source)
                val readyErr = try { InfobipClient.validateAudioFile(f); null } catch (e: Exception) { e.message ?: "অডিও ঠিক নয়" }
                val isSelected = rec.id in infobipSelectedVoiceIds
                val isPlaying = infobipPreviewPlaying && infobipPreviewVoiceId == rec.id

                val rowCard = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(UiKit.dp(this@MainActivity, 8), UiKit.dp(this@MainActivity, 6), UiKit.dp(this@MainActivity, 8), UiKit.dp(this@MainActivity, 6))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                        cornerRadius = UiKit.dp(this@MainActivity, 10).toFloat()
                        setColor(if (isSelected) UiKit.PRIMARY_SOFT else UiKit.SURFACE_SUBTLE)
                        setStroke(
                            UiKit.dp(this@MainActivity, if (isSelected) 2 else 1),
                            if (isSelected) UiKit.PRIMARY else UiKit.BORDER
                        )
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiKit.dp(this@MainActivity, 6) }
                }

                val toggleSelection = {
                    if (rec.id in infobipSelectedVoiceIds) {
                        infobipSelectedVoiceIds.remove(rec.id)
                    } else {
                        infobipSelectedVoiceIds.add(rec.id)
                    }
                    saveInfobipSelectedVoices()
                    renderInfobipVoiceList()
                }

                val cb = CheckBox(this).apply {
                    isChecked = isSelected
                    contentDescription = "${rec.name} বাছাই করুন"
                    minimumWidth = UiKit.dp(this@MainActivity, 44)
                    minimumHeight = UiKit.dp(this@MainActivity, 44)
                    setOnClickListener { toggleSelection() }
                }
                rowCard.addView(cb)

                val infoCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        leftMargin = UiKit.dp(this@MainActivity, 4)
                        rightMargin = UiKit.dp(this@MainActivity, 6)
                    }
                    setOnClickListener { toggleSelection() }
                }
                val titleTv = TextView(this).apply {
                    text = rec.name
                    textSize = 13f
                    typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(UiKit.TEXT_PRIMARY)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                val metaTv = TextView(this).apply {
                    val statusPart = if (readyErr == null) "✅ প্রস্তুত" else "⚠️ $readyErr"
                    text = "$srcBn · $ext · ${durSec}s · ${kb} KB · $statusPart"
                    textSize = 11f
                    setTextColor(if (readyErr == null) UiKit.TEXT_SECONDARY else UiKit.WARN_TEXT)
                }
                infoCol.addView(titleTv)
                infoCol.addView(metaTv)
                rowCard.addView(infoCol)

                val playBtn = Button(this).apply {
                    text = if (isPlaying) "⏹" else "▶"
                    contentDescription = if (isPlaying) "${rec.name} থামান" else "${rec.name} শুনুন"
                    textSize = 14f
                    setTextColor(if (isPlaying) UiKit.DANGER_TEXT else UiKit.PRIMARY_SOFT_TEXT)
                    setPadding(0, 0, 0, 0)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                        cornerRadius = UiKit.dp(this@MainActivity, 8).toFloat()
                        setColor(if (isPlaying) UiKit.DANGER_SOFT else UiKit.PRIMARY_SOFT)
                        setStroke(UiKit.dp(this@MainActivity, 1), if (isPlaying) UiKit.DANGER else UiKit.PRIMARY)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        UiKit.dp(this@MainActivity, 48),
                        UiKit.dp(this@MainActivity, 48)
                    )
                    setOnClickListener {
                        if (isPlaying) {
                            stopInfobipPreview()
                            return@setOnClickListener
                        }
                        if (!f.exists() || f.length() <= 0L) {
                            toast("অডিও ফাইলটি পাওয়া যায়নি")
                            return@setOnClickListener
                        }
                        VoicePlayer.stop()
                        infobipPreviewPlaying = true
                        infobipPreviewVoiceId = rec.id
                        renderInfobipVoiceList()
                        VoicePlayer.playPreview(
                            this@MainActivity,
                            VoiceSource.Rec(f, rec.name),
                            AudioRouter.effectiveCallBoost(this@MainActivity, Prefs.getBool(this@MainActivity, Prefs.BOOST, true)),
                            done = {
                                handler.post {
                                    if (infobipPreviewVoiceId == rec.id) {
                                        infobipPreviewPlaying = false
                                        infobipPreviewVoiceId = null
                                        renderInfobipVoiceList()
                                    }
                                }
                            },
                            error = { err ->
                                handler.post {
                                    if (infobipPreviewVoiceId == rec.id) {
                                        infobipPreviewPlaying = false
                                        infobipPreviewVoiceId = null
                                        renderInfobipVoiceList()
                                    }
                                    toast(err)
                                }
                            }
                        )
                    }
                }
                rowCard.addView(playBtn)
                infobipVoiceListBox.addView(rowCard)
            }
        }
        updateInfobipVoiceSummary()
    }

    private fun updateInfobipVoiceSummary() {
        if (!::infobipVoiceInfoText.isInitialized) return
        val selected = getSelectedInfobipVoices()
        if (selected.isEmpty()) {
            infobipVoiceInfoText.setTextColor(UiKit.WARN_TEXT)
            infobipVoiceInfoText.text = "⚠️ কোনো ভয়েস বাছাই করা হয়নি — উপরের তালিকা থেকে ১ বা একাধিক ভয়েস টিক দিন।"
            return
        }
        val bad = selected.count {
            try { InfobipClient.validateAudioFile(Recordings.file(this, it)); false } catch (_: Exception) { true }
        }
        if (selected.size == 1) {
            val r = selected.first()
            infobipVoiceInfoText.setTextColor(if (bad == 0) UiKit.PRIMARY_SOFT_TEXT else UiKit.WARN_TEXT)
            infobipVoiceInfoText.text = if (bad == 0) {
                "✅ বাছাই করা (১টি): ${r.name} — একক কল ও বাল্কে এটাই যাবে"
            } else {
                "⚠️ বাছাই করা: ${r.name} (ফাইলটি Infobip সীমার বাইরে)"
            }
        } else {
            infobipVoiceInfoText.setTextColor(if (bad == 0) UiKit.PRIMARY_SOFT_TEXT else UiKit.WARN_TEXT)
            val badPart = if (bad > 0) " · ⚠️ ${bad}টি অযোগ্য" else ""
            infobipVoiceInfoText.text = "✅ বাছাই করা (${selected.size}টি): একক কলে '${selected.first().name}', বাল্কে ${selected.size}টি পালাক্রমে (A/B) যাবে$badPart"
        }
        if (::providerHub.isInitialized) providerHub.refreshVoiceSyncBanner()
    }

    private fun refreshInfobipQueueStatus() {
        if (!::infobipQueueStatusText.isInitialized) return
        val entries = QueueStore.load(this)
        val pending = entries.filter { it.status == EntryStatus.PENDING }
        val dncSet = DncStore.load(this).mapNotNull { InfobipClient.normalizeBdMobile(it) }.toSet()
        val eligible = pending.count {
            val n = InfobipClient.normalizeBdMobile(it.phone)
            n != null && n !in dncSet
        }
        val rejected = entries.count { it.status == EntryStatus.FAILED || it.status == EntryStatus.REJECTED }
        val maxRounds = Prefs.getInt(this, Prefs.FOLLOWUP_ROUNDS, 2).coerceIn(1, 5)
        val nowMs = System.currentTimeMillis()
        val dueFollowUps = entries.count { FollowUp.isDue(it, nowMs, maxRounds, paused = false) }
        val scheduledFollowUps = entries.count { it.followUpAtMs > nowMs && it.followUpRoundsDone < maxRounds }
        val fuPart = if (dueFollowUps > 0 || scheduledFollowUps > 0) {
            " · ফলো-আপ বকেয়া: ${dueFollowUps}টি (নির্ধারিত: ${scheduledFollowUps}টি)"
        } else ""
        infobipQueueStatusText.text =
            "মোট কিউ: ${entries.size}টি · অপেক্ষমাণ: ${pending.size}টি · Infobip-এর জন্য বৈধ (DNC বাদ): ${eligible}টি · ব্যর্থ: ${rejected}টি$fuPart"
    }

    private fun persistInfobipSingleCallState(
        messageId: String,
        to: String,
        groupName: String,
        terminal: Boolean,
        statusText: String
    ) {
        Prefs.putString(this, Prefs.INFOBIP_LAST_MSG_ID, messageId)
        Prefs.putString(this, Prefs.INFOBIP_LAST_TO, to)
        Prefs.putString(this, Prefs.INFOBIP_LAST_GROUP, groupName.uppercase())
        Prefs.putBool(this, Prefs.INFOBIP_LAST_TERMINAL, terminal)
        Prefs.putString(this, Prefs.INFOBIP_LAST_STATUS, statusText)
        Prefs.putLong(this, Prefs.INFOBIP_LAST_AT_MS, System.currentTimeMillis())
    }

    private fun restoreInfobipLastCallStatus(resumePoll: Boolean) {
        if (!::infobipResultText.isInitialized) return
        val statusText = Prefs.getString(this, Prefs.INFOBIP_LAST_STATUS, "")
        val msgId = Prefs.getString(this, Prefs.INFOBIP_LAST_MSG_ID, "")
        val group = Prefs.getString(this, Prefs.INFOBIP_LAST_GROUP, "").uppercase()
        val terminal = Prefs.getBool(this, Prefs.INFOBIP_LAST_TERMINAL, true)
        val atMs = Prefs.getLong(this, Prefs.INFOBIP_LAST_AT_MS, 0L)
        if (statusText.isNotBlank()) {
            infobipResultText.visibility = View.VISIBLE
            infobipResultText.setTextColor(
                when {
                    group == "DELIVERED" -> UiKit.PRIMARY_SOFT_TEXT
                    group in setOf("REJECTED", "EXPIRED", "UNDELIVERABLE") || statusText.startsWith("❌") -> UiKit.WARN_TEXT
                    else -> UiKit.TEXT_SECONDARY
                }
            )
            infobipResultText.text = statusText
        }
        val within48h = atMs == 0L || (System.currentTimeMillis() - atMs) < 48L * 3_600_000L
        if (resumePoll && !terminal && msgId.isNotBlank() && within48h) {
            val base = InfobipClient.normalizeBaseUrl(Prefs.getString(this, Prefs.INFOBIP_BASE_URL, "")) ?: return
            val key = SecureStore.infobipKey(this)
            if (key.isEmpty()) return
            val audioUrl = Prefs.getString(this, Prefs.INFOBIP_AUDIO_URL, "")
            pollSingleInfobipCallStatus(base, key, msgId, audioUrl, immediate = true)
        }
    }

    private fun pollSingleInfobipCallStatus(
        baseUrl: String,
        apiKey: String,
        messageId: String,
        audioUrl: String,
        immediate: Boolean
    ) {
        if (messageId.isBlank()) return
        val token = infobipPollToken.incrementAndGet()
        Thread {
            val delaysMs = if (immediate) {
                longArrayOf(0L, 3_000L, 4_000L, 5_000L, 6_000L, 8_000L, 10_000L, 10_000L, 12_000L, 12_000L)
            } else {
                longArrayOf(2_500L, 3_500L, 4_500L, 6_000L, 8_000L, 10_000L, 10_000L, 12_000L, 15_000L, 15_000L)
            }
            for (waitMs in delaysMs) {
                if (infobipPollToken.get() != token) return@Thread
                if (waitMs > 0L) {
                    try { Thread.sleep(waitMs) } catch (_: InterruptedException) { return@Thread }
                }
                if (infobipPollToken.get() != token) return@Thread
                val log = try {
                    val logs = InfobipClient.fetchVoiceLogs(
                        baseUrlRaw = baseUrl,
                        apiKey = apiKey,
                        messageIds = listOf(messageId),
                        limit = 10
                    )
                    logs.firstOrNull { it.messageId == messageId } ?: logs.firstOrNull()
                } catch (_: Exception) {
                    null
                } ?: continue

                if (infobipPollToken.get() != token) return@Thread
                if (log.isTerminal) {
                    val finalText = InfobipClient.formatSingleCallTerminalStatusBn(log, audioUrl)
                    persistInfobipSingleCallState(
                        messageId = messageId,
                        to = log.to,
                        groupName = log.groupName.ifBlank { if (log.isDelivered) "DELIVERED" else "REJECTED" },
                        terminal = true,
                        statusText = finalText
                    )
                    AppLog.add(this, "Infobip চূড়ান্ত স্ট্যাটাস ($messageId): ${log.summaryBn}")
                    handler.post {
                        if (::infobipResultText.isInitialized) {
                            infobipResultText.visibility = View.VISIBLE
                            infobipResultText.setTextColor(
                                if (log.isDelivered) UiKit.PRIMARY_SOFT_TEXT else UiKit.WARN_TEXT
                            )
                            infobipResultText.text = finalText
                        }
                        if (log.isDelivered) toast("✅ কল DELIVERED হয়েছে")
                        else toast(log.summaryBn)
                    }
                    return@Thread
                } else {
                    val pendingText = InfobipClient.formatSingleCallPendingBn(
                        log.statusName.ifBlank { log.groupName },
                        messageId,
                        log.description
                    )
                    persistInfobipSingleCallState(
                        messageId = messageId,
                        to = log.to,
                        groupName = log.groupName.ifBlank { "PENDING" },
                        terminal = false,
                        statusText = pendingText
                    )
                    handler.post {
                        if (::infobipResultText.isInitialized && infobipPollToken.get() == token) {
                            infobipResultText.visibility = View.VISIBLE
                            infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
                            infobipResultText.text = pendingText
                        }
                    }
                }
            }
        }.start()
    }

    private fun refreshInfobipTemplateSpinner() {
        if (!::infobipTemplateSpinner.isInitialized) return
        val list = TemplateStore.all(this)
        infobipTemplates = list
        val labels = listOf("— টেমপ্লেট বাছুন (${list.size}টি) —") + list.map { it.title }
        syncingInfobipTpl = true
        val adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        infobipTemplateSpinner.adapter = adapter
        infobipTemplateSpinner.setSelection(0, false)
        syncingInfobipTpl = false
    }

    private fun syncInfobipDeliveryLogs() {
        if (infobipBulkRunning) { toast("বাল্ক ক্যাম্পেইন চলাকালীন রিপোর্ট আনা যাবে না"); return }
        val baseInput = infobipBaseUrlField.text.toString().trim()
        val typedKey = infobipApiKeyField.text.toString().trim()
        val candidateKey = if (typedKey.isNotEmpty()) typedKey else SecureStore.infobipKey(this)
        val base = InfobipClient.normalizeBaseUrl(baseInput)
        if (base == null) {
            val msg = "❌ ভুল Base URL — শুধু https://xxxx.api.infobip.com অনুমোদিত"
            infobipResultText.visibility = View.VISIBLE
            infobipResultText.setTextColor(UiKit.WARN_TEXT)
            infobipResultText.text = msg
            toast("Base URL ঠিক নয়")
            return
        }
        if (candidateKey.isEmpty()) {
            val msg = "❌ আগে Infobip API key বসান বা পেস্ট করুন"
            infobipResultText.visibility = View.VISIBLE
            infobipResultText.setTextColor(UiKit.WARN_TEXT)
            infobipResultText.text = msg
            toast("Infobip API key নেই")
            return
        }

        val snapshot = QueueStore.load(this)
        val msgIds = snapshot.mapNotNull { InfobipClient.extractMessageId(it.note) }.distinct().take(50)
        setInfobipControlsEnabled(enabled = false, bulkActive = false)
        infobipResultText.visibility = View.VISIBLE
        infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
        infobipResultText.text = "⏳ Infobip ডেলিভারি রিপোর্ট ও দৈর্ঘ্য আনা হচ্ছে…"

        Thread {
            try {
                val logs = InfobipClient.fetchVoiceLogs(
                    baseUrlRaw = base,
                    apiKey = candidateKey,
                    messageIds = msgIds,
                    limit = 100
                )
                val logByMsgId = logs.filter { it.messageId.isNotBlank() }.associateBy { it.messageId }
                val logByTo = logs.filter { it.to.isNotBlank() }.associateBy { it.to }
                val nowMs = System.currentTimeMillis()
                val autoFollowUp = Prefs.getBool(this, Prefs.INFOBIP_AUTO_FOLLOWUP, true)
                val guardOn = Prefs.getBool(this, Prefs.CALLING_HOURS_GUARD, true)
                val maxRounds = Prefs.getInt(this, Prefs.FOLLOWUP_ROUNDS, 2).coerceIn(1, 5)
                val terminalStatuses = setOf(
                    EntryStatus.ANSWERED, EntryStatus.NO_ANSWER, EntryStatus.BUSY,
                    EntryStatus.REJECTED, EntryStatus.FAILED
                )

                val entries = QueueStore.load(this)
                var matched = 0
                var answeredCount = 0
                var totalDurationSec = 0L
                var noAnswerCount = 0
                var busyCount = 0
                var failedCount = 0
                var scheduledFuCount = 0
                val sampleLines = ArrayList<String>()

                for (entry in entries) {
                    val existingId = InfobipClient.extractMessageId(entry.note)
                    val norm = InfobipClient.normalizeBdMobile(entry.phone)
                    val log = when {
                        existingId != null -> logByMsgId[existingId]
                        (entry.status == EntryStatus.UNKNOWN || entry.status == EntryStatus.PENDING) && norm != null ->
                            logByTo[norm]
                        else -> null
                    } ?: continue

                    matched++
                    val prevStatus = entry.status
                    entry.status = log.mappedStatus
                    if (log.durationSec > 0L) entry.durationSec = log.durationSec
                    if (log.mappedStatus == EntryStatus.ANSWERED && entry.answeredAtMs == 0L) {
                        entry.answeredAtMs = nowMs
                    }
                    entry.disconnectCause = log.errorName.ifBlank { log.statusName }
                    entry.updatedAtMs = nowMs
                    val keptId = log.messageId.ifBlank { existingId.orEmpty() }
                    val idSuffix = if (keptId.isNotBlank()) " · ID: $keptId" else ""
                    entry.note = "${log.summaryBn}$idSuffix"

                    if (prevStatus == EntryStatus.UNKNOWN || prevStatus == EntryStatus.PENDING) {
                        if (log.mappedStatus in terminalStatuses) {
                            DailyStats.record(this, log.mappedStatus == EntryStatus.ANSWERED, log.durationSec)
                        }
                    }

                    when (log.mappedStatus) {
                        EntryStatus.ANSWERED -> {
                            answeredCount++
                            totalDurationSec += log.durationSec
                            entry.followUpAtMs = 0L
                        }
                        EntryStatus.NO_ANSWER -> noAnswerCount++
                        EntryStatus.BUSY -> busyCount++
                        EntryStatus.FAILED, EntryStatus.REJECTED -> failedCount++
                        else -> {}
                    }

                    if (autoFollowUp &&
                        log.mappedStatus in setOf(EntryStatus.NO_ANSWER, EntryStatus.BUSY, EntryStatus.FAILED, EntryStatus.REJECTED) &&
                        entry.followUpRoundsDone < maxRounds &&
                        entry.followUpAtMs == 0L
                    ) {
                        entry.followUpAtMs = FollowUp.applyCallingHours(nowMs + 3_600_000L, guardOn)
                        scheduledFuCount++
                    }

                    if (sampleLines.size < 5) {
                        val labelName = entry.name.ifBlank { entry.phone }
                        sampleLines.add("• $labelName: ${log.summaryBn}")
                    }
                }

                if (matched > 0) QueueStore.save(this)
                AppLog.add(this, "Infobip লগ সিঙ্ক: মোট ${logs.size}, মিল ${matched}, রিসিভ ${answeredCount} (${totalDurationSec}s), ফলো-আপ ${scheduledFuCount}")
                val detailBlock = if (sampleLines.isNotEmpty()) "\n" + sampleLines.joinToString("\n") else ""
                val reportText = buildString {
                    append("📊 Infobip রিপোর্ট সিঙ্ক সম্পন্ন (গত ৪৮ ঘণ্টা)")
                    append("\n• লগ পাওয়া গেছে: ${logs.size}টি · কিউর সাথে মিলেছে: ${matched}টি")
                    append("\n• রিসিভ হয়েছে: ${answeredCount}টি (মোট কথা: ${totalDurationSec} সেকেন্ড)")
                    append("\n• রিসিভ হয়নি: ${noAnswerCount}টি · ব্যস্ত: ${busyCount}টি · ব্যর্থ/রিজেক্ট: ${failedCount}টি")
                    if (scheduledFuCount > 0) append("\n• অটো ফলো-আপ শিডিউল হয়েছে: ${scheduledFuCount}টি")
                    append(detailBlock)
                    append("\nℹ️ এটি ডেলিভারি রিপোর্ট সারাংশ; কাস্টমারের কথার লাইভ AI ট্রান্সক্রিপ্ট নয়।")
                }

                handler.post {
                    if (typedKey.isNotEmpty()) {
                        SecureStore.saveInfobipKey(this, candidateKey)
                        infobipApiKeyField.setText("")
                        val tail = if (candidateKey.length >= 4) candidateKey.takeLast(4) else ""
                        val maskNote = if (tail.isNotEmpty()) " (••••$tail)" else ""
                        infobipKeyStatus.text = "✅ Infobip API key সেভ আছে (এনক্রিপ্টেড)$maskNote"
                        infobipKeyStatus.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
                    }
                    Prefs.putString(this, Prefs.INFOBIP_BASE_URL, base)
                    setInfobipControlsEnabled(enabled = true, bulkActive = false)
                    infobipResultText.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
                    infobipResultText.text = reportText
                    refreshProgress()
                    refreshInfobipQueueStatus()
                    toast("রিপোর্ট সিঙ্ক সম্পন্ন: ${matched}টি আপডেট")
                }
            } catch (e: Exception) {
                val safeErr = InfobipClient.sanitizeErrorDetail(e.message ?: "লগ আনা যায়নি", candidateKey)
                AppLog.add(this, "Infobip লগ সিঙ্ক ব্যর্থ: $safeErr")
                handler.post {
                    setInfobipControlsEnabled(enabled = true, bulkActive = false)
                    infobipResultText.setTextColor(UiKit.WARN_TEXT)
                    infobipResultText.text = "❌ $safeErr"
                    toast(safeErr)
                }
            }
        }.start()
    }

    private fun requeueDueInfobipFollowUps() {
        if (infobipBulkRunning) { toast("বাল্ক ক্যাম্পেইন চলাকালীন ফলো-আপ কিউ করা যাবে না"); return }
        val entries = QueueStore.load(this)
        val maxRounds = Prefs.getInt(this, Prefs.FOLLOWUP_ROUNDS, 2).coerceIn(1, 5)
        val nowMs = System.currentTimeMillis()
        var requeued = 0
        for (e in entries) {
            if (FollowUp.isDue(e, nowMs, maxRounds, paused = false)) {
                e.status = EntryStatus.PENDING
                e.followUpRoundsDone += 1
                e.followUpAtMs = 0L
                e.updatedAtMs = nowMs
                e.note = "ফলো-আপ রাউন্ড ${e.followUpRoundsDone} (Infobip)"
                requeued++
            }
        }
        if (requeued > 0) {
            QueueStore.save(this)
            refreshProgress()
            refreshInfobipQueueStatus()
            val msg = "🔁 ${requeued}টি বকেয়া ফলো-আপ নম্বর PENDING কিউতে যোগ হয়েছে — এখন বাল্ক বাটন চাপুন"
            infobipResultText.visibility = View.VISIBLE
            infobipResultText.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
            infobipResultText.text = msg
            toast("${requeued}টি ফলো-আপ কিউতে যোগ হয়েছে")
        } else {
            val nextMs = FollowUp.nextDueMs(entries, maxRounds)
            val msg = if (nextMs != null) {
                val fmt = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.US).format(java.util.Date(nextMs))
                "এখন কোনো বকেয়া ফলো-আপ নেই। পরবর্তী নির্ধারিত সময়: $fmt"
            } else {
                "কোনো ফলো-আপ নম্বর নির্ধারিত নেই (আগে ডেলিভারি রিপোর্ট সিঙ্ক করুন)"
            }
            toast(msg)
            infobipResultText.visibility = View.VISIBLE
            infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
            infobipResultText.text = msg
        }
    }

    private fun fetchServerOrdersToQueue() {
        if (queueEditBlocked()) return
        val base = serverUrlField.text.toString().trim()
        ServerClient.validateBase(base)?.let { toast(it); return }
        val key = SecureStore.apiKey(this)
        if (key.isEmpty()) { toast("আগে সার্ভার API key সেভ করুন"); return }
        serverFetchToQueueBtn.isEnabled = false
        serverFetchToQueueBtn.text = "⏳ সার্ভার থেকে অর্ডার আনা হচ্ছে…"
        Thread {
            try {
                val pending = ServerClient.fetchOrders(base, key, "pending")
                val noResp = ServerClient.fetchOrders(base, key, "no_response")
                val combined = pending + noResp
                val entries = QueueStore.load(this)
                val existing = entries.map { it.phone }.toSet()
                val dncNorm = DncStore.load(this).mapNotNull { InfobipClient.normalizeBdMobile(it) }.toSet()
                val seen = HashSet(existing)
                var added = 0
                var duplicates = 0
                var dncSkipped = 0
                var invalid = 0
                for (o in combined) {
                    val ok = BdPhone.validate(o.phone) as? PhoneResult.Ok
                    if (ok == null) { invalid++; continue }
                    val norm = InfobipClient.normalizeBdMobile(ok.e164)
                    if (norm != null && norm in dncNorm) { dncSkipped++; continue }
                    if (!seen.add(ok.e164)) { duplicates++; continue }
                    entries.add(
                        QueueEntry(
                            name = o.customerName,
                            phone = ok.e164,
                            note = "অর্ডার #${o.id} · ${o.product} · ৳${o.total.toInt()}"
                        )
                    )
                    added++
                }
                if (added > 0) QueueStore.save(this)
                val msg = "সার্ভার ইমপোর্ট: যোগ ${added}টি · ডুপ্লিকেট ${duplicates}টি · DNC বাদ ${dncSkipped}টি · ভুল ${invalid}টি"
                AppLog.add(this, msg)
                handler.post {
                    serverFetchToQueueBtn.isEnabled = true
                    serverFetchToQueueBtn.text = "📥 সার্ভারের অর্ডার কিউতে আনুন (pending + no_response)"
                    refreshProgress()
                    refreshInfobipQueueStatus()
                    toast(msg)
                }
            } catch (e: Exception) {
                val safeErr = InfobipClient.sanitizeErrorDetail(e.message ?: "সার্ভার এরর", key)
                AppLog.add(this, "সার্ভার অর্ডার ইমপোর্ট ব্যর্থ: $safeErr")
                handler.post {
                    serverFetchToQueueBtn.isEnabled = true
                    serverFetchToQueueBtn.text = "📥 সার্ভারের অর্ডার কিউতে আনুন (pending + no_response)"
                    toast("সার্ভার এরর: $safeErr")
                }
            }
        }.start()
    }

    private fun setInfobipControlsEnabled(enabled: Boolean, bulkActive: Boolean = false) {
        if (::infobipTestBtn.isInitialized) infobipTestBtn.isEnabled = enabled
        if (::infobipUploadSendBtn.isInitialized) infobipUploadSendBtn.isEnabled = enabled
        if (::infobipBulkAudioBtn.isInitialized) infobipBulkAudioBtn.isEnabled = enabled
        if (::infobipBulkTtsBtn.isInitialized) infobipBulkTtsBtn.isEnabled = enabled
        if (::infobipSyncLogsBtn.isInitialized) infobipSyncLogsBtn.isEnabled = enabled
        if (::infobipFollowUpBtn.isInitialized) infobipFollowUpBtn.isEnabled = enabled
        if (::infobipBulkStopBtn.isInitialized) infobipBulkStopBtn.isEnabled = bulkActive
    }

    private fun launchInfobipBulkCampaign(useRecordedVoice: Boolean) {
        if (infobipBulkRunning) { toast("আরেকটি বাল্ক ক্যাম্পেইন চলছে"); return }
        val entries = QueueStore.load(this)
        val pendingEntries = entries.filter { it.status == EntryStatus.PENDING }
        if (pendingEntries.isEmpty()) {
            toast("কিউতে কোনো অপেক্ষমাণ (PENDING) নম্বর নেই — CSV ইমপোর্ট বা সার্ভার থেকে অর্ডার আনুন")
            return
        }

        val selectedRecs = if (useRecordedVoice) getSelectedInfobipVoices() else emptyList()
        if (useRecordedVoice && selectedRecs.isEmpty()) {
            toast("আগে তালিকা থেকে অন্তত একটি ভয়েস টিক দিন বা নতুন ভয়েস তৈরি করুন")
            return
        }
        val audioFiles = selectedRecs.map { Recordings.file(this, it) }

        val baseInput = infobipBaseUrlField.text.toString().trim()
        val typedKey = infobipApiKeyField.text.toString().trim()
        val candidateKey = if (typedKey.isNotEmpty()) typedKey else SecureStore.infobipKey(this)
        val fromRaw = infobipFromField.text.toString().trim()
        val msgTemplate = infobipMsgField.text.toString().trim()
        val lang = InfobipClient.normalizeLanguage(
            InfobipClient.LANGUAGES.getOrNull(infobipLangSpinner.selectedItemPosition)?.first
                ?: Prefs.getString(this, Prefs.INFOBIP_LANG, "bn")
        )
        val retryEnabled = Prefs.getBool(this, Prefs.INFOBIP_RETRY_ENABLED, false)

        // Validate base URL, key, optional From, and all selected audio files BEFORE saving or confirming
        val req = try {
            val r = InfobipClient.validateRequest(
                baseUrlRaw = baseInput,
                apiKeyRaw = candidateKey,
                fromRaw = fromRaw,
                toRaw = "8801712345678",
                textRaw = if (useRecordedVoice) "audio-file" else msgTemplate,
                languageRaw = lang,
                audioFileUrlRaw = ""
            )
            for (af in audioFiles) InfobipClient.validateAudioFile(af)
            r
        } catch (e: Exception) {
            val errMsg = "❌ ${e.message ?: "তথ্য সঠিক নয়"}"
            infobipResultText.visibility = View.VISIBLE
            infobipResultText.setTextColor(UiKit.WARN_TEXT)
            infobipResultText.text = errMsg
            toast(e.message ?: "তথ্য সঠিক নয়")
            return
        }

        val dncSet = DncStore.load(this)
        val dncNorm = dncSet.mapNotNull { InfobipClient.normalizeBdMobile(it) }.toSet()
        val validCount = pendingEntries.mapNotNull { InfobipClient.normalizeBdMobile(it.phone) }
            .distinct().count { it !in dncNorm }
        if (validCount == 0) {
            toast("বাল্ক পাঠানোর মতো কোনো বৈধ (DNC বাদে) নম্বর নেই")
            return
        }

        val vipBypass = Prefs.getBool(this, Prefs.INFOBIP_VIP_BYPASS, true)
        val vipSet = if (vipBypass) VipStore.load(this) else emptySet()
        val eligiblePhones = pendingEntries.mapNotNull { InfobipClient.normalizeBdMobile(it.phone) }
            .distinct().filter { it !in dncNorm }
        val vipCount = if (vipBypass && vipSet.isNotEmpty()) {
            eligiblePhones.count { VipBypassLogic.isVip(it, vipSet) }
        } else 0
        val allEligibleAreVip = vipBypass && vipCount > 0 && vipCount == eligiblePhones.size

        val nowCal = java.util.Calendar.getInstance()
        val hour = nowCal.get(java.util.Calendar.HOUR_OF_DAY)
        val offHoursWarn = when {
            hour in 9 until 21 -> ""
            allEligibleAreVip -> "\n👑 সব নম্বর VIP — সময়ের গার্ড বাইপাস করা হচ্ছে।"
            vipCount > 0 -> "\n⚠️ এখন সকাল ৯টা–রাত ৯টার বাইরে (VIP ${vipCount}টি আগে কল হবে)।"
            else -> "\n⚠️ এখন সকাল ৯টা–রাত ৯টার বাইরে।"
        }
        val vipInfo = if (vipCount > 0) "\n• VIP অগ্রাধিকার: ${vipCount}টি (তালিকার সামনে)" else ""
        val retryWarn = if (retryEnabled) "\n⚠️ রিট্রাই চালু আছে — রিং না হলে অতিরিক্ত কল কোটা খরচ হবে।" else ""
        val modeDesc = if (useRecordedVoice) {
            if (selectedRecs.size == 1) {
                "ভয়েস ফাইল: ${selectedRecs.first().name} (একবার আপলোড → ১ ঘণ্টা অটো-ডিলিট)"
            } else {
                "মাল্টি-ভয়েস (${selectedRecs.size}টি পালাক্রমে A/B): ${selectedRecs.joinToString(", ") { it.name }}"
            }
        } else {
            "TTS ভাষা: $lang ({name} সহ পার্সোনালাইজড)"
        }
        confirm(
            "Infobip বাল্ক ক্যাম্পেইন নিশ্চিত করুন:\n• নম্বর: ${validCount}টি (DNC বাদ)$vipInfo\n• মাধ্যম: $modeDesc\n• ফ্রি ট্রায়ালে প্রতিটি কল কোটা খরচ করবে ও শুধু ভেরিফাই করা নম্বরে যাবে।$retryWarn$offHoursWarn"
        ) {
            if (typedKey.isNotEmpty()) {
                SecureStore.saveInfobipKey(this, req.apiKey)
                infobipApiKeyField.setText("")
                val tail = if (req.apiKey.length >= 4) req.apiKey.takeLast(4) else ""
                val maskNote = if (tail.isNotEmpty()) " (••••$tail)" else ""
                infobipKeyStatus.text = "✅ Infobip API key সেভ আছে (এনক্রিপ্টেড)$maskNote"
                infobipKeyStatus.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
            }
            Prefs.putString(this, Prefs.INFOBIP_BASE_URL, req.baseUrl)
            Prefs.putString(this, Prefs.INFOBIP_FROM, req.from)
            Prefs.putString(this, Prefs.INFOBIP_LANG, req.language)
            if (!useRecordedVoice) Prefs.putString(this, Prefs.INFOBIP_MESSAGE, msgTemplate)
            Prefs.clearLegacyInfobipCallsConfig(this)

            val rawRecipients = pendingEntries.map {
                InfobipClient.BulkRecipient(name = it.name, phone = it.phone, note = it.note)
            }
            val recipients = if (vipBypass && vipSet.isNotEmpty()) {
                InfobipClient.prioritizeVipRecipients(rawRecipients, vipSet).first
            } else rawRecipients
            val retryCfg = InfobipClient.CallRetryConfig(retryEnabled = retryEnabled)
            infobipBulkRunning = true
            infobipBulkStopFlag = false
            setInfobipControlsEnabled(enabled = false, bulkActive = true)
            infobipResultText.visibility = View.VISIBLE
            infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
            infobipResultText.text = "বাল্ক ক্যাম্পেইন শুরু হচ্ছে (${validCount}টি নম্বর)…"

            Thread {
                try {
                    val campaign = InfobipClient.sendBulkVoiceCampaign(
                        baseUrlRaw = req.baseUrl,
                        apiKey = req.apiKey,
                        fromRaw = req.from,
                        recipients = recipients,
                        textTemplate = if (useRecordedVoice) "" else msgTemplate,
                        language = req.language,
                        audioFiles = audioFiles,
                        dncNumbers = dncSet,
                        retryConfig = retryCfg,
                        shouldStop = { infobipBulkStopFlag },
                        audioProber = InfobipClient.defaultRemoteAudioProber,
                        onProgress = { msg ->
                            handler.post {
                                infobipResultText.setTextColor(UiKit.TEXT_SECONDARY)
                                infobipResultText.text = msg
                            }
                        }
                    )
                    val nowMs = System.currentTimeMillis()
                    val byNorm = campaign.results.associateBy { it.to }
                    val qList = QueueStore.load(this)
                    var updated = 0
                    for (entry in qList) {
                        if (entry.status != EntryStatus.PENDING) continue
                        val norm = InfobipClient.normalizeBdMobile(entry.phone) ?: continue
                        val item = byNorm[norm] ?: continue
                        entry.attempts += 1
                        entry.lastCallAtMs = nowMs
                        entry.updatedAtMs = nowMs
                        if (item.ok) {
                            entry.status = EntryStatus.UNKNOWN
                            val idPart = if (item.messageId.isNotBlank()) " · ID: ${item.messageId}" else ""
                            entry.note = "Infobip Queue-তে: ${item.statusName}$idPart"
                        } else {
                            entry.status = if (item.groupName == "REJECTED") EntryStatus.REJECTED else EntryStatus.FAILED
                            entry.note = item.description.take(160)
                        }
                        updated++
                    }
                    if (updated > 0) QueueStore.save(this)
                    val allRejected = campaign.sentCount == 0 && campaign.rejectedCount > 0
                    val statusHead = when {
                        campaign.cancelled -> "⏹ বাল্ক থামানো হয়েছে"
                        allRejected -> "❌ সবগুলো কল প্রত্যাখ্যাত হয়েছে"
                        else -> "⏳ বাল্ক Queue-তে পাঠানো হয়েছে (final status-এর জন্য রিপোর্ট সিঙ্ক করুন)"
                    }
                    val firstRejReason = campaign.results.firstOrNull { !it.ok }?.description.orEmpty()
                    val rejNote = if (firstRejReason.isNotBlank()) "\n• প্রত্যাখ্যানের কারণ: $firstRejReason" else ""
                    val urlsNote = when {
                        campaign.audioFileUrls.size > 1 -> "\n• ব্যবহৃত ভয়েস: ${campaign.audioFileUrls.size}টি (পালাক্রমে A/B, ১ ঘণ্টা পর অটো-ডিলিট)"
                        campaign.audioFileUrl.isNotBlank() -> "\n• Audio URL (১ ঘণ্টা): ${campaign.audioFileUrl}"
                        else -> ""
                    }
                    val summary = "$statusHead\n• Queue-তে গেছে: ${campaign.sentCount}টি\n• তাৎক্ষণিক প্রত্যাখ্যাত: ${campaign.rejectedCount}টি" +
                        "\n• বাদ (DNC): ${campaign.skippedDnc}টি · ভুল: ${campaign.skippedInvalid}টি$rejNote$urlsNote"
                    AppLog.add(this, "Infobip বাল্ক: Queue ${campaign.sentCount}, প্রত্যাখ্যাত ${campaign.rejectedCount}, DNC ${campaign.skippedDnc}")
                    handler.post {
                        if (campaign.audioFileUrl.isNotBlank()) {
                            infobipAudioUrlField.setText(campaign.audioFileUrl)
                            Prefs.putString(this, Prefs.INFOBIP_AUDIO_URL, campaign.audioFileUrl)
                            if (campaign.audioExpiresAtMs > 0L) {
                                Prefs.putLong(this, Prefs.INFOBIP_AUDIO_EXPIRES_AT_MS, campaign.audioExpiresAtMs)
                                if (selectedRecs.size == 1) {
                                    Prefs.putString(
                                        this,
                                        Prefs.INFOBIP_AUDIO_SOURCE_SIG,
                                        InfobipClient.fileSignature(Recordings.file(this, selectedRecs.first()))
                                    )
                                }
                            }
                        }
                        infobipBulkRunning = false
                        setInfobipControlsEnabled(enabled = true, bulkActive = false)
                        infobipResultText.setTextColor(
                            when {
                                allRejected || campaign.rejectedCount > campaign.sentCount -> UiKit.WARN_TEXT
                                else -> UiKit.TEXT_SECONDARY
                            }
                        )
                        infobipResultText.text = summary
                        refreshProgress()
                        refreshInfobipQueueStatus()
                        toast(
                            if (allRejected) firstRejReason.ifBlank { "Infobip সব কল প্রত্যাখ্যান করেছে" }
                            else "Queue-তে ${campaign.sentCount}টি গেছে · প্রত্যাখ্যাত ${campaign.rejectedCount}টি"
                        )
                    }
                } catch (e: Exception) {
                    val safeErr = InfobipClient.sanitizeErrorDetail(
                        e.message ?: "বাল্ক পাঠানো যায়নি",
                        req.apiKey
                    )
                    AppLog.add(this, "Infobip বাল্ক ব্যর্থ: $safeErr")
                    handler.post {
                        infobipBulkRunning = false
                        setInfobipControlsEnabled(enabled = true, bulkActive = false)
                        infobipResultText.setTextColor(UiKit.WARN_TEXT)
                        infobipResultText.text = "❌ $safeErr"
                        toast(safeErr)
                    }
                }
            }.start()
        }
    }

    private fun shareRecording(rec: Recording) {
        try {
            val file = Recordings.file(this, rec)
            if (!file.exists() || file.length() <= 0L) {
                toast("অডিও ফাইলটি পাওয়া যায়নি")
                return
            }
            val uri = Uri.parse("content://com.farid.simvoicecall.share/${file.name}")
            val mime = InfobipClient.audioMimeType(file.name)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, rec.name)
                clipData = ClipData.newRawUri(rec.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "ভয়েস ফাইল শেয়ার / সেভ"))
        } catch (e: Exception) {
            toast("ভয়েস শেয়ার করা যায়নি: ${e.message}")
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
                    speed = Prefs.getInt(this, Prefs.TTS_SPEED, 105) / 100f,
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
            REQ_EXPORT_BACKUP -> {
                try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(BackupStore.exportJson(this).toByteArray(Charsets.UTF_8))
                    }
                    toast("নিরাপদ JSON ব্যাকআপ সেভ হয়েছে (API key বাদে)")
                    AppLog.add(this, "নিরাপদ ব্যাকআপ JSON এক্সপোর্ট সম্পন্ন")
                } catch (e: Exception) {
                    toast("ব্যাকআপ সেভ হয়নি: ${e.message}")
                }
            }
            REQ_IMPORT_BACKUP -> {
                try {
                    val json = contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                    val msg = BackupStore.importJson(this, json)
                    refreshTemplateSpinner()
                    refreshCampaignSpinner()
                    refreshVipStatus()
                    refreshDncStatus()
                    toast(msg)
                    AppLog.add(this, msg)
                } catch (e: Exception) {
                    toast("রিস্টোর হয়নি: ${e.message}")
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
            infobipSelectedVoiceIds.add(rec.id)
            saveInfobipSelectedVoices()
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
        val allLogs = AiCallLogStore.list(this)
        if (allLogs.isEmpty()) {
            label(aiLogsBox, "এখনো কোনো ইনকামিং AI কলের সারাংশ নেই।", 13f, UiKit.TEXT_MUTED)
            return
        }
        val query = aiSearchQuery.lowercase(Locale.getDefault())
        val logs = allLogs.filter { rec ->
            val matchChip = when (aiLogFilter) {
                1 -> rec.callbackNeeded
                2 -> !rec.callbackNeeded
                else -> true
            }
            val matchSearch = query.isEmpty() ||
                rec.callerName.lowercase(Locale.getDefault()).contains(query) ||
                rec.callerNumber.contains(query) ||
                rec.orderOrTopic.lowercase(Locale.getDefault()).contains(query) ||
                rec.summary.lowercase(Locale.getDefault()).contains(query)
            matchChip && matchSearch
        }
        if (logs.isEmpty()) {
            label(aiLogsBox, "এই ফিল্টার বা সার্চে কোনো AI কল সারাংশ পাওয়া যায়নি।", 13f, UiKit.TEXT_MUTED)
            return
        }
        val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        logs.take(25).forEach { rec ->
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
        updateActiveVoiceBadge()
        if (!::elevenKeyStatus.isInitialized) return
        val hasKey = SecureStore.hasElevenKey(this)
        val vid = Prefs.getString(this, Prefs.ELEVEN_VOICE_ID, "")
        val vName = Prefs.getString(this, Prefs.ELEVEN_VOICE_NAME, "")
        elevenKeyStatus.text = when {
            !hasKey -> "API key সেভ করা নেই"
            vid.isBlank() -> "Key সেভ ✓ · ভয়েস বাছুন বা ID দিন"
            vName.isNotBlank() -> "প্রস্তুত ✓ · $vName"
            else -> "প্রস্তুত ✓ · Voice ID সেভ আছে"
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
        } else if (requestCode == REQ_LOOPBACK_TEST_AUDIO) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                startLoopbackTest()
            } else {
                toast("কেবল টেস্টের জন্য মাইক অনুমতি প্রয়োজন")
            }
        }
    }
}
