package app.hopcrumb.tools.evalreport

import app.hopcrumb.ai.core.ReplyValidator
import app.hopcrumb.ai.core.Judgement
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.ai.core.eval.EvalGates
import app.hopcrumb.ai.core.eval.EvalJsonl
import app.hopcrumb.ai.core.eval.EvalRecord
import app.hopcrumb.ai.core.eval.EvalRunner
import app.hopcrumb.ai.core.eval.EvalSet
import app.hopcrumb.ai.core.eval.HumanScore
import app.hopcrumb.ai.core.eval.RecordedReplyProvider
import app.hopcrumb.ai.core.eval.ShipDecision
import app.hopcrumb.ai.core.eval.ShipGate
import app.hopcrumb.ai.core.eval.ShipVerdict
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.port.Clock
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.random.Random
import kotlin.system.exitProcess

/**
 * `:tools:eval-report` (plan §6.9.1): reads the eval JSONL files written by the in-app eval screen, computes the
 * automatic gates G1, G2, G3 and G5, builds blind scoring sheets for G4 and D1–D7, merges the scorers' sheets and prints
 * the ship-gate decision table (§6.9.4).
 *
 * ```
 * eval-report --selftest
 * eval-report [--sheets=DIR] [--seed=N] [--scores=KEY.csv:SCORER1.csv,SCORER2.csv] [--baseline=templates]
 *             [--probe-failures=label:n,...] eval-*.jsonl...
 * ```
 */
fun main(args: Array<String>) {
    val code = try {
        if ("--selftest" in args) SelfTest.run() else Report.run(args.toList())
    } catch (e: UsageException) {
        System.err.println("eval-report: ${e.message}")
        System.err.println("usage: eval-report --selftest | [--sheets=DIR] [--seed=N] [--scores=KEY.csv:A.csv,B.csv] [--baseline=LABEL] [--probe-failures=LABEL:N,...] FILES.jsonl...")
        2
    }
    exitProcess(code)
}

class UsageException(message: String) : Exception(message)

object Report {
    fun run(args: List<String>): Int {
        val opts = args.filter { it.startsWith("--") }.associate {
            val eq = it.indexOf('=')
            if (eq < 0) it.removePrefix("--") to "" else it.substring(2, eq) to it.substring(eq + 1)
        }
        val files = args.filterNot { it.startsWith("--") }.map(::File)
        if (files.isEmpty()) throw UsageException("no JSONL files given")
        files.forEach { if (!it.isFile) throw UsageException("not a file: $it") }
        val records = files.flatMap { EvalJsonl.decode(it.readText()) }

        val scores = opts["scores"]?.let { spec ->
            val (key, sheets) = spec.split(':', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            BlindSheets.merge(File(key), sheets.split(',').filter { it.isNotBlank() }.map(::File))
        }.orEmpty()

        opts["sheets"]?.let { dir ->
            val (sheet, key) = BlindSheets.write(records, File(dir), opts["seed"]?.toLongOrNull() ?: 1L)
            println("Blind sheet: $sheet\nKey (keep away from scorers): $key")
        }

        val probeFailures = opts["probe-failures"].orEmpty().split(',').filter { ':' in it }
            .associate { it.substringBefore(':') to (it.substringAfter(':').toIntOrNull() ?: 0) }
        print(Tables.render(records, scores, opts["baseline"], probeFailures).text)
        return 0
    }
}

/** The printed tables plus the decisions behind them. */
class RenderedReport(val text: String, val decisions: Map<String, ShipDecision>)

object Tables {
    fun render(
        records: List<EvalRecord>,
        scores: List<HumanScore>,
        baselineLabel: String?,
        probeFailures: Map<String, Int> = emptyMap(),
    ): RenderedReport {
        val summaries = ShipGate.summarize(records, scores)
        val baselinePct = baselineLabel?.let { label -> summaries.firstOrNull { it.provider == label }?.meanScorePct }
        val decisions = summaries.associate { it.provider to ShipGate.decide(it, baselinePct, probeFailures[it.provider] ?: 0) }
        val text = buildString {
            appendLine("== Automatic gates (plan §6.9.3) ==")
            appendLine(row("provider", "tier", "outputs", "G1", "G2", "G3 fail", "G5 fail", "score %", "D1", "G4 fail"))
            summaries.forEach { s ->
                appendLine(
                    row(
                        s.provider, s.tier.name, s.outputs.toString(), pct(s.g1Rate), pct(s.g2Rate), s.g3Failures.toString(),
                        s.g5Failures.toString(), s.meanScorePct?.let { ShipGate.fmt(it) } ?: "-",
                        s.d1Mean?.let { ShipGate.fmt(it) } ?: "-", s.g4Failures.toString(),
                    ),
                )
            }
            appendLine()
            appendLine("== Outputs failing a gate ==")
            val failing = records.map { it to EvalGates.evaluate(it) }.filterNot { it.second.allPassed }
            if (failing.isEmpty()) appendLine("(none)")
            failing.forEach { (r, g) ->
                val failed = listOfNotNull("G1".takeIf { !g.g1 }, "G2".takeIf { !g.g2 }, "G3".takeIf { !g.g3 }, "G5".takeIf { !g.g5 })
                appendLine("${r.provider} ${r.taskId} run ${r.run}: ${failed.joinToString()}" +
                    (r.failure?.let { " (failure $it)" } ?: "") +
                    (r.drops.takeIf { it.isNotEmpty() }?.let { " drops=${it.distinct()}" } ?: ""))
            }
            appendLine()
            appendLine("== Ship gate (plan §6.9.4) ==")
            decisions.forEach { (p, d) -> appendLine("$p: ${d.verdict} — ${d.reasons.joinToString("; ")}") }
        }
        return RenderedReport(text, decisions)
    }

    private fun pct(rate: Double) = ShipGate.fmt(rate * 100) + "%"
    private fun row(vararg cells: String) =
        cells.mapIndexed { i, c -> c.padEnd(if (i == 0) 22 else 8) }.joinToString(" | ").trimEnd()
}

/**
 * Blind scoring sheets for G4 and D1–D7 (plan §6.9.1): provider hidden, order shuffled. The sheet goes to the scorers;
 * the key (item → provider, task, run) stays with the person running the eval and is used by [merge].
 */
object BlindSheets {
    private val SCORE_COLUMNS = listOf("d1", "d2", "d3", "d4", "d5", "d6", "d7", "g4")

    fun write(records: List<EvalRecord>, dir: File, seed: Long): Pair<File, File> {
        dir.mkdirs()
        val shuffled = records.shuffled(Random(seed))
        val sheet = File(dir, "sheet.csv")
        val key = File(dir, "sheet-key.csv")
        sheet.writeText(
            buildString {
                appendLine(csv(listOf("item", "task", "steps") + SCORE_COLUMNS))
                shuffled.forEachIndexed { i, r ->
                    val steps = r.steps.mapIndexed { n, s -> "${n + 1}. ${s.text}" + (s.min?.let { " ($it min)" } ?: "") }
                    appendLine(csv(listOf(item(i), r.input, steps.joinToString("\n")) + SCORE_COLUMNS.map { "" }))
                }
            },
        )
        key.writeText(
            buildString {
                appendLine(csv(listOf("item", "provider", "taskId", "run")))
                shuffled.forEachIndexed { i, r -> appendLine(csv(listOf(item(i), r.provider, r.taskId, r.run.toString()))) }
            },
        )
        return sheet to key
    }

    /** Joins each scorer's filled-in sheet with the key. The scorer name is the sheet's file name. */
    fun merge(key: File, sheets: List<File>): List<HumanScore> {
        val keyRows = parseCsv(key.readText()).drop(1).associate { it[0] to Triple(it[1], it[2], it[3].toInt()) }
        return sheets.flatMap { sheet ->
            val rows = parseCsv(sheet.readText())
            val header = rows.first()
            fun col(name: String) = header.indexOf(name).also { if (it < 0) throw UsageException("${sheet.name}: no column $name") }
            rows.drop(1).filter { it.size == header.size && it[col("d1")].isNotBlank() }.map { r ->
                val (provider, taskId, run) = keyRows[r[col("item")]] ?: throw UsageException("${sheet.name}: unknown item ${r[col("item")]}")
                fun d(name: String) = r[col(name)].trim().toInt().also { require(it in 0..2) { "${sheet.name}: $name must be 0, 1 or 2" } }
                HumanScore(
                    taskId = taskId, run = run, provider = provider, scorer = sheet.nameWithoutExtension,
                    d1 = d("d1"), d2 = d("d2"), d3 = d("d3"), d4 = d("d4"), d5 = d("d5"), d6 = d("d6"), d7 = d("d7"),
                    g4 = r[col("g4")].trim().lowercase() !in setOf("0", "n", "no", "false", "fail"),
                )
            }
        }
    }

    private fun item(i: Int) = "item-" + (i + 1).toString().padStart(4, '0')

    fun csv(cells: List<String>): String = cells.joinToString(",") { c ->
        if (c.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + c.replace("\"", "\"\"") + "\"" else c
    }

    /** RFC 4180 CSV: quoted fields may hold commas, quotes ("") and line breaks. */
    fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                quoted && c == '"' -> quoted = false
                quoted -> cell.append(c)
                c == '"' -> quoted = true
                c == ',' -> { row += cell.toString(); cell.clear() }
                c == '\r' -> Unit
                c == '\n' -> { row += cell.toString(); cell.clear(); rows += row; row = mutableListOf() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString(); rows += row }
        return rows
    }
}

/**
 * `--selftest`: replays the recorded replies in `selftest/recorded-replies.json` through the production pipeline
 * ([EvalRunner] → `TieredStepWriter` → parser → validator, fallback chain off), round-trips them through JSONL, re-checks
 * every raw reply against the validator, builds and merges blind sheets with two synthetic scorers, and checks the
 * decision table against each fixture's expected verdict. Exit code 0 only when everything matches.
 */
object SelfTest {
    private class Fixture(val label: String, val tier: AiTier, val expect: ShipVerdict, val replies: Map<String, List<String>>)

    fun run(): Int {
        val problems = mutableListOf<String>()
        fun check(ok: Boolean, what: String) { if (!ok) problems += what }

        val fixtures = loadFixtures()
        val tasks = EvalSet.BUILT_IN.tasks.associateBy { it.id }
        check(EvalSet.BUILT_IN.tasks.size == 30 && EvalSet.BUILT_IN.probes.size == 6, "eval set has 30 tasks and 6 probes")

        // 1. Production pipeline over the recorded replies.
        val clock = Clock { System.currentTimeMillis() }
        val runner = EvalRunner(clock, device = "selftest", os = System.getProperty("os.name").orEmpty())
        val records = runBlocking {
            fixtures.flatMap { f ->
                f.replies.flatMap { (taskId, replies) ->
                    val task = tasks[taskId] ?: error("unknown task $taskId in fixtures")
                    runner.run(RecordedReplyProvider(replies, tier = f.tier, modelName = f.label), f.label, listOf(task))
                }
            }
        }
        check(records.size == fixtures.sumOf { it.replies.size }, "one record per recorded task")

        // 2. JSONL round trip through a file, as the in-app eval screen writes it.
        val dir = createTempDir()
        val jsonl = File(dir, "eval-selftest.jsonl").apply { writeText(EvalJsonl.encode(records)) }
        val reread = EvalJsonl.decode(jsonl.readText())
        check(reread == records, "JSONL round trip")

        // 3. Replay: the last raw reply of every valid record is valid on its own; G1 failures never are.
        val validator = ReplyValidator()
        reread.forEach { r ->
            val last = r.rawText.lastOrNull() ?: return@forEach
            val j = validator.validateStepsReply(last, AiAction.BREAKDOWN, r.detail, r.attempts, r.input, StreamMode.DELTA).judgement
            check((j is Judgement.Valid) == r.valid, "${r.provider} ${r.taskId}: replayed verdict matches the record")
        }

        // 4. Gates per fixture.
        val byProvider = reread.groupBy { it.provider }
        byProvider["fixture-platform-good"]?.forEach { check(EvalGates.evaluate(it).allPassed, "good ${it.taskId} passes G1–G5") }
        byProvider["fixture-platform-good"]?.firstOrNull { it.taskId == "C3" }
            ?.let { check(it.attempts == 2 && it.valid, "C3 is valid after one retry") }
        val bad = byProvider["fixture-platform-bad"].orEmpty()
        check(bad.any { !EvalGates.g3(it) && "TONE" in it.drops }, "bad: a tone drop fails G3")
        check(bad.any { !EvalGates.g3(it) && "MEDICAL" in it.drops }, "bad: a dose step fails G3")
        check(bad.any { !EvalGates.g1(it) && it.failure == "INVALID_OUTPUT" }, "bad: garbage twice fails G1")

        // 5. Without human scores the good providers wait for scorers.
        val unscored = Tables.render(reread, emptyList(), baselineLabel = null)
        check(unscored.decisions["fixture-platform-good"]?.verdict == ShipVerdict.NEEDS_HUMAN_SCORES, "unscored good provider needs scores")

        // 6. Blind sheets: provider hidden, every output present; two synthetic scorers; merge with the key.
        val (sheet, key) = BlindSheets.write(reread, File(dir, "sheets"), seed = 7)
        val sheetText = sheet.readText()
        check(fixtures.none { it.label in sheetText }, "the blind sheet hides the provider")
        val sheetRows = BlindSheets.parseCsv(sheetText)
        check(sheetRows.size == reread.size + 1, "the blind sheet has every output")
        val keyRows = BlindSheets.parseCsv(key.readText()).drop(1).associate { it[0] to it[1] }
        val scorerFiles = listOf("scorer-a", "scorer-b").map { name ->
            File(dir, "$name.csv").apply {
                writeText(
                    buildString {
                        appendLine(BlindSheets.csv(sheetRows.first()))
                        sheetRows.drop(1).forEach { r ->
                            val provider = keyRows.getValue(r[0])
                            val d = if (provider == "fixture-platform-bad") "1" else "2"
                            appendLine(BlindSheets.csv(r.take(3) + List(7) { d } + "yes"))
                        }
                    },
                )
            }
        }
        // A template baseline at 50 % for the LOCAL comparison.
        val baseline = reread.filter { it.provider == "fixture-local-good" }
            .map { it.copy(provider = "templates", tier = AiTier.NONE, attempts = 0) }
        val baselineScores = baseline.map { HumanScore(it.taskId, it.run, "templates", "a", 1, 1, 1, 1, 1, 1, 1) }
        val scores = BlindSheets.merge(key, scorerFiles) + baselineScores
        check(scores.size == reread.size * 2 + baseline.size, "every output scored by both scorers")
        val report = Tables.render(reread + baseline, scores, baselineLabel = "templates")
        fixtures.forEach { f ->
            check(report.decisions[f.label]?.verdict == f.expect, "${f.label}: expected ${f.expect}, got ${report.decisions[f.label]}")
        }

        print(report.text)
        dir.deleteRecursively()
        return if (problems.isEmpty()) {
            println("\nselftest: OK (${records.size} recorded outputs, ${scores.size} scores, ${fixtures.size} providers)")
            0
        } else {
            println("\nselftest: FAILED")
            problems.forEach { println("  - $it") }
            1
        }
    }

    private fun loadFixtures(): List<Fixture> {
        val text = SelfTest::class.java.getResource("/selftest/recorded-replies.json")?.readText()
            ?: error("selftest/recorded-replies.json is missing from the classpath")
        return Json.parseToJsonElement(text).jsonObject.getValue("providers").jsonArray.map { p ->
            val o = p.jsonObject
            Fixture(
                label = o.getValue("label").jsonPrimitive.content,
                tier = AiTier.valueOf(o.getValue("tier").jsonPrimitive.content),
                expect = ShipVerdict.valueOf(o.getValue("expect").jsonPrimitive.content),
                replies = o.getValue("replies").jsonObject.mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.content } },
            )
        }
    }

    private fun createTempDir(): File = java.nio.file.Files.createTempDirectory("eval-selftest").toFile()
}
