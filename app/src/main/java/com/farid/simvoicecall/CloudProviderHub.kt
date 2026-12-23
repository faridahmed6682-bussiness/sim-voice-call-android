package com.farid.simvoicecall

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import java.io.File

/**
 * ক্লাউড ভয়েস প্রোভাইডার হাব UI:
 * - উপরে ৯টি প্রোভাইডারের স্ক্রলযোগ্য চিপ সিলেক্টর (Infobip, AwajDigital BD, MoceanAPI, Twilio, ClickSend, Bird, Sinch, Vonage, Custom BD)।
 * - প্রতিটি চিপে লাইভ সেভ স্ট্যাটাস, বাংলাদেশি রেট ব্যাজ, ১-ট্যাপ ডিফল্ট URL, BD প্রিসেট ও AES-GCM এনক্রিপ্টেড কী স্টোরেজ।
 * - Infobip বেছে নিলে বিদ্যমান পূর্ণাঙ্গ `infobipCard` দেখায়; অন্য প্রোভাইডার বেছে নিলে একীভূত `altProviderCard` দেখায়।
 */
class CloudProviderHub(
    private val ctx: Context,
    private val handler: Handler,
    private val parent: LinearLayout,
    private val toast: (String) -> Unit,
    private val confirm: (String, () -> Unit) -> Unit,
    private val getSelectedVoices: () -> List<Recording>,
    private val openVoiceTab: () -> Unit,
    private val onQueueUpdated: () -> Unit
) {
    private var activeProvider: CloudVoiceProvider =
        CloudVoiceProvider.fromId(Prefs.getString(ctx, Prefs.CLOUD_PROVIDER, CloudVoiceProvider.INFOBIP.id))

    private var infobipCardRef: LinearLayout? = null
    private lateinit var chipStrip: LinearLayout
    private lateinit var capabilityRow: LinearLayout
    private lateinit var hubNoteText: TextView

    private lateinit var altCard: LinearLayout
    private lateinit var altTitleTv: TextView
    private lateinit var altKeyStatusTv: TextView
    private lateinit var altUrlField: EditText
    private lateinit var altAccountField: EditText
    private lateinit var altSecretField: EditText
    private lateinit var altCustomBox: LinearLayout
    private lateinit var altCustomAuthSpinner: Spinner
    private lateinit var altCustomHeaderField: EditText
    private lateinit var altCustomTemplateField: EditText
    private lateinit var altFromField: EditText
    private lateinit var altToField: EditText
    private lateinit var altLangSpinner: Spinner
    private lateinit var altTplSpinner: Spinner
    private lateinit var altMsgField: EditText
    private lateinit var altAudioUrlField: EditText
    private lateinit var altVoiceSyncTv: TextView
    private lateinit var altTestBtn: Button
    private lateinit var altUploadCallBtn: Button
    private lateinit var altBulkTtsBtn: Button
    private lateinit var altBulkAudioBtn: Button
    private lateinit var altBulkStopBtn: Button
    private lateinit var altResultTv: TextView

    private var templates: List<ScriptTemplate> = emptyList()
    private var syncingTpl = false
    private var syncingAuth = false
    private var currentCustomAuth: CustomAuthType =
        CustomAuthType.fromId(Prefs.getString(ctx, Prefs.CUSTOM_AUTH_TYPE, CustomAuthType.BEARER.id))

    @Volatile private var running = false
    @Volatile private var stopFlag = false

    private fun mkLabel(target: LinearLayout, text: String, sizeSp: Float, color: Int): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            setPadding(0, UiKit.dp(ctx, 2), 0, UiKit.dp(ctx, 3))
            target.addView(this)
        }

    /** সার্ভার পেজে প্রোভাইডার সুইচার হিরো কার্ড যোগ করে। */
    fun attachHubHeader() {
        val hubCard = UiKit.card(ctx, parent)
        UiKit.cardHeaderIcon(
            ctx, hubCard, R.drawable.ic_server,
            "ক্লাউড ভয়েস প্রোভাইডার হাব",
            "১ ক্লিকে প্রোভাইডার বদলান — URL ও Key আলাদাভাবে এনক্রিপ্টেড থাকে",
            UiKit.PRIMARY_SOFT, UiKit.PRIMARY
        )

        val hScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(ctx, 4)
                bottomMargin = UiKit.dp(ctx, 6)
            }
        }
        chipStrip = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        hScroll.addView(chipStrip)
        hubCard.addView(hScroll)

        capabilityRow = UiKit.flowRow(ctx, hubCard)
        hubNoteText = mkLabel(hubCard, "", 12f, UiKit.TEXT_SECONDARY)
        mkLabel(
            hubCard,
            "💡 Plivo ও SignalWire-এ আলাদা বহিঃস্থ XML সার্ভার (answer_url) লাগে—সেগুলো নিজস্ব প্রক্সি থাকলে 'Custom API' দিয়ে চালানো যাবে।",
            11f,
            UiKit.TEXT_MUTED
        )
    }

    /** Infobip কার্ডের রেফারেন্স দিয়ে অন্য ৬টি প্রোভাইডারের একীভূত কার্ড যোগ করে। */
    fun attachAltProviderCard(infobipCard: LinearLayout) {
        infobipCardRef = infobipCard
        altCard = UiKit.card(ctx, parent)

        altTitleTv = TextView(ctx).apply {
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(UiKit.TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 2) }
        }
        altCard.addView(altTitleTv)

        altKeyStatusTv = mkLabel(altCard, "", 12f, UiKit.TEXT_MUTED)

        val quickRow = UiKit.buttonRow(ctx, altCard)
        UiKit.button(ctx, quickRow, "⚡ ডিফল্ট URL বসান", UiKit.BtnStyle.TONAL, 1f) {
            if (activeProvider.defaultUrl.isNotEmpty()) {
                altUrlField.setText(activeProvider.defaultUrl)
                Prefs.putString(ctx, Prefs.providerUrlKey(activeProvider.id), activeProvider.defaultUrl)
                toast("${activeProvider.shortName} ডিফল্ট URL বসেছে")
            } else {
                toast("কাস্টম API-এর জন্য আপনার নিজের https:// URL বসান")
            }
        }
        UiKit.button(ctx, quickRow, "📋 Key পেস্ট (সেভ)", UiKit.BtnStyle.OUTLINE, 1f) {
            pasteAndSaveSecret()
        }

        altUrlField = UiKit.field(ctx, altCard, "Endpoint URL (https://...)")
        altAccountField = UiKit.field(ctx, altCard, "Account ID / Username")
        altSecretField = UiKit.field(ctx, altCard, "API Key / Token", password = true)

        // Custom REST provider extra settings
        altCustomBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        altCard.addView(altCustomBox)
        mkLabel(altCustomBox, "Auth হেডার ধরন:", 12f, UiKit.TEXT_MUTED)
        val authTypes = CustomAuthType.entries
        altCustomAuthSpinner = UiKit.spinner(
            ctx, altCustomBox, authTypes.map { it.labelBn },
            authTypes.indexOf(currentCustomAuth).coerceAtLeast(0)
        ) { pos ->
            if (syncingAuth) return@spinner
            val chosen = authTypes.getOrNull(pos) ?: return@spinner
            currentCustomAuth = chosen
            Prefs.putString(ctx, Prefs.CUSTOM_AUTH_TYPE, chosen.id)
            updateFieldVisibility()
        }
        altCustomHeaderField = UiKit.field(
            ctx, altCustomBox, "কাস্টম Header নাম (যেমন X-API-Key)",
            Prefs.getString(ctx, Prefs.CUSTOM_HEADER_NAME, "X-API-Key")
        )
        mkLabel(
            altCustomBox,
            "১-ট্যাপ BD প্রিসেট বাছুন:",
            12f,
            UiKit.TEXT_MUTED
        )
        val presetScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 6) }
        }
        val presetRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        presetScroll.addView(presetRow)
        altCustomBox.addView(presetScroll)
        for (preset in VoiceProviders.CUSTOM_PRESETS) {
            val presetBtn = Button(ctx).apply {
                text = preset.labelBn
                textSize = 11.5f
                isAllCaps = false
                minHeight = UiKit.dp(ctx, 48)
                setTextColor(UiKit.PRIMARY_SOFT_TEXT)
                setPadding(UiKit.dp(ctx, 12), UiKit.dp(ctx, 6), UiKit.dp(ctx, 12), UiKit.dp(ctx, 6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = UiKit.dp(ctx, 14).toFloat()
                    setColor(UiKit.PRIMARY_SOFT)
                    setStroke(UiKit.dp(ctx, 1), UiKit.PRIMARY)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = UiKit.dp(ctx, 6) }
                setOnClickListener {
                    altCustomTemplateField.setText(preset.template)
                    currentCustomAuth = preset.authType
                    syncingAuth = true
                    altCustomAuthSpinner.setSelection(CustomAuthType.entries.indexOf(preset.authType).coerceAtLeast(0), false)
                    syncingAuth = false
                    altCustomHeaderField.setText(preset.headerName)
                    Prefs.putString(ctx, Prefs.CUSTOM_JSON_TEMPLATE, preset.template)
                    Prefs.putString(ctx, Prefs.CUSTOM_AUTH_TYPE, preset.authType.id)
                    Prefs.putString(ctx, Prefs.CUSTOM_HEADER_NAME, preset.headerName)
                    updateFieldVisibility()
                    toast("${preset.labelBn} প্রিসেট বসেছে")
                }
            }
            presetRow.addView(presetBtn)
        }
        mkLabel(
            altCustomBox,
            "JSON বডি টেমপ্লেট ({{to}}, {{to01}}, {{toPlus}}, {{from}}, {{name}}, {{text}}, {{audioFileUrl}}, {{accountId}}, {{apiKey}}, {{bulkId}}):",
            11.5f,
            UiKit.TEXT_MUTED
        )
        altCustomTemplateField = UiKit.field(
            ctx, altCustomBox, VoiceProviders.DEFAULT_CUSTOM_TEMPLATE,
            Prefs.getString(ctx, Prefs.CUSTOM_JSON_TEMPLATE, VoiceProviders.DEFAULT_CUSTOM_TEMPLATE),
            multiline = true
        )

        altFromField = UiKit.field(ctx, altCard, "From নম্বর")
        altToField = UiKit.field(
            ctx, altCard, "To নম্বর (BD মোবাইল, যেমন 017XXXXXXXX)",
            Prefs.getString(ctx, Prefs.INFOBIP_TO, "")
        )

        mkLabel(altCard, "ভয়েস ভাষা (TTS):", 12f, UiKit.TEXT_MUTED)
        val langs = InfobipClient.LANGUAGES
        val savedLang = InfobipClient.normalizeLanguage(Prefs.getString(ctx, Prefs.INFOBIP_LANG, "bn"))
        altLangSpinner = UiKit.spinner(
            ctx, altCard, langs.map { it.second },
            langs.indexOfFirst { it.first == savedLang }.coerceAtLeast(0)
        ) { pos ->
            langs.getOrNull(pos)?.let { Prefs.putString(ctx, Prefs.INFOBIP_LANG, it.first) }
        }

        mkLabel(altCard, "স্ক্রিপ্ট টেমপ্লেট:", 12f, UiKit.TEXT_MUTED)
        altTplSpinner = UiKit.spinner(ctx, altCard, listOf("— টেমপ্লেট বাছুন —"), 0) { pos ->
            if (syncingTpl || pos <= 0) return@spinner
            val tpl = templates.getOrNull(pos - 1) ?: return@spinner
            altMsgField.setText(tpl.body)
            Prefs.putString(ctx, Prefs.INFOBIP_MESSAGE, tpl.body)
            toast("টেমপ্লেট বসেছে: ${tpl.title}")
        }

        altMsgField = UiKit.field(
            ctx, altCard, "ভয়েস মেসেজ (বাংলা/English TTS, {name} ব্যবহার করতে পারেন)",
            Prefs.getString(
                ctx, Prefs.INFOBIP_MESSAGE,
                "আসসালামু আলাইকুম। মুনসি স্টোর থেকে আপনার অর্ডার কনফার্ম করার জন্য কল করেছি। ধন্যবাদ।"
            ),
            multiline = true
        )
        altAudioUrlField = UiKit.field(
            ctx, altCard, "পাবলিক MP3/WAV/M4A URL (ঐচ্ছিক, https://...)",
            Prefs.getString(ctx, Prefs.INFOBIP_AUDIO_URL, "")
        )

        altVoiceSyncTv = mkLabel(altCard, "", 12f, UiKit.TEXT_MUTED)
        UiKit.button(ctx, altCard, "🎙️ ভয়েস ট্যাবে নতুন ভয়েস তৈরি/বাছাই", UiKit.BtnStyle.OUTLINE) {
            openVoiceTab()
        }

        val callRow = UiKit.buttonRow(ctx, altCard)
        altTestBtn = UiKit.button(ctx, callRow, "📞 টেস্ট কল পাঠান", UiKit.BtnStyle.PRIMARY, 1f) {
            sendSingleCall(uploadSelectedVoice = false)
        }
        altUploadCallBtn = UiKit.button(ctx, callRow, "📤 ভয়েস আপলোড কল", UiKit.BtnStyle.TONAL, 1f) {
            sendSingleCall(uploadSelectedVoice = true)
        }

        UiKit.divider(ctx, altCard)
        mkLabel(altCard, "📦 বাল্ক ক্যাম্পেইন (কিউয়ের সব PENDING নম্বর):", 12.5f, UiKit.TEXT_PRIMARY)
        altBulkTtsBtn = UiKit.button(ctx, altCard, "📨 কিউতে বাল্ক TTS কল পাঠান", UiKit.BtnStyle.OUTLINE) {
            launchBulk(useRecordedVoices = false)
        }
        altBulkAudioBtn = UiKit.button(ctx, altCard, "📢 কিউতে বাল্ক বাছাই করা ভয়েস (A/B)", UiKit.BtnStyle.TONAL) {
            launchBulk(useRecordedVoices = true)
        }
        altBulkStopBtn = UiKit.button(ctx, altCard, "⏹ বাল্ক থামান", UiKit.BtnStyle.DANGER_SOFT) {
            if (running) {
                stopFlag = true
                altBulkStopBtn.isEnabled = false
                toast("চলতি কল শেষে বাল্ক থামবে…")
            }
        }.apply { isEnabled = false }

        altResultTv = mkLabel(altCard, "", 12f, UiKit.TEXT_SECONDARY).apply {
            visibility = View.GONE
            setPadding(UiKit.dp(ctx, 10), UiKit.dp(ctx, 8), UiKit.dp(ctx, 10), UiKit.dp(ctx, 8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = UiKit.dp(ctx, 10).toFloat()
                setColor(UiKit.SURFACE_SUBTLE)
                setStroke(UiKit.dp(ctx, 1), UiKit.BORDER)
            }
        }

        refresh()
    }

    fun refresh() {
        renderChips()
        renderCapabilities()
        refreshTemplates()
        val isInfobip = activeProvider == CloudVoiceProvider.INFOBIP
        infobipCardRef?.visibility = if (isInfobip) View.VISIBLE else View.GONE
        altCard.visibility = if (isInfobip) View.GONE else View.VISIBLE
        if (!isInfobip) bindActiveProviderFields()
        refreshVoiceSyncBanner()
    }

    fun refreshVoiceSyncBanner() {
        if (!::altVoiceSyncTv.isInitialized) return
        val p = activeProvider
        if (!p.supportsAudioUrl) {
            altVoiceSyncTv.setTextColor(UiKit.WARN_TEXT)
            altVoiceSyncTv.text = "⚠️ ${p.shortName} শুধু TTS মেসেজ সমর্থন করে (অডিও ফাইল আপলোড নিষ্ক্রিয়)।"
            return
        }
        val selected = getSelectedVoices()
        if (selected.isEmpty()) {
            altVoiceSyncTv.setTextColor(UiKit.TEXT_MUTED)
            altVoiceSyncTv.text = "কোনো সেভ করা ভয়েস বাছাই করা হয়নি — ভয়েস ট্যাবে তৈরি করুন বা TTS মেসেজ দিন।"
        } else {
            val mb = (p.maxAudioBytes / (1024L * 1024L)).coerceAtLeast(1L)
            val overLimit = selected.count { Recordings.file(ctx, it).length() > p.maxAudioBytes }
            if (overLimit > 0) {
                altVoiceSyncTv.setTextColor(UiKit.WARN_TEXT)
                altVoiceSyncTv.text = "⚠️ বাছাই করা ${selected.size}টি ভয়েসের মধ্যে ${overLimit}টি ${p.shortName} সীমা (${mb} MB)-এর বেশি।"
            } else {
                altVoiceSyncTv.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
                altVoiceSyncTv.text = "✅ ${selected.size}টি ভয়েস প্রস্তুত (একক: ${selected.first().name}, বাল্ক: A/B, সীমা ${mb} MB)।"
            }
        }
    }

    private fun refreshTemplates() {
        if (!::altTplSpinner.isInitialized) return
        val list = TemplateStore.all(ctx)
        templates = list
        val labels = listOf("— টেমপ্লেট বাছুন (${list.size}টি) —") + list.map { it.title }
        syncingTpl = true
        val adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_item, labels).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        altTplSpinner.adapter = adapter
        altTplSpinner.setSelection(0, false)
        syncingTpl = false
    }

    private fun renderChips() {
        chipStrip.removeAllViews()
        for (p in CloudVoiceProvider.entries) {
            val active = p == activeProvider
            val hasKey = SecureStore.hasProviderSecret(ctx, p.id)
            val dot = if (hasKey) "● " else ""
            val isBdLowCost = p == CloudVoiceProvider.AWAJDIGITAL || p == CloudVoiceProvider.MOCEAN
            val chip = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = UiKit.dp(ctx, 48)
                setPadding(UiKit.dp(ctx, 13), UiKit.dp(ctx, 7), UiKit.dp(ctx, 13), UiKit.dp(ctx, 7))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = UiKit.dp(ctx, 18).toFloat()
                    setColor(
                        when {
                            active -> UiKit.PRIMARY
                            isBdLowCost -> UiKit.TEAL_SOFT
                            else -> UiKit.SURFACE_SUBTLE
                        }
                    )
                    setStroke(
                        UiKit.dp(ctx, 1),
                        when {
                            active -> UiKit.PRIMARY
                            isBdLowCost -> UiKit.TEAL
                            else -> UiKit.BORDER
                        }
                    )
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = UiKit.dp(ctx, 8) }

                addView(TextView(ctx).apply {
                    text = "$dot${p.shortName}"
                    textSize = 12.5f
                    typeface = if (active || isBdLowCost) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setTextColor(if (active) UiKit.SURFACE else UiKit.TEXT_PRIMARY)
                    gravity = Gravity.CENTER
                })
                addView(TextView(ctx).apply {
                    text = p.priceBadgeBn
                    textSize = 10f
                    setTextColor(
                        when {
                            active -> UiKit.PRIMARY_SOFT
                            isBdLowCost -> UiKit.TEAL
                            else -> UiKit.TEXT_MUTED
                        }
                    )
                    gravity = Gravity.CENTER
                })

                setOnClickListener {
                    if (activeProvider == p) return@setOnClickListener
                    activeProvider = p
                    Prefs.putString(ctx, Prefs.CLOUD_PROVIDER, p.id)
                    refresh()
                }
            }
            chipStrip.addView(chip)
        }
    }

    private fun renderCapabilities() {
        capabilityRow.removeAllViews()
        val p = activeProvider
        val badges = buildList {
            add(p.priceBadgeBn to (p == CloudVoiceProvider.AWAJDIGITAL || p == CloudVoiceProvider.MOCEAN))
            add(p.authSummaryBn to false)
            if (p.supportsTts) add("TTS সমর্থিত" to true)
            if (p.supportsAudioUrl) {
                val mb = (p.maxAudioBytes / (1024L * 1024L)).coerceAtLeast(1L)
                add("অডিও URL (${mb} MB)" to true)
            } else {
                add("শুধু TTS" to false)
            }
            add((if (p.requiresFrom) "From আবশ্যক" else "From ঐচ্ছিক") to false)
            if (p == CloudVoiceProvider.INFOBIP) add("লগ সিঙ্ক ও রিট্রাই" to true)
        }
        for ((txt, highlight) in badges) {
            val pill = TextView(ctx).apply {
                text = txt
                textSize = 11f
                setTextColor(if (highlight) UiKit.PRIMARY_SOFT_TEXT else UiKit.TEXT_SECONDARY)
                setPadding(UiKit.dp(ctx, 8), UiKit.dp(ctx, 4), UiKit.dp(ctx, 8), UiKit.dp(ctx, 4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = UiKit.dp(ctx, 12).toFloat()
                    setColor(if (highlight) UiKit.PRIMARY_SOFT else UiKit.SURFACE_SUBTLE)
                    setStroke(UiKit.dp(ctx, 1), if (highlight) UiKit.PRIMARY else UiKit.BORDER)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    rightMargin = UiKit.dp(ctx, 6)
                    bottomMargin = UiKit.dp(ctx, 6)
                }
            }
            capabilityRow.addView(pill)
        }
        hubNoteText.text = p.noteBn
    }

    private fun bindActiveProviderFields() {
        val p = activeProvider
        altTitleTv.text = "${p.titleBn} — ${p.authSummaryBn}"
        updateKeyStatusLabel()
        altUrlField.hint = p.urlHintBn
        altUrlField.setText(Prefs.getString(ctx, Prefs.providerUrlKey(p.id), p.defaultUrl))
        altAccountField.hint = p.idLabelBn.ifBlank { "Account ID / Username" }
        altAccountField.setText(Prefs.getString(ctx, Prefs.providerAccountKey(p.id), ""))
        altSecretField.hint = if (SecureStore.hasProviderSecret(ctx, p.id)) {
            "নতুন ${p.secretLabelBn} (বদলাতে লিখুন)"
        } else p.secretLabelBn
        altSecretField.setText("")
        altFromField.hint = if (p.requiresFrom) "From নম্বর (আবশ্যক, E.164)" else "From নম্বর (ঐচ্ছিক)"
        altFromField.setText(Prefs.getString(ctx, Prefs.providerFromKey(p.id), ""))
        altResultTv.visibility = View.GONE
        syncingAuth = true
        altCustomAuthSpinner.setSelection(CustomAuthType.entries.indexOf(currentCustomAuth).coerceAtLeast(0), false)
        syncingAuth = false
        updateFieldVisibility()
    }

    private fun updateFieldVisibility() {
        val p = activeProvider
        val isCustom = p == CloudVoiceProvider.CUSTOM
        altCustomBox.visibility = if (isCustom) View.VISIBLE else View.GONE
        val tplUsesAccount = isCustom && altCustomTemplateField.text.toString().contains("{{accountId}}")
        val needId = p.needsAccountId || (isCustom && (currentCustomAuth == CustomAuthType.BASIC || tplUsesAccount))
        altAccountField.visibility = if (needId) View.VISIBLE else View.GONE
        altCustomHeaderField.visibility =
            if (isCustom && currentCustomAuth == CustomAuthType.X_API_KEY) View.VISIBLE else View.GONE
        altAudioUrlField.visibility = if (p.supportsAudioUrl) View.VISIBLE else View.GONE
        altUploadCallBtn.visibility = if (p.supportsAudioUrl) View.VISIBLE else View.GONE
        altBulkAudioBtn.visibility = if (p.supportsAudioUrl) View.VISIBLE else View.GONE
    }

    private fun updateKeyStatusLabel() {
        val p = activeProvider
        val saved = SecureStore.providerSecret(ctx, p.id)
        if (saved.isNotEmpty()) {
            val tail = if (saved.length >= 4) saved.takeLast(4) else ""
            val mask = if (tail.isNotEmpty()) " (••••$tail)" else ""
            altKeyStatusTv.setTextColor(UiKit.PRIMARY_SOFT_TEXT)
            altKeyStatusTv.text = "✅ ${p.secretLabelBn} এনক্রিপ্টেড সেভ আছে$mask"
        } else {
            altKeyStatusTv.setTextColor(UiKit.TEXT_MUTED)
            altKeyStatusTv.text = "${p.secretLabelBn} এখনো সেভ করা হয়নি"
        }
    }

    private fun pasteAndSaveSecret() {
        val p = activeProvider
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty()
        if (pasted.isEmpty()) { toast("ক্লিপবোর্ডে কোনো Key/Token পাওয়া যায়নি"); return }
        if (pasted.length < 6 || pasted.any { it.isWhitespace() }) {
            toast("স্পেস ছাড়া শুধু বৈধ API Key/Token কপি করুন")
            return
        }
        SecureStore.saveProviderSecret(ctx, p.id, pasted)
        altSecretField.setText("")
        updateKeyStatusLabel()
        renderChips()
        toast("${p.shortName} Key এনক্রিপ্টেড সেভ হয়েছে")
    }

    private fun setControlsEnabled(enabled: Boolean, bulkActive: Boolean = false) {
        altTestBtn.isEnabled = enabled
        altUploadCallBtn.isEnabled = enabled
        altBulkTtsBtn.isEnabled = enabled
        altBulkAudioBtn.isEnabled = enabled
        altBulkStopBtn.isEnabled = bulkActive
    }

    private fun showResult(msg: String, isError: Boolean = false, isPending: Boolean = false) {
        altResultTv.visibility = View.VISIBLE
        altResultTv.setTextColor(
            when {
                isError -> UiKit.WARN_TEXT
                isPending -> UiKit.TEXT_SECONDARY
                else -> UiKit.PRIMARY_SOFT_TEXT
            }
        )
        altResultTv.text = msg
    }

    private fun buildRequestFromForm(toRaw: String, audioUrlOverride: String, textOverride: String? = null): Triple<ProviderRequest, String, String> {
        val p = activeProvider
        val url = altUrlField.text.toString().trim().ifBlank { p.defaultUrl }
        val accountId = altAccountField.text.toString().trim()
        val typedSecret = altSecretField.text.toString().trim()
        val secret = if (typedSecret.isNotEmpty()) typedSecret else SecureStore.providerSecret(ctx, p.id)
        val from = altFromField.text.toString().trim()
        val lang = InfobipClient.LANGUAGES.getOrNull(altLangSpinner.selectedItemPosition)?.first ?: "bn"
        val req = ProviderRequest(
            provider = p,
            url = url,
            accountId = accountId,
            secret = secret,
            from = from,
            to = toRaw,
            text = textOverride ?: altMsgField.text.toString().trim(),
            language = lang,
            audioFileUrl = audioUrlOverride,
            customAuth = currentCustomAuth,
            customHeaderName = altCustomHeaderField.text.toString().trim().ifEmpty { "X-API-Key" },
            customJsonTemplate = altCustomTemplateField.text.toString().trim()
        )
        return Triple(req, typedSecret, url)
    }

    private fun persistValidated(req: ProviderRequest, typedSecret: String) {
        val p = req.provider
        if (typedSecret.isNotEmpty()) {
            SecureStore.saveProviderSecret(ctx, p.id, typedSecret)
            altSecretField.setText("")
            updateKeyStatusLabel()
            renderChips()
        }
        Prefs.putString(ctx, Prefs.providerUrlKey(p.id), req.url)
        Prefs.putString(ctx, Prefs.providerAccountKey(p.id), req.accountId)
        Prefs.putString(ctx, Prefs.providerFromKey(p.id), req.from)
        Prefs.putString(ctx, Prefs.INFOBIP_TO, req.to)
        Prefs.putString(ctx, Prefs.INFOBIP_LANG, req.language)
        if (req.text.isNotBlank()) Prefs.putString(ctx, Prefs.INFOBIP_MESSAGE, req.text)
        if (p == CloudVoiceProvider.CUSTOM) {
            Prefs.putString(ctx, Prefs.CUSTOM_AUTH_TYPE, req.customAuth.id)
            Prefs.putString(ctx, Prefs.CUSTOM_HEADER_NAME, req.customHeaderName)
            Prefs.putString(ctx, Prefs.CUSTOM_JSON_TEMPLATE, req.customJsonTemplate)
        }
    }

    private fun sendSingleCall(uploadSelectedVoice: Boolean) {
        if (running) { toast("একটি কাজ ইতিমধ্যে চলছে"); return }
        val p = activeProvider
        val selectedFile: File? = if (uploadSelectedVoice) {
            val rec = getSelectedVoices().firstOrNull()
            if (rec == null) { toast("আগে ভয়েস ট্যাব থেকে একটি ভয়েস বাছাই করুন"); return }
            val f = Recordings.file(ctx, rec)
            try { VoiceProviders.validateAudioForProvider(p, f) } catch (e: Exception) {
                showResult("❌ ${e.message}", isError = true); toast(e.message ?: "অডিও ঠিক নয়"); return
            }
            f
        } else null

        val audioUrl = if (uploadSelectedVoice) "" else altAudioUrlField.text.toString().trim()
        val (req, typedSecret, _) = buildRequestFromForm(
            toRaw = altToField.text.toString().trim(),
            audioUrlOverride = audioUrl,
            textOverride = if (uploadSelectedVoice) "" else altMsgField.text.toString().trim()
        )
        // Quick pre-validation before saving/uploading
        if (InfobipClient.normalizeBdMobile(req.to) == null) {
            showResult("❌ সঠিক বাংলাদেশি মোবাইল নম্বর দিন (যেমন 017XXXXXXXX)", isError = true); return
        }
        if (p != CloudVoiceProvider.CUSTOM && req.secret.isBlank()) {
            showResult("❌ আগে ${p.secretLabelBn} বসান", isError = true); return
        }
        if (p.requiresFrom && req.from.isBlank()) {
            showResult("❌ ${p.shortName}-এ From নম্বর আবশ্যক", isError = true); return
        }
        if (p.needsAccountId && req.accountId.isBlank()) {
            showResult("❌ আগে ${p.idLabelBn} বসান", isError = true); return
        }
        if (!uploadSelectedVoice && audioUrl.isEmpty() && req.text.isEmpty()) {
            showResult("❌ মেসেজ লিখুন অথবা Audio URL দিন", isError = true); return
        }

        running = true
        setControlsEnabled(enabled = false, bulkActive = false)
        showResult(if (uploadSelectedVoice) "⏳ ভয়েস আপলোড ও ${p.shortName} কল চলছে…" else "⏳ ${p.shortName}-এ কল পাঠানো হচ্ছে…", isPending = true)

        Thread {
            try {
                var finalReq = req
                if (selectedFile != null) {
                    val uploaded = InfobipClient.defaultTempAudioUploader.uploadAndGetPublicUrl(
                        selectedFile,
                        InfobipClient.generateUnguessableFileName(selectedFile.name),
                        InfobipClient.audioMimeType(selectedFile.name)
                    ).trim()
                    if (!InfobipClient.isValidPublicAudioUrl(uploaded) || !InfobipClient.defaultTempAudioUploader.verifyHeadOk(uploaded)) {
                        throw IllegalStateException("আপলোড হওয়া অডিও লিংক যাচাই ব্যর্থ (HEAD চেক)")
                    }
                    finalReq = req.copy(audioFileUrl = uploaded)
                }
                val res = VoiceProviders.sendCall(finalReq)
                AppLog.add(ctx, "${p.shortName} কল সফল: ${res.statusName}")
                handler.post {
                    persistValidated(finalReq, typedSecret)
                    if (res.audioFileUrl.isNotBlank()) {
                        altAudioUrlField.setText(res.audioFileUrl)
                        Prefs.putString(ctx, Prefs.INFOBIP_AUDIO_URL, res.audioFileUrl)
                    }
                    running = false
                    setControlsEnabled(enabled = true)
                    showResult(
                        "✅ ${p.shortName} কল পাঠানো হয়েছে (${res.statusName})" +
                            (if (res.callId.isNotBlank()) "\nID: ${res.callId}" else "") +
                            (if (res.audioFileUrl.isNotBlank()) "\nAudio URL: ${res.audioFileUrl}" else "")
                    )
                    toast("${p.shortName} কল পাঠানো হয়েছে")
                }
            } catch (e: Exception) {
                val safe = VoiceProviders.sanitizeSecrets(e.message ?: "কল ব্যর্থ", req.secret, req.accountId)
                AppLog.add(ctx, "${p.shortName} কল ব্যর্থ: $safe")
                handler.post {
                    running = false
                    setControlsEnabled(enabled = true)
                    showResult("❌ $safe", isError = true)
                    toast(safe)
                }
            }
        }.start()
    }

    private fun launchBulk(useRecordedVoices: Boolean) {
        if (running) { toast("আরেকটি বাল্ক চলছে"); return }
        val p = activeProvider
        val entries = QueueStore.load(ctx)
        val pending = entries.filter { it.status == EntryStatus.PENDING }
        if (pending.isEmpty()) {
            toast("কিউতে কোনো PENDING নম্বর নেই — Infobip কার্ড বা CSV থেকে আনুন")
            return
        }
        val selectedRecs = if (useRecordedVoices) getSelectedVoices() else emptyList()
        if (useRecordedVoices && selectedRecs.isEmpty()) {
            toast("আগে অন্তত একটি ভয়েস বাছাই করুন"); return
        }
        val files = selectedRecs.map { Recordings.file(ctx, it) }
        try {
            for (f in files) VoiceProviders.validateAudioForProvider(p, f)
        } catch (e: Exception) {
            showResult("❌ ${e.message}", isError = true); return
        }

        val (baseReq, typedSecret, _) = buildRequestFromForm(
            toRaw = "8801712345678",
            audioUrlOverride = if (useRecordedVoices) "" else altAudioUrlField.text.toString().trim(),
            textOverride = if (useRecordedVoices) "" else altMsgField.text.toString().trim()
        )
        if (p != CloudVoiceProvider.CUSTOM && baseReq.secret.isBlank()) {
            showResult("❌ আগে ${p.secretLabelBn} বসান", isError = true); return
        }
        if (p.requiresFrom && baseReq.from.isBlank()) {
            showResult("❌ ${p.shortName}-এ From নম্বর আবশ্যক", isError = true); return
        }
        val dncSet = DncStore.load(ctx)
        val vipSet = if (Prefs.getBool(ctx, Prefs.INFOBIP_VIP_BYPASS, true)) VipStore.load(ctx) else emptySet()
        val rawRecipients = pending.map { InfobipClient.BulkRecipient(it.name, it.phone, it.note) }
        val recipients = if (vipSet.isNotEmpty()) InfobipClient.prioritizeVipRecipients(rawRecipients, vipSet).first else rawRecipients

        val modeLabel = if (useRecordedVoices) "মাল্টি-ভয়েস (${files.size}টি A/B)" else "TTS ({name})"
        confirm("${p.shortName} বাল্ক কল নিশ্চিত করুন:\n• নম্বর: ${pending.size}টি\n• মাধ্যম: $modeLabel") {
            running = true
            stopFlag = false
            setControlsEnabled(enabled = false, bulkActive = true)
            showResult("⏳ ${p.shortName} বাল্ক শুরু হচ্ছে…", isPending = true)
            Thread {
                try {
                    val bulk = VoiceProviders.sendBulk(
                        templateReq = baseReq,
                        recipients = recipients,
                        audioFiles = files,
                        dncNumbers = dncSet,
                        shouldStop = { stopFlag },
                        onProgress = { msg -> handler.post { showResult("⏳ $msg", isPending = true) } }
                    )
                    val nowMs = System.currentTimeMillis()
                    val byPhone = bulk.items.toMap()
                    val qList = QueueStore.load(ctx)
                    for (entry in qList) {
                        if (entry.status != EntryStatus.PENDING) continue
                        val norm = InfobipClient.normalizeBdMobile(entry.phone) ?: continue
                        val item = byPhone[norm] ?: continue
                        entry.attempts += 1
                        entry.lastCallAtMs = nowMs
                        entry.updatedAtMs = nowMs
                        if (item.ok) {
                            entry.status = EntryStatus.UNKNOWN
                            val idPart = if (item.callId.isNotBlank()) " · ID: ${item.callId}" else ""
                            entry.note = "${p.shortName} গ্রহণ: ${item.statusName}$idPart"
                        } else {
                            entry.status = EntryStatus.FAILED
                            entry.note = "${p.shortName} ব্যর্থ: ${item.description.take(120)}"
                        }
                    }
                    QueueStore.save(ctx)
                    handler.post {
                        persistValidated(baseReq, typedSecret)
                        running = false
                        setControlsEnabled(enabled = true)
                        onQueueUpdated()
                        val head = if (bulk.cancelled) "⏹ থামানো হয়েছে" else "✅ বাল্ক সম্পন্ন"
                        showResult(
                            "$head (${p.shortName})\n• সফল: ${bulk.sentCount}টি · ব্যর্থ: ${bulk.failedCount}টি\n• বাদ (DNC): ${bulk.skippedDnc}টি · ভুল: ${bulk.skippedInvalid}টি"
                        )
                    }
                } catch (e: Exception) {
                    val safe = VoiceProviders.sanitizeSecrets(e.message ?: "বাল্ক ব্যর্থ", baseReq.secret, baseReq.accountId)
                    handler.post {
                        running = false
                        setControlsEnabled(enabled = true)
                        showResult("❌ $safe", isError = true)
                    }
                }
            }.start()
        }
    }
}
