package com.farid.simvoicecall

/**
 * খাঁটি (pure) লজিক — Android API নেই, তাই JVM unit test-এ সরাসরি চলে।
 * org.json এখানে ব্যবহার করা হয়নি (unit test classpath-এ সেটা stub)।
 */

// ---------------------------------------------------------------- ফোন নম্বর

sealed class PhoneResult {
    data class Ok(val e164: String, val local: String) : PhoneResult()
    data class Bad(val reasonBn: String) : PhoneResult()
}

object BdPhone {
    private val LOCAL = Regex("^01[3-9]\\d{8}$")

    /** শুধু বাংলাদেশি মোবাইল (01[3-9]xxxxxxxx)। প্রিমিয়াম/শর্টকোড/আন্তর্জাতিক/ল্যান্ডলাইন বাতিল। */
    fun validate(raw: String?): PhoneResult {
        val s = (raw ?: "").trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "")
        if (s.isEmpty()) return PhoneResult.Bad("নম্বর খালি")
        if (!s.all { it.isDigit() || it == '+' }) return PhoneResult.Bad("নম্বরে অক্ষর আছে: $raw")
        val local = when {
            LOCAL.matches(s) -> s
            s.startsWith("+880") && LOCAL.matches(s.drop(3)) -> s.drop(3)
            s.startsWith("880") && LOCAL.matches(s.drop(2)) -> s.drop(2)
            else -> null
        }
        if (local != null) return PhoneResult.Ok("+88$local", local)
        val reason = when {
            s.startsWith("+") && !s.startsWith("+880") -> "আন্তর্জাতিক নম্বরে কল করা যাবে না: $raw"
            s.length <= 6 -> "শর্টকোড/প্রিমিয়াম নম্বরে কল করা যাবে না: $raw"
            s.startsWith("096") || s.startsWith("09") -> "প্রিমিয়াম/আইপি নম্বরে কল করা যাবে না: $raw"
            s.startsWith("02") || s.startsWith("0") && !s.startsWith("01") -> "ল্যান্ডলাইন নম্বরে কল করা যাবে না: $raw"
            s.startsWith("01") -> "মোবাইল নম্বর ঠিক নেই (01 দিয়ে শুরু, মোট ১১ ডিজিট লাগবে): $raw"
            else -> "বাংলাদেশি মোবাইল নম্বর নয়: $raw"
        }
        return PhoneResult.Bad(reason)
    }

    fun isValid(raw: String?): Boolean = validate(raw) is PhoneResult.Ok

    fun sameNumber(a: String?, b: String?): Boolean {
        val da = (a ?: "").filter { it.isDigit() }
        val db = (b ?: "").filter { it.isDigit() }
        if (da.isEmpty() || db.isEmpty()) return false
        if (da.length >= 10 && db.length >= 10) return da.takeLast(10) == db.takeLast(10)
        return da == db
    }
}

// ---------------------------------------------------------------- স্ক্রিপ্ট

object Scripts {
    const val DEFAULT_TEMPLATE: String =
        "আসসালামু আলাইকুম {name}। মুনসি স্টোর থেকে বলছি। আপনার অর্ডারটি কনফার্ম করার জন্য কল করেছি। " +
            "অর্ডারটি ঠিক থাকলে ক্যাশ অন ডেলিভারিতে পণ্য পেয়ে টাকা পরিশোধ করবেন। " +
            "কোনো পরিবর্তন থাকলে এই নম্বরে কল করে জানাবেন। ধন্যবাদ।"

    const val DEFAULT_MANUAL: String =
        "আসসালামু আলাইকুম। মুনসি স্টোর থেকে বলছি। আপনার অর্ডারটি কনফার্ম করার জন্য কল করেছি। " +
            "অর্ডারটি ঠিক থাকলে ক্যাশ অন ডেলিভারিতে পণ্য পেয়ে টাকা পরিশোধ করবেন। " +
            "কোনো পরিবর্তন থাকলে এই নম্বরে কল করে জানাবেন। ধন্যবাদ।"

    fun banglaDigits(s: String): String {
        val bn = "০১২৩৪৫৬৭৮৯"
        return s.map { c -> if (c in '0'..'9') bn[c - '0'] else c }.joinToString("")
    }

    fun money(total: Double): String {
        val v = if (total == total.toLong().toDouble()) total.toLong().toString()
        else String.format("%.2f", total)
        return banglaDigits(v)
    }

    fun greetingForHour(hour: Int): String = when (hour) {
        in 5..11 -> "শুভ সকাল"
        in 12..15 -> "শুভ দুপুর"
        in 16..18 -> "শুভ বিকাল"
        in 19..21 -> "শুভ সন্ধ্যা"
        else -> "আসসালামু আলাইকুম"
    }

    /** {name} {number} {product} {total} {greeting} বসায়; নাম না থাকলে বাড়তি ফাঁকা জায়গা পরিষ্কার করে। */
    fun render(template: String, name: String = "", number: String = "",
               product: String = "", total: Double? = null, hour: Int? = null): String {
        val greet = if (template.contains("{greeting}")) {
            greetingForHour(hour ?: java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))
        } else ""
        var out = template
            .replace("{greeting}", greet)
            .replace("{name}", name.trim())
            .replace("{number}", banglaDigits(number.trim()))
            .replace("{product}", product.trim())
            .replace("{total}", if (total == null) "" else money(total))
        out = out.replace(Regex(" +"), " ").replace(" ।", "।").replace(" ,", ",").trim()
        return out
    }

    fun orderScript(name: String, product: String, total: Double): String {
        val who = if (name.isBlank()) "" else " $name"
        val prod = if (product.isBlank()) "আপনার অর্ডার করা পণ্য" else product
        val bill = if (total > 0) "মোট বিল ${money(total)} টাকা। " else ""
        return "আসসালামু আলাইকুম$who। মুনসি স্টোর থেকে বলছি। আপনার অর্ডারটি কনফার্ম করার জন্য কল করেছি। " +
            "আপনি অর্ডার করেছেন $prod। $bill" +
            "অর্ডারটি ঠিক থাকলে ক্যাশ অন ডেলিভারিতে পণ্য পেয়ে টাকা পরিশোধ করবেন। " +
            "কোনো পরিবর্তন থাকলে এই নম্বরে কল করে জানাবেন। ধন্যবাদ।"
    }
}

// ---------------------------------------------------------------- ছোট JSON

/** org.json-এর বদলে ছোট pure JSON parser/writer (unit test-এ চলে)। */
object MiniJson {
    fun parse(text: String): Any? {
        val p = Parser(text)
        val v = p.value()
        p.ws()
        return v
    }

    private class Parser(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws()
            if (i >= s.length) return null
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> num()
            }
        }
        fun expect(w: String) {
            require(s.startsWith(w, i)) { "bad json at $i" }
            i += w.length
        }
        fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++; ws()
            if (i < s.length && s[i] == '}') { i++; return m }
            while (true) {
                ws(); val k = str(); ws()
                require(i < s.length && s[i] == ':') { "expected : at $i" }
                i++; m[k] = value(); ws()
                if (i < s.length && s[i] == ',') { i++; continue }
                if (i < s.length && s[i] == '}') { i++; return m }
                throw IllegalArgumentException("bad object at $i")
            }
        }
        fun arr(): List<Any?> {
            val l = ArrayList<Any?>()
            i++; ws()
            if (i < s.length && s[i] == ']') { i++; return l }
            while (true) {
                l.add(value()); ws()
                if (i < s.length && s[i] == ',') { i++; continue }
                if (i < s.length && s[i] == ']') { i++; return l }
                throw IllegalArgumentException("bad array at $i")
            }
        }
        fun str(): String {
            require(i < s.length && s[i] == '"') { "expected string at $i" }
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) break
                        when (val e = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 <= s.length) {
                                    sb.append(s.substring(i, i + 4).toIntOrNull(16)?.toChar() ?: '?')
                                    i += 4
                                }
                            }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("unterminated string")
        }
        fun num(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(start, i).toDoubleOrNull()
                ?: throw IllegalArgumentException("bad number at $start")
        }
    }

    fun stringify(v: Any?): String {
        val sb = StringBuilder()
        write(sb, v)
        return sb.toString()
    }

    private fun write(sb: StringBuilder, v: Any?) {
        when (v) {
            null -> sb.append("null")
            is String -> writeString(sb, v)
            is Boolean -> sb.append(v.toString())
            is Number -> {
                val d = v.toDouble()
                if (d == d.toLong().toDouble() && !d.isInfinite()) sb.append(d.toLong().toString())
                else sb.append(d.toString())
            }
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, value) in v) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(sb, k.toString())
                    sb.append(':')
                    write(sb, value)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (e in v) {
                    if (!first) sb.append(',')
                    first = false
                    write(sb, e)
                }
                sb.append(']')
            }
            else -> writeString(sb, v.toString())
        }
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }
}

// ---------------------------------------------------------------- কিউ (bulk)

enum class EntryStatus { PENDING, CALLING, ANSWERED, NO_ANSWER, BUSY, REJECTED, FAILED, UNKNOWN }

data class QueueEntry(
    val name: String,
    val phone: String,           // +8801XXXXXXXXX
    var status: EntryStatus = EntryStatus.PENDING,
    var attempts: Int = 0,
    var updatedAtMs: Long = 0,
    var note: String = "",
    /** ফলো-আপ কলের নির্ধারিত সময় (epoch ms); 0 = নির্ধারিত নেই। */
    var followUpAtMs: Long = 0,
    /** কয় রাউন্ড ফলো-আপ কল ইতিমধ্যে করা হয়েছে। */
    var followUpRoundsDone: Int = 0,
    /** শেষ কলের সময়, উত্তর ধরার সময়, কথা বলার দৈর্ঘ্য (সেকেন্ড), disconnect কারণ। */
    var lastCallAtMs: Long = 0,
    var answeredAtMs: Long = 0,
    var durationSec: Long = 0,
    var disconnectCause: String = ""
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "name" to name, "phone" to phone, "status" to status.name,
        "attempts" to attempts, "updatedAtMs" to updatedAtMs, "note" to note,
        "followUpAtMs" to followUpAtMs, "followUpRoundsDone" to followUpRoundsDone,
        "lastCallAtMs" to lastCallAtMs, "answeredAtMs" to answeredAtMs,
        "durationSec" to durationSec, "disconnectCause" to disconnectCause
    )
    companion object {
        fun fromMap(m: Map<*, *>): QueueEntry? {
            val phone = m["phone"]?.toString() ?: return null
            val st = try { EntryStatus.valueOf(m["status"]?.toString() ?: "PENDING") }
                     catch (e: Exception) { EntryStatus.PENDING }
            return QueueEntry(
                name = m["name"]?.toString() ?: "",
                phone = phone,
                status = if (st == EntryStatus.CALLING) EntryStatus.PENDING else st,
                attempts = (m["attempts"] as? Number)?.toInt() ?: 0,
                updatedAtMs = (m["updatedAtMs"] as? Number)?.toLong() ?: 0,
                note = m["note"]?.toString() ?: "",
                followUpAtMs = (m["followUpAtMs"] as? Number)?.toLong() ?: 0,
                followUpRoundsDone = (m["followUpRoundsDone"] as? Number)?.toInt() ?: 0,
                lastCallAtMs = (m["lastCallAtMs"] as? Number)?.toLong() ?: 0,
                answeredAtMs = (m["answeredAtMs"] as? Number)?.toLong() ?: 0,
                durationSec = (m["durationSec"] as? Number)?.toLong() ?: 0,
                disconnectCause = m["disconnectCause"]?.toString() ?: ""
            )
        }
    }
}

data class ImportResult(
    val entries: List<QueueEntry>,
    val invalid: List<String>,
    val duplicates: Int
)

object Importer {
    private val PHONE_TOKEN = Regex("^[+\\d][\\d\\-]{5,}$")
    private val HEADER_WORDS = listOf("phone", "number", "mobile", "name", "নম্বর", "নাম", "মোবাইল")

    /**
     * লাইন/কমা/স্পেস আলাদা করা তালিকা, CSV (name,number বা number,name) — সব চলে।
     * existing = আগে থেকে কিউতে থাকা নম্বর (সেগুলো duplicate হিসেবে বাদ)।
     */
    fun parse(text: String, existing: Set<String> = emptySet(), cap: Int = 5000): ImportResult {
        val out = ArrayList<QueueEntry>()
        val invalid = ArrayList<String>()
        var duplicates = 0
        val seen = HashSet(existing)

        fun add(name: String, rawPhone: String, sourceLine: String) {
            when (val r = BdPhone.validate(rawPhone)) {
                is PhoneResult.Ok -> {
                    if (!seen.add(r.e164)) { duplicates++; return }
                    if (out.size >= cap) { invalid.add("সীমা $cap পূর্ণ, বাদ: $sourceLine"); return }
                    out.add(QueueEntry(name = name.trim().trim('"', '\''), phone = r.e164))
                }
                is PhoneResult.Bad -> invalid.add(r.reasonBn)
            }
        }

        for (rawLine in text.lines()) {
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isEmpty()) continue
            val lower = line.lowercase()
            val hasSeparator = line.any { it == ',' || it == ';' || it == '\t' }
            if (hasSeparator) {
                val parts = line.split(',', ';', '\t').map { it.trim() }.filter { it.isNotEmpty() }
                // কমা-আলাদা শুধু নম্বরের তালিকা হলে প্রতিটিই নম্বর (নাম নয়)
                if (parts.size > 1 && parts.all { PHONE_TOKEN.matches(it.replace(" ", "")) }) {
                    parts.forEach { add("", it, line) }
                    continue
                }
                val phonePart = parts.firstOrNull { BdPhone.isValid(it) }
                if (phonePart != null) {
                    val name = parts.filter { it != phonePart }.joinToString(" ")
                    add(name, phonePart, line)
                } else if (HEADER_WORDS.any { lower.contains(it) }) {
                    continue // CSV header
                } else {
                    // কমা-আলাদা শুধু নম্বরের তালিকা হতে পারে
                    val phoneLike = parts.filter { PHONE_TOKEN.matches(it.replace(" ", "")) }
                    if (phoneLike.size == parts.size && parts.size > 1) {
                        parts.forEach { add("", it, line) }
                    } else invalid.add("নম্বর পাওয়া যায়নি: $line")
                }
                continue
            }
            val tokens = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val phoneTokens = tokens.filter { PHONE_TOKEN.matches(it) }
            when {
                tokens.size == 1 -> add("", tokens[0], line)
                phoneTokens.size == tokens.size -> tokens.forEach { add("", it, line) }
                phoneTokens.size == 1 -> {
                    val name = tokens.filter { it != phoneTokens[0] }.joinToString(" ")
                    add(name, phoneTokens[0], line)
                }
                HEADER_WORDS.any { lower.contains(it) } && phoneTokens.isEmpty() -> continue
                else -> invalid.add("বোঝা যায়নি: $line")
            }
        }
        return ImportResult(out, invalid, duplicates)
    }
}

object QueueStats {
    data class Stats(val total: Int, val done: Int, val answered: Int, val noAnswer: Int,
                     val failed: Int, val remaining: Int, val busy: Int = 0,
                     val rejected: Int = 0, val unknown: Int = 0)

    fun of(entries: List<QueueEntry>): Stats {
        val answered = entries.count { it.status == EntryStatus.ANSWERED }
        val noAnswer = entries.count { it.status == EntryStatus.NO_ANSWER }
        val failed = entries.count { it.status == EntryStatus.FAILED }
        val unknown = entries.count { it.status == EntryStatus.UNKNOWN }
        val busy = entries.count { it.status == EntryStatus.BUSY }
        val rejected = entries.count { it.status == EntryStatus.REJECTED }
        val remaining = entries.count {
            it.status == EntryStatus.PENDING || it.status == EntryStatus.CALLING
        }
        return Stats(entries.size, answered + noAnswer + failed + unknown + busy + rejected, answered, noAnswer, failed, remaining, busy, rejected, unknown)
    }

    /** গড়ে এক কল ~৪৫ সেকেন্ড (রিং+মেসেজ×২) + বিরতি। */
    fun estimateText(remaining: Int, delaySec: Int, avgCallSec: Int = 45): String {
        if (remaining <= 0) return "বাকি নেই"
        val totalSec = remaining.toLong() * (avgCallSec + delaySec)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val bn = Scripts.banglaDigits(h.toString())
        val bm = Scripts.banglaDigits(m.toString())
        return if (h > 0) "আনুমানিক $bn ঘণ্টা $bm মিনিট লাগবে"
        else "আনুমানিক $bm মিনিট লাগবে"
    }

    fun toCsv(entries: List<QueueEntry>): String {
        fun esc(s: String): String =
            if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        val sb = StringBuilder()
        sb.append('\uFEFF') // Excel-এ বাংলা ঠিক দেখাতে BOM
        sb.append("name,number,status,attempts,last_call_at,answered_at,duration_sec,disconnect_cause,followup_rounds,next_retry_at,updated_at,note\n")
        for (e in entries) {
            sb.append(esc(e.name)).append(',')
                .append(esc(e.phone)).append(',')
                .append(e.status.name.lowercase()).append(',')
                .append(e.attempts).append(',')
                .append(if (e.lastCallAtMs > 0) java.time.Instant.ofEpochMilli(e.lastCallAtMs).toString() else "")
                .append(',')
                .append(if (e.answeredAtMs > 0) java.time.Instant.ofEpochMilli(e.answeredAtMs).toString() else "")
                .append(',')
                .append(e.durationSec).append(',')
                .append(esc(e.disconnectCause)).append(',')
                .append(e.followUpRoundsDone).append(',')
                .append(if (e.followUpAtMs > 0) java.time.Instant.ofEpochMilli(e.followUpAtMs).toString() else "")
                .append(',')
                .append(if (e.updatedAtMs > 0) java.time.Instant.ofEpochMilli(e.updatedAtMs).toString() else "")
                .append(',').append(esc(e.note)).append('\n')
        }
        return sb.toString()
    }
}

// ---------------------------------------------------------------- ফলো-আপ

object FollowUp {
    /**
     * উত্তর না-পাওয়া (no-answer/busy/failed) নম্বরে ১–২ ঘণ্টা পর আবার কল।
     * উত্তর পাওয়া নম্বর = শেষ, অটো আবার কল নয় (শুধু ম্যানুয়াল re-queue)।
     */
    fun isDue(e: QueueEntry, nowMs: Long, maxRounds: Int, paused: Boolean): Boolean =
        !paused && e.followUpAtMs in 1..nowMs && e.followUpRoundsDone < maxRounds &&
            (e.status == EntryStatus.NO_ANSWER || e.status == EntryStatus.BUSY || e.status == EntryStatus.REJECTED || e.status == EntryStatus.FAILED || e.status == EntryStatus.UNKNOWN)

    fun nextDueMs(entries: List<QueueEntry>, maxRounds: Int): Long? =
        entries.filter { it.followUpAtMs > 0 && it.followUpRoundsDone < maxRounds }
            .minOfOrNull { it.followUpAtMs }

    /**
     * কলিং-আওয়ার গার্ড চালু থাকলে রাত ৯টা–সকাল ৯টার মধ্যে পড়া সময়
     * পরের সকাল ৯টায় সরিয়ে দেয়।
     */
    fun applyCallingHours(atMs: Long, guardOn: Boolean): Long {
        if (!guardOn) return atMs
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = atMs }
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        if (hour in 9 until 21) return atMs
        if (hour >= 21) cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 9)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun isCallingHour(nowMs: Long): Boolean {
        val hour = java.util.Calendar.getInstance()
            .apply { timeInMillis = nowMs }.get(java.util.Calendar.HOUR_OF_DAY)
        return hour in 9 until 21
    }
}

// ---------------------------------------------------------------- সার্ভার অর্ডার

data class ServerOrder(
    val id: String, val customerName: String, val phone: String,
    val product: String, val total: Double, val status: String, val attempts: Int
)

object OrdersParser {
    /** বিদ্যমান সার্ভারের আকার: {"orders":[{id,customerName,phone,product,total,status,attempts}]} */
    fun parse(json: String): List<ServerOrder> {
        val root = MiniJson.parse(json) as? Map<*, *> ?: return emptyList()
        val list = root["orders"] as? List<*> ?: return emptyList()
        return list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val id = m["id"]?.toString() ?: return@mapNotNull null
            ServerOrder(
                id = id,
                customerName = m["customerName"]?.toString() ?: "",
                phone = m["phone"]?.toString() ?: "",
                product = m["product"]?.toString() ?: "",
                total = (m["total"] as? Number)?.toDouble() ?: 0.0,
                status = m["status"]?.toString() ?: "",
                attempts = (m["attempts"] as? Number)?.toInt() ?: 0
            )
        }
    }
}

// ---------------------------------------------------------------- অটো আপডেট

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String
)

sealed class UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String, val remoteVersion: String) : UpdateCheckResult()
    data class Error(val reasonBn: String, val canOpenReleasePage: Boolean = true) : UpdateCheckResult()
}

object UpdaterLogic {
    const val REPO_PREFIX = "https://github.com/faridahmed6682-bussiness/sim-voice-call-android/"
    const val RELEASES_PAGE_URL = "${REPO_PREFIX}releases/latest"

    /** "v1.0.12" -> 12 (versionCode = run_number), বোঝা না গেলে -1 */
    fun versionCodeOf(tag: String): Int {
        val clean = tag.trim().removePrefix("v").removePrefix("V")
        val parts = clean.split(".")
        if (parts.size != 3) return -1
        if (parts[0] != "1" || parts[1] != "0") return -1
        return parts[2].toIntOrNull() ?: -1
    }

    fun isNewer(remoteCode: Int, currentCode: Int): Boolean =
        remoteCode > 0 && remoteCode > currentCode

    /**
     * নোটস বা GitHub asset digest ("sha256:...") থেকে আসল APK sha256 বের করে।
     * signer-sha256 লাইনকে ইচ্ছাকৃতভাবে এড়িয়ে যায়।
     */
    fun extractSha256(notes: String, assetDigest: String = ""): String {
        val digestMatch = Regex("(?i)sha-?256[: ]+([0-9a-f]{64})").find(assetDigest.trim())
        if (digestMatch != null) return digestMatch.groupValues[1].lowercase()
        val notesMatch = Regex("(?i)(?<![a-z0-9-])sha-?256[\\s`*:=-]+([0-9a-f]{64})").find(notes)
        return notesMatch?.groupValues?.get(1)?.lowercase() ?: ""
    }

    /** GitHub Releases latest JSON থেকে আপডেট তথ্য; ব্যর্থ হলে স্পষ্ট বাংলা কারণসহ Error দেয়। */
    fun parseLatestReleaseResult(json: String, currentCode: Int, currentName: String = ""): UpdateCheckResult {
        val root = try {
            MiniJson.parse(json) as? Map<*, *>
        } catch (e: Exception) {
            return UpdateCheckResult.Error("GitHub রেসপন্স পড়া যায়নি (JSON সমস্যা)")
        } ?: return UpdateCheckResult.Error("GitHub থেকে খালি আপডেট তথ্য এসেছে")

        if (root["draft"] == true) {
            return UpdateCheckResult.Error("সর্বশেষ রিলিজটি এখনো খসড়া (draft) অবস্থায় আছে")
        }
        if (root["prerelease"] == true) {
            return UpdateCheckResult.Error("সর্বশেষ রিলিজটি prerelease হিসেবে চিহ্নিত আছে")
        }
        val tag = root["tag_name"]?.toString()?.trim().orEmpty()
        if (tag.isEmpty()) {
            return UpdateCheckResult.Error("GitHub রিলিজে সংস্করণ ট্যাগ (tag_name) পাওয়া যায়নি")
        }
        val code = versionCodeOf(tag)
        if (code <= 0) {
            return UpdateCheckResult.Error("রিলিজ ট্যাগ ($tag) চেনা যায়নি — v1.0.<নম্বর> ফরম্যাটে হতে হবে")
        }
        val assets = root["assets"] as? List<*>
            ?: return UpdateCheckResult.Error("রিলিজ $tag-এ কোনো APK ফাইল তালিকা নেই")

        var apkUrl = ""
        var apkSize = 0L
        var assetDigest = ""
        var fallbackUrl = ""
        var fallbackSize = 0L
        var fallbackDigest = ""

        for (a in assets) {
            val m = a as? Map<*, *> ?: continue
            val name = m["name"]?.toString()?.trim().orEmpty()
            val url = m["browser_download_url"]?.toString()?.trim().orEmpty()
            val size = (m["size"] as? Number)?.toLong() ?: 0L
            val digest = m["digest"]?.toString()?.trim().orEmpty()
            if (name == "sim-voice-call-release.apk") {
                apkUrl = url
                apkSize = size
                assetDigest = digest
            } else if (name.lowercase().endsWith(".apk") && fallbackUrl.isEmpty()) {
                fallbackUrl = url
                fallbackSize = size
                fallbackDigest = digest
            }
        }
        if (apkUrl.isEmpty()) {
            apkUrl = fallbackUrl
            apkSize = fallbackSize
            assetDigest = fallbackDigest
        }
        if (apkUrl.isEmpty()) {
            return UpdateCheckResult.Error("রিলিজ $tag-এ এখনো APK ফাইল আপলোড হয়নি")
        }
        if (!apkUrl.startsWith(REPO_PREFIX)) {
            return UpdateCheckResult.Error("রিলিজ APK-এর লিংক বিশ্বস্ত GitHub রিপো থেকে আসেনি")
        }
        val notes = root["body"]?.toString() ?: ""
        val sha = extractSha256(notes, assetDigest)
        if (apkSize <= 0) {
            return UpdateCheckResult.Error("রিলিজ $tag-এর APK সাইজ তথ্য সঠিক নয়")
        }
        val remoteName = tag.removePrefix("v").removePrefix("V")
        if (!isNewer(code, currentCode)) {
            return UpdateCheckResult.UpToDate(
                currentVersion = currentName.ifBlank { "1.0.$currentCode" },
                remoteVersion = remoteName
            )
        }
        if (sha.isEmpty()) {
            return UpdateCheckResult.Error(
                "নতুন রিলিজ v$remoteName পাওয়া গেছে, কিন্তু SHA-256 চেকসাম নেই — নিচের বাটন থেকে GitHub পেজে দেখুন"
            )
        }
        return UpdateCheckResult.Available(
            UpdateInfo(
                versionName = remoteName,
                versionCode = code,
                notes = notes,
                apkUrl = apkUrl,
                apkSize = apkSize,
                sha256 = sha
            )
        )
    }

    /** GitHub Releases latest JSON থেকে আপডেট তথ্য; APK asset/sha না থাকলে null। */
    fun parseLatestRelease(json: String): UpdateInfo? =
        when (val res = parseLatestReleaseResult(json, currentCode = 0)) {
            is UpdateCheckResult.Available -> res.info
            else -> null
        }
}

// ---------------------------------------------------------------- লাইভ বাংলা TTS স্বাভাবিকীকরণ

object BanglaTtsNormalizer {
    private val WORD_RULES: List<Pair<Regex, String>> = listOf(
        Regex("\\bCOD\\b", RegexOption.IGNORE_CASE) to "ক্যাশ অন ডেলিভারি",
        Regex("\\bBDT\\b", RegexOption.IGNORE_CASE) to "টাকা",
        Regex("\\bTk\\.?\\b", RegexOption.IGNORE_CASE) to "টাকা",
        Regex("\\bOTP\\b", RegexOption.IGNORE_CASE) to "ও টি পি",
        Regex("\\bSMS\\b", RegexOption.IGNORE_CASE) to "এস এম এস",
        Regex("\\bID\\b", RegexOption.IGNORE_CASE) to "আই ডি",
        Regex("\\bOK\\b", RegexOption.IGNORE_CASE) to "ওকে",
        Regex("\\bbKash\\b", RegexOption.IGNORE_CASE) to "বিকাশ",
        Regex("\\bNagad\\b", RegexOption.IGNORE_CASE) to "নগদ",
        Regex("\\bRocket\\b", RegexOption.IGNORE_CASE) to "রকেট",
        Regex("\\bDelivery\\b", RegexOption.IGNORE_CASE) to "ডেলিভারি",
        Regex("\\bConfirm\\b", RegexOption.IGNORE_CASE) to "কনফার্ম",
        Regex("\\bOrder\\b", RegexOption.IGNORE_CASE) to "অর্ডার",
        Regex("\\bCancel\\b", RegexOption.IGNORE_CASE) to "বাতিল",
        Regex("\\bStore\\b", RegexOption.IGNORE_CASE) to "স্টোর",
        Regex("\\bCourier\\b", RegexOption.IGNORE_CASE) to "কুরিয়ার",
        Regex("\\bParcel\\b", RegexOption.IGNORE_CASE) to "পার্সেল",
        Regex("(\\d[\\d.,]*)\\s*(?:kg|কেজি)\\b", RegexOption.IGNORE_CASE) to "$1 কেজি",
        Regex("(\\d[\\d.,]*)\\s*(?:gm|gram|g)\\b", RegexOption.IGNORE_CASE) to "$1 গ্রাম",
        Regex("(\\d[\\d.,]*)\\s*(?:pcs|pc)\\b", RegexOption.IGNORE_CASE) to "$1 পিস",
        Regex("(\\d[\\d.,]*)\\s*(?:ml)\\b", RegexOption.IGNORE_CASE) to "$1 মিলি",
        Regex("(\\d[\\d.,]*)\\s*(?:ltr|l)\\b", RegexOption.IGNORE_CASE) to "$1 লিটার"
    )

    private val CURRENCY_PREFIX = Regex("৳\\s*([\\d০-৯]+(?:[.,][\\d০-৯]+)?)")
    private val CURRENCY_SUFFIX = Regex("([\\d০-৯]+(?:[.,][\\d০-৯]+)?)\\s*৳")
    private val MULTI_SPACE = Regex(" +")

    /**
     * TTS-এ পাঠানোর আগে সাধারণ ই-কমার্স সংক্ষিপ্ত রূপ ও মুদ্রা/একক বাংলা উচ্চারণে রূপান্তর করে।
     */
    fun normalize(raw: String): String {
        if (raw.isBlank()) return raw
        var text = raw.trim()
        text = CURRENCY_PREFIX.replace(text) { "${it.groupValues[1]} টাকা" }
        text = CURRENCY_SUFFIX.replace(text) { "${it.groupValues[1]} টাকা" }
        for ((regex, replacement) in WORD_RULES) {
            text = regex.replace(text, replacement)
        }
        text = text.replace("৳", " টাকা ")
        text = text.replace("&", " এবং ")
        text = MULTI_SPACE.replace(text, " ").replace(" ।", "।").replace(" ,", ",").trim()
        return text
    }

    /**
     * স্বাভাবিক বিরতির জন্য লেখা বাক্যে ভাগ করে (দাঁড়ি, প্রশ্নবোধক, বিস্ময়চিহ্ন, নতুন লাইন)।
     */
    fun splitSentences(raw: String): List<String> {
        val clean = raw.trim()
        if (clean.isEmpty()) return emptyList()
        val parts = ArrayList<String>()
        val current = StringBuilder()
        for (c in clean) {
            if (c == '\n' || c == '\r') {
                val s = current.toString().trim()
                if (s.isNotEmpty()) parts.add(s)
                current.setLength(0)
                continue
            }
            current.append(c)
            if (c == '।' || c == '!' || c == '?') {
                val s = current.toString().trim()
                if (s.isNotEmpty()) parts.add(s)
                current.setLength(0)
            }
        }
        val tail = current.toString().trim()
        if (tail.isNotEmpty()) parts.add(tail)
        return parts
    }
}

// ---------------------------------------------------------------- কল লিমিট ও র‍্যান্ডম বিরতি

object CallPacing {
    /**
     * randomEnabled হলে [minSec, maxSec] সীমার মধ্যে বিরতি বাছে; নইলে baseSec।
     */
    fun pickDelaySec(
        baseSec: Int,
        randomEnabled: Boolean,
        minSec: Int,
        maxSec: Int,
        randomValue01: Double = Math.random()
    ): Int {
        if (!randomEnabled) return baseSec.coerceIn(3, 300)
        val lo = minSec.coerceIn(3, 300)
        val hi = maxOf(lo, maxSec.coerceIn(3, 300))
        if (lo == hi) return lo
        val r = randomValue01.coerceIn(0.0, 0.999999)
        return lo + ((hi - lo + 1) * r).toInt().coerceAtMost(hi - lo)
    }

    /** dailyLimit <= 0 হলে সীমাহীন। */
    fun isDailyLimitReached(callsToday: Int, dailyLimit: Int): Boolean =
        dailyLimit > 0 && callsToday >= dailyLimit
}

// ---------------------------------------------------------------- স্ক্রিপ্ট টেমপ্লেট

data class ScriptTemplate(
    val id: String,
    val title: String,
    val body: String,
    val builtIn: Boolean = false
)

object BuiltInTemplates {
    val ALL: List<ScriptTemplate> = listOf(
        ScriptTemplate(
            id = "preset_order_confirm",
            title = "অর্ডার কনফার্ম",
            body = Scripts.DEFAULT_TEMPLATE,
            builtIn = true
        ),
        ScriptTemplate(
            id = "preset_parcel_reminder",
            title = "পার্সেল রিমাইন্ডার",
            body = "{greeting} {name}। মুনসি স্টোর থেকে বলছি। আপনার পার্সেলটি ডেলিভারির জন্য প্রস্তুত আছে। " +
                "অনুগ্রহ করে ফোন চালু রাখুন এবং ক্যাশ অন ডেলিভারিতে পণ্যটি গ্রহণ করুন। কোনো সমস্যা হলে এই নম্বরে কল করুন। ধন্যবাদ।",
            builtIn = true
        ),
        ScriptTemplate(
            id = "preset_payment_reminder",
            title = "পেমেন্ট রিমাইন্ডার",
            body = "আসসালামু আলাইকুম {name}। মুনসি স্টোর থেকে বলছি। আপনার বকেয়া পেমেন্টটি মনে করিয়ে দিতে কল করেছি। " +
                "সুবিধামতো বিকাশ বা নগদে পরিশোধ করে আমাদের জানাবেন। আগে পরিশোধ করে থাকলে এই মেসেজটি উপেক্ষা করুন। ধন্যবাদ।",
            builtIn = true
        ),
        ScriptTemplate(
            id = "preset_missed_followup",
            title = "মিসড কল ফলো-আপ",
            body = "আসসালামু আলাইকুম {name}। এর আগে আপনার সাথে ফোনে কথা হয়নি। মুনসি স্টোর থেকে আপনার অর্ডার সম্পর্কে " +
                "জানাতে আবার কল করেছি। অনুগ্রহ করে সুবিধামতো সময়ে এই নম্বরে কল-ব্যাক করবেন। ধন্যবাদ।",
            builtIn = true
        )
    )
}

// ---------------------------------------------------------------- Do Not Call (ব্লক লিস্ট)

object DncLogic {
    fun filterOut(entries: List<QueueEntry>, blockedE164: Set<String>): Pair<List<QueueEntry>, Int> {
        if (blockedE164.isEmpty()) return entries to 0
        val kept = ArrayList<QueueEntry>(entries.size)
        var skipped = 0
        for (e in entries) {
            if (e.phone in blockedE164) skipped++ else kept.add(e)
        }
        return kept to skipped
    }
}

// ---------------------------------------------------------------- বাল্ক Gemini API Key পুল

data class ApiKeyItem(
    val id: String,
    val label: String,
    val key: String,
    val enabled: Boolean = true,
    val cooldownUntilMs: Long = 0L,
    val lastError: String = ""
)

object ApiKeyPoolLogic {
    fun maskKey(key: String): String {
        val k = key.trim()
        if (k.length <= 8) return "••••"
        return k.take(4) + "••••" + k.takeLast(4)
    }

    /**
     * একাধিক API key পার্স করে (লাইন / কমা / সেমিকোলন আলাদা)।
     * ফরম্যাট সমর্থন: "AIza..." অথবা "অ্যাকাউন্ট-১:AIza..." অথবা "অ্যাকাউন্ট-১|AIza..."
     */
    fun parseBulkInput(raw: String, existingKeys: Set<String> = emptySet(),
                       startCounter: Int = 1): Pair<List<ApiKeyItem>, Int> {
        val seen = existingKeys.toMutableSet()
        val added = ArrayList<ApiKeyItem>()
        var invalid = 0
        var idx = startCounter
        val parts = raw.split(Regex("[\\r\\n,;]+"))
        for (part in parts) {
            val clean = part.trim()
            if (clean.isEmpty()) continue
            val (rawLabel, rawKey) = when {
                clean.contains('|') -> {
                    val split = clean.split('|', limit = 2)
                    split[0].trim() to split[1].trim()
                }
                clean.contains(':') -> {
                    val split = clean.split(':', limit = 2)
                    split[0].trim() to split[1].trim()
                }
                else -> "" to clean
            }
            val key = rawKey.trim()
            if (key.length < 12 || key.contains(' ')) {
                invalid++
                continue
            }
            if (!seen.add(key)) continue
            val label = rawLabel.ifBlank { "Key #$idx" }
            added.add(ApiKeyItem(id = "gk_${idx}_${key.takeLast(4)}", label = label, key = key))
            idx++
        }
        return added to invalid
    }

    /**
     * সক্রিয় ও cooldown শেষ হওয়া key গুলো round-robin ক্রমে দেয়।
     * সব key cooldown-এ থাকলে সবচেয়ে আগে শেষ হবে এমন key-টি fallback হিসেবে দেয়।
     */
    fun pickCandidates(
        items: List<ApiKeyItem>,
        nowMs: Long,
        startIndex: Int
    ): List<ApiKeyItem> {
        val enabled = items.filter { it.enabled && it.key.isNotBlank() }
        if (enabled.isEmpty()) return emptyList()
        val size = enabled.size
        val start = ((startIndex % size) + size) % size
        val rotated = (0 until size).map { i -> enabled[(start + i) % size] }
        val ready = rotated.filter { it.cooldownUntilMs <= nowMs }
        return if (ready.isNotEmpty()) ready
        else rotated.sortedBy { it.cooldownUntilMs }
    }

    fun shouldFailover(httpCode: Int): Boolean =
        httpCode == 429 || httpCode == 401 || httpCode == 403 || httpCode in 500..599

    fun cooldownDurationMs(httpCode: Int): Long = when (httpCode) {
        429 -> 60_000L
        401, 403 -> 300_000L
        in 500..599 -> 15_000L
        else -> 10_000L
    }
}

// ---------------------------------------------------------------- AI অটো-রিসিভ সময়সূচি

object AiScheduleLogic {
    /**
     * দিনে (যেমন ৯–১৭) অথবা রাতে (যেমন ২১–৯) — দুই ধরনের সময়সীমাই সমর্থন করে।
     */
    fun isWithinWindow(hourOfDay: Int, enabled: Boolean, startHour: Int, endHour: Int): Boolean {
        if (!enabled) return true
        val h = hourOfDay.coerceIn(0, 23)
        val s = startHour.coerceIn(0, 23)
        val e = endHour.coerceIn(0, 23)
        if (s == e) return true
        return if (s < e) h in s until e
        else h >= s || h < e
    }
}

// ---------------------------------------------------------------- VIP / জরুরি বাইপাস

object VipBypassLogic {
    fun isVip(rawPhone: String, vipNumbers: Set<String>): Boolean {
        if (vipNumbers.isEmpty()) return false
        val rawDigits = rawPhone.filter { it.isDigit() }
        if (rawDigits.isEmpty()) return false
        val tail = rawDigits.takeLast(11)
        return vipNumbers.any { v ->
            val vd = v.filter { it.isDigit() }
            vd.isNotEmpty() && (vd == rawDigits || vd.takeLast(11) == tail)
        }
    }
}

// ---------------------------------------------------------------- ক্যাম্পেইন প্রোফাইল

data class CampaignProfile(
    val id: String,
    val name: String,
    val template: String,
    val voiceSource: String,
    val repeat: Int,
    val delaySec: Int,
    val aiGreeting: String,
    val aiSystemPrompt: String
)

// ---------------------------------------------------------------- স্ট্রাকচার্ড AI কল সারাংশ

data class StructuredCallSummary(
    val summary: String,
    val callerName: String = "",
    val orderOrTopic: String = "",
    val callbackNeeded: Boolean = false
) {
    companion object {
        fun parseFromText(raw: String): StructuredCallSummary {
            val trimmed = raw.trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val start = trimmed.indexOf('{')
            val end = trimmed.lastIndexOf('}')
            if (start >= 0 && end > start) {
                val jsonSlice = trimmed.substring(start, end + 1)
                val parsed = try { MiniJson.parse(jsonSlice) as? Map<*, *> } catch (e: Exception) { null }
                if (parsed != null) {
                    val summary = parsed["summary"]?.toString()?.trim().orEmpty()
                    val name = parsed["callerName"]?.toString()?.trim().orEmpty()
                    val topic = parsed["orderOrTopic"]?.toString()?.trim().orEmpty()
                    val cbRaw = parsed["callbackNeeded"]
                    val cb = when (cbRaw) {
                        is Boolean -> cbRaw
                        is String -> cbRaw.equals("true", true) || cbRaw.equals("yes", true) || cbRaw == "হ্যাঁ"
                        else -> false
                    }
                    if (summary.isNotEmpty() || name.isNotEmpty() || topic.isNotEmpty()) {
                        return StructuredCallSummary(
                            summary = summary.ifBlank { topic },
                            callerName = name,
                            orderOrTopic = topic,
                            callbackNeeded = cb
                        )
                    }
                }
            }
            return StructuredCallSummary(summary = trimmed.take(240))
        }
    }
}

// ---------------------------------------------------------------- একীভূত রিপোর্ট CSV

data class UnifiedAiRow(
    val callerName: String,
    val callerNumber: String,
    val durationSec: Long,
    val turns: Int,
    val orderOrTopic: String,
    val callbackNeeded: Boolean,
    val startedAtMs: Long,
    val summary: String
)

object UnifiedReportCsv {
    fun build(outgoing: List<QueueEntry>, incomingAi: List<UnifiedAiRow>): String {
        fun esc(s: String): String =
            if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append("direction,name,number,status,duration_sec,turns,order_or_topic,callback_needed,timestamp,summary_or_note\n")
        for (e in outgoing) {
            sb.append("outgoing,")
                .append(esc(e.name)).append(',')
                .append(esc(e.phone)).append(',')
                .append(e.status.name.lowercase()).append(',')
                .append(e.durationSec).append(',')
                .append(e.attempts).append(',')
                .append(',') // order_or_topic
                .append(if (e.followUpAtMs > 0) "yes" else "no").append(',')
                .append(if (e.lastCallAtMs > 0) java.time.Instant.ofEpochMilli(e.lastCallAtMs).toString() else "")
                .append(',')
                .append(esc(e.note)).append('\n')
        }
        for (a in incomingAi) {
            sb.append("incoming_ai,")
                .append(esc(a.callerName)).append(',')
                .append(esc(a.callerNumber)).append(',')
                .append("ai_handled").append(',')
                .append(a.durationSec).append(',')
                .append(a.turns).append(',')
                .append(esc(a.orderOrTopic)).append(',')
                .append(if (a.callbackNeeded) "yes" else "no").append(',')
                .append(if (a.startedAtMs > 0) java.time.Instant.ofEpochMilli(a.startedAtMs).toString() else "")
                .append(',')
                .append(esc(a.summary)).append('\n')
        }
        return sb.toString()
    }
}

// ---------------------------------------------------------------- অটো-পজ সেফটি গার্ড

object AutoPauseLogic {
    /** টানা ব্যর্থ কলের সংখ্যা সীমায় পৌঁছালে কিউ অটো-বিরতি করবে। limit <= 0 মানে বন্ধ। */
    fun shouldAutoPause(consecutiveFails: Int, limit: Int): Boolean =
        limit > 0 && consecutiveFails >= limit
}

// ---------------------------------------------------------------- ব্যাকগ্রাউন্ড কল মোড লজিক

object BackgroundCallLogic {
    /**
     * জরুরি বা VIP ইনকামিং কল সবসময় পুরো স্ক্রিনে দেখাবে।
     * screenOffAutoCallEnabled চালু থাকলে অটো আউটগোয়িং কল স্ক্রিন বন্ধ/লক থাকলেও আলো না জ্বালিয়ে নোটিফিকেশনে চলবে।
     * bgModeEnabled চালু থাকলে ফোন আনলক অবস্থায় সাধারণ কলও স্ক্রিন দখল না করে নোটিফিকেশনে থাকবে।
     */
    fun shouldLaunchFullScreen(
        bgModeEnabled: Boolean,
        isUnlocked: Boolean,
        isVipIncoming: Boolean,
        isEmergency: Boolean,
        screenOffAutoCallEnabled: Boolean = false,
        isAutoOutgoing: Boolean = false
    ): Boolean {
        if (isEmergency || isVipIncoming) return true
        if (isAutoOutgoing && screenOffAutoCallEnabled) return false
        if (bgModeEnabled && isUnlocked) return false
        return true
    }
}

// ---------------------------------------------------------------- কল টাইমিং ও কণ্ঠ

object CallTiming {
    /** কল ধরার (STATE_ACTIVE) পর সালাম/ভয়েস শুরু করার বিরতি (১.৮–২.২ সেকেন্ডের মধ্যে ২.০ সেকেন্ড)। */
    const val POST_ANSWER_GREETING_DELAY_MS: Long = 2_000L

    fun remainingGreetingDelayMs(
        activeAtMs: Long,
        nowMs: Long,
        delayMs: Long = POST_ANSWER_GREETING_DELAY_MS
    ): Long {
        if (activeAtMs <= 0L) return delayMs
        val elapsed = (nowMs - activeAtMs).coerceAtLeast(0L)
        return (delayMs - elapsed).coerceAtLeast(0L)
    }
}

enum class VoiceGender { FEMALE, MALE }

object VoiceGenderLogic {
    fun fromPref(raw: String?): VoiceGender =
        if (raw.equals("MALE", ignoreCase = true)) VoiceGender.MALE else VoiceGender.FEMALE

    fun labelBn(gender: VoiceGender): String =
        if (gender == VoiceGender.MALE) "ছেলে কণ্ঠ" else "মেয়ে কণ্ঠ"

    fun shortLabelBn(gender: VoiceGender): String =
        if (gender == VoiceGender.MALE) "ছেলে" else "মেয়ে"

    fun detectDeviceVoiceGender(voiceName: String, features: Set<String> = emptySet()): VoiceGender? {
        val lowerName = voiceName.lowercase()
        val lowerFeatures = features.map { it.lowercase() }
        if (lowerFeatures.any { it.contains("female") } ||
            Regex("(^|[^a-z])female([^a-z]|$)").containsMatchIn(lowerName) ||
            lowerName.endsWith("-f")) {
            return VoiceGender.FEMALE
        }
        if (lowerFeatures.any { it.contains("male") } ||
            Regex("(^|[^a-z])male([^a-z]|$)").containsMatchIn(lowerName) ||
            lowerName.endsWith("-m")) {
            return VoiceGender.MALE
        }
        return when {
            lowerName.contains("-ban-") || lowerName.contains("-ene-") || lowerName.contains("-bnf-") ->
                VoiceGender.FEMALE
            lowerName.contains("-baa-") || lowerName.contains("-bab-") ||
                lowerName.contains("-bnd-") || lowerName.contains("-bng-") ->
                VoiceGender.MALE
            else -> null
        }
    }

    /**
     * ফোনে আলাদা ছেলে/মেয়ে ভয়েস না থাকলে পিচ সামঞ্জস্য করে ছেলে ও মেয়ে কণ্ঠ স্পষ্ট করে।
     */
    fun effectivePitch(
        basePitch: Float,
        target: VoiceGender,
        detectedDeviceGender: VoiceGender?
    ): Float {
        val clean = basePitch.coerceIn(0.65f, 1.45f)
        if (detectedDeviceGender == target) return clean
        return when (target) {
            VoiceGender.FEMALE -> when (detectedDeviceGender) {
                VoiceGender.MALE -> (clean * 1.24f).coerceIn(0.80f, 1.40f)
                else -> (clean * 1.05f).coerceIn(0.80f, 1.35f)
            }
            VoiceGender.MALE -> (clean * 0.78f).coerceIn(0.65f, 1.10f)
        }
    }
}

object GeminiVoiceCatalog {
    data class VoiceSpec(val name: String, val gender: VoiceGender, val styleBn: String)

    val ALL: List<VoiceSpec> = listOf(
        VoiceSpec("Kore", VoiceGender.FEMALE, "পরিষ্কার ও শান্ত"),
        VoiceSpec("Puck", VoiceGender.MALE, "প্রাণবন্ত ও দ্রুত"),
        VoiceSpec("Aoede", VoiceGender.FEMALE, "উষ্ণ ও স্বাভাবিক"),
        VoiceSpec("Charon", VoiceGender.MALE, "গম্ভীর ও স্পষ্ট"),
        VoiceSpec("Leda", VoiceGender.FEMALE, "মিষ্টি ও ভদ্র"),
        VoiceSpec("Fenrir", VoiceGender.MALE, "দৃঢ় ও প্রফেশনাল"),
        VoiceSpec("Zephyr", VoiceGender.FEMALE, "উজ্জ্বল"),
        VoiceSpec("Orus", VoiceGender.MALE, "শান্ত ও ভদ্র"),
        VoiceSpec("Callirrhoe", VoiceGender.FEMALE, "সাবলীল")
    )

    fun genderOf(name: String): VoiceGender =
        ALL.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.gender ?: VoiceGender.FEMALE

    fun displayLabel(name: String): String {
        val spec = ALL.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
            ?: return name
        val tag = if (spec.gender == VoiceGender.MALE) "👨 ছেলে কণ্ঠ" else "👩 মেয়ে কণ্ঠ"
        return "${spec.name} · $tag (${spec.styleBn})"
    }

    fun resolveVoiceForGender(savedVoice: String, target: VoiceGender): String {
        val existing = ALL.firstOrNull { it.name.equals(savedVoice.trim(), ignoreCase = true) }
        if (existing != null && existing.gender == target) return existing.name
        return if (target == VoiceGender.MALE) "Puck" else "Kore"
    }
}

// ---------------------------------------------------------------- ৭ দিনের কল ইতিহাস

data class DailyHistoryPoint(
    val dateKey: String,   // yyyy-MM-dd
    val label: String,     // যেমন "22" বা "আজ"
    val calls: Int,
    val answered: Int,
    val aiCalls: Int
)

// ---------------------------------------------------------------- নিরাপদ ব্যাকআপ (API key বাদে)

data class SafeBackupPayload(
    val templates: List<ScriptTemplate>,
    val campaigns: List<CampaignProfile>,
    val vipNumbers: List<String>,
    val dncNumbers: List<String>
)

object SafeBackupLogic {
    fun encode(payload: SafeBackupPayload): String {
        val root = linkedMapOf<String, Any?>(
            "version" to 1,
            "note" to "SIM Voice Call safe backup (API keys excluded)",
            "templates" to payload.templates.map {
                linkedMapOf<String, Any?>("id" to it.id, "title" to it.title, "body" to it.body)
            },
            "campaigns" to payload.campaigns.map {
                linkedMapOf<String, Any?>(
                    "id" to it.id,
                    "name" to it.name,
                    "template" to it.template,
                    "voiceSource" to it.voiceSource,
                    "repeat" to it.repeat,
                    "delaySec" to it.delaySec,
                    "aiGreeting" to it.aiGreeting,
                    "aiSystemPrompt" to it.aiSystemPrompt
                )
            },
            "vip" to payload.vipNumbers,
            "dnc" to payload.dncNumbers
        )
        return MiniJson.stringify(root)
    }

    fun decode(json: String): SafeBackupPayload? {
        val root = try { MiniJson.parse(json) as? Map<*, *> } catch (e: Exception) { null }
            ?: return null
        val tpls = (root["templates"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val title = m["title"]?.toString()?.trim().orEmpty()
            val body = m["body"]?.toString()?.trim().orEmpty()
            if (title.isEmpty() || body.isEmpty()) return@mapNotNull null
            ScriptTemplate(
                id = m["id"]?.toString()?.ifBlank { null } ?: "tpl_${System.nanoTime()}",
                title = title,
                body = body,
                builtIn = false
            )
        } ?: emptyList()
        val camps = (root["campaigns"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val name = m["name"]?.toString()?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            CampaignProfile(
                id = m["id"]?.toString()?.ifBlank { null } ?: "camp_${System.nanoTime()}",
                name = name,
                template = m["template"]?.toString() ?: Scripts.DEFAULT_TEMPLATE,
                voiceSource = m["voiceSource"]?.toString() ?: "TTS",
                repeat = (m["repeat"] as? Number)?.toInt() ?: 1,
                delaySec = (m["delaySec"] as? Number)?.toInt() ?: 10,
                aiGreeting = m["aiGreeting"]?.toString() ?: "",
                aiSystemPrompt = m["aiSystemPrompt"]?.toString() ?: ""
            )
        } ?: emptyList()
        val vip = (root["vip"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?: emptyList()
        val dnc = (root["dnc"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?: emptyList()
        return SafeBackupPayload(tpls, camps, vip, dnc)
    }
}

enum class AudioOutputMode { AUTO, LOOPBACK, SPEAKER }

enum class TargetCallRoute { WIRED_LOOPBACK, SPEAKER }

object AudioRouteLogic {
    fun fromPref(raw: String?): AudioOutputMode = when (raw?.trim()?.uppercase()) {
        "LOOPBACK" -> AudioOutputMode.LOOPBACK
        "SPEAKER" -> AudioOutputMode.SPEAKER
        else -> AudioOutputMode.AUTO
    }

    fun targetRoute(mode: AudioOutputMode, hasWiredAudio: Boolean): TargetCallRoute = when (mode) {
        AudioOutputMode.SPEAKER -> TargetCallRoute.SPEAKER
        AudioOutputMode.LOOPBACK, AudioOutputMode.AUTO ->
            if (hasWiredAudio) TargetCallRoute.WIRED_LOOPBACK else TargetCallRoute.SPEAKER
    }

    fun effectiveMediaPercent(route: TargetCallRoute, loopbackVolumePct: Int): Int = when (route) {
        TargetCallRoute.SPEAKER -> 100
        TargetCallRoute.WIRED_LOOPBACK -> loopbackVolumePct.coerceIn(25, 100)
    }

    fun effectiveBoost(
        route: TargetCallRoute,
        speakerBoost: Boolean,
        loopbackBoost: Boolean
    ): Boolean = when (route) {
        TargetCallRoute.SPEAKER -> speakerBoost
        TargetCallRoute.WIRED_LOOPBACK -> loopbackBoost
    }

    fun evaluateLoopbackTestPeak(peakPct: Int): Pair<Boolean, String> = when {
        peakPct < 4 -> false to "মাইকে সিগন্যাল আসেনি ($peakPct%) — কেবল ও পিন সংযোগ দেখুন"
        peakPct < 40 -> true to "সিগন্যাল দুর্বল ($peakPct%) — লুপব্যাক ভলিউম ৯৫–১০০% ও বুস্ট চালু করুন, এবং ইয়ারবাড মাইকের আরও কাছে রাখুন"
        peakPct > 92 -> true to "সিগন্যাল খুব জোরে ($peakPct%) — শব্দ ফাটলে লুপব্যাক ভলিউম একটু কমান"
        else -> true to "কেবল ঠিক আছে — মাইকে পরিষ্কার সিগন্যাল যাচ্ছে ($peakPct%)"
    }

    /**
     * সস্তা ইয়ারফোন/লুপব্যাকে ভয়েস স্পষ্টতা:
     * <150Hz গুমগুম শব্দ কমানো, 150-500Hz কণ্ঠের স্বাভাবিক ভরাট ভাব রাখা,
     * 501-4000Hz কথার স্পষ্টতা বাড়ানো, >4500Hz কর্কশ শিস কমানো (millibels)।
     */
    fun clarityBandGainMb(centerHz: Int): Int = when {
        centerHz < 150 -> -300
        centerHz in 150..500 -> 150
        centerHz in 501..4000 -> 550
        centerHz > 4500 -> -200
        else -> 0
    }

    fun clampLoopbackBoostDb(db: Int): Int = db.coerceIn(0, 15)

    fun effectiveBoostGainMb(route: TargetCallRoute, speakerGainMb: Int): Int =
        effectiveBoostGainMb(route, speakerGainMb, loopbackBoostDb = 11)

    fun effectiveBoostGainMb(
        route: TargetCallRoute,
        speakerGainMb: Int,
        loopbackBoostDb: Int
    ): Int = when (route) {
        TargetCallRoute.SPEAKER -> speakerGainMb
        TargetCallRoute.WIRED_LOOPBACK -> clampLoopbackBoostDb(loopbackBoostDb) * 100
    }

    fun boostLevelWarningBn(db: Int): String = when (val clamped = clampLoopbackBoostDb(db)) {
        0 -> "অতিরিক্ত বুস্ট বন্ধ — শুধু স্বাভাবিক ভলিউম চলবে"
        in 1..10 -> "নিরাপদ ও পরিষ্কার বুস্ট (+${clamped}dB)"
        in 11..13 -> "জোরালো বুস্ট (+${clamped}dB) — বেশিরভাগ ইয়ারফোনে পরিষ্কার শোনাবে"
        else -> "সর্বোচ্চ বুস্ট (+${clamped}dB) — শব্দ ফাটলে একটু কমিয়ে নিন"
    }
}
