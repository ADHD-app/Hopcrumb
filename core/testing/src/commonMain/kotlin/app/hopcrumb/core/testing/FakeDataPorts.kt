package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.ExportWriter
import app.hopcrumb.core.domain.port.ImportReader
import app.hopcrumb.core.domain.port.ImportResult
import app.hopcrumb.core.domain.port.TransactionRunner
import app.hopcrumb.core.domain.usecase.ExportSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Pass-through [TransactionRunner]. With a [db] it also rolls the in-memory tables back when the outermost block
 * throws, like a SQLite transaction. [transactions] counts outermost blocks; [inTransaction] is true while one runs, so
 * fakes and tests can check that a write happened inside a transaction.
 */
class FakeTransactionRunner(private val db: InMemoryDatabase? = null) : TransactionRunner {
    var transactions: Int = 0
        private set
    var rollbacks: Int = 0
        private set
    private var depth = 0

    val inTransaction: Boolean get() = depth > 0

    override suspend fun <R> inTransaction(block: suspend () -> R): R {
        val outermost = depth == 0
        val snapshot = if (outermost) db?.snapshot() else null
        if (outermost) transactions++
        depth++
        try {
            return block()
        } catch (e: Throwable) {
            if (outermost && snapshot != null) {
                db?.restore(snapshot)
                rollbacks++
            }
            throw e
        } finally {
            depth--
        }
    }
}

/** In-memory [DeviceStateRepository]; seed or inspect [current] directly. */
class InMemoryDeviceStateRepository(initial: DeviceState = DeviceState()) : DeviceStateRepository {
    private val flow = MutableStateFlow(initial)
    override val state: StateFlow<DeviceState> = flow

    val current: DeviceState get() = flow.value

    override suspend fun update(transform: (DeviceState) -> DeviceState) {
        flow.update(transform)
    }

    override suspend fun incrementSessionCount(): Int {
        flow.update { it.copy(sessionCount = it.sessionCount + 1) }
        return flow.value.sessionCount
    }

    /** What `:data` HopcrumbDataEraser does: keep entitlement, model record and AI guards, reset the rest. */
    fun resetKeepingDeviceFacts() {
        flow.update { DeviceState(entitlement = it.entitlement, localModel = it.localModel, aiGuards = it.aiGuards) }
    }
}

/** Records the snapshots it was given and returns a fake path per format. */
/** Returns [result] for every import and records the texts it was given. */
class FakeImportReader(var result: ImportResult = ImportResult.Imported(0, 0, 0)) : ImportReader {
    val imported = mutableListOf<String>()

    override suspend fun import(json: String): ImportResult {
        imported += json
        return result
    }
}

class FakeExportWriter(private val dir: String = "/tmp/hopcrumb-test/cache/export") : ExportWriter {
    data class Written(val path: String, val snapshot: ExportSnapshot)

    val written = mutableListOf<Written>()

    override suspend fun writeJson(snapshot: ExportSnapshot): String = record("json", snapshot)

    override suspend fun writeMarkdown(snapshot: ExportSnapshot): String = record("md", snapshot)

    private fun record(extension: String, snapshot: ExportSnapshot): String {
        val path = "$dir/hopcrumb-export-${snapshot.exportedAt}.$extension"
        written += Written(path, snapshot)
        return path
    }
}
