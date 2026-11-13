package app.hopcrumb.ai.core

import java.io.File
import kotlin.test.Test

/** Writes the prompt golden files when RECORD_GOLDENS=1; otherwise does nothing. Review the diff before committing. */
class GoldenRecorder {
    @Test
    fun record() {
        if (System.getenv("RECORD_GOLDENS") != "1") return
        val dir = File("src/commonTest/resources/golden").apply { mkdirs() }
        PromptGoldens.render().forEach { (name, text) -> File(dir, "$name.txt").writeText(text) }
    }
}
