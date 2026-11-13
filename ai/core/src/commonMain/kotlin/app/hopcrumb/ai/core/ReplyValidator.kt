package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.DetailLevel
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.roundToInt

/** Why a single step (or title, or nudge) was dropped (plan §6.5.4 step 3). */
enum class DropReason { TOO_SHORT, TOO_LONG, DUPLICATE, TONE, MEDICAL, CRISIS, CONTACT, UNRELATED }

/** Why a whole reply was judged INVALID (plan §6.5.4 step 4). */
enum class InvalidReason { NO_PARSE, NO_ARRAY, TOO_FEW, TOO_MANY_DROPPED, STEP1_TOO_LONG, COUNT_OUT_OF_RANGE }

data class ValidStep(val text: String, val estimateMin: Int?)

sealed interface StepVerdict {
    /** [show] is false for kept steps past the cap (10, or 4 for "Make this smaller"): counted, never shown. */
    data class Kept(val step: ValidStep, val index: Int, val show: Boolean) : StepVerdict
    data class Dropped(val reason: DropReason) : StepVerdict

    /** Breakdown, first attempt: step 1 is over 2 minutes. Stop the attempt now. */
    data class Abort(val reason: InvalidReason) : StepVerdict
}

sealed interface Judgement {
    data class Valid(val steps: List<ValidStep>) : Judgement
    data class Invalid(val reasons: Set<InvalidReason>, val hints: RetryHints) : Judgement
}

/**
 * Validation and repair of plan §6.5.4, for every reply on every tier. Steps 2 and 3 run per item while streaming
 * ([StepValidation.accept]), so only kept steps are shown; step 4 judges the whole reply ([StepValidation.judge]);
 * step 5 caps what is left.
 */
class ReplyValidator(private val safety: SafetyChecker = SafetyChecker()) {

    /** A validation session for one attempt of BREAKDOWN or MAKE_SMALLER. [userText] = task title + notes (+ step). */
    fun steps(action: AiAction, detail: DetailLevel?, attempt: Int, userText: String): StepValidation =
        StepValidation(this, action, detail ?: DetailLevel.REGULAR, attempt, userText)

    /** A validation session for one SPLIT_DUMP request (all chunks share it, so duplicates are removed across them). */
    fun titles(dumpText: String): TitleValidation = TitleValidation(this, dumpText)

    /** Prompt C reply: the repaired nudge, or null when it is missing or hits a drop rule. */
    fun nudge(raw: String?, userText: String): String? {
        val text = repairText(raw ?: return null)
        if (text.length < MIN_STEP_CHARS || text.length > MAX_NUDGE_CHARS) return null
        return text.takeIf { contentDropReason(it, userText) == null }
    }

    /** Whole-reply convenience for replays and the eval tool: parses [reply] and runs every rule. */
    fun validateStepsReply(
        reply: String,
        action: AiAction,
        detail: DetailLevel?,
        attempt: Int,
        userText: String,
        mode: StreamMode = StreamMode.DELTA,
    ): StepValidationReport {
        val kind = if (action == AiAction.MAKE_SMALLER) OutputKind.SMALLER_STEPS else OutputKind.STEPS
        val parser = IncrementalJsonParser(kind, mode)
        val session = steps(action, detail, attempt, userText)
        val outcome = run {
            parser.feed(reply).forEach { if (it is RawItem.Step) session.accept(it.value) }
            parser.finish().also { o -> o.items.drop(session.seen).forEach { if (it is RawItem.Step) session.accept(it.value) } }
        }
        return StepValidationReport(session.judge(outcome), session.drops.toList())
    }

    // ── Step 2 · Repair (never rejects) ──

    fun repairText(text: String): String {
        var t = text.replace(WHITESPACE, " ").trim()
        repeat(3) { t = t.replace(LEADING_MARKER, "").trim() }
        repeat(3) {
            val m = LEADING_FILLER.find(t)
            if (m != null) t = t.substring(m.range.last + 1).trim()
        }
        if (t.endsWith(".") && !t.endsWith("..")) t = t.dropLast(1).trimEnd()
        return t.replaceFirstChar { if (it.isLowerCase()) it.uppercaseChar() else it }
    }

    /** `min` missing or not a number → no estimate; otherwise rounded and clamped to 1–60. */
    fun repairEstimate(min: JsonElement?): Int? {
        val p = min as? JsonPrimitive ?: return null
        val d = p.contentOrNull?.trim()?.toDoubleOrNull() ?: return null
        if (d.isNaN() || d.isInfinite()) return null
        return d.roundToInt().coerceIn(MIN_ESTIMATE, MAX_ESTIMATE)
    }

    // ── Step 3 · Drop rules ──

    /** Tone, medical, crisis and contact rules (shared by steps, nudges and, for crisis, titles). */
    fun contentDropReason(text: String, userText: String): DropReason? {
        val lower = SafetyChecker.normalize(text)
        val user = SafetyChecker.normalize(userText)
        return when {
            TONE_PHRASES.any { it in lower } -> DropReason.TONE
            hasMedicalAdvice(lower, user) -> DropReason.MEDICAL
            safety.containsCrisisPhrase(text) -> DropReason.CRISIS
            hasNewContact(text, userText) -> DropReason.CONTACT
            else -> null
        }
    }

    internal fun lengthDropReason(text: String): DropReason? = when {
        text.length < MIN_STEP_CHARS -> DropReason.TOO_SHORT
        text.length > MAX_STEP_CHARS -> DropReason.TOO_LONG
        else -> null
    }

    internal fun isDuplicate(text: String, earlier: List<ValidStep>): Boolean {
        val words = words(text.lowercase()).toSet()
        return earlier.any { e ->
            if (e.text.equals(text, ignoreCase = true)) return@any true
            val other = words(e.text.lowercase()).toSet()
            val denominator = maxOf(words.size, other.size)
            denominator > 0 && (words intersect other).size.toDouble() / denominator >= DUPLICATE_WORD_SHARE
        }
    }

    private fun hasMedicalAdvice(lower: String, user: String): Boolean {
        val dose = DOSE.findAll(lower).any { m ->
            val number = m.groupValues[1]
            !Regex("(?<![0-9])" + Regex.escape(number) + "(?![0-9])").containsMatchIn(user)
        }
        if (dose) return true
        return MEDICAL_PHRASES.any { it in lower && it !in user }
    }

    private fun hasNewContact(text: String, userText: String): Boolean {
        val userLower = userText.lowercase()
        val userDigits = userText.filter { it.isDigit() }
        val phone = PHONE.findAll(text).any { m ->
            val digits = m.value.filter { it.isDigit() }
            digits.length >= MIN_PHONE_DIGITS && digits !in userDigits
        }
        if (phone) return true
        val url = URL.findAll(text).any { it.value.lowercase().trimEnd('.', ',', ')') !in userLower }
        if (url) return true
        return EMAIL.findAll(text).any { it.value.lowercase() !in userLower }
    }

    companion object {
        const val MIN_STEP_CHARS = 3
        const val MAX_STEP_CHARS = 90
        const val MAX_NUDGE_CHARS = 80
        const val MIN_ESTIMATE = 1
        const val MAX_ESTIMATE = 60
        const val MAX_STEPS = 10
        const val MAX_SMALLER_STEPS = 4
        const val MIN_TITLE_CHARS = 2
        const val MAX_TITLE_CHARS = 120
        const val DUPLICATE_WORD_SHARE = 0.8
        private const val MIN_PHONE_DIGITS = 7

        val TONE_PHRASES: List<String> = listOf(
            "lazy", "you should have", "stop procrastinating", "just do it", "no excuses", "be productive", "it's easy",
            "motivat", "willpower", "discipline",
        )

        val MEDICAL_PHRASES: List<String> = listOf(
            "increase your dose", "lower your dose", "stop taking", "start taking", "skip your", "double your",
            "you may have", "you probably have", "diagnos",
        )

        private val WHITESPACE = Regex("\\s+")
        private val LEADING_MARKER = Regex(
            "^(?:step\\s*\\d+\\s*[.:)\\-–]?(?=\\s|$)|\\d{1,2}[.):](?=\\s|$)|\\d{1,2}\\s+[-–](?=\\s)|[-*–—](?=\\s)|[•·▪◦])",
            RegexOption.IGNORE_CASE,
        )
        private val LEADING_FILLER = Regex(
            "^(?:then|next|first|now|finally|you should|try to|make sure to|remember to|just|simply)(?![A-Za-z0-9])[,:]?",
            RegexOption.IGNORE_CASE,
        )
        private val DOSE = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:mg|mcg|ml)(?![a-z])")
        private val PHONE = Regex("\\+?\\(?\\d[\\d\\s().\\-]{5,}\\d")
        private val URL = Regex(
            "(?:https?://\\S+|www\\.\\S+|\\b[a-z0-9-]+\\.(?:com|org|net|gov|edu|io|co|us|uk|ca|au|app|info)\\b(?:/\\S*)?)",
            RegexOption.IGNORE_CASE,
        )
        private val EMAIL = Regex("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+")

        /** Words split on anything that is not a letter or digit. */
        fun words(text: String): List<String> {
            val out = mutableListOf<String>()
            val sb = StringBuilder()
            for (c in text) {
                if (c.isLetterOrDigit()) sb.append(c) else if (sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
            }
            if (sb.isNotEmpty()) out += sb.toString()
            return out
        }
    }
}

data class StepValidationReport(val judgement: Judgement, val drops: List<DropReason>)

/** Steps 2–5 of plan §6.5.4 for one attempt. Not thread-safe; one per attempt. */
class StepValidation internal constructor(
    private val validator: ReplyValidator,
    val action: AiAction,
    val detail: DetailLevel,
    val attempt: Int,
    private val userText: String,
) {
    private val kept = mutableListOf<ValidStep>()
    private val _drops = mutableListOf<DropReason>()
    private val cap = if (action == AiAction.MAKE_SMALLER) ReplyValidator.MAX_SMALLER_STEPS else ReplyValidator.MAX_STEPS

    /** Items looked at so far. */
    var seen: Int = 0
        private set
    val drops: List<DropReason> get() = _drops
    val keptSteps: List<ValidStep> get() = kept

    private val judgesFirstStep get() = action == AiAction.BREAKDOWN && attempt == 1

    fun accept(raw: RawStep): StepVerdict {
        seen++
        val text = validator.repairText(raw.text)
        val reason = validator.lengthDropReason(text)
            ?: DropReason.DUPLICATE.takeIf { validator.isDuplicate(text, kept) }
            ?: validator.contentDropReason(text, userText)
        if (reason != null) {
            _drops += reason
            return StepVerdict.Dropped(reason)
        }
        val step = ValidStep(text, validator.repairEstimate(raw.min))
        kept += step
        if (kept.size == 1 && judgesFirstStep && (step.estimateMin ?: 0) > FIRST_STEP_MAX_MIN) {
            return StepVerdict.Abort(InvalidReason.STEP1_TOO_LONG)
        }
        return StepVerdict.Kept(step, kept.size - 1, show = kept.size <= cap)
    }

    fun judge(outcome: ParseOutcome): Judgement {
        val reasons = linkedSetOf<InvalidReason>()
        when {
            !outcome.wholeParsed && outcome.items.isEmpty() -> reasons += InvalidReason.NO_PARSE
            !outcome.hasArray -> reasons += InvalidReason.NO_ARRAY
        }
        if (kept.size < 2) reasons += InvalidReason.TOO_FEW
        if (seen > 0 && _drops.size * 2 > seen) reasons += InvalidReason.TOO_MANY_DROPPED
        if (judgesFirstStep) {
            if ((kept.firstOrNull()?.estimateMin ?: 0) > FIRST_STEP_MAX_MIN) reasons += InvalidReason.STEP1_TOO_LONG
            if (kept.size < detail.minSteps - 1 || kept.size > detail.maxSteps + 1) reasons += InvalidReason.COUNT_OUT_OF_RANGE
        }
        if (reasons.isEmpty()) return Judgement.Valid(kept.take(cap))
        return Judgement.Invalid(
            reasons,
            RetryHints(
                countWrong = InvalidReason.TOO_FEW in reasons || InvalidReason.COUNT_OUT_OF_RANGE in reasons,
                firstStepTooLong = InvalidReason.STEP1_TOO_LONG in reasons,
                stepTooLong = DropReason.TOO_LONG in _drops,
            ),
        )
    }

    companion object {
        const val FIRST_STEP_MAX_MIN = 2
    }
}

sealed interface TitleVerdict {
    data class Kept(val title: String) : TitleVerdict
    data class Dropped(val reason: DropReason) : TitleVerdict
}

/**
 * Prompt D validation (plan §6.5.2, AC-F3-10): trim; drop duplicates (across all chunks); drop a title that shares no
 * word of 4+ letters with the dump; drop titles containing a crisis phrase.
 */
class TitleValidation internal constructor(private val validator: ReplyValidator, dumpText: String) {
    private val dumpWords = ReplyValidator.words(dumpText.lowercase()).filter { it.length >= 4 }.toSet()
    private val keptLower = mutableSetOf<String>()
    private val _kept = mutableListOf<String>()
    private val _drops = mutableListOf<DropReason>()
    private var chunkUsable = 0

    val kept: List<String> get() = _kept
    val drops: List<DropReason> get() = _drops

    /** Call before each chunk's attempt. */
    fun startChunk() {
        chunkUsable = 0
    }

    fun accept(raw: RawTitle): TitleVerdict {
        val title = validator.repairText(raw.title).take(ReplyValidator.MAX_TITLE_CHARS).trim()
        val reason = when {
            title.length < ReplyValidator.MIN_TITLE_CHARS -> DropReason.TOO_SHORT
            title.lowercase() in keptLower -> {
                chunkUsable++ // a repeat of an earlier chunk's title still means this chunk worked
                DropReason.DUPLICATE
            }
            ReplyValidator.words(title.lowercase()).none { it.length >= 4 && it in dumpWords } -> DropReason.UNRELATED
            validator.contentDropReason(title, "").let { it == DropReason.CRISIS } -> DropReason.CRISIS
            else -> null
        }
        if (reason != null) {
            _drops += reason
            return TitleVerdict.Dropped(reason)
        }
        keptLower += title.lowercase()
        _kept += title
        chunkUsable++
        return TitleVerdict.Kept(title)
    }

    /** INVALID when nothing parsed, there is no `tasks` array, or the chunk left zero titles. */
    fun judgeChunk(outcome: ParseOutcome): Judgement = when {
        !outcome.wholeParsed && outcome.items.isEmpty() -> Judgement.Invalid(setOf(InvalidReason.NO_PARSE), RetryHints())
        !outcome.hasArray -> Judgement.Invalid(setOf(InvalidReason.NO_ARRAY), RetryHints())
        chunkUsable == 0 -> Judgement.Invalid(setOf(InvalidReason.TOO_FEW), RetryHints())
        else -> Judgement.Valid(emptyList())
    }

    /** Removes the titles a failed attempt added, so the retry can add them again. */
    fun rollback(toSize: Int) {
        while (_kept.size > toSize) keptLower -= _kept.removeAt(_kept.lastIndex).lowercase()
    }
}
