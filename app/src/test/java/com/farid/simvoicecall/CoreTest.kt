package com.farid.simvoicecall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    @Test fun phoneValidForms() {
        assertEquals("+8801712345678", (BdPhone.validate("01712345678") as PhoneResult.Ok).e164)
        assertEquals("+8801712345678", (BdPhone.validate("+8801712345678") as PhoneResult.Ok).e164)
        assertEquals("+8801712345678", (BdPhone.validate("880 1712-345678") as PhoneResult.Ok).e164)
        assertEquals("+8801912345678", (BdPhone.validate("01912345678") as PhoneResult.Ok).e164)
        assertTrue(BdPhone.sameNumber("+8801712345678", "01712345678"))
        assertTrue(BdPhone.sameNumber("1712345678", "+8801712345678"))
        assertTrue(!BdPhone.sameNumber("+8801712345678", "01812345678"))
    }

    @Test fun phoneRejects() {
        for (bad in listOf("", "12345", "09612345678", "+14155552671", "021234567",
            "01212345678", "0171234567", "017123456789", "abcdefghijk", "+8801212345678")) {
            assertTrue("should reject $bad", BdPhone.validate(bad) is PhoneResult.Bad)
        }
    }

    @Test fun scriptRender() {
        val s = Scripts.render("আসসালামু আলাইকুম {name}। মোট {total} টাকা।", name = "রহিম", total = 550.0)
        assertEquals("আসসালামু আলাইকুম রহিম। মোট ৫৫০ টাকা।", s)
        val noName = Scripts.render(Scripts.DEFAULT_TEMPLATE)
        assertTrue(noName.startsWith("আসসালামু আলাইকুম।"))
        val order = Scripts.orderScript("করিম", "জিলেট গার্ড ১ ডজন", 240.0)
        assertTrue(order.contains("করিম") && order.contains("২৪০"))
    }

    @Test fun importMixed() {
        val text = """
            name,number
            রহিম,01712345678
            01812345678,করিম
            01912345678 01612345678
            01712345678
            12345
            জামাল 01512345678
            +8801712345678
        """.trimIndent()
        val r = Importer.parse(text)
        assertEquals(5, r.entries.size)
        assertEquals("রহিম", r.entries[0].name)
        assertEquals("+8801712345678", r.entries[0].phone)
        assertEquals("করিম", r.entries[1].name)
        assertEquals(2, r.duplicates)
        assertEquals(1, r.invalid.size)
    }

    @Test fun importExistingDedupeAndCsvNumbersOnly() {
        val r = Importer.parse("01712345678,01812345678", existing = setOf("+8801712345678"))
        assertEquals(1, r.entries.size)
        assertEquals(1, r.duplicates)
    }

    @Test fun jsonRoundTripQueue() {
        val e = QueueEntry("রহিম \"ভাই\"", "+8801712345678", EntryStatus.ANSWERED, 2, 123456789L, "টাইমার মোড")
        val json = MiniJson.stringify(listOf(e.toMap()))
        val back = (MiniJson.parse(json) as List<*>).map { QueueEntry.fromMap(it as Map<*, *>) }
        assertEquals(e.name, back[0]!!.name)
        assertEquals(EntryStatus.ANSWERED, back[0]!!.status)
        assertEquals(2, back[0]!!.attempts)
        // CALLING অবস্থায় অ্যাপ বন্ধ হলে আবার PENDING হবে
        val calling = QueueEntry("", "+8801812345678", EntryStatus.CALLING)
        val restored = QueueEntry.fromMap(
            (MiniJson.parse(MiniJson.stringify(listOf(calling.toMap()))) as List<*>)[0] as Map<*, *>)
        assertEquals(EntryStatus.PENDING, restored!!.status)
    }

    @Test fun ordersParse() {
        val json = """{"orders":[{"id":"abc1","customerName":"রহিম","phone":"+8801712345678",""" +
            """"product":"গার্ড","address":"গাইবান্ধা","total":550,"status":"no_response","attempts":1}]}"""
        val orders = OrdersParser.parse(json)
        assertEquals(1, orders.size)
        assertEquals("abc1", orders[0].id)
        assertEquals(550.0, orders[0].total, 0.001)
        assertEquals("no_response", orders[0].status)
    }

    @Test fun statsEstimateCsv() {
        val entries = listOf(
            QueueEntry("ক", "+8801712345678", EntryStatus.ANSWERED, 1, 1000),
            QueueEntry("", "+8801812345678", EntryStatus.NO_ANSWER, 1, 1000),
            QueueEntry("", "+8801912345678", EntryStatus.PENDING)
        )
        val st = QueueStats.of(entries)
        assertEquals(3, st.total); assertEquals(2, st.done); assertEquals(1, st.remaining)
        assertTrue(QueueStats.estimateText(500, 10).contains("ঘণ্টা"))
        val csv = QueueStats.toCsv(entries)
        assertTrue(csv.contains("name,number,status"))
        assertTrue(csv.contains("+8801712345678,answered"))
    }

    @Test fun followUpDueLogic() {
        val now = 1_000_000L
        val e = QueueEntry("ক", "+8801712345678", EntryStatus.NO_ANSWER, 1, now,
            followUpAtMs = now + 3600_000, followUpRoundsDone = 0)
        assertTrue(!FollowUp.isDue(e, now, maxRounds = 1, paused = false))
        assertTrue(FollowUp.isDue(e, now + 3600_000, maxRounds = 1, paused = false))
        assertTrue(!FollowUp.isDue(e, now + 3600_000, maxRounds = 1, paused = true))
        e.followUpRoundsDone = 1
        assertTrue(!FollowUp.isDue(e, now + 7200_000, maxRounds = 1, paused = false))
        // উত্তর পাওয়া নম্বরে ফলো-আপ নয়
        val answered = QueueEntry("খ", "+8801812345678", EntryStatus.ANSWERED, 1, now,
            followUpAtMs = now, followUpRoundsDone = 0)
        assertTrue(!FollowUp.isDue(answered, now + 3600_000, maxRounds = 1, paused = false))
        // JSON-এ follow-up সময় টিকে থাকে
        val back = QueueEntry.fromMap(
            (MiniJson.parse(MiniJson.stringify(listOf(e.toMap()))) as List<*>)[0] as Map<*, *>)!!
        assertEquals(now + 3600_000, back.followUpAtMs)
        assertEquals(1, back.followUpRoundsDone)
    }

    @Test fun unknownFollowUpDue() {
        val now = 1_000_000L
        val e = QueueEntry("", "+8801712345678", EntryStatus.UNKNOWN, 1, now,
            followUpAtMs = now, followUpRoundsDone = 0)
        assertTrue(FollowUp.isDue(e, now + 1, maxRounds = 1, paused = false))
        val back = QueueEntry.fromMap(
            (MiniJson.parse(MiniJson.stringify(listOf(e.toMap()))) as List<*>)[0] as Map<*, *>)!!
        assertEquals(EntryStatus.UNKNOWN, back.status)
    }

    @Test fun updaterLogic() {
        assertEquals(12, UpdaterLogic.versionCodeOf("v1.0.12"))
        assertEquals(-1, UpdaterLogic.versionCodeOf("v2.0.1"))
        assertEquals(-1, UpdaterLogic.versionCodeOf("release"))
        assertTrue(UpdaterLogic.isNewer(13, 12))
        assertTrue(!UpdaterLogic.isNewer(12, 12))
        assertTrue(!UpdaterLogic.isNewer(11, 12))
        val sha = "a".repeat(64)
        val json = """{"tag_name":"v1.0.13","draft":false,"prerelease":false,""" +
            """"body":"notes sha256: $sha","assets":[""" +
            """{"name":"sim-voice-call-release.apk","size":123456,""" +
            """"browser_download_url":"https://github.com/faridahmed6682-bussiness/sim-voice-call-android/releases/download/v1.0.13/sim-voice-call-release.apk"}]}"""
        val info = UpdaterLogic.parseLatestRelease(json)!!
        assertEquals("1.0.13", info.versionName)
        assertEquals(13, info.versionCode)
        assertEquals(123456L, info.apkSize)
        assertEquals(sha, info.sha256)
        // অন্য repo-র APK হলে বাতিল
        val bad = json.replace("faridahmed6682-bussiness/sim-voice-call-android", "evil/other")
        assertTrue(UpdaterLogic.parseLatestRelease(bad) == null)
        assertTrue(UpdaterLogic.parseLatestReleaseResult(bad, 1) is UpdateCheckResult.Error)
        // draft হলে বাতিল ও স্পষ্ট Error
        val draft = json.replace("\"draft\":false", "\"draft\":true")
        assertTrue(UpdaterLogic.parseLatestRelease(draft) == null)
        assertTrue(UpdaterLogic.parseLatestReleaseResult(draft, 1) is UpdateCheckResult.Error)
        // signer-sha256 আগে থাকলেও আসল APK sha256 নেবে
        val certSha = "b".repeat(64)
        assertEquals(sha, UpdaterLogic.extractSha256("signer-sha256: $certSha\n**sha256:** `$sha`"))
        // GitHub asset digest থাকলে notes ছাড়াও কাজ করবে
        assertEquals(sha, UpdaterLogic.extractSha256("release notes", "sha256:$sha"))
        // একই/পুরনো ভার্সন হলে UpToDate
        assertTrue(UpdaterLogic.parseLatestReleaseResult(json, 13) is UpdateCheckResult.UpToDate)
        // আলাদা নামের .apk asset ও digest হলেও Available
        val altApkJson = """{"tag_name":"v1.0.14","draft":false,"prerelease":false,"body":"no sha","assets":[""" +
            """{"name":"app-release.apk","size":23456,"digest":"sha256:$sha",""" +
            """"browser_download_url":"https://github.com/faridahmed6682-bussiness/sim-voice-call-android/releases/download/v1.0.14/app-release.apk"}]}"""
        val altRes = UpdaterLogic.parseLatestReleaseResult(altApkJson, 10)
        assertTrue(altRes is UpdateCheckResult.Available)
        assertEquals(14, (altRes as UpdateCheckResult.Available).info.versionCode)
        // sha256 একেবারেই না থাকলে Error দেখাবে (চুপচাপ null নয়)
        val noSha = json.replace("sha256: $sha", "no hash")
        assertTrue(UpdaterLogic.parseLatestReleaseResult(noSha, 1) is UpdateCheckResult.Error)
    }

    @Test fun markingBusyRejectedDurationCsv() {
        val now = 1_700_000_000_000L
        val entries = listOf(
            QueueEntry("ক", "+8801712345678", EntryStatus.ANSWERED, 1, now,
                lastCallAtMs = now, answeredAtMs = now + 5000, durationSec = 42,
                disconnectCause = "REMOTE"),
            QueueEntry("", "+8801812345678", EntryStatus.BUSY, 1, now,
                followUpAtMs = now + 3600_000, disconnectCause = "BUSY"),
            QueueEntry("", "+8801912345678", EntryStatus.REJECTED, 1, now,
                followUpAtMs = now + 3600_000, disconnectCause = "REJECTED")
        )
        val st = QueueStats.of(entries)
        assertEquals(1, st.busy); assertEquals(1, st.rejected); assertEquals(3, st.done)
        assertTrue(FollowUp.isDue(entries[1], now + 3600_000, 1, false))
        assertTrue(FollowUp.isDue(entries[2], now + 3600_000, 1, false))
        val csv = QueueStats.toCsv(entries)
        assertTrue(csv.contains("duration_sec,disconnect_cause"))
        assertTrue(csv.contains(",42,REMOTE,"))
        assertTrue(csv.contains("busy"))
        // JSON round-trip-এ mark তথ্য টিকে
        val back = QueueEntry.fromMap(
            (MiniJson.parse(MiniJson.stringify(listOf(entries[0].toMap()))) as List<*>)[0] as Map<*, *>)!!
        assertEquals(42L, back.durationSec)
        assertEquals("REMOTE", back.disconnectCause)
        assertEquals(now + 5000, back.answeredAtMs)
    }

    @Test fun callingHoursGuard() {
        // রাত ১১টায় (23:00) হলে পরের দিন সকাল ৯টা
        val cal = java.util.Calendar.getInstance()
        cal.set(2026, 11, 23, 23, 0, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
        val adjusted = FollowUp.applyCallingHours(cal.timeInMillis, guardOn = true)
        val out = java.util.Calendar.getInstance().apply { timeInMillis = adjusted }
        assertEquals(24, out.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(9, out.get(java.util.Calendar.HOUR_OF_DAY))
        // দিনের বেলায় অপরিবর্তিত, guard বন্ধ থাকলেও অপরিবর্তিত
        cal.set(2026, 11, 23, 14, 0, 0)
        assertEquals(cal.timeInMillis, FollowUp.applyCallingHours(cal.timeInMillis, guardOn = true))
        cal.set(2026, 11, 23, 23, 0, 0)
        assertEquals(cal.timeInMillis, FollowUp.applyCallingHours(cal.timeInMillis, guardOn = false))
    }

    @Test fun banglaTtsNormalizer() {
        val norm = BanglaTtsNormalizer.normalize("COD ৳1250 বা 500 Tk, ওজন 2kg, 3pcs, bKash")
        assertTrue(norm.contains("ক্যাশ অন ডেলিভারি"))
        assertTrue(norm.contains("1250 টাকা"))
        assertTrue(norm.contains("500 টাকা"))
        assertTrue(norm.contains("2 কেজি"))
        assertTrue(norm.contains("3 পিস"))
        assertTrue(norm.contains("বিকাশ"))
    }

    @Test fun sentenceSplitAndGreeting() {
        val parts = BanglaTtsNormalizer.splitSentences("আসসালামু আলাইকুম। কেমন আছেন? ধন্যবাদ!")
        assertEquals(3, parts.size)
        assertEquals("আসসালামু আলাইকুম।", parts[0])
        assertEquals("শুভ সকাল", Scripts.greetingForHour(9))
        assertEquals("শুভ দুপুর", Scripts.greetingForHour(13))
        assertEquals("শুভ বিকাল", Scripts.greetingForHour(17))
        assertEquals("শুভ সন্ধ্যা", Scripts.greetingForHour(20))
        val rendered = Scripts.render("{greeting} {name}।", name = "করিম", hour = 9)
        assertEquals("শুভ সকাল করিম।", rendered)
    }

    @Test fun callPacingAndDnc() {
        assertEquals(10, CallPacing.pickDelaySec(10, randomEnabled = false, minSec = 15, maxSec = 40))
        assertEquals(15, CallPacing.pickDelaySec(10, randomEnabled = true, minSec = 15, maxSec = 40, randomValue01 = 0.0))
        assertEquals(40, CallPacing.pickDelaySec(10, randomEnabled = true, minSec = 15, maxSec = 40, randomValue01 = 0.999))
        assertTrue(!CallPacing.isDailyLimitReached(5, 0))
        assertTrue(!CallPacing.isDailyLimitReached(9, 10))
        assertTrue(CallPacing.isDailyLimitReached(10, 10))

        val entries = listOf(
            QueueEntry("ক", "+8801712345678"),
            QueueEntry("খ", "+8801812345678")
        )
        val (kept, skipped) = DncLogic.filterOut(entries, setOf("+8801712345678"))
        assertEquals(1, kept.size)
        assertEquals("+8801812345678", kept[0].phone)
        assertEquals(1, skipped)
    }

    @Test fun incomingAiReplyCleaning() {
        val (clean1, end1) = GeminiClient.cleanReplyForSpeech("**ধন্যবাদ**, আপনার অর্ডার নোট হয়েছে। [END_CALL]")
        assertEquals("ধন্যবাদ, আপনার অর্ডার নোট হয়েছে।", clean1)
        assertTrue(end1)

        val (clean2, end2) = GeminiClient.cleanReplyForSpeech("- জি, ডেলিভারি আগামীকাল যাবে।\n  আপনার ঠিকানাটি বলবেন?")
        assertEquals("জি, ডেলিভারি আগামীকাল যাবে। আপনার ঠিকানাটি বলবেন?", clean2)
        assertTrue(!end2)
    }

    @Test fun bulkKeyPoolRotationAndCooldown() {
        val raw = """
            শপ১:AIzaSyKeyOne123456
            AIzaSyKeyTwo987654,শপ৩|AIzaSyKeyThree5555
            bad
            AIzaSyKeyOne123456
        """.trimIndent()
        val (added, invalid) = ApiKeyPoolLogic.parseBulkInput(raw)
        assertEquals(3, added.size)
        assertEquals(1, invalid)
        assertEquals("শপ১", added[0].label)
        assertEquals("Key #2", added[1].label)
        assertEquals("শপ৩", added[2].label)
        assertEquals("AIza••••3456", ApiKeyPoolLogic.maskKey(added[0].key))

        val cooled = listOf(
            added[0].copy(cooldownUntilMs = 5_000L),
            added[1],
            added[2]
        )
        val picked = ApiKeyPoolLogic.pickCandidates(cooled, nowMs = 1_000L, startIndex = 0)
        assertEquals(2, picked.size)
        assertEquals(added[1].id, picked[0].id)
        assertTrue(ApiKeyPoolLogic.shouldFailover(429))
        assertTrue(ApiKeyPoolLogic.shouldFailover(403))
        assertTrue(!ApiKeyPoolLogic.shouldFailover(400))
    }

    @Test fun aiScheduleAndVipBypass() {
        // রাত ২১টা থেকে সকাল ৯টা পর্যন্ত (overnight)
        assertTrue(AiScheduleLogic.isWithinWindow(22, enabled = true, startHour = 21, endHour = 9))
        assertTrue(AiScheduleLogic.isWithinWindow(8, enabled = true, startHour = 21, endHour = 9))
        assertTrue(!AiScheduleLogic.isWithinWindow(12, enabled = true, startHour = 21, endHour = 9))
        assertTrue(AiScheduleLogic.isWithinWindow(12, enabled = false, startHour = 21, endHour = 9))

        assertTrue(VipBypassLogic.isVip("01712345678", setOf("+8801712345678")))
        assertTrue(!VipBypassLogic.isVip("01812345678", setOf("+8801712345678")))
    }

    @Test fun structuredSummaryAndUnifiedCsv() {
        val rawJson = "```json\n{\"callerName\":\"রহিম\",\"orderOrTopic\":\"পার্সেল\",\"callbackNeeded\":true,\"summary\":\"ডেলিভারি সময় জানতে চেয়েছেন।\"}\n```"
        val parsed = StructuredCallSummary.parseFromText(rawJson)
        assertEquals("রহিম", parsed.callerName)
        assertEquals("পার্সেল", parsed.orderOrTopic)
        assertTrue(parsed.callbackNeeded)
        assertEquals("ডেলিভারি সময় জানতে চেয়েছেন।", parsed.summary)

        val fallback = StructuredCallSummary.parseFromText("কলার দাম জানতে চেয়েছেন")
        assertEquals("কলার দাম জানতে চেয়েছেন", fallback.summary)

        val csv = UnifiedReportCsv.build(
            outgoing = listOf(QueueEntry("করিম", "+8801712345678", EntryStatus.ANSWERED, 1, 1000L)),
            incomingAi = listOf(
                UnifiedAiRow("রহিম", "+8801812345678", 35, 3, "পার্সেল", true, 2000L, "ডেলিভারি সময় জানতে চেয়েছেন।")
            )
        )
        assertTrue(csv.contains("outgoing,করিম,+8801712345678,answered"))
        assertTrue(csv.contains("incoming_ai,রহিম,+8801812345678,ai_handled,35,3,পার্সেল,yes"))
    }

    @Test fun elevenLabsVoiceItemLabels() {
        val cloned = ElevenLabsClient.VoiceItem("v1", "Amar Voice", "cloned")
        val premade = ElevenLabsClient.VoiceItem("v2", "Rachel", "premade")
        assertTrue(cloned.isCloned)
        assertTrue(!premade.isCloned)
        assertEquals("Amar Voice (ক্লোন)", cloned.displayLabel())
        assertEquals("Rachel (premade)", premade.displayLabel())
    }

    @Test fun autoPauseGuard() {
        assertTrue(!AutoPauseLogic.shouldAutoPause(consecutiveFails = 0, limit = 5))
        assertTrue(!AutoPauseLogic.shouldAutoPause(consecutiveFails = 4, limit = 5))
        assertTrue(AutoPauseLogic.shouldAutoPause(consecutiveFails = 5, limit = 5))
        assertTrue(AutoPauseLogic.shouldAutoPause(consecutiveFails = 7, limit = 5))
        assertTrue(!AutoPauseLogic.shouldAutoPause(consecutiveFails = 10, limit = 0))
    }

    @Test fun safeBackupRoundTrip() {
        val payload = SafeBackupPayload(
            templates = listOf(ScriptTemplate("t1", "ঈদ অফার", "আসসালামু আলাইকুম {name}।")),
            campaigns = listOf(
                CampaignProfile(
                    id = "c1", name = "মূল ক্যাম্পেইন", template = "হ্যালো {name}",
                    voiceSource = "HYBRID", repeat = 2, delaySec = 15,
                    aiGreeting = "হ্যালো", aiSystemPrompt = "সহকারী"
                )
            ),
            vipNumbers = listOf("+8801712345678"),
            dncNumbers = listOf("+8801812345678")
        )
        val json = SafeBackupLogic.encode(payload)
        assertTrue(!json.contains("apiKey", ignoreCase = true))
        val back = SafeBackupLogic.decode(json)!!
        assertEquals(1, back.templates.size)
        assertEquals("ঈদ অফার", back.templates[0].title)
        assertEquals(1, back.campaigns.size)
        assertEquals("HYBRID", back.campaigns[0].voiceSource)
        assertEquals(listOf("+8801712345678"), back.vipNumbers)
        assertEquals(listOf("+8801812345678"), back.dncNumbers)
        assertTrue(SafeBackupLogic.decode("not json") == null)
    }

    @Test fun backgroundCallModeLogic() {
        // মোড বন্ধ থাকলে সবসময় ফুল-স্ক্রিন
        assertTrue(BackgroundCallLogic.shouldLaunchFullScreen(false, true, false, false))
        // মোড চালু + ফোন আনলক + সাধারণ কল -> শুধু নোটিফিকেশন
        assertTrue(!BackgroundCallLogic.shouldLaunchFullScreen(true, true, false, false))
        // মোড চালু + ফোন লক -> ফুল-স্ক্রিন
        assertTrue(BackgroundCallLogic.shouldLaunchFullScreen(true, false, false, false))
        // মোড চালু + আনলক + VIP ইনকামিং -> ফুল-স্ক্রিন
        assertTrue(BackgroundCallLogic.shouldLaunchFullScreen(true, true, true, false))
        // মোড চালু + আনলক + জরুরি কল -> ফুল-স্ক্রিন
        assertTrue(BackgroundCallLogic.shouldLaunchFullScreen(true, true, false, true))
        // স্ক্রিন বন্ধ + অটো আউটগোয়িং + screenOffAutoCall চালু -> আলো জ্বালাবে না (ফুল-স্ক্রিন নয়)
        assertTrue(!BackgroundCallLogic.shouldLaunchFullScreen(false, false, false, false, true, true))
        // স্ক্রিন বন্ধ + অটো আউটগোয়িং + screenOffAutoCall বন্ধ -> ফুল-স্ক্রিন
        assertTrue(BackgroundCallLogic.shouldLaunchFullScreen(true, false, false, false, false, true))
        // স্ক্রিন বন্ধ + জরুরি কল + screenOffAutoCall চালু -> সবসময় ফুল-স্ক্রিন
        assertTrue(BackgroundCallLogic.shouldLaunchFullScreen(true, false, false, true, true, true))
        // স্ক্রিন বন্ধ + VIP ইনকামিং + screenOffAutoCall চালু -> সবসময় ফুল-স্ক্রিন
        assertTrue(BackgroundCallLogic.shouldLaunchFullScreen(true, false, true, false, true, false))
    }

    @Test fun callTimingGreetingDelay() {
        assertTrue(CallTiming.POST_ANSWER_GREETING_DELAY_MS in 1800L..2200L)
        assertEquals(
            2000L,
            CallTiming.remainingGreetingDelayMs(activeAtMs = 0L, nowMs = 5000L)
        )
        assertEquals(
            1500L,
            CallTiming.remainingGreetingDelayMs(activeAtMs = 1000L, nowMs = 1500L)
        )
        assertEquals(
            0L,
            CallTiming.remainingGreetingDelayMs(activeAtMs = 1000L, nowMs = 3200L)
        )
    }

    @Test fun voiceGenderAndGeminiCatalog() {
        assertEquals(VoiceGender.FEMALE, VoiceGenderLogic.fromPref(null))
        assertEquals(VoiceGender.MALE, VoiceGenderLogic.fromPref("MALE"))
        assertEquals(
            VoiceGender.MALE,
            VoiceGenderLogic.detectDeviceVoiceGender("bn-in-x-bnd-local")
        )
        assertEquals(
            VoiceGender.FEMALE,
            VoiceGenderLogic.detectDeviceVoiceGender("bn-bd-x-ban-local")
        )
        assertEquals(
            VoiceGender.MALE,
            VoiceGenderLogic.detectDeviceVoiceGender("custom-voice", setOf("male"))
        )
        // ছেলে কণ্ঠ চাইলে একই/অজানা ভয়েসে পিচ নিচে নামে, ছেলে ভয়েস থাকলে আসল পিচ থাকে
        assertTrue(VoiceGenderLogic.effectivePitch(1.0f, VoiceGender.MALE, VoiceGender.FEMALE) < 0.9f)
        assertEquals(1.0f, VoiceGenderLogic.effectivePitch(1.0f, VoiceGender.MALE, VoiceGender.MALE), 0.001f)
        // Gemini ভয়েস ক্যাটালগে ছেলে ও মেয়ে দুই কণ্ঠই আছে
        assertTrue(GeminiVoiceCatalog.ALL.any { it.gender == VoiceGender.FEMALE })
        assertTrue(GeminiVoiceCatalog.ALL.any { it.gender == VoiceGender.MALE })
        assertEquals("Puck", GeminiVoiceCatalog.resolveVoiceForGender("Kore", VoiceGender.MALE))
        assertEquals("Charon", GeminiVoiceCatalog.resolveVoiceForGender("Charon", VoiceGender.MALE))
        assertEquals("Kore", GeminiVoiceCatalog.resolveVoiceForGender("Puck", VoiceGender.FEMALE))
        assertTrue(GeminiVoiceCatalog.displayLabel("Charon").contains("ছেলে কণ্ঠ"))
        assertTrue(GeminiVoiceCatalog.displayLabel("Kore").contains("মেয়ে কণ্ঠ"))
    }

    @Test fun audioRouteAndLoopbackLogic() {
        assertEquals(AudioOutputMode.AUTO, AudioRouteLogic.fromPref(null))
        assertEquals(AudioOutputMode.LOOPBACK, AudioRouteLogic.fromPref("LOOPBACK"))
        assertEquals(AudioOutputMode.SPEAKER, AudioRouteLogic.fromPref("SPEAKER"))

        assertEquals(TargetCallRoute.WIRED_LOOPBACK, AudioRouteLogic.targetRoute(AudioOutputMode.AUTO, true))
        assertEquals(TargetCallRoute.SPEAKER, AudioRouteLogic.targetRoute(AudioOutputMode.AUTO, false))
        assertEquals(TargetCallRoute.WIRED_LOOPBACK, AudioRouteLogic.targetRoute(AudioOutputMode.LOOPBACK, true))
        assertEquals(TargetCallRoute.SPEAKER, AudioRouteLogic.targetRoute(AudioOutputMode.LOOPBACK, false))
        assertEquals(TargetCallRoute.SPEAKER, AudioRouteLogic.targetRoute(AudioOutputMode.SPEAKER, true))

        assertEquals(100, AudioRouteLogic.effectiveMediaPercent(TargetCallRoute.SPEAKER, 60))
        assertEquals(80, AudioRouteLogic.effectiveMediaPercent(TargetCallRoute.WIRED_LOOPBACK, 80))
        assertEquals(25, AudioRouteLogic.effectiveMediaPercent(TargetCallRoute.WIRED_LOOPBACK, 5))

        assertTrue(AudioRouteLogic.effectiveBoost(TargetCallRoute.SPEAKER, speakerBoost = true, loopbackBoost = false))
        assertTrue(!AudioRouteLogic.effectiveBoost(TargetCallRoute.WIRED_LOOPBACK, speakerBoost = true, loopbackBoost = false))
        assertTrue(AudioRouteLogic.effectiveBoost(TargetCallRoute.WIRED_LOOPBACK, speakerBoost = false, loopbackBoost = true))

        assertTrue(!AudioRouteLogic.evaluateLoopbackTestPeak(2).first)
        val weak = AudioRouteLogic.evaluateLoopbackTestPeak(25)
        assertTrue(weak.first && weak.second.contains("দুর্বল"))
        val strong = AudioRouteLogic.evaluateLoopbackTestPeak(55)
        assertTrue(strong.first && strong.second.contains("পরিষ্কার"))
        val loud = AudioRouteLogic.evaluateLoopbackTestPeak(96)
        assertTrue(loud.first && loud.second.contains("জোরে"))

        assertTrue(AudioRouteLogic.clarityBandGainMb(100) < 0)
        assertTrue(AudioRouteLogic.clarityBandGainMb(230) > 0)
        assertTrue(AudioRouteLogic.clarityBandGainMb(1000) > 0)
        assertTrue(AudioRouteLogic.clarityBandGainMb(3000) > 0)
        assertEquals(0, AudioRouteLogic.clarityBandGainMb(4200))
        assertTrue(AudioRouteLogic.clarityBandGainMb(8000) < 0)

        assertEquals(800, AudioRouteLogic.effectiveBoostGainMb(TargetCallRoute.SPEAKER, 800))
        assertEquals(1100, AudioRouteLogic.effectiveBoostGainMb(TargetCallRoute.WIRED_LOOPBACK, 800))
        assertEquals(0, AudioRouteLogic.effectiveBoostGainMb(TargetCallRoute.WIRED_LOOPBACK, 800, -5))
        assertEquals(1500, AudioRouteLogic.effectiveBoostGainMb(TargetCallRoute.WIRED_LOOPBACK, 800, 22))
        assertEquals(1400, AudioRouteLogic.effectiveBoostGainMb(TargetCallRoute.WIRED_LOOPBACK, 800, 14))
        assertEquals(800, AudioRouteLogic.effectiveBoostGainMb(TargetCallRoute.SPEAKER, 800, 15))
        assertTrue(AudioRouteLogic.boostLevelWarningBn(0).contains("বন্ধ"))
        assertTrue(AudioRouteLogic.boostLevelWarningBn(8).contains("নিরাপদ"))
        assertTrue(AudioRouteLogic.boostLevelWarningBn(12).contains("জোরালো"))
        assertTrue(AudioRouteLogic.boostLevelWarningBn(15).contains("সর্বোচ্চ"))
    }

    @Test fun infobipClientHelpers() {
        // Host pinning: strictly https://*.api.infobip.com
        assertEquals("https://4kp1l8.api.infobip.com", InfobipClient.normalizeBaseUrl("4kp1l8.api.infobip.com/"))
        assertEquals("https://4kp1l8.api.infobip.com", InfobipClient.normalizeBaseUrl("https://4kp1l8.api.infobip.com/tts/3"))
        assertEquals(null, InfobipClient.normalizeBaseUrl("https://api.infobip.com"))
        assertEquals(null, InfobipClient.normalizeBaseUrl("https://evil.com"))
        assertEquals(null, InfobipClient.normalizeBaseUrl("https://4kp1l8.api.infobip.com.evil.com"))
        assertEquals(null, InfobipClient.normalizeBaseUrl("http://4kp1l8.api.infobip.com"))
        assertEquals(null, InfobipClient.normalizeBaseUrl("https://user@4kp1l8.api.infobip.com"))
        assertEquals(null, InfobipClient.normalizeBaseUrl("   "))

        // Strict BD mobile normalization (Bangla digits, +, 01, 8801)
        assertEquals("8801712345678", InfobipClient.normalizeBdMobile("01712-345 678"))
        assertEquals("8801712345678", InfobipClient.normalizeBdMobile("০১৭১২-৩৪৫৬৭৮"))
        assertEquals("8801636410157", InfobipClient.normalizeBdMobile("+8801636410157"))
        assertEquals("8801636410157", InfobipClient.normalizeBdMobile("008801636410157"))
        assertEquals(null, InfobipClient.normalizeBdMobile("8801112345678")) // invalid operator 11
        assertEquals(null, InfobipClient.normalizeBdMobile("442032864231"))  // non-BD
        assertEquals(null, InfobipClient.normalizeBdMobile("1234"))
        assertEquals(null, InfobipClient.normalizeBdMobile(""))

        // Optional From normalization
        assertEquals("", InfobipClient.normalizeOptionalFrom("   "))
        assertEquals("8801636410157", InfobipClient.normalizeOptionalFrom("01636410157"))
        assertEquals("8801636410157", InfobipClient.normalizeOptionalFrom("০১৬৩৬৪১০১৫৭"))
        assertEquals(null, InfobipClient.normalizeOptionalFrom("12"))

        // Language normalization
        assertEquals("bn", InfobipClient.normalizeLanguage("bn-BD"))
        assertEquals("bn", InfobipClient.normalizeLanguage("bn-IN"))
        assertEquals("bn", InfobipClient.normalizeLanguage(""))
        assertEquals("en", InfobipClient.normalizeLanguage("en"))

        // Payload builder guard: never emits destinations:[{"to":""}]
        var emptyToFailed = false
        try {
            InfobipClient.buildVoicePayload(from = "", to = "", text = "হ্যালো", language = "bn")
        } catch (_: InfobipClient.InfobipError) {
            emptyToFailed = true
        }
        assertTrue(emptyToFailed)

        // Full validation errors (>120 chars, >2 entries) preserved + secret redacted
        val fakeKey = "test-secret-token-xyz-987654321"
        val longBody = """{"requestError":{"serviceException":{"text":"Invalid request for App $fakeKey","validationErrors":{"messages[0].destinations":"must not be empty","messages[0].text":"text field contains unsupported characters that exceed normal length for verification testing","messages[0].language":"unsupported locale format provided by client"}}}}"""
        var errMsg = ""
        try {
            InfobipClient.parseResponse(400, longBody, fakeKey)
        } catch (e: InfobipClient.InfobipError) {
            errMsg = e.message.orEmpty()
        }
        assertTrue(errMsg.contains(" — "))
        assertTrue(errMsg.contains("messages[0].destinations: must not be empty"))
        assertTrue(errMsg.contains("messages[0].language: unsupported locale format provided by client"))
        assertTrue(errMsg.length > 160)
        assertTrue(!errMsg.contains(fakeKey))
        assertTrue(errMsg.contains("[REDACTED]"))

        // 2xx with per-message REJECTED status must throw InfobipError with HTTP code
        var rejectedThrew = false
        try {
            InfobipClient.parseResponse(
                200,
                """{"messages":[{"to":"8801636410157","messageId":"mid-r","status":{"groupName":"REJECTED","name":"REJECTED_DESTINATION","description":"Destination not allowed on trial"}}]}"""
            )
        } catch (e: InfobipClient.InfobipError) {
            val m = e.message.orEmpty()
            rejectedThrew = m.contains("HTTP 200") && m.contains("REJECTED_DESTINATION")
        }
        assertTrue(rejectedThrew)

        // HTTP 404 must explicitly show HTTP 404 + Infobip detail (never hide HTTP code as Base URL only)
        var err404 = ""
        try {
            InfobipClient.parseResponse(
                404,
                """{"requestError":{"serviceException":{"text":"Resource not found on server"}}}"""
            )
        } catch (e: InfobipClient.InfobipError) {
            err404 = e.message.orEmpty()
        }
        assertTrue(err404.contains("HTTP 404"))
        assertTrue(err404.contains("Resource not found on server"))
        assertTrue(!err404.contains("Base URL ঠিক নয়"))

        // Public audio URL validation
        assertTrue(InfobipClient.isValidPublicAudioUrl("https://litterbox.catbox.moe/abc123.m4a"))
        assertTrue(!InfobipClient.isValidPublicAudioUrl("http://litterbox.catbox.moe/abc123.m4a"))
        assertTrue(!InfobipClient.isValidPublicAudioUrl("https://user@example.com/a.mp3"))
        assertTrue(!InfobipClient.isValidPublicAudioUrl("https://"))

        // Legacy Calls API cached config ID cleanup
        val fakePrefs = mutableMapOf("infobipCallsConfigId" to "old-broken-id", "infobipTo" to "8801636410157")
        val cleared = InfobipClient.clearLegacyCallsConfig(
            hasKey = { fakePrefs.containsKey(it) },
            removeKey = { fakePrefs.remove(it) }
        )
        assertTrue(cleared)
        assertTrue(!fakePrefs.containsKey("infobipCallsConfigId"))
        assertEquals("8801636410157", fakePrefs["infobipTo"])
        assertTrue(!InfobipClient.clearLegacyCallsConfig({ fakePrefs.containsKey(it) }, { fakePrefs.remove(it) }))
    }

    @Test fun infobipFakeTransportIntegration() {
        var capturedUrl = ""
        var capturedAuth = ""
        var capturedBody = ""
        var callCount = 0
        val okTransport = InfobipClient.HttpTransport { url, auth, body ->
            callCount++
            capturedUrl = url
            capturedAuth = auth
            capturedBody = body
            InfobipClient.HttpResp(
                200,
                """{"messages":[{"to":"8801636410157","messageId":"mid-ok","status":{"groupName":"PENDING","name":"PENDING_ACCEPTED","description":"Message accepted"}}]}"""
            )
        }

        // 1. Optional blank From + Bangla-digit To + legacy bn-BD -> proven shape (language "bn", no voice, no from, no retry by default)
        val fakeKey = "dummy-key-for-unit-test-only"
        val res = InfobipClient.sendVoiceCall(
            baseUrlRaw = "4kp1l8.api.infobip.com",
            apiKey = fakeKey,
            fromRaw = "",
            toRaw = "০১৬৩৬৪১০১৫৭",
            text = "হ্যালো টেস্ট",
            language = "bn-BD",
            audioFileUrl = "",
            transport = okTransport
        )
        assertTrue(res.ok)
        assertEquals("mid-ok", res.messageId)
        assertEquals(1, callCount)
        assertEquals("https://4kp1l8.api.infobip.com/tts/3/advanced", capturedUrl)
        assertEquals("App $fakeKey", capturedAuth)
        val parsed = MiniJson.parse(capturedBody) as Map<*, *>
        val msgs = parsed["messages"] as List<*>
        val msg = msgs[0] as Map<*, *>
        val dests = msg["destinations"] as List<*>
        val dest0 = dests[0] as Map<*, *>
        assertEquals("8801636410157", dest0["to"])
        assertEquals("bn", msg["language"])
        assertEquals("হ্যালো টেস্ট", msg["text"])
        assertEquals(45, (msg["ringTimeout"] as Number).toInt())
        assertEquals(30, (msg["validityPeriod"] as Number).toInt())
        assertTrue(!msg.containsKey("retry"))
        assertTrue(!msg.containsKey("voice"))
        assertTrue(!msg.containsKey("from"))

        // 2. Filled optional From + retryEnabled=true -> ringTimeout 45, validityPeriod 30, retry 2/2/4
        InfobipClient.sendVoiceCall(
            baseUrlRaw = "https://4kp1l8.api.infobip.com",
            apiKey = fakeKey,
            fromRaw = "01636410157",
            toRaw = "8801636410157",
            text = "হ্যালো",
            language = "bn",
            retryConfig = InfobipClient.CallRetryConfig(retryEnabled = true),
            transport = okTransport
        )
        val msgWithRetry = ((MiniJson.parse(capturedBody) as Map<*, *>)["messages"] as List<*>)[0] as Map<*, *>
        assertEquals("8801636410157", msgWithRetry["from"])
        assertEquals(45, (msgWithRetry["ringTimeout"] as Number).toInt())
        assertEquals(30, (msgWithRetry["validityPeriod"] as Number).toInt())
        val retryObj = msgWithRetry["retry"] as Map<*, *>
        assertEquals(2, (retryObj["minPeriod"] as Number).toInt())
        assertEquals(2, (retryObj["maxPeriod"] as Number).toInt())
        assertEquals(4, (retryObj["maxCount"] as Number).toInt())

        // 3. Invalid host or invalid To fails BEFORE HTTP call is sent
        val beforeBad = callCount
        var badHostThrew = false
        try {
            InfobipClient.sendVoiceCall(
                baseUrlRaw = "https://example.com",
                apiKey = fakeKey,
                fromRaw = "",
                toRaw = "8801636410157",
                text = "test",
                transport = okTransport
            )
        } catch (_: InfobipClient.InfobipError) {
            badHostThrew = true
        }
        assertTrue(badHostThrew)
        var badToThrew = false
        try {
            InfobipClient.sendVoiceCall(
                baseUrlRaw = "https://4kp1l8.api.infobip.com",
                apiKey = fakeKey,
                fromRaw = "",
                toRaw = "12345",
                text = "test",
                transport = okTransport
            )
        } catch (_: InfobipClient.InfobipError) {
            badToThrew = true
        }
        assertTrue(badToThrew)
        assertEquals(beforeBad, callCount)
    }

    @Test fun infobipAudioFileUrlUploadIntegration() {
        assertEquals("audio/mpeg", InfobipClient.audioMimeType("voice.mp3"))
        assertEquals("audio/wav", InfobipClient.audioMimeType("reply.WAV"))
        assertEquals("audio/mp4", InfobipClient.audioMimeType("rec.m4a"))
        assertEquals("audio/ogg", InfobipClient.audioMimeType("clip.ogg"))
        assertEquals("audio/aac", InfobipClient.audioMimeType("clip.aac"))

        val tmpDir = java.io.File.createTempFile("ibaudio", "dir").apply {
            delete()
            mkdirs()
        }
        try {
            // m4a must be accepted for audioFileUrl flow
            val m4aFile = java.io.File(tmpDir, "customer_secret_name.m4a").apply {
                writeBytes(ByteArray(512) { 7 })
            }
            InfobipClient.validateAudioFile(m4aFile)

            val fakeKey = "dummy-infobip-key-never-uploaded"
            var uploadedFileName = ""
            var uploadedMime = ""
            var headCheckedUrl = ""
            var capturedInfobipUrl = ""
            var capturedInfobipAuth = ""
            var capturedInfobipBody = ""
            val steps = mutableListOf<String>()

            val fakeUploader = object : InfobipClient.TempAudioUploader {
                override fun uploadAndGetPublicUrl(
                    file: java.io.File,
                    unguessableName: String,
                    mimeType: String
                ): String {
                    uploadedFileName = unguessableName
                    uploadedMime = mimeType
                    assertTrue(!unguessableName.contains("customer_secret_name"))
                    assertTrue(unguessableName.endsWith(".m4a"))
                    return "https://litterbox.catbox.moe/rand987.m4a"
                }

                override fun verifyHeadOk(publicUrl: String): Boolean {
                    headCheckedUrl = publicUrl
                    return true
                }
            }
            val fakeTransport = InfobipClient.HttpTransport { url, auth, body ->
                capturedInfobipUrl = url
                capturedInfobipAuth = auth
                capturedInfobipBody = body
                InfobipClient.HttpResp(
                    200,
                    """{"messages":[{"to":"8801636410157","messageId":"mid-audio-1","status":{"groupName":"PENDING","name":"PENDING_ACCEPTED","description":"Accepted"}}]}"""
                )
            }

            val res = InfobipClient.uploadAndSendAudioCall(
                baseUrlRaw = "4kp1l8.api.infobip.com",
                apiKey = fakeKey,
                fromRaw = "",
                toRaw = "০১৬৩৬৪১০১৫৭",
                audioFile = m4aFile,
                retryConfig = InfobipClient.CallRetryConfig(retryEnabled = true),
                uploader = fakeUploader,
                transport = fakeTransport,
                onProgress = { steps.add(it) }
            )
            assertTrue(res.ok)
            assertEquals("mid-audio-1", res.messageId)
            assertEquals("https://litterbox.catbox.moe/rand987.m4a", res.audioFileUrl)
            assertEquals("audio/mp4", uploadedMime)
            assertTrue(uploadedFileName.endsWith(".m4a") && uploadedFileName.length > 20)
            assertEquals("https://litterbox.catbox.moe/rand987.m4a", headCheckedUrl)
            assertEquals("https://4kp1l8.api.infobip.com/tts/3/advanced", capturedInfobipUrl)
            assertEquals("App $fakeKey", capturedInfobipAuth)
            assertEquals(3, steps.size)

            val msg = ((MiniJson.parse(capturedInfobipBody) as Map<*, *>)["messages"] as List<*>)[0] as Map<*, *>
            val dest0 = (msg["destinations"] as List<*>)[0] as Map<*, *>
            assertEquals("8801636410157", dest0["to"])
            assertEquals("https://litterbox.catbox.moe/rand987.m4a", msg["audioFileUrl"])
            assertTrue(!msg.containsKey("text"))
            assertTrue(!msg.containsKey("language"))
            assertTrue(!msg.containsKey("voice"))
            assertTrue(!msg.containsKey("from"))
            assertEquals(45, (msg["ringTimeout"] as Number).toInt())
            assertEquals(30, (msg["validityPeriod"] as Number).toInt())
            assertEquals(4, ((msg["retry"] as Map<*, *>)["maxCount"] as Number).toInt())

            // Failed HEAD check must abort BEFORE calling Infobip
            var infobipCalls = 0
            val countTransport = InfobipClient.HttpTransport { _, _, _ ->
                infobipCalls++
                InfobipClient.HttpResp(200, "{}")
            }
            val badHeadUploader = object : InfobipClient.TempAudioUploader {
                override fun uploadAndGetPublicUrl(file: java.io.File, unguessableName: String, mimeType: String) =
                    "https://litterbox.catbox.moe/deadlink.m4a"
                override fun verifyHeadOk(publicUrl: String) = false
            }
            var headFailed = false
            try {
                InfobipClient.uploadAndSendAudioCall(
                    baseUrlRaw = "https://4kp1l8.api.infobip.com",
                    apiKey = fakeKey,
                    fromRaw = "",
                    toRaw = "8801636410157",
                    audioFile = m4aFile,
                    uploader = badHeadUploader,
                    transport = countTransport
                )
            } catch (e: InfobipClient.InfobipError) {
                headFailed = e.message.orEmpty().contains("HEAD")
            }
            assertTrue(headFailed)
            assertEquals(0, infobipCalls)

            // Exact 4 MB boundary (>= 4 MB) must fail BEFORE upload or Infobip call
            val fourMbFile = java.io.File(tmpDir, "limit.mp3").apply {
                writeBytes(ByteArray(4 * 1024 * 1024))
            }
            var uploadCalls = 0
            val countUploader = object : InfobipClient.TempAudioUploader {
                override fun uploadAndGetPublicUrl(file: java.io.File, unguessableName: String, mimeType: String): String {
                    uploadCalls++
                    return "https://litterbox.catbox.moe/x.mp3"
                }
                override fun verifyHeadOk(publicUrl: String) = true
            }
            var limitThrew = false
            try {
                InfobipClient.uploadAndSendAudioCall(
                    baseUrlRaw = "https://4kp1l8.api.infobip.com",
                    apiKey = fakeKey,
                    fromRaw = "",
                    toRaw = "8801636410157",
                    audioFile = fourMbFile,
                    uploader = countUploader,
                    transport = countTransport
                )
            } catch (e: InfobipClient.InfobipError) {
                limitThrew = e.message.orEmpty().contains("৪ MB")
            }
            assertTrue(limitThrew)
            assertEquals(0, uploadCalls)
            assertEquals(0, infobipCalls)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test fun infobipBulkCampaignIntegration() {
        val tmpDir = java.io.File.createTempFile("ibbulk", "dir").apply {
            delete()
            mkdirs()
        }
        try {
            val m4aFile = java.io.File(tmpDir, "campaign_clip.m4a").apply {
                writeBytes(ByteArray(320) { 3 })
            }
            val fakeKey = "dummy-bulk-infobip-secret-123"
            var uploadCount = 0
            var headCount = 0
            val capturedBodies = mutableListOf<String>()

            val uploader = object : InfobipClient.TempAudioUploader {
                override fun uploadAndGetPublicUrl(
                    file: java.io.File,
                    unguessableName: String,
                    mimeType: String
                ): String {
                    uploadCount++
                    assertTrue(!unguessableName.contains("campaign_clip"))
                    return "https://litterbox.catbox.moe/bulkclip99.m4a"
                }

                override fun verifyHeadOk(publicUrl: String): Boolean {
                    headCount++
                    return true
                }
            }

            var batchNo = 0
            val transport = InfobipClient.HttpTransport { url, auth, body ->
                batchNo++
                assertEquals("https://4kp1l8.api.infobip.com/tts/3/advanced", url)
                assertEquals("App $fakeKey", auth)
                capturedBodies.add(body)
                if (batchNo == 1) {
                    // Partial rejection inside 2xx response
                    InfobipClient.HttpResp(
                        200,
                        """{"messages":[
                            {"to":"8801711111111","messageId":"m-1","status":{"groupName":"PENDING","name":"PENDING_ACCEPTED","description":"Accepted"}},
                            {"to":"8801822222222","messageId":"m-2","status":{"groupName":"REJECTED","name":"REJECTED_DESTINATION","description":"Not verified"}}
                        ]}"""
                    )
                } else {
                    InfobipClient.HttpResp(
                        200,
                        """{"messages":[
                            {"to":"8801933333333","messageId":"m-3","status":{"groupName":"PENDING","name":"PENDING_ACCEPTED","description":"Accepted"}}
                        ]}"""
                    )
                }
            }

            val recipients = listOf(
                InfobipClient.BulkRecipient("রহিম", "01711111111"),
                InfobipClient.BulkRecipient("রহিম-ডুপ", "+8801711111111"), // duplicate -> skipped
                InfobipClient.BulkRecipient("ব্লকড", "01600000000"),       // DNC -> skipped
                InfobipClient.BulkRecipient("ভুল", "12345"),                // invalid -> skipped
                InfobipClient.BulkRecipient("করিম", "০১৮২২২২২২২২"),        // Bangla digits -> valid (rejected by mock)
                InfobipClient.BulkRecipient("সালমা", "8801933333333")       // batch 2 -> valid
            )
            val bulkRes = InfobipClient.sendBulkVoiceCampaign(
                baseUrlRaw = "4kp1l8.api.infobip.com",
                apiKey = fakeKey,
                fromRaw = "",
                recipients = recipients,
                audioFile = m4aFile,
                dncNumbers = setOf("+8801600000000"),
                retryConfig = InfobipClient.CallRetryConfig(retryEnabled = true),
                batchSize = 2,
                bulkId = "cmp-test",
                uploader = uploader,
                transport = transport
            )
            assertEquals(1, uploadCount) // uploaded ONCE and reused across both batches!
            assertEquals(1, headCount)
            assertEquals(2, capturedBodies.size)
            assertEquals(2, bulkRes.sentCount)
            assertEquals(1, bulkRes.rejectedCount)
            assertEquals(1, bulkRes.skippedInvalid)
            assertEquals(1, bulkRes.skippedDnc)
            assertTrue(!bulkRes.cancelled)
            assertEquals("https://litterbox.catbox.moe/bulkclip99.m4a", bulkRes.audioFileUrl)

            val b1 = MiniJson.parse(capturedBodies[0]) as Map<*, *>
            assertEquals("cmp-test-b1", b1["bulkId"])
            val m1 = (b1["messages"] as List<*>)[0] as Map<*, *>
            assertEquals("https://litterbox.catbox.moe/bulkclip99.m4a", m1["audioFileUrl"])
            assertTrue(!m1.containsKey("voice"))
            assertTrue(!m1.containsKey("from"))
            assertEquals(4, ((m1["retry"] as Map<*, *>)["maxCount"] as Number).toInt())

            // Personalized TTS bulk mode + cancellation after 1st batch
            val ttsBodies = mutableListOf<String>()
            var stopNow = false
            val ttsRes = InfobipClient.sendBulkVoiceCampaign(
                baseUrlRaw = "https://4kp1l8.api.infobip.com",
                apiKey = fakeKey,
                fromRaw = "",
                recipients = listOf(
                    InfobipClient.BulkRecipient("আলী", "01711111111"),
                    InfobipClient.BulkRecipient("মিনা", "01822222222")
                ),
                textTemplate = "আসসালামু আলাইকুম {name}",
                language = "bn-BD",
                batchSize = 1,
                transport = InfobipClient.HttpTransport { _, _, body ->
                    ttsBodies.add(body)
                    stopNow = true
                    InfobipClient.HttpResp(
                        200,
                        """{"messages":[{"to":"8801711111111","messageId":"t-1","status":{"groupName":"PENDING","name":"PENDING_ACCEPTED","description":"Accepted"}}]}"""
                    )
                },
                shouldStop = { stopNow }
            )
            assertTrue(ttsRes.cancelled)
            assertEquals(1, ttsBodies.size)
            assertEquals(1, ttsRes.sentCount)
            val tm0 = ((MiniJson.parse(ttsBodies[0]) as Map<*, *>)["messages"] as List<*>)[0] as Map<*, *>
            assertEquals("bn", tm0["language"])
            assertTrue(tm0["text"].toString().contains("আলী"))
            assertTrue(!tm0.containsKey("voice"))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test fun infobipLogsVipAndFollowUpIntegration() {
        // 1. Extract messageId from saved queue note
        assertEquals("mid-9988", InfobipClient.extractMessageId("Infobip গ্রহণ: PENDING_ACCEPTED · ID: mid-9988"))
        assertEquals(null, InfobipClient.extractMessageId("no id here"))

        // 2. VIP prioritization moves VIP numbers ahead without losing others
        val recs = listOf(
            InfobipClient.BulkRecipient("সাধারণ", "01711111111"),
            InfobipClient.BulkRecipient("ভিআইপি", "01822222222"),
            InfobipClient.BulkRecipient("অন্য", "01933333333")
        )
        val (ordered, vipCount) = InfobipClient.prioritizeVipRecipients(recs, setOf("+8801822222222"))
        assertEquals(1, vipCount)
        assertEquals("01822222222", ordered[0].phone)
        assertEquals(3, ordered.size)

        // 3. GET /tts/3/logs parses ANSWERED (+duration), NO_ANSWER, BUSY, REJECTED & redacts secret
        val fakeKey = "super-secret-logs-key-99999"
        var capturedUrl = ""
        val logs = InfobipClient.fetchVoiceLogs(
            baseUrlRaw = "4kp1l8.api.infobip.com",
            apiKey = fakeKey,
            messageIds = listOf("m-ans", "m-no", "m-busy", "m-rej"),
            getTransport = InfobipClient.GetTransport { url, auth ->
                capturedUrl = url
                assertEquals("App $fakeKey", auth)
                InfobipClient.HttpResp(
                    200,
                    """{"results":[
                        {"messageId":"m-ans","to":"8801711111111","voiceCall":{"duration":18,"answerTime":"2026-12-23T10:00:05Z"},"status":{"groupName":"DELIVERED","name":"DELIVERED_TO_HANDSET"},"error":{"name":"VOICE_ANSWERED","description":"Answered"}},
                        {"messageId":"m-no","to":"8801822222222","voiceCall":{"duration":0},"status":{"groupName":"UNDELIVERABLE","name":"UNDELIVERABLE_NOT_DELIVERED"},"error":{"name":"VOICE_NO_ANSWER","description":"No answer"}},
                        {"messageId":"m-busy","to":"8801933333333","voiceCall":{"duration":0},"status":{"groupName":"UNDELIVERABLE","name":"UNDELIVERABLE_NOT_DELIVERED"},"error":{"name":"VOICE_USER_BUSY","description":"User busy"}},
                        {"messageId":"m-rej","to":"8801644444444","voiceCall":{"duration":0},"status":{"groupName":"REJECTED","name":"REJECTED_DESTINATION"},"error":{"name":"REJECTED_DEST","description":"Blocked for $fakeKey"}}
                    ]}"""
                )
            }
        )
        assertTrue(capturedUrl.startsWith("https://4kp1l8.api.infobip.com/tts/3/logs?"))
        assertTrue(capturedUrl.contains("messageId=m-ans"))
        assertEquals(4, logs.size)

        assertEquals(EntryStatus.ANSWERED, logs[0].mappedStatus)
        assertEquals(18L, logs[0].durationSec)
        assertTrue(logs[0].summaryBn.contains("18 সেকেন্ড"))

        assertEquals(EntryStatus.NO_ANSWER, logs[1].mappedStatus)
        assertTrue(logs[1].summaryBn.contains("No Answer"))

        assertEquals(EntryStatus.BUSY, logs[2].mappedStatus)
        assertTrue(logs[2].summaryBn.contains("Busy"))

        assertEquals(EntryStatus.REJECTED, logs[3].mappedStatus)
        assertTrue(!logs[3].description.contains(fakeKey))
        assertTrue(logs[3].description.contains("[REDACTED]"))

        // 4. FollowUp logic works for unanswered Infobip entry
        val entry = QueueEntry(
            name = "করিম",
            phone = "+8801822222222",
            status = logs[1].mappedStatus,
            followUpAtMs = 1000L,
            followUpRoundsDone = 0
        )
        assertTrue(FollowUp.isDue(entry, nowMs = 2000L, maxRounds = 2, paused = false))

        // 5. Invalid host rejected BEFORE GET call
        var getHits = 0
        var badHostThrew = false
        try {
            InfobipClient.fetchVoiceLogs(
                baseUrlRaw = "https://evil.com",
                apiKey = fakeKey,
                getTransport = InfobipClient.GetTransport { _, _ -> getHits++; InfobipClient.HttpResp(200, "{}") }
            )
        } catch (_: InfobipClient.InfobipError) {
            badHostThrew = true
        }
        assertTrue(badHostThrew)
        assertEquals(0, getHits)
    }

    @Test
    fun infobipMultiVoiceBulkRotationIntegration() {
        val tmpDir = java.io.File.createTempFile("ib_multi_", "_dir").apply {
            delete()
            mkdirs()
        }
        try {
            val v1 = java.io.File(tmpDir, "voice_one.mp3").apply { writeBytes(ByteArray(256) { 1 }) }
            val v2 = java.io.File(tmpDir, "voice_two.m4a").apply { writeBytes(ByteArray(256) { 2 }) }
            val bad = java.io.File(tmpDir, "too_big.mp3").apply { writeBytes(ByteArray(4 * 1024 * 1024)) }

            val uploadedFiles = mutableListOf<String>()
            var capturedBody = ""
            val uploader = object : InfobipClient.TempAudioUploader {
                override fun uploadAndGetPublicUrl(
                    file: java.io.File,
                    unguessableName: String,
                    mimeType: String
                ): String {
                    uploadedFiles.add(file.name)
                    return if (file.name == "voice_one.mp3") {
                        "https://litterbox.catbox.moe/one111.mp3"
                    } else {
                        "https://litterbox.catbox.moe/two222.m4a"
                    }
                }
                override fun verifyHeadOk(publicUrl: String) = true
            }
            val transport = InfobipClient.HttpTransport { _, _, body ->
                capturedBody = body
                InfobipClient.HttpResp(
                    200,
                    """{"messages":[
                        {"to":"8801711111111","messageId":"m1","status":{"groupName":"PENDING","name":"PENDING_ACCEPTED","description":"ok"}},
                        {"to":"8801822222222","messageId":"m2","status":{"groupName":"PENDING","name":"PENDING_ACCEPTED","description":"ok"}},
                        {"to":"8801933333333","messageId":"m3","status":{"groupName":"PENDING","name":"PENDING_ACCEPTED","description":"ok"}}
                    ]}"""
                )
            }

            val recipients = listOf(
                InfobipClient.BulkRecipient("A", "01711111111"),
                InfobipClient.BulkRecipient("B", "01822222222"),
                InfobipClient.BulkRecipient("C", "01933333333")
            )
            val result = InfobipClient.sendBulkVoiceCampaign(
                baseUrlRaw = "https://4kp1l8.api.infobip.com",
                apiKey = "dummy-key-multi-test",
                fromRaw = "",
                recipients = recipients,
                audioFiles = listOf(v1, v2),
                uploader = uploader,
                transport = transport
            )
            assertEquals(listOf("voice_one.mp3", "voice_two.m4a"), uploadedFiles)
            assertEquals(2, result.audioFileUrls.size)
            assertEquals(3, result.sentCount)

            val msgs = (MiniJson.parse(capturedBody) as Map<*, *>)["messages"] as List<*>
            assertEquals("https://litterbox.catbox.moe/one111.mp3", (msgs[0] as Map<*, *>)["audioFileUrl"])
            assertEquals("https://litterbox.catbox.moe/two222.m4a", (msgs[1] as Map<*, *>)["audioFileUrl"])
            assertEquals("https://litterbox.catbox.moe/one111.mp3", (msgs[2] as Map<*, *>)["audioFileUrl"])

            // Validation failure on 2nd voice file must abort BEFORE any upload
            uploadedFiles.clear()
            var threw = false
            try {
                InfobipClient.sendBulkVoiceCampaign(
                    baseUrlRaw = "https://4kp1l8.api.infobip.com",
                    apiKey = "dummy-key-multi-test",
                    fromRaw = "",
                    recipients = recipients,
                    audioFiles = listOf(v1, bad),
                    uploader = uploader,
                    transport = transport
                )
            } catch (_: InfobipClient.InfobipError) {
                threw = true
            }
            assertTrue(threw)
            assertEquals(0, uploadedFiles.size)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun cloudProvidersIntegration() {
        var lastUrl = ""
        var lastCt = ""
        var lastHeaders = emptyMap<String, String>()
        var lastBody = ""
        val transport = ProviderTransport { url, ct, headers, body ->
            lastUrl = url
            lastCt = ct
            lastHeaders = headers
            lastBody = body
            ProviderHttpResp(201, """{"sid":"CA123","callId":"sc-99","uuid":"vn-77","id":"mb-55","status":"queued"}""")
        }

        // 1. Twilio: inline TwiML <Say> XML escaping + Basic auth + form encoding
        val twRes = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.TWILIO,
                url = "https://api.twilio.com",
                accountId = "AC1234567890abcdef1234567890",
                secret = "dummy-twilio-token",
                from = "+14155550100",
                to = "01711111111",
                text = "A & B <test>",
                language = "bn"
            ),
            transport
        )
        assertTrue(twRes.ok)
        assertEquals("CA123", twRes.callId)
        assertEquals("https://api.twilio.com/2010-04-01/Accounts/AC1234567890abcdef1234567890/Calls.json", lastUrl)
        assertEquals("application/x-www-form-urlencoded", lastCt)
        assertTrue(lastHeaders["Authorization"].orEmpty().startsWith("Basic "))
        assertTrue(lastBody.contains("Twiml="))
        assertTrue(java.net.URLDecoder.decode(lastBody, "UTF-8").contains("A &amp; B &lt;test&gt;"))

        // 2. ClickSend: JSON TTS + rejects audioFileUrl
        val csRes = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.CLICKSEND,
                url = CloudVoiceProvider.CLICKSEND.defaultUrl,
                accountId = "demo_user",
                secret = "dummy-cs-key",
                to = "01822222222",
                text = "Hello ClickSend",
                language = "en"
            ),
            transport
        )
        assertTrue(csRes.ok)
        assertEquals("application/json", lastCt)
        assertTrue(lastBody.contains("\"Hello ClickSend\""))
        var csAudioRejected = false
        try {
            VoiceProviders.sendCall(
                ProviderRequest(
                    provider = CloudVoiceProvider.CLICKSEND,
                    url = CloudVoiceProvider.CLICKSEND.defaultUrl,
                    accountId = "demo_user",
                    secret = "dummy-cs-key",
                    to = "01822222222",
                    audioFileUrl = "https://litterbox.catbox.moe/a.mp3"
                ),
                transport
            )
        } catch (_: IllegalArgumentException) {
            csAudioRejected = true
        }
        assertTrue(csAudioRejected)

        // 3. MessageBird: AccessKey + inline callFlow play
        val mbRes = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.MESSAGEBIRD,
                url = CloudVoiceProvider.MESSAGEBIRD.defaultUrl,
                secret = "dummy-mb-access-key",
                from = "+442079460958",
                to = "01933333333",
                audioFileUrl = "https://litterbox.catbox.moe/v.mp3"
            ),
            transport
        )
        assertTrue(mbRes.ok)
        assertEquals("AccessKey dummy-mb-access-key", lastHeaders["Authorization"])
        assertTrue(lastBody.contains("\"action\":\"play\""))

        // 4. Sinch: regional host allowed + customCallout playFiles + 1 MB limit enforced
        val scRes = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.SINCH,
                url = "https://calling-apse1.api.sinch.com/calling/v1/callouts",
                accountId = "sinch-app-key",
                secret = "sinch-app-secret",
                from = "+14155550101",
                to = "01644444444",
                audioFileUrl = "https://litterbox.catbox.moe/v.wav"
            ),
            transport
        )
        assertTrue(scRes.ok)
        assertTrue(lastBody.contains("\"method\":\"customCallout\""))
        assertTrue(lastBody.contains("\"playFiles\""))
        val bigTmp = java.io.File.createTempFile("sinch_big_", ".mp3").apply { writeBytes(ByteArray(1024 * 1024 + 10)) }
        var sinchTooBig = false
        try {
            VoiceProviders.validateAudioForProvider(CloudVoiceProvider.SINCH, bigTmp)
        } catch (_: IllegalArgumentException) {
            sinchTooBig = true
        } finally {
            bigTmp.delete()
        }
        assertTrue(sinchTooBig)

        // 5. Vonage: Bearer JWT + inline ncco stream
        val vnRes = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.VONAGE,
                url = CloudVoiceProvider.VONAGE.defaultUrl,
                secret = "dummy-vonage-jwt-token",
                from = "+14155550102",
                to = "01555555555",
                audioFileUrl = "https://litterbox.catbox.moe/v.mp3"
            ),
            transport
        )
        assertTrue(vnRes.ok)
        assertEquals("Bearer dummy-vonage-jwt-token", lastHeaders["Authorization"])
        assertTrue(lastBody.contains("\"action\":\"stream\""))

        // 6. Custom REST: SSRF protection + safe JSON escaping
        assertTrue(VoiceProviders.validateSafePublicHttpsUrl("http://example.com/call") == null)
        assertTrue(VoiceProviders.validateSafePublicHttpsUrl("https://localhost/call") == null)
        assertTrue(VoiceProviders.validateSafePublicHttpsUrl("https://127.0.0.1/call") == null)
        assertTrue(VoiceProviders.validateSafePublicHttpsUrl("https://192.168.1.5/call") == null)
        assertTrue(VoiceProviders.validateSafePublicHttpsUrl("https://10.0.0.1/call") == null)
        assertTrue(VoiceProviders.validateSafePublicHttpsUrl("https://hooks.example.com/voice") != null)

        val custRes = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.CUSTOM,
                url = "https://hooks.example.com/voice",
                secret = "my-custom-secret",
                from = "8801700000000",
                to = "01712345678",
                name = "করিম \"ভিআইপি\"",
                text = "লাইন১\nলাইন২",
                customAuth = CustomAuthType.X_API_KEY,
                customHeaderName = "X-Auth-Token"
            ),
            transport
        )
        assertTrue(custRes.ok)
        assertEquals("my-custom-secret", lastHeaders["X-Auth-Token"])
        val parsedCustom = MiniJson.parse(lastBody) as Map<*, *>
        assertEquals("8801712345678", parsedCustom["to"])
        assertEquals("করিম \"ভিআইপি\"", parsedCustom["name"])
        assertEquals("লাইন১\nলাইন২", parsedCustom["text"])

        // 7. Secret redaction on error response
        var errMsg = ""
        try {
            VoiceProviders.parseResponse(
                CloudVoiceProvider.VONAGE, 401,
                """{"message":"Invalid token super-secret-xyz-123"}""",
                "", "super-secret-xyz-123"
            )
        } catch (e: Exception) {
            errMsg = e.message.orEmpty()
        }
        assertTrue(errMsg.contains("HTTP 401"))
        assertTrue(!errMsg.contains("super-secret-xyz-123"))
    }

    @Test
    fun bangladeshLowCostProvidersIntegration() {
        var lastUrl = ""
        var lastCt = ""
        var lastHeaders = emptyMap<String, String>()
        var lastBody = ""

        val okTransport = ProviderTransport { url, ct, headers, body ->
            lastUrl = url
            lastCt = ct
            lastHeaders = headers
            lastBody = body
            when {
                url.contains("awajdigital.com") -> ProviderHttpResp(
                    202,
                    """{"success":true,"data":{"broadcast_id":"awaj-901","status":"QUEUED"}}"""
                )
                url.contains("moceanapi.com") -> ProviderHttpResp(
                    200,
                    """{"calls":[{"status":0,"session_uuid":"sess-1","call_uuid":"mc-777","to":"8801712345678"}]}"""
                )
                else -> ProviderHttpResp(200, """{"request_id":"bd-cust-1","status":"OK"}""")
            }
        }

        // 1a. AwajDigital audioFileUrl -> POST /api/broadcasts/direct with 01... local format
        val awajAudio = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.AWAJDIGITAL,
                url = "https://api.awajdigital.com/api",
                secret = "awaj-secret-token",
                to = "+8801712345678",
                audioFileUrl = "https://litterbox.catbox.moe/voice123.mp3"
            ),
            okTransport
        )
        assertTrue(awajAudio.ok)
        assertEquals("awaj-901", awajAudio.callId)
        assertEquals("https://api.awajdigital.com/api/broadcasts/direct", lastUrl)
        assertEquals("application/json", lastCt)
        assertEquals("Bearer awaj-secret-token", lastHeaders["Authorization"])
        val awajAudioMap = MiniJson.parse(lastBody) as Map<*, *>
        assertEquals(listOf("01712345678"), awajAudioMap["phoneNumbers"])
        assertEquals(listOf("https://litterbox.catbox.moe/voice123.mp3"), awajAudioMap["voices"])

        // 1b. AwajDigital Bangla TTS -> POST /api/broadcasts/direct-tts
        val awajTts = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.AWAJDIGITAL,
                url = CloudVoiceProvider.AWAJDIGITAL.defaultUrl,
                secret = "awaj-secret-token",
                from = "09612000111",
                to = "০১৮২২২২২২২২",
                text = "আসসালামু আলাইকুম, অর্ডার কনফার্মেশন কল।"
            ),
            okTransport
        )
        assertTrue(awajTts.ok)
        assertEquals("https://api.awajdigital.com/api/broadcasts/direct-tts", lastUrl)
        val awajTtsMap = MiniJson.parse(lastBody) as Map<*, *>
        assertEquals(listOf("01822222222"), awajTtsMap["to"])
        assertEquals("09612000111", awajTtsMap["from"])
        assertEquals("আসসালামু আলাইকুম, অর্ডার কনফার্মেশন কল।", awajTtsMap["text"])

        // 1c. AwajDigital host pinning blocks non-awajdigital URLs
        var awajHostBlocked = false
        try {
            VoiceProviders.sendCall(
                ProviderRequest(
                    provider = CloudVoiceProvider.AWAJDIGITAL,
                    url = "https://evil.example.com/api",
                    secret = "awaj-secret-token",
                    to = "01712345678",
                    text = "hello"
                ),
                okTransport
            )
        } catch (_: IllegalArgumentException) {
            awajHostBlocked = true
        }
        assertTrue(awajHostBlocked)

        // 2a. MoceanAPI play audioFileUrl + Bearer token + call_uuid parsing
        val moceanPlay = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.MOCEAN,
                url = "https://rest.moceanapi.com",
                secret = "mocean-bearer-tok",
                to = "01712345678",
                audioFileUrl = "https://litterbox.catbox.moe/m1.mp3"
            ),
            okTransport
        )
        assertTrue(moceanPlay.ok)
        assertEquals("mc-777", moceanPlay.callId)
        assertEquals("ACCEPTED", moceanPlay.statusName)
        assertEquals("https://rest.moceanapi.com/rest/2/voice/dial", lastUrl)
        assertEquals("application/x-www-form-urlencoded", lastCt)
        assertEquals("Bearer mocean-bearer-tok", lastHeaders["Authorization"])
        val decodedPlay = java.net.URLDecoder.decode(lastBody, "UTF-8")
        assertTrue(decodedPlay.contains("mocean-to=8801712345678"))
        assertTrue(decodedPlay.contains("\"action\":\"play\""))

        // 2b. MoceanAPI say TTS
        VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.MOCEAN,
                url = CloudVoiceProvider.MOCEAN.defaultUrl,
                secret = "mocean-bearer-tok",
                to = "01933333333",
                text = "আপনার পার্সেল রেডি",
                language = "bn"
            ),
            okTransport
        )
        val decodedSay = java.net.URLDecoder.decode(lastBody, "UTF-8")
        assertTrue(decodedSay.contains("\"action\":\"say\""))
        assertTrue(decodedSay.contains("\"language\":\"bn-IN\""))

        // 2c. MoceanAPI HTTP-200 error payload must throw & redact secret
        var moceanErr = ""
        try {
            VoiceProviders.parseResponse(
                CloudVoiceProvider.MOCEAN,
                200,
                """{"status":1,"err_msg":"Authorization failed for mocean-secret-999"}""",
                "",
                "mocean-secret-999"
            )
        } catch (e: IllegalStateException) {
            moceanErr = e.message.orEmpty()
        }
        assertTrue(moceanErr.contains("Authorization failed"))
        assertTrue(!moceanErr.contains("mocean-secret-999"))

        // 3. Custom BD panel body preset expands {{to01}}, {{accountId}}, {{apiKey}} safely
        val bdPreset = VoiceProviders.CUSTOM_PRESETS.first { it.id == "bd_panel_body" }
        val custBdRes = VoiceProviders.sendCall(
            ProviderRequest(
                provider = CloudVoiceProvider.CUSTOM,
                url = "https://panel.bdgateway.example.com/api/voice",
                accountId = "shop_user_1",
                secret = "bd-panel-key-77",
                to = "8801712345678",
                text = "হ্যালো বিডি",
                customAuth = bdPreset.authType,
                customJsonTemplate = bdPreset.template
            ),
            okTransport
        )
        assertTrue(custBdRes.ok)
        assertEquals("bd-cust-1", custBdRes.callId)
        val parsedBd = MiniJson.parse(lastBody) as Map<*, *>
        assertEquals("01712345678", parsedBd["mobile"])
        assertEquals("shop_user_1", parsedBd["userName"])
        assertEquals("bd-panel-key-77", parsedBd["apiKey"])
    }

    @Test
    fun infobipStatusAuditFixesAndExpiry() {
        // 1. PENDING_ACCEPTED must NEVER be marked delivered or show ✅
        val pendingRes = InfobipClient.parseResponse(
            200,
            """{"messages":[{"to":"8801712345678","messageId":"mid-p1","status":{"groupId":1,"groupName":"PENDING","id":26,"name":"PENDING_ACCEPTED","description":"Message accepted"}}]}"""
        )
        assertTrue(pendingRes.ok)
        assertTrue(!pendingRes.isDelivered)
        assertTrue(!pendingRes.isTerminal)
        assertEquals("PENDING", pendingRes.groupName)
        val pendingUi = InfobipClient.formatSingleCallPendingBn(pendingRes.statusName, pendingRes.messageId, pendingRes.description)
        assertTrue(pendingUi.contains("Queue-তে আছে"))
        assertTrue(!pendingUi.contains("✅"))

        // 2. REJECTED_NOT_ENOUGH_CREDITS (#10200) shows clear Bengali credit error
        var creditMsg200 = ""
        try {
            InfobipClient.parseResponse(
                200,
                """{"messages":[{"to":"8801712345678","messageId":"mid-cred","status":{"groupId":5,"groupName":"REJECTED","id":10200,"name":"REJECTED_NOT_ENOUGH_CREDITS","description":"Not enough credits"}}]}"""
            )
        } catch (e: InfobipClient.InfobipError) {
            creditMsg200 = e.message.orEmpty()
        }
        assertTrue(creditMsg200.contains("Balance/credit নেই, তাই Infobip কল পাঠায়নি"))
        assertTrue(creditMsg200.contains("#10200"))

        var creditMsgLog = ""
        val credLogs = InfobipClient.parseVoiceLogs(
            200,
            """{"results":[{"messageId":"mid-cred-log","to":"8801712345678","status":{"groupName":"REJECTED","id":5,"name":"REJECTED_NOT_ENOUGH_CREDITS"},"error":{"id":10200,"name":"EC_NOT_ENOUGH_CREDITS","description":"Not enough credits"}}]}"""
        )
        assertEquals(1, credLogs.size)
        assertTrue(credLogs[0].isTerminal)
        assertTrue(!credLogs[0].isDelivered)
        assertEquals(10200, credLogs[0].errorId)
        assertEquals(EntryStatus.REJECTED, credLogs[0].mappedStatus)
        creditMsgLog = credLogs[0].summaryBn
        assertTrue(creditMsgLog.contains("Balance/credit নেই, তাই Infobip কল পাঠায়নি"))
        assertTrue(creditMsgLog.contains("#10200"))
        assertTrue(!InfobipClient.formatSingleCallTerminalStatusBn(credLogs[0]).contains("✅"))

        // 3. Numeric error IDs 10400, 10401 + validationErrors preserved in non-2xx /tts/3/logs
        var logErr10400 = ""
        try {
            InfobipClient.parseVoiceLogs(
                400,
                """{"requestError":{"serviceException":{"messageId":"BAD_REQUEST","id":10400,"text":"Invalid query parameters","validationErrors":{"messageId":"invalid uuid","limit":"must be <= 1000"}}}}"""
            )
        } catch (e: InfobipClient.InfobipError) {
            logErr10400 = e.message.orEmpty()
        }
        assertTrue(logErr10400.contains("HTTP 400"))
        assertTrue(logErr10400.contains("#10400"))
        assertTrue(logErr10400.contains("messageId: invalid uuid"))
        assertTrue(logErr10400.contains("limit: must be <= 1000"))

        var err10401 = ""
        try {
            InfobipClient.parseResponse(
                400,
                """{"requestError":{"serviceException":{"messageId":"REQUEST_ERROR","errorCode":10401,"text":"Malformed payload"}}}"""
            )
        } catch (e: InfobipClient.InfobipError) {
            err10401 = e.message.orEmpty()
        }
        assertTrue(err10401.contains("#10401"))

        // 4. DELIVERED with NO_ERROR must mark isDelivered=true and answered (not broken by "NO_ERROR".contains("ERROR"))
        val deliveredLogs = InfobipClient.parseVoiceLogs(
            200,
            """{"results":[{"messageId":"mid-deliv","to":"8801712345678","voiceCall":{"duration":0},"status":{"groupName":"DELIVERED","name":"DELIVERED_TO_HANDSET"},"error":{"id":0,"name":"NO_ERROR","description":"No error"}}]}"""
        )
        assertEquals(EntryStatus.ANSWERED, deliveredLogs[0].mappedStatus)
        assertTrue(deliveredLogs[0].isDelivered)
        assertTrue(deliveredLogs[0].isTerminal)
        assertTrue(InfobipClient.formatSingleCallTerminalStatusBn(deliveredLogs[0]).startsWith("✅"))

        // 5. Audio URL expiry blocks stale direct URL & triggers fresh re-upload when < 5 min left
        val tmpDir = java.io.File.createTempFile("ibaudit", "dir").apply { delete(); mkdirs() }
        try {
            val wavFile = java.io.File(tmpDir, "voice_mono.wav").apply { writeBytes(ByteArray(2048) { 5 }) }
            val sig = InfobipClient.fileSignature(wavFile)
            val now = 1_700_000_000_000L
            var apiHits = 0
            val okTransport = InfobipClient.HttpTransport { _, _, body ->
                apiHits++
                val msg = ((MiniJson.parse(body) as Map<*, *>)["messages"] as List<*>)[0] as Map<*, *>
                InfobipClient.HttpResp(
                    200,
                    """{"messages":[{"to":"8801712345678","messageId":"mid-$apiHits","status":{"groupName":"PENDING","name":"PENDING_ACCEPTED","description":"ok"}}]}"""
                )
            }

            // 5a. Direct expired URL (< 5 min left) blocked BEFORE HTTP call
            var expiredBlocked = false
            try {
                InfobipClient.sendVoiceCall(
                    baseUrlRaw = "https://4kp1l8.api.infobip.com",
                    apiKey = "dummy-key-audit",
                    fromRaw = "",
                    toRaw = "01712345678",
                    text = "",
                    audioFileUrl = "https://litterbox.catbox.moe/old.wav",
                    audioExpiresAtMs = now + 4 * 60_000L, // only 4m left (< 5m buffer)
                    nowMs = now,
                    transport = okTransport
                )
            } catch (e: InfobipClient.InfobipError) {
                expiredBlocked = e.message.orEmpty().contains("মেয়াদ")
            }
            assertTrue(expiredBlocked)
            assertEquals(0, apiHits)

            // 5b. Remote probe rejects text/html Content-Type and >=4MB Content-Length before call
            var htmlBlocked = false
            try {
                InfobipClient.sendVoiceCall(
                    baseUrlRaw = "https://4kp1l8.api.infobip.com",
                    apiKey = "dummy-key-audit",
                    fromRaw = "",
                    toRaw = "01712345678",
                    text = "",
                    audioFileUrl = "https://litterbox.catbox.moe/not_audio.wav",
                    audioProber = InfobipClient.RemoteAudioProber {
                        InfobipClient.RemoteAudioProbe(ok = true, httpCode = 200, contentType = "text/html; charset=utf-8", contentLength = 1024)
                    },
                    transport = okTransport
                )
            } catch (e: InfobipClient.InfobipError) {
                htmlBlocked = e.message.orEmpty().contains("Content-Type")
            }
            assertTrue(htmlBlocked)
            assertEquals(0, apiHits)

            var remote4MbBlocked = false
            try {
                InfobipClient.sendVoiceCall(
                    baseUrlRaw = "https://4kp1l8.api.infobip.com",
                    apiKey = "dummy-key-audit",
                    fromRaw = "",
                    toRaw = "01712345678",
                    text = "",
                    audioFileUrl = "https://litterbox.catbox.moe/huge.wav",
                    audioProber = InfobipClient.RemoteAudioProber {
                        InfobipClient.RemoteAudioProbe(ok = true, httpCode = 200, contentType = "audio/wav", contentLength = 4L * 1024L * 1024L)
                    },
                    transport = okTransport
                )
            } catch (e: InfobipClient.InfobipError) {
                remote4MbBlocked = e.message.orEmpty().contains("৪ MB")
            }
            assertTrue(remote4MbBlocked)
            assertEquals(0, apiHits)

            // 5c. uploadAndSendAudioCall reuses valid cached URL (>5m + retryWindow), then re-uploads when <5m left
            var uploadCount = 0
            val uploader = object : InfobipClient.TempAudioUploader {
                override fun uploadAndGetPublicUrl(file: java.io.File, unguessableName: String, mimeType: String): String {
                    uploadCount++
                    return "https://litterbox.catbox.moe/fresh_$uploadCount.wav"
                }
                override fun verifyHeadOk(publicUrl: String) = true
            }
            val goodProber = InfobipClient.RemoteAudioProber {
                InfobipClient.RemoteAudioProbe(ok = true, httpCode = 200, contentType = "audio/wav", contentLength = 2048)
            }
            val reused = InfobipClient.uploadAndSendAudioCall(
                baseUrlRaw = "https://4kp1l8.api.infobip.com",
                apiKey = "dummy-key-audit",
                fromRaw = "",
                toRaw = "01712345678",
                audioFile = wavFile,
                existingUpload = InfobipClient.AudioUploadState("https://litterbox.catbox.moe/cached.wav", now + 40 * 60_000L, sig),
                audioProber = goodProber,
                uploader = uploader,
                transport = okTransport,
                nowMs = now
            )
            assertEquals(0, uploadCount)
            assertEquals("https://litterbox.catbox.moe/cached.wav", reused.audioFileUrl)

            val refreshed = InfobipClient.uploadAndSendAudioCall(
                baseUrlRaw = "https://4kp1l8.api.infobip.com",
                apiKey = "dummy-key-audit",
                fromRaw = "",
                toRaw = "01712345678",
                audioFile = wavFile,
                existingUpload = InfobipClient.AudioUploadState("https://litterbox.catbox.moe/cached.wav", now + 3 * 60_000L, sig),
                audioProber = goodProber,
                uploader = uploader,
                transport = okTransport,
                nowMs = now
            )
            assertEquals(1, uploadCount)
            assertEquals("https://litterbox.catbox.moe/fresh_1.wav", refreshed.audioFileUrl)
            assertEquals(now + InfobipClient.TEMP_UPLOAD_TTL_MS, refreshed.audioExpiresAtMs)

            // 6. Retry window clamping keeps validity & retry within audio URL expiry
            val clamped = InfobipClient.clampRetryConfigForExpiry(
                InfobipClient.CallRetryConfig(validityPeriodMin = 30, retryEnabled = true, retryMinPeriodMin = 2, retryMaxPeriodMin = 2, retryMaxCount = 4),
                expiresAtMs = now + 7 * 60_000L,
                nowMs = now
            )
            assertEquals(6, clamped.validityPeriodMin)
            assertEquals(2, clamped.retryMaxCount)
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
