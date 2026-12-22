# SIM Voice Call

নিজের SIM মিনিটে কল করে লাউডস্পিকারে বাংলা ভয়েস মেসেজ শোনানোর Android অ্যাপ।
Galaxy A07 (Android 15 / One UI 7, 4GB) লক্ষ্য করে বানানো — ছোট APK, কোনো AndroidX লাইব্রেরি নেই।
Package: `com.farid.simvoicecall`, minSdk 26, targetSdk 35।

## কী কী আছে

1. **ম্যানুয়াল টেস্ট কল** — নম্বর + মেসেজ, ট্যাপে SIM কল, স্পিকার চালু, বাংলা TTS/রেকর্ডিং ১–২ বার, তারপর কল কাটা।
2. **Bulk কিউ (৫০০–১০০০ নম্বর)** — পেস্ট বা CSV/TXT ফাইল (লাইন/কমা/স্পেস, `নাম,নম্বর` CSV), ডুপ্লিকেট ও ভুল নম্বর আলাদা করে দেখায়, শুধু বাংলাদেশি মোবাইল (01[3-9]…) — প্রিমিয়াম/শর্টকোড/আন্তর্জাতিক/ল্যান্ডলাইন বাতিল। শুরু/বিরতি/resume/STOP, প্রগ্রেস (হয়েছে/উত্তর/উত্তর নেই/ব্যর্থ/বাকি), সময়ের হিসাব, রেজাল্ট CSV সেভ/শেয়ার। কিউ ফাইলে সেভ থাকে — অ্যাপ/ফোন রিস্টার্টেও থাকে।
3. **ফলো-আপ (উত্তর না পেলে)** — no-answer/busy/failed নম্বরে ১ ঘণ্টা / ২ ঘণ্টা / কাস্টম মিনিট পর আবার কল, সর্বোচ্চ রাউন্ড বাছা যায় (ডিফল্ট ১)। উত্তর পাওয়া নম্বরে অটো আবার কল নয় (শুধু ম্যানুয়াল re-queue বাটন)। সময় প্রতি নম্বরে সেভ থাকে, AlarmManager + BOOT_COMPLETED দিয়ে রিবুটেও টিকে, ৫ মিনিট আগে নোটিফিকেশন, pause/বাতিল, কলিং-আওয়ার গার্ড (সকাল ৯টা–রাত ৯টা) ঐচ্ছিক।
4. **ভয়েস তিন রকম** — (ক) লাইভ বাংলা TTS, (খ) নিজের রেকর্ড করা / ইমপোর্ট করা অডিও (mp3/wav/m4a, একাধিক নামসহ), (গ) সেভ করা AI ভয়েস। ভলিউম বুস্ট ঐচ্ছিক।
5. **AI ভয়েস স্টুডিও** — বাংলা/English লেখা, ফোনের TTS ভয়েসের তালিকা (নাম/ভাষা/লিঙ্গ জানা থাকলে), গতি+পিচ, প্রিভিউ, `synthesizeToFile` দিয়ে WAV বানিয়ে লাইব্রেরিতে সেভ (লেখা, ভয়েস, গতি/পিচ, দৈর্ঘ্য; শোনা/মোছা/লেখা আবার ব্যবহার)।
6. **ডিফল্ট ডায়ালার (সুপারিশ)** — InCallService + ইনকামিং/চলমান কলের UI (ধরুন/কাটুন/স্পিকার), CallStyle + full-screen intent নোটিফিকেশন। উত্তর = `STATE_ACTIVE` + ৭০০ms পর ভয়েস। ডিফল্ট ডায়ালার না হলে **টাইমার মোড**: ~১২ সেকেন্ড পর মেসেজ বাজে, উত্তর নিশ্চিত বোঝা যায় না — UI/লগে স্পষ্ট লেখা থাকে।
7. **ডুয়াল SIM বাছাই** — `placeCall` + `EXTRA_START_CALL_WITH_SPEAKERPHONE` + phone account handle।
8. **সার্ভার অর্ডার অটো মোড** — বিদ্যমান `GET /api/orders?status=pending|no_response` (`x-api-key` হেডার) পোল করে অর্ডারের নাম/পণ্য/মোট দিয়ে স্ক্রিপ্ট বাজায়। **অটো-কনফার্ম হয় না** — শুধু লোকাল লগ, কনফার্ম ম্যানুয়াল বাটনে (`POST /api/orders/{id}/confirm`)। একই অর্ডারে দুবার কল হয় না (লোকাল তালিকা)। API key Keystore AES-GCM এনক্রিপ্টেড, কখনো লগ হয় না।
9. Foreground service (`phoneCall` type) + STOP/বিরতি নোটিফিকেশন, wake lock ঐচ্ছিক, চার্জে না থাকলে সতর্কতা।
10. **Gemini (ঐচ্ছিক, নিজের ফ্রি key)** — key ফোনে Keystore AES-GCM এনক্রিপ্টেড, মুছে ফেলা যায়, APK/লগে কখনো নয়। মডেলের তালিকা API থেকে আনা যায় (না পারলে fallback flash/TTS নাম, ফ্রি টিয়ার চিহ্নসহ)। কাজ: (ক) বাংলা স্ক্রিপ্ট লেখা/সুন্দর করা, (খ) Gemini TTS ভয়েস বানিয়ে লাইব্রেরিতে সেভ (লেখা+মডেল+ভয়েসসহ)। key না থাকলে/কোটা শেষে/ভুল হলে সহজ বাংলায় জানিয়ে ফোনের TTS-এ ফিরে যাওয়া যায়। মূল কাজে কোনো key লাগে না।

## সৎ সীমাবদ্ধতা (honest limits)

- **কলের ভিতরে সরাসরি অডিও ঢোকানো যায় না।** Android সেলুলার uplink-এ অ্যাপের অডিও মেশাতে দেয় না। একমাত্র পথ acoustic: লাউডস্পিকার থেকে বাজিয়ে মাইক দিয়ে শোনানো। তাই শব্দের মান ফোনের স্পিকার/মাইক ও আশপাশের শব্দের উপর নির্ভর করে; ফোন খোলা জায়গায় রাখুন, কানে/পকেটে নয়।
- ডিফল্ট ডায়ালার না হলে উত্তর ধরার মুহূর্ত জানা যায় না (টাইমার মোড) — রিং বাজার সময় মেসেজ শুরু হয়ে যেতে পারে, "উত্তর পেয়েছে" হিসাবও তখন অনুমান।
- ডিফল্ট ডায়ালার করলে Samsung Phone-এর কল রেকর্ডিং, স্প্যাম সুরক্ষা, Bixby টেক্সট কল ইত্যাদি পাওয়া যাবে না। পরে সেটিংস থেকে ফিরিয়ে নেওয়া যায়।
- Samsung ব্যাটারি স্লিপ লম্বা কিউ/ফলো-আপ আটকাতে পারে — অ্যাপকে Sleeping apps থেকে বাদ দিন + ব্যাটারি exemption দিন।
- Exact alarm অনুমতি না দিলে ফলো-আপ আনুমানিক সময়ে হবে। ব্যাকগ্রাউন্ড থেকে foreground service শুরু Android আটকালে ফলো-আপ নোটিফিকেশনে ট্যাপ করে শুরু করতে হবে।
- TTS ভয়েস ফোনের TTS ইঞ্জিনের উপর নির্ভরশীল; বাংলা ডেটা না থাকলে নামাতে হবে। কিছু ভয়েসে নেট লাগতে পারে।
- প্রতিটি কলে SIM মিনিট কাটবে; bulk কলে অপারেটর SIM ব্লক/সীমিত করতে পারে। শুধু নিজের গ্রাহক/অনুমতি দেওয়া নম্বরে, সকাল ৯টা–রাত ৯টার মধ্যে কল করুন। ৫০০ নম্বর × ~৪৫ সেকেন্ড ≈ ৬ ঘণ্টা+।
- DTMF শোনা হয় না — গ্রাহক বাটন চেপে উত্তর দিতে পারবে না; মেসেজে কল-ব্যাকের কথা বলা আছে।
- Release APK **স্থায়ী (pinned) signing key** দিয়ে সাইন করা — প্রতি আপডেট আগেরটার উপর install হয়, ডেটা (কিউ/রেকর্ডিং/key) থাকে। Signer SHA-256: `42:CA:B8:E9:9E:8A:02:C2:CB:A7:60:F1:5E:7D:61:FA:55:D2:87:AA:2C:DB:14:9F:B7:0B:AB:E6:44:E4:C7:7B`।
- **অটো আপডেট:** অ্যাপ খুললেই (ও "আপডেট আছে কিনা দেখুন" বাটনে) GitHub Releases-এ নতুন সংস্করণ দেখা হয়; থাকলে বাংলা ডায়ালগে সংস্করণ/নোট দেখিয়ে APK ডাউনলোড (progress সহ, সাইজ+sha256 যাচাই) করে installer খোলে। Android নীরবে install দেয় না — Install বাটনে চাপ দিতেই হবে, আর প্রথমবার "অজানা অ্যাপ install" অনুমতি দিতে হবে। কল/কিউ চললে আপডেট পরে হয়।
- ডায়ালপ্যাড থেকে 999/112 সহ যেকোনো নম্বরে কল যায়; bulk কিউতে শুধু BD মোবাইল। Incoming কল bulk session দখল করে না। টাইমার মোডের ফলাফল UNKNOWN (ভুয়া "উত্তর পেয়েছে" নয়) — ফলো-আপ তবু schedule হয়।
- সার্ভার অটো মোডে অর্ডারের status সার্ভারে বদলায় না (শুধু ম্যানুয়াল কনফার্মে) — তাই একই অর্ডার অন্য জায়গা থেকে কনফার্ম হলে অ্যাপ জানবে না; লোকাল "কল করা অর্ডার" তালিকা দিয়ে দুবার কল আটকানো হয়।

## অনুমতি কেন লাগে

| অনুমতি | কেন |
|---|---|
| CALL_PHONE | SIM কল করতে |
| READ_PHONE_STATE | কলের অবস্থা ও SIM তালিকা |
| ANSWER_PHONE_CALLS | ডিফল্ট ডায়ালার না হলে মেসেজ শেষে কল কাটতে |
| POST_NOTIFICATIONS | চলমান কিউ/STOP নোটিফিকেশন |
| USE_FULL_SCREEN_INTENT | ইনকামিং কলে পুরো স্ক্রিন |
| FOREGROUND_SERVICE + FOREGROUND_SERVICE_PHONE_CALL + MANAGE_OWN_CALLS | ব্যাকগ্রাউন্ডে একটার পর একটা কল |
| RECORD_AUDIO | শুধু নিজের ভয়েস রেকর্ড করার সময় (কলের কথা রেকর্ড হয় না) |
| WAKE_LOCK / REQUEST_IGNORE_BATTERY_OPTIMIZATIONS | ঐচ্ছিক, লম্বা কিউতে |
| RECEIVE_BOOT_COMPLETED / SCHEDULE_EXACT_ALARM | ফলো-আপ অ্যালার্ম রিবুটের পরও |

## বিল্ড

GitHub Actions: unit test → pinned signing decode/verify → release APK → signer verify → artifact + release (push-এ, sha256 notes-সহ)। ব্যর্থ হলে job summary-তে exact error লাইন।
লোকাল: `./gradlew assembleDebug` (Android 35 platform লাগবে)।

---

## English summary

Android app that calls from your own SIM minutes and plays a Bangla voice message
(TTS / recorded / saved AI-TTS file) over the loudspeaker so the microphone picks it up —
Android does not allow injecting audio into the cellular uplink. Manual test call,
bulk queue (paste/CSV import, BD-mobile validation only, progress, CSV export,
persisted queue), no-answer follow-up after 1h/2h/custom (persisted schedule,
AlarmManager + boot receiver, notification, pause/stop, calling-hours guard),
default-dialer InCallService with in-call UI (timer fallback clearly labelled when
not default dialer), dual-SIM selection, TTS studio (voice list, speed/pitch,
synthesize-to-file library), and a server order auto mode polling the existing
`GET /api/orders?status=pending|no_response` with a user-entered encrypted API key —
never auto-confirming, local log + manual confirm only. No DTMF detection.
SIM minutes are charged per call; operators may block SIMs for bulk calling;
only call your own/consented customers, ideally 9am–9pm.
