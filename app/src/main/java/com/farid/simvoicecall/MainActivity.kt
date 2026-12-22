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

/**
 * SIM Voice Call — নিজের SIM মিনিটে কল করে লাউডস্পিকারে ভয়েস শোনানো।
 * ম্যানুয়াল টেস্ট, bulk কিউ (৫০০–১০০০ নম্বর), রেকর্ড/AI ভয়েস, সার্ভার অটো।
 */
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var statusText: TextView
    private lateinit var progressText: TextView
    private lateinit var queueText: TextView
    private lateinit var logText: TextView
    private lateinit var recordingsBox: LinearLayout
    private lateinit var manualPhone: EditText
    private lateinit var dialpadField: EditText
    private lateinit var updateText: TextView
    private var pendingUpdate: UpdateInfo? = null
    private var queueFilter: EntryStatus? = null
    private var updateCheckedThisOpen = false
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
    private lateinit var geminiTopicField: EditText
    private lateinit var geminiTextModelSpinner: Spinner
    private lateinit var geminiTtsModelSpinner: Spinner
    private var geminiTextModels: List<String> = GeminiClient.FALLBACK_TEXT_MODELS
    private var geminiTtsModels: List<String> = GeminiClient.FALLBACK_TTS_MODELS
    private var simHandles: List<Pair<android.telecom.PhoneAccountHandle, String>> = emptyList()

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingStartedAt = 0L

    private val logListener: () -> Unit = { handler.post { refreshLog(); refreshProgress() } }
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
        private const val REQ_IMPORT_FILE = 201
        private const val REQ_IMPORT_AUDIO = 202
        private const val REQ_EXPORT_CSV = 203
    }

    // ------------------------------------------------ UI সাহায্য

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun section(parent: LinearLayout, title: String) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 19f
            setTextColor(Color.parseColor("#14532D"))
            setPadding(0, dp(22), 0, dp(6))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
    }

    private fun label(parent: LinearLayout, text: String, size: Float = 15f): TextView {
        val tv = TextView(this).apply {
            this.text = text
            textSize = size
            setPadding(0, dp(6), 0, dp(6))
        }
        parent.addView(tv)
        return tv
    }

    private fun field(parent: LinearLayout, hint: String, initial: String = "",
                      multiline: Boolean = false, password: Boolean = false): EditText {
        val et = EditText(this).apply {
            this.hint = hint
            setText(initial)
            textSize = 16f
            if (multiline) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 3
                gravity = android.view.Gravity.TOP
            }
            if (password) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
        }
        parent.addView(et)
        return et
    }

    private fun btn(parent: LinearLayout, text: String, onClick: () -> Unit): Button {
        val b = Button(this).apply {
            this.text = text
            textSize = 16f
            setOnClickListener { onClick() }
        }
        parent.addView(b)
        return b
    }

    private fun check(parent: LinearLayout, text: String, key: String, def: Boolean,
                      onChange: (Boolean) -> Unit = {}): CheckBox {
        val cb = CheckBox(this).apply {
            this.text = text
            textSize = 15f
            isChecked = Prefs.getBool(this@MainActivity, key, def)
            setOnCheckedChangeListener { _, v ->
                Prefs.putBool(this@MainActivity, key, v)
                onChange(v)
            }
        }
        parent.addView(cb)
        return cb
    }

    private fun spinner(parent: LinearLayout, items: List<String>, selected: Int,
                        onSelect: (Int) -> Unit): Spinner {
        val sp = Spinner(this)
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        sp.setSelection(selected.coerceIn(0, items.size - 1))
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                onSelect(pos)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        parent.addView(sp)
        return sp
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    // ------------------------------------------------ জীবনচক্র

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VoicePlayer.initTts(this) { refreshStatus() }
        handleDialIntent(intent)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
            fitsSystemWindows = true
        }
        val scroll = ScrollView(this).apply { fitsSystemWindows = true; addView(root) }

        label(root, "SIM Voice Call", 26f).typeface = android.graphics.Typeface.DEFAULT_BOLD
        label(root, "নিজের SIM থেকে কল করে লাউডস্পিকারে ভয়েস মেসেজ শোনানো হয়। " +
            "কলের ভিতরে সরাসরি অডিও ঢোকানো Android-এ সম্ভব নয় — স্পিকার থেকে মাইকে শব্দ যায়, " +
            "তাই ফোনটা খোলা জায়গায়, স্পিকার উপরের দিকে রাখুন।")
        statusText = label(root, "")

        // ---------- সতর্কতা
        section(root, "⚠ আগে পড়ুন")
        label(root, "• প্রতিটি কলে আপনার SIM-এর মিনিট/টাকা কাটবে। ৫০০ নম্বরে গড়ে ৪৫ সেকেন্ড করে " +
            "কল গেলে প্রায় ৬ ঘণ্টা+ সময় ও সেই পরিমাণ মিনিট লাগবে।\n" +
            "• একসাথে অনেক কল করলে অপারেটর SIM ব্লক/সীমিত করতে পারে।\n" +
            "• শুধু নিজের গ্রাহক/অনুমতি দেওয়া নম্বরে কল করুন। সকাল ৯টা–রাত ৯টার মধ্যে কল করা ভালো।\n" +
            "• এই অ্যাপ ডিফল্ট ডায়ালার করলে Samsung Phone-এর কিছু সুবিধা (কল রেকর্ডিং, স্প্যাম সুরক্ষা, " +
            "Bixby টেক্সট কল ইত্যাদি) পাওয়া যাবে না। পরে সেটিংস থেকে আবার Samsung Phone ডিফল্ট করা যাবে।\n" +
            "• Samsung ব্যাটারি সেটিংসে এই অ্যাপকে 'Sleeping apps' থেকে বাদ দিন, নইলে লম্বা কিউ থেমে যেতে পারে।\n" +
            "• লম্বা কিউ চলার সময় ফোন চার্জারে রাখুন।")

        // ---------- সেটআপ
        section(root, "সেটআপ")
        label(root, "ডিফল্ট ডায়ালার করলে উত্তর ধরার মুহূর্ত (STATE_ACTIVE) ঠিকমতো বোঝা যায়। " +
            "না করলে টাইমার মোডে ~১২ সেকেন্ড পর মেসেজ বাজবে — উত্তর ধরেছে কিনা নিশ্চিত বোঝা যাবে না, " +
            "রিং বাজা অবস্থায়ও মেসেজ শুরু হয়ে যেতে পারে।")
        btn(root, "ডিফল্ট ডায়ালার করুন (সুপারিশ)") { requestDialerRole() }
        label(root, "অনুমতি: কল করা, কলের অবস্থা জানা, নোটিফিকেশন, কল কাটা। " +
            "মাইক অনুমতি শুধু নিজের ভয়েস রেকর্ড করার সময় চাওয়া হবে; কলের কথা রেকর্ড হয় না।")
        btn(root, "প্রয়োজনীয় অনুমতি দিন") { requestCorePermissions() }
        btn(root, "ব্যাটারি স্লিপ থেকে বাদ দিন (Samsung)") { requestBatteryExemption() }
        btn(root, "ফলো-আপ exact alarm অনুমতি") { requestExactAlarm() }
        btn(root, "ইনকামিং কলে পুরো স্ক্রিন অনুমতি") { requestFullScreenIntent() }
        label(root, "কোন SIM দিয়ে কল যাবে (ডুয়াল SIM):")
        simSpinner = spinner(root, listOf("অটো (সিস্টেম বাছবে)"), 0) { pos ->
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

        // ---------- ডায়ালপ্যাড (জরুরি/যেকোনো নম্বর)
        section(root, "ডায়ালপ্যাড — যেকোনো নম্বরে কল")
        label(root, "999/112 জরুরি, শর্টকোড, ল্যান্ডলাইন — সব নম্বরে এখান থেকে কল যাবে। " +
            "Bulk কিউতে শুধু বাংলাদেশি মোবাইল নম্বরই যাবে, জরুরি নম্বর কখনো bulk-এ নয়।")
        dialpadField = field(root, "নম্বর লিখুন (যেমন 999)")
        dialpadField.inputType = InputType.TYPE_CLASS_PHONE
        val padRows = listOf(listOf("1","2","3"), listOf("4","5","6"),
            listOf("7","8","9"), listOf("*","0","#"))
        for (rowKeys in padRows) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            root.addView(row)
            for (key in rowKeys) {
                btn(row, key) { dialpadField.append(key) }
            }
        }
        btn(root, "📞 ডায়ালপ্যাড থেকে কল করুন") {
            val dialNumber = dialpadField.text.toString()
            if (CallEngine.isEmergency(dialNumber)) {
                // জরুরি: permission/কিউ gate ছাড়াই, কিউ থামিয়ে কল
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
        btn(root, "মুছুন (এক অক্ষর)") {
            val t = dialpadField.text.toString()
            if (t.isNotEmpty()) dialpadField.setText(t.dropLast(1))
        }

        // ---------- অটো আপডেট
        section(root, "অটো আপডেট")
        updateText = label(root, "বর্তমান সংস্করণ: v" + Updater.currentVersionName(this) +
            " · নতুন সংস্করণ এলে অ্যাপ খুললেই জানানো হবে। " +
            "ডাউনলোডের পর Android নিজে Install চাপতে বলবে (নীরবে install হয় না)। " +
            "স্থায়ী signing key থাকায় আপডেট আগেরটার উপরেই বসবে, ডেটা মুছবে না।")
        btn(root, "আপডেট আছে কিনা দেখুন") { checkUpdate(manual = true) }

        // ---------- ম্যানুয়াল টেস্ট
        section(root, "১) ম্যানুয়াল টেস্ট কল")
        manualPhone = field(root, "মোবাইল নম্বর (01XXXXXXXXX)")
        manualPhone.inputType = InputType.TYPE_CLASS_PHONE
        manualMessage = field(root, "মেসেজ", Scripts.DEFAULT_MANUAL, multiline = true)
        btn(root, "ভয়েস টেস্ট শুনুন (কল ছাড়া)") { previewVoice(manualMessage.text.toString()) }
        btn(root, "📞 টেস্ট কল করুন") { manualCall() }
        btn(root, "কল কাটুন") { CallEngine.hangupByUser(this) }
        btn(root, "💬 এক-ট্যাপ বাংলা SMS পাঠান") {
            openSmsApp(manualPhone.text.toString().trim(), "")
        }

        // ---------- ভয়েস বাছাই
        section(root, "২) ভয়েস বাছাই (সব কলের জন্য)")
        val sourceGroup = RadioGroup(this)
        val rbTts = RadioButton(this).apply { text = "লাইভ বাংলা TTS (লেখা থেকে)"; id = 1 }
        val rbRec = RadioButton(this).apply { text = "রেকর্ড করা / ইমপোর্ট করা ভয়েস"; id = 2 }
        val rbAi = RadioButton(this).apply { text = "সেভ করা AI ভয়েস (TTS স্টুডিও)"; id = 3 }
        val rbHybrid = RadioButton(this).apply { text = "হাইব্রিড (লাইভ নাম TTS + রেকর্ড করা অডিও)"; id = 4 }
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
        root.addView(sourceGroup)
        label(root, "হাইব্রিড শুরুর লাইভ TTS সম্ভাষণ ({greeting} ও {name} সমর্থিত):")
        hybridGreetingField = field(root, "{greeting} {name}।",
            Prefs.getString(this, Prefs.HYBRID_GREETING, "{greeting} {name}।"))
        btn(root, "হাইব্রিড সম্ভাষণ সেভ করুন") {
            Prefs.putString(this, Prefs.HYBRID_GREETING, hybridGreetingField.text.toString().trim())
            toast("হাইব্রিড সম্ভাষণ সেভ হয়েছে")
        }
        label(root, "মেসেজ কয়বার বাজবে:")
        spinner(root, listOf("১ বার", "২ বার"),
            Prefs.getInt(this, Prefs.REPEAT, 2) - 1) { pos ->
            Prefs.putInt(this, Prefs.REPEAT, pos + 1)
        }
        check(root, "ভলিউম বুস্ট (রেকর্ডিং/AI ভয়েস জোরে বাজবে)", Prefs.BOOST, false)

        // ---------- রেকর্ডিং
        section(root, "৩) নিজের ভয়েস রেকর্ড / ইমপোর্ট")
        label(root, "রেকর্ড করতে মাইক অনুমতি লাগবে — শুধু আপনার নিজের গলা রেকর্ড হবে।")
        recordNameField = field(root, "রেকর্ডিংয়ের নাম (যেমন: অর্ডার কনফার্ম)")
        recordBtn = btn(root, "🎙 রেকর্ড শুরু") { toggleRecording() }
        btn(root, "অডিও ফাইল ইমপোর্ট করুন (mp3/wav/m4a)") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_IMPORT_AUDIO)
        }
        recordingsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(recordingsBox)

        // ---------- TTS স্টুডিও
        section(root, "৪) AI ভয়েস স্টুডিও (TTS)")
        label(root, "ভয়েসগুলো ফোনের TTS ইঞ্জিনের উপর নির্ভর করে। বাংলা ভয়েস না থাকলে " +
            "সেটিংস → সাধারণ ব্যবস্থাপনা → টেক্সট-টু-স্পিচ থেকে বাংলা ডেটা নামান।")
        studioText = field(root, "বাংলা/English লেখা", Scripts.DEFAULT_MANUAL, multiline = true)
        label(root, "ভয়েস:")
        voiceSpinner = spinner(root, listOf("ডিফল্ট বাংলা ভয়েস"), 0) { pos ->
            val voices = VoicePlayer.listVoices()
            if (pos == 0) Prefs.putString(this, Prefs.TTS_VOICE, "")
            else voices.getOrNull(pos - 1)?.let {
                Prefs.putString(this, Prefs.TTS_VOICE, it.name)
            }
        }
        btn(root, "ভয়েসের তালিকা রিফ্রেশ") { refreshVoiceList() }
        speedLabel = label(root, "")
        root.addView(SeekBar(this).apply {
            max = 100 // 50..150
            progress = Prefs.getInt(this@MainActivity, Prefs.TTS_SPEED, 95) - 50
            setOnSeekBarChangeListener(seekListener { v ->
                Prefs.putInt(this@MainActivity, Prefs.TTS_SPEED, v + 50)
                refreshSpeedPitchLabels()
            })
        })
        pitchLabel = label(root, "")
        root.addView(SeekBar(this).apply {
            max = 100 // 50..150
            progress = Prefs.getInt(this@MainActivity, Prefs.TTS_PITCH, 100) - 50
            setOnSeekBarChangeListener(seekListener { v ->
                Prefs.putInt(this@MainActivity, Prefs.TTS_PITCH, v + 50)
                refreshSpeedPitchLabels()
            })
        })
        check(root, "স্বয়ংক্রিয় উচ্চারণ ঠিক করা (COD, Tk/৳, kg, bKash ইত্যাদি বাংলায়)",
            Prefs.TTS_NATURAL_NORMALIZE, true)
        check(root, "বাক্যের মাঝে স্বাভাবিক বিরতি (দাঁড়ি/প্রশ্ন/বিস্ময়ে)",
            Prefs.TTS_SENTENCE_PAUSE, true)
        label(root, "বাক্যের মাঝের বিরতির সময়:")
        val pauseOptions = listOf(250, 350, 500)
        spinner(root, pauseOptions.map { "${it} ms" },
            pauseOptions.indexOf(Prefs.getInt(this, Prefs.TTS_PAUSE_MS, 350)).coerceAtLeast(1)) { pos ->
            Prefs.putInt(this, Prefs.TTS_PAUSE_MS, pauseOptions[pos])
        }
        btn(root, "▶ শুনুন (প্রিভিউ)") { previewVoice(studioText.text.toString()) }
        btn(root, "স্বাভাবিকীকৃত লেখা দেখুন") {
            val raw = Scripts.render(studioText.text.toString(), name = "রহিম")
            val norm = BanglaTtsNormalizer.normalize(raw)
            AlertDialog.Builder(this)
                .setTitle("TTS যা পড়বে")
                .setMessage(norm)
                .setPositiveButton("ঠিক আছে", null)
                .show()
        }
        btn(root, "AI ভয়েস বানিয়ে সেভ করুন") { generateAiVoice() }
        btn(root, "বাংলা TTS ডেটা নামানোর সেটিংস") {
            try {
                startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
            } catch (e: Exception) {
                try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                catch (e2: Exception) { toast("TTS সেটিংস খোলা যায়নি") }
            }
        }

        // ---------- bulk কিউ
        section(root, "৫) Bulk কল কিউ (৫০০–১০০০ নম্বর)")
        pasteField = field(root, "নম্বরের তালিকা পেস্ট করুন — প্রতি লাইনে একটি, " +
            "অথবা CSV: নাম,নম্বর", multiline = true)
        pasteField.minLines = 5
        btn(root, "পেস্ট করা তালিকা কিউতে যোগ করুন") { importText(pasteField.text.toString()) }
        btn(root, "CSV/TXT ফাইল থেকে যোগ করুন") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES,
                    arrayOf("text/csv", "text/plain", "text/comma-separated-values"))
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_IMPORT_FILE)
        }
        importInfo = label(root, "")
        label(root, "মেসেজ টেমপ্লেট — {greeting} ও {name} লিখলে সময়/নাম বসবে:")
        templateSpinner = spinner(root, listOf("টেমপ্লেট বাছুন"), 0) { pos ->
            val all = TemplateStore.all(this)
            all.getOrNull(pos - 1)?.let { tpl ->
                templateField.setText(tpl.body)
                manualMessage.setText(Scripts.render(tpl.body, name = ""))
                studioText.setText(tpl.body)
                Prefs.putString(this, Prefs.TEMPLATE, tpl.body)
                toast("টেমপ্লেট বসানো হয়েছে: ${tpl.title}")
            }
        }
        templateField = field(root, "টেমপ্লেট",
            Prefs.getString(this, Prefs.TEMPLATE, Scripts.DEFAULT_TEMPLATE), multiline = true)
        btn(root, "টেমপ্লেট সেভ করুন") {
            Prefs.putString(this, Prefs.TEMPLATE, templateField.text.toString())
            toast("টেমপ্লেট সেভ হয়েছে")
        }
        btn(root, "নতুন কাস্টম টেমপ্লেট হিসেবে সংরক্ষণ") { saveCustomTemplateDialog() }
        btn(root, "কাস্টম টেমপ্লেট মুছুন") { deleteCustomTemplateDialog() }
        label(root, "দুই কলের মাঝে বিরতি (সেকেন্ড):")
        val delayOptions = listOf(5, 10, 15, 30, 60)
        spinner(root, delayOptions.map { "$it সেকেন্ড" },
            delayOptions.indexOf(Prefs.getInt(this, Prefs.DELAY_SEC, 10)).coerceAtLeast(0)) { pos ->
            Prefs.putInt(this, Prefs.DELAY_SEC, delayOptions[pos])
            refreshProgress()
        }
        check(root, "র‍্যান্ডম বিরতি (SIM ব্লক ঝুঁকি কমাতে)", Prefs.RANDOM_DELAY_ENABLED, false)
        val randRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val minDelayField = field(randRow, "সর্বনিম্ন (সেকেন্ড)",
            Prefs.getInt(this, Prefs.RANDOM_DELAY_MIN, 15).toString())
        minDelayField.inputType = InputType.TYPE_CLASS_NUMBER
        minDelayField.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        val maxDelayField = field(randRow, "সর্বোচ্চ (সেকেন্ড)",
            Prefs.getInt(this, Prefs.RANDOM_DELAY_MAX, 40).toString())
        maxDelayField.inputType = InputType.TYPE_CLASS_NUMBER
        maxDelayField.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        root.addView(randRow)
        val limitField = field(root, "দৈনিক সর্বোচ্চ কল সীমা (0 = সীমাহীন)",
            Prefs.getInt(this, Prefs.DAILY_CALL_LIMIT, 0).toString())
        limitField.inputType = InputType.TYPE_CLASS_NUMBER
        btn(root, "র‍্যান্ডম বিরতি ও কল সীমা সেভ করুন") {
            val lo = (minDelayField.text.toString().toIntOrNull() ?: 15).coerceIn(3, 300)
            val hi = maxOf(lo, (maxDelayField.text.toString().toIntOrNull() ?: 40).coerceIn(3, 300))
            val lim = (limitField.text.toString().toIntOrNull() ?: 0).coerceIn(0, 5000)
            Prefs.putInt(this, Prefs.RANDOM_DELAY_MIN, lo)
            Prefs.putInt(this, Prefs.RANDOM_DELAY_MAX, hi)
            Prefs.putInt(this, Prefs.DAILY_CALL_LIMIT, lim)
            toast("সেভ হয়েছে: বিরতি ${lo}–${hi}s · সীমা ${if (lim == 0) "সীমাহীন" else lim}")
            refreshProgress()
        }
        dailyStatsText = label(root, "", 14f)
        check(root, "উত্তর না পেলে ফলো-আপ কল (১–২ ঘণ্টা পর আবার)", Prefs.FOLLOWUP_ENABLED, true) {
            FollowUpScheduler.scheduleNext(this)
        }
        label(root, "ফলো-আপ কতক্ষণ পর:")
        val followDelayField = field(root, "কাস্টম মিনিট (শুধু কাস্টম বাছলে)",
            Prefs.getInt(this, Prefs.FOLLOWUP_DELAY_MIN, 60).toString())
        followDelayField.inputType = InputType.TYPE_CLASS_NUMBER
        spinner(root, listOf("১ ঘণ্টা পর", "২ ঘণ্টা পর", "কাস্টম মিনিট"),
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
        label(root, "ফলো-আপ সর্বোচ্চ রাউন্ড:")
        spinner(root, listOf("০ (বন্ধ)", "১ রাউন্ড", "২ রাউন্ড", "৩ রাউন্ড"),
            Prefs.getInt(this, Prefs.FOLLOWUP_ROUNDS, 1)) { pos ->
            Prefs.putInt(this, Prefs.FOLLOWUP_ROUNDS, pos)
        }
        check(root, "ফলো-আপ বিরতি (pause)", Prefs.FOLLOWUP_PAUSED, false) {
            FollowUpScheduler.scheduleNext(this)
        }
        btn(root, "সব ফলো-আপ বাতিল করুন") {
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
        check(root, "কলিং-আওয়ার গার্ড (শুধু সকাল ৯টা–রাত ৯টা)", Prefs.CALLING_HOURS_GUARD, false)
        check(root, "Wake lock (লম্বা কিউতে ফোন জাগিয়ে রাখা)", Prefs.WAKE_LOCK, false)
        label(root, "তালিকা ফিল্টার (mark অনুযায়ী):")
        spinner(root, listOf("সব", "উত্তর পেয়েছে", "উত্তর নেই", "ব্যস্ত",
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
        progressText = label(root, "")
        btn(root, "▶ কিউ শুরু / ফলো-আপ শুরু") {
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
        btn(root, "⏸ বিরতি") { AutoCallService.sendAction(this, AutoCallService.ACTION_PAUSE) }
        btn(root, "▶ আবার শুরু (resume)") {
            AutoCallService.sendAction(this, AutoCallService.ACTION_RESUME)
        }
        btn(root, "⏹ বন্ধ (STOP)") { AutoCallService.sendAction(this, AutoCallService.ACTION_STOP) }
        btn(root, "রেজাল্ট CSV সেভ করুন") {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_TITLE, "sim-voice-call-results.csv")
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(intent, REQ_EXPORT_CSV)
        }
        btn(root, "রেজাল্ট CSV শেয়ার করুন") { shareCsv() }
        btn(root, "💬 উত্তর না পাওয়া নম্বরে SMS পাঠান") { pickUnansweredForSms() }
        btn(root, "উত্তর পাওয়া নম্বর আবার কিউতে (ম্যানুয়াল)") {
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
        btn(root, "সব আবার pending করুন (রিসেট)") {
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
        btn(root, "কিউ মুছে ফেলুন") {
            if (queueEditBlocked()) return@btn
            confirm("পুরো কিউ মুছে যাবে। নিশ্চিত?") {
                QueueStore.clear(this)
                FollowUpScheduler.scheduleNext(this)
                refreshProgress()
            }
        }
        queueText = label(root, "", 13f)

        // ---------- সার্ভার অটো
        section(root, "৬) সার্ভার অর্ডার অটো মোড")
        label(root, "বিদ্যমান সার্ভার থেকে pending/no_response অর্ডার এনে SIM কল করা হয়। " +
            "অটো-কনফার্ম করা হয় না — কল শেষে শুধু লোকাল লগ থাকে, কনফার্ম আপনি নিজে বাটনে চাপবেন।")
        serverUrlField = field(root, "সার্ভার URL",
            Prefs.getString(this, Prefs.SERVER_URL, ServerClient.DEFAULT_BASE))
        apiKeyField = field(root,
            if (SecureStore.hasApiKey(this)) "API key সেভ আছে (বদলাতে নতুনটা লিখুন)"
            else "API key (x-api-key)", password = true)
        btn(root, "API key সেভ করুন (এনক্রিপ্টেড)") {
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
        btn(root, "▶ সার্ভার অটো শুরু") {
            if (!ensureCallPermissions()) return@btn
            if (!SecureStore.hasApiKey(this)) { toast("আগে API key সেভ করুন"); return@btn }
            Prefs.putString(this, Prefs.SERVER_URL, serverUrlField.text.toString().trim())
            AutoCallService.start(this, serverMode = true)
        }
        btn(root, "⏹ সার্ভার অটো বন্ধ") {
            AutoCallService.sendAction(this, AutoCallService.ACTION_STOP)
        }
        btn(root, "শেষ অর্ডার ম্যানুয়াল কনফার্ম করুন") { manualConfirm() }

        // ---------- Gemini (ঐচ্ছিক)
        section(root, "৭) Gemini AI (ঐচ্ছিক, নিজের ফ্রি key)")
        label(root, "নিজের Gemini API key দিলে বাংলা স্ক্রিপ্ট লিখিয়ে নেওয়া ও Gemini TTS ভয়েস " +
            "বানানো যাবে। key ফোনেই এনক্রিপ্টেড থাকে, APK/লগে থাকে না, মুছেও ফেলা যায়। " +
            "key না থাকলে বা ফ্রি কোটা শেষ হলে ফোনের TTS-ই চলবে — মূল কাজে key লাগে না।")
        geminiKeyField = field(root,
            if (SecureStore.hasGeminiKey(this)) "Gemini key সেভ আছে (বদলাতে নতুনটা লিখুন)"
            else "Gemini API key পেস্ট করুন", password = true)
        btn(root, "Gemini key সেভ করুন") {
            val key = geminiKeyField.text.toString().trim()
            if (key.isEmpty()) { toast("আগে key পেস্ট করুন"); return@btn }
            SecureStore.saveGeminiKey(this, key)
            geminiKeyField.setText("")
            toast("Gemini key সেভ হয়েছে")
            AppLog.add(this, "Gemini key সেভ করা হয়েছে (এনক্রিপ্টেড)")
        }
        btn(root, "Gemini key মুছে ফেলুন") {
            SecureStore.removeGeminiKey(this)
            toast("Gemini key মুছে ফেলা হয়েছে")
            AppLog.add(this, "Gemini key মুছে ফেলা হয়েছে")
        }
        btn(root, "Gemini মডেলের তালিকা আনুন") { fetchGeminiModels() }
        label(root, "স্ক্রিপ্ট লেখার মডেল (ফ্রি টিয়ারে সাধারণত flash):")
        geminiTextModelSpinner = spinner(root, geminiTextModels, 0) { pos ->
            geminiTextModels.getOrNull(pos)?.let {
                Prefs.putString(this, Prefs.GEMINI_TEXT_MODEL, it)
            }
        }
        label(root, "Gemini TTS মডেল:")
        geminiTtsModelSpinner = spinner(root, geminiTtsModels, 0) { pos ->
            geminiTtsModels.getOrNull(pos)?.let {
                Prefs.putString(this, Prefs.GEMINI_TTS_MODEL, it)
            }
        }
        label(root, "Gemini TTS ভয়েস:")
        spinner(root, GeminiClient.TTS_VOICES,
            GeminiClient.TTS_VOICES.indexOf(
                Prefs.getString(this, Prefs.GEMINI_VOICE, "Kore")).coerceAtLeast(0)) { pos ->
            Prefs.putString(this, Prefs.GEMINI_VOICE, GeminiClient.TTS_VOICES[pos])
        }
        geminiTopicField = field(root, "স্ক্রিপ্টের বিষয় (যেমন: ঈদের অফার, অর্ডার কনফার্ম)")
        btn(root, "Gemini দিয়ে স্ক্রিপ্ট লিখুন") { geminiScript(improve = false) }
        btn(root, "স্টুডিওর লেখাটা Gemini দিয়ে সুন্দর করুন") { geminiScript(improve = true) }
        btn(root, "Gemini TTS দিয়ে ভয়েস বানিয়ে সেভ করুন") { geminiTts() }

        // ---------- Do Not Call (ব্লক লিস্ট) ও SMS টেমপ্লেট
        section(root, "৮) Do Not Call (ব্লক লিস্ট) ও SMS ফলো-আপ")
        label(root, "ব্লক লিস্টে থাকা নম্বরে Bulk কিউ বা সার্ভার অটো কল যাবে না।")
        dncPasteField = field(root, "ব্লক করার নম্বর (এক বা একাধিক, লাইন/কমা)")
        dncPasteField.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        btn(root, "ব্লক লিস্টে যোগ করুন") {
            val txt = dncPasteField.text.toString()
            if (txt.isBlank()) { toast("নম্বর লিখুন"); return@btn }
            val (added, invalid) = DncStore.addText(this, txt)
            dncPasteField.setText("")
            toast("ব্লক লিস্টে যোগ: ${added}টি · ভুল: ${invalid}টি")
            refreshDncStatus()
        }
        btn(root, "ব্লক লিস্ট দেখুন / মুছুন") { manageDncDialog() }
        dncStatusText = label(root, "", 13f)
        label(root, "এক-ট্যাপ বাংলা SMS ফলো-আপ টেমপ্লেট:")
        smsTemplateField = field(root, "SMS লেখা",
            Prefs.getString(this, Prefs.SMS_TEMPLATE,
                "আসসালামু আলাইকুম {name}। মুনসি স্টোর থেকে আপনার অর্ডার সম্পর্কে কল করেছিলাম। অনুগ্রহ করে সুবিধামতো এই নম্বরে কল করুন। ধন্যবাদ।"),
            multiline = true)
        btn(root, "SMS টেমপ্লেট সেভ করুন") {
            Prefs.putString(this, Prefs.SMS_TEMPLATE, smsTemplateField.text.toString().trim())
            toast("SMS টেমপ্লেট সেভ হয়েছে")
        }

        // ---------- লগ
        section(root, "লগ")
        logText = label(root, "", 13f)

        setContentView(scroll)
        refreshRecordings()
        refreshVoiceList()
        refreshSpeedPitchLabels()
        refreshTemplateSpinner()
        refreshDncStatus()
        refreshSimList()
        refreshStatus()
        refreshProgress()
        refreshLog()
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
                        toast("নম্বর ডায়ালপ্যাডে বসানো হয়েছে — কল বাটন চাপুন")
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppLog.addListener(logListener)
        handler.post(ticker)
        refreshRecordings()
        refreshSimList()
        if (!updateCheckedThisOpen) {
            updateCheckedThisOpen = true
            handler.postDelayed({ checkUpdate(manual = false) }, 2_000)
        }
    }

    override fun onPause() {
        super.onPause()
        AppLog.removeListener(logListener)
        handler.removeCallbacks(ticker)
        Prefs.putString(this, Prefs.TEMPLATE, templateField.text.toString())
    }

    // ------------------------------------------------ অবস্থা/প্রগ্রেস

    private fun refreshStatus() {
        if (!::statusText.isInitialized) return
        val dialer = CallEngine.isDefaultDialer(this)
        val tts = when {
            VoicePlayer.isBanglaReady() -> "বাংলা TTS তৈরি"
            VoicePlayer.isReady() -> "বাংলা TTS ভয়েস নেই (ডেটা নামান)"
            else -> "TTS তৈরি হচ্ছে…"
        }
        val perms = corePermissionsGranted()
        statusText.text = "ডিফল্ট ডায়ালার: ${if (dialer) "হ্যাঁ ✓" else "না — টাইমার মোড চলবে"}\n" +
            "$tts · অনুমতি: ${if (perms) "ঠিক আছে ✓" else "কিছু বাকি"}\n" +
            "কল অবস্থা: ${CallEngine.statusText}"
    }

    private fun refreshProgress() {
        if (!::progressText.isInitialized) return
        val entries = QueueStore.load(this)
        val st = QueueStats.of(entries)
        val now = System.currentTimeMillis()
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
        if (::dailyStatsText.isInitialized) {
            dailyStatsText.text = DailyStats.summaryBn(this)
        }
        progressText.text =
            "কিউ: মোট ${st.total} · হয়েছে ${st.done} · উত্তর ${st.answered} · " +
            "উত্তর নেই ${st.noAnswer} · ব্যস্ত ${st.busy} · কেটে দিয়েছে ${st.rejected} · " +
            "ব্যর্থ ${st.failed} · জানা যায়নি ${st.unknown} · বাকি ${st.remaining}\n" +
            QueueStats.estimateText(st.remaining, Prefs.getInt(this, Prefs.DELAY_SEC, 10)) +
            " · সার্ভিস: $service\n" +
            "ফলো-আপ নির্ধারিত: ${scheduled.size}টি" +
            if (nextDue != null) " · পরেরটা ${fmt.format(Date(nextDue))}" else ""
        val shown = if (queueFilter == null) entries
                    else entries.filter { it.status == queueFilter }
        val lines = shown.take(100).map { e ->
            val follow = if (e.followUpAtMs > 0 && e.followUpRoundsDone < maxRounds)
                " · আবার কল ${fmt.format(Date(e.followUpAtMs))}" else ""
            val dur = if (e.durationSec > 0) " · ${e.durationSec} সেকেন্ড" else ""
            val last = if (e.lastCallAtMs > 0) " · শেষ কল ${fmt.format(Date(e.lastCallAtMs))}" else ""
            "${e.name.ifBlank { "-" }} ${e.phone} — ${statusBn(e.status)}" +
                " (চেষ্টা ${e.attempts})$dur$last$follow"
        }
        queueText.text = when {
            entries.isEmpty() -> "কিউ খালি"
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
            label(recordingsBox, "কোনো রেকর্ডিং/AI ভয়েস সেভ নেই")
            return
        }
        val selectedId = Prefs.getString(this, Prefs.RECORDING_ID, "")
        for (rec in items) {
            val durSec = VoicePlayer.durationMs(
                VoiceSource.Rec(Recordings.file(this, rec), rec.name)) / 1000
            val sourceBn = when (rec.source) {
                "ai-tts" -> "AI ভয়েস"
                "gemini-tts" -> "Gemini AI ভয়েস"
                "imported" -> "ইমপোর্ট"
                else -> "রেকর্ড"
            }
            val extra = if (rec.source == "ai-tts" || rec.source == "gemini-tts")
                " · ভয়েস: ${rec.voiceName.ifBlank { "ডিফল্ট" }} · গতি ${(rec.speed * 100).toInt()}% · পিচ ${(rec.pitch * 100).toInt()}%"
            else ""
            label(recordingsBox,
                "${if (rec.id == selectedId) "✓ " else ""}${rec.name} " +
                "($sourceBn, ${durSec} সেকেন্ড)$extra" +
                if (rec.text.isNotBlank()) "\nলেখা: ${rec.text.take(120)}" else "")
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            recordingsBox.addView(row)
            btn(row, "▶ শুনুন") {
                VoicePlayer.playPreview(this,
                    VoiceSource.Rec(Recordings.file(this, rec), rec.name),
                    Prefs.getBool(this, Prefs.BOOST, false),
                    done = {}, error = { toast(it) })
            }
            btn(row, "কলে ব্যবহার") {
                Prefs.putString(this, Prefs.RECORDING_ID, rec.id)
                Prefs.putString(this, Prefs.VOICE_SOURCE,
                    if (rec.source == "ai-tts" || rec.source == "gemini-tts") "AI" else "REC")
                toast("বাছা হয়েছে: ${rec.name}")
                refreshRecordings()
            }
            if ((rec.source == "ai-tts" || rec.source == "gemini-tts") && rec.text.isNotBlank()) {
                btn(row, "লেখা আবার ব্যবহার") {
                    studioText.setText(rec.text)
                    toast("লেখা স্টুডিওতে বসানো হয়েছে")
                }
            }
            btn(row, "মুছুন") {
                confirm("'${rec.name}' মুছে যাবে। নিশ্চিত?") {
                    Recordings.delete(this, rec)
                    refreshRecordings()
                }
            }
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

    // ------------------------------------------------ Gemini

    private fun geminiKeyOrWarn(): String? {
        val key = SecureStore.geminiKey(this)
        if (key.isEmpty()) {
            toast("Gemini key দেওয়া হয়নি — ফোনের TTS ব্যবহার করুন, অথবা উপরে key সেভ করুন")
            return null
        }
        return key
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
                    AppLog.add(this, "Gemini মডেল তালিকা: ${models.size}টি " +
                        "(TTS ${ttsModels.size}টি)")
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
        val key = geminiKeyOrWarn() ?: return
        val topic = geminiTopicField.text.toString().trim()
        val current = if (improve) studioText.text.toString().trim() else ""
        if (!improve && topic.isEmpty()) { toast("স্ক্রিপ্টের বিষয় লিখুন"); return }
        if (improve && current.isEmpty()) { toast("স্টুডিওতে আগে লেখা লিখুন"); return }
        val model = Prefs.getString(this, Prefs.GEMINI_TEXT_MODEL,
            GeminiClient.FALLBACK_TEXT_MODELS[0])
        toast("Gemini স্ক্রিপ্ট লিখছে…")
        Thread {
            try {
                val text = GeminiClient.generateText(
                    key, model, GeminiClient.scriptPrompt(topic, current))
                handler.post {
                    studioText.setText(text)
                    toast("স্ক্রিপ্ট তৈরি — স্টুডিওতে বসানো হয়েছে, শুনে দেখুন")
                    AppLog.add(this, "Gemini স্ক্রিপ্ট তৈরি ($model)")
                }
            } catch (e: Exception) {
                handler.post {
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
        val key = geminiKeyOrWarn() ?: run {
            toast("ফোনের TTS দিয়ে বানাতে 'AI ভয়েস বানিয়ে সেভ করুন' চাপুন")
            return
        }
        val text = studioText.text.toString().trim()
        if (text.isEmpty()) { toast("স্টুডিওতে আগে লেখা লিখুন"); return }
        val model = Prefs.getString(this, Prefs.GEMINI_TTS_MODEL,
            GeminiClient.FALLBACK_TTS_MODELS[0])
        val voice = Prefs.getString(this, Prefs.GEMINI_VOICE, "Kore")
        val id = "gem_${System.currentTimeMillis()}"
        val file = File(Recordings.dir(this), "$id.wav")
        toast("Gemini TTS ভয়েস বানাচ্ছে…")
        Thread {
            try {
                GeminiClient.synthesizeTts(key, model, text, voice, file)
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
                    AppLog.add(this, "Gemini TTS ভয়েস সেভ হয়েছে ($model, $voice)")
                    toast("Gemini ভয়েস সেভ হয়েছে — কলে ব্যবহারের জন্য বাছা হয়েছে")
                    refreshRecordings()
                }
            } catch (e: Exception) {
                handler.post {
                    file.delete()
                    toast("${e.message} — ফোনের TTS দিয়ে বানাতে পারেন")
                    AppLog.add(this, "Gemini TTS হয়নি: ${e.message}")
                }
            }
        }.start()
    }

    // ------------------------------------------------ অটো আপডেট

    private fun checkUpdate(manual: Boolean) {
        if (CallEngine.busy || ServiceState.running) {
            if (manual) toast("কল/কিউ চলছে — শেষ হলে আপডেট দেখা হবে")
            else AppLog.add(this, "আপডেট চেক পরে হবে (কল/কিউ চলছে)")
            return
        }
        if (manual) toast("আপডেট দেখা হচ্ছে…")
        Thread {
            try {
                val info = Updater.checkLatest(this)
                handler.post {
                    if (info == null) {
                        if (::updateText.isInitialized) {
                            updateText.text = "বর্তমান সংস্করণ: v" +
                                Updater.currentVersionName(this) + " — এটাই সর্বশেষ ✓"
                        }
                        if (manual) toast("সর্বশেষ সংস্করণই আছে")
                    } else {
                        pendingUpdate = info
                        showUpdateDialog(info)
                    }
                }
            } catch (e: Exception) {
                handler.post {
                    AppLog.add(this, "আপডেট চেক হয়নি: ${e.message}")
                    if (manual) toast("আপডেট চেক হয়নি: ${e.message}")
                }
            }
        }.start()
    }

    private fun showUpdateDialog(info: UpdateInfo) {
        if (CallEngine.busy || ServiceState.running) {
            AppLog.add(this, "নতুন সংস্করণ v${info.versionName} আছে — কল শেষ হলে আপডেট করুন")
            return
        }
        val sizeMb = if (info.apkSize > 0) "%.1f MB".format(info.apkSize / 1048576.0) else "?"
        AlertDialog.Builder(this)
            .setTitle("নতুন সংস্করণ v${info.versionName} এসেছে")
            .setMessage("আকার: $sizeMb\n\n${info.notes.take(600)}\n\n" +
                "ডাউনলোডের পর Android Install চাপতে বলবে। " +
                "ডেটা (কিউ, রেকর্ডিং, key) মুছবে না।")
            .setPositiveButton("ডাউনলোড করে আপডেট") { _, _ -> downloadUpdate(info) }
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

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>,
                                            grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
        refreshSimList()
        if (requestCode == REQ_RECORD_AUDIO &&
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        }
    }
}
