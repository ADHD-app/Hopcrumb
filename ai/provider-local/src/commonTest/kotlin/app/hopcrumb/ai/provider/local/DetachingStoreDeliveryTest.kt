package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.provider.local.TestModels.PRIMARY
import app.hopcrumb.ai.provider.local.TestModels.PRIMARY_CONTENT
import app.hopcrumb.core.domain.model.ModelFailure
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Once the store has delivered the model, the app owns it and the store forgets the pack (no re-download on updates). */
class DetachingStoreDeliveryTest {
    private val fs = FakeFileSystem()
    private val packDir = "/files/assetpacks/helper_primary/assets".toPath()
    private val ownDir = "/no_backup/models".toPath()
    private val store = FakeModelDelivery(fs, packDir).apply { storeManaged = true }
    private val delivery = DetachingStoreDelivery(store, ownDir, fs)
    private val owned = ownDir / "${PRIMARY.id}-v${PRIMARY.version}" / PRIMARY.fileName

    @Test
    fun aDeliveredPack_isMovedIntoAppStorage_andTheStoreForgetsIt() = runTest {
        store.script.send(DeliveryEvent.Progress(5, PRIMARY.sizeBytes))
        store.script.send(store.deliver(PRIMARY, PRIMARY_CONTENT))

        val events = delivery.fetch(PRIMARY, wifiOnly = true).toList()

        assertEquals(DeliveryEvent.Progress(5, PRIMARY.sizeBytes), events.first())
        assertEquals(DeliveryEvent.Delivered(owned.toString()), events.last())
        assertEquals(PRIMARY_CONTENT, fs.read(owned) { readUtf8() })
        assertFalse(fs.exists(store.pathOf(PRIMARY)))
        assertEquals(listOf(PRIMARY.id), store.removed)
        assertTrue(delivery.storeManaged)
    }

    @Test
    fun aPackTheStoreInstalledByItself_isDetachedWhenLocated() = runTest {
        // For example an app update from a build that kept the file in the pack.
        store.deliver(PRIMARY, PRIMARY_CONTENT)

        assertEquals(owned.toString(), delivery.locate(PRIMARY))
        assertEquals(listOf(PRIMARY.id), store.removed)

        // Later looks and fetches use the app's file; the store is not asked again.
        assertEquals(owned.toString(), delivery.locate(PRIMARY))
        assertEquals(listOf(DeliveryEvent.Delivered(owned.toString())), delivery.fetch(PRIMARY, wifiOnly = true).toList())
        assertEquals(0, store.fetches)
        assertEquals(1, store.removed.size)
    }

    @Test
    fun nothingAnywhere_locatesNothing() = runTest {
        assertNull(delivery.locate(PRIMARY))
        assertTrue(store.removed.isEmpty())
    }

    @Test
    fun aFailedFetch_passesThroughUnchanged() = runTest {
        store.script.send(DeliveryEvent.Failed(ModelFailure.NO_NETWORK))
        assertEquals(listOf(DeliveryEvent.Failed(ModelFailure.NO_NETWORK)), delivery.fetch(PRIMARY, wifiOnly = true).toList())
        assertTrue(store.removed.isEmpty())
    }

    @Test
    fun aTruncatedAppFile_isNotUsed() = runTest {
        fs.createDirectories(owned.parent!!)
        fs.write(owned) { writeUtf8("short") }
        assertNull(delivery.locate(PRIMARY))
    }

    @Test
    fun remove_deletesTheAppFileAndThePack() = runTest {
        store.deliver(PRIMARY, PRIMARY_CONTENT)
        delivery.locate(PRIMARY)

        delivery.remove(PRIMARY)

        assertFalse(fs.exists(owned))
        assertFalse(fs.exists(owned.parent!!))
        assertEquals(2, store.removed.size)
        assertNull(delivery.locate(PRIMARY))
    }
}
