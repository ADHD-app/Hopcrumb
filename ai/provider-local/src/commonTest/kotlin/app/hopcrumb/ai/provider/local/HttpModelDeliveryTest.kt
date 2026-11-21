package app.hopcrumb.ai.provider.local

import app.cash.turbine.test
import app.hopcrumb.core.domain.model.ModelFailure
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HttpModelDeliveryTest {
    private val dir = TestModels.DIR
    private val bytes = ByteArray(100_000) { (it * 31 % 251).toByte() }
    private val entry = TestModels.PRIMARY.copy(
        fileName = "helper.gguf",
        sizeBytes = bytes.size.toLong(),
        sha256 = bytes.toByteString().sha256().hex(),
    )
    private val target = dir / entry.fileName
    private val part = dir / "${entry.fileName}.part"
    private val tag = dir / "${entry.fileName}.etag"
    private val fs = FakeFileSystem().apply { createDirectories(dir) }

    /** Serves [content] like R2: Range, If-Range against [etag], 416 past the end. */
    private inner class FakeServer(var content: ByteArray = bytes, var etag: String? = "\"v1\"") {
        val requests = mutableListOf<HttpRequestData>()
        var forcedStatus: Int? = null
        var ignoreRange = false

        /** The next response stops after this many body bytes (a dropped connection). */
        var cutNextAfter: Int? = null

        val engine = MockEngine { req ->
            requests += req
            forcedStatus?.let { return@MockEngine respond("", HttpStatusCode.fromValue(it)) }
            val range = req.headers[HttpHeaders.Range]
            val ifRange = req.headers[HttpHeaders.IfRange]
            val start = range?.takeIf { !ignoreRange && (ifRange == null || ifRange == etag) }
                ?.removePrefix("bytes=")?.removeSuffix("-")?.toInt()
            if (start != null && start >= content.size) {
                return@MockEngine respond("", HttpStatusCode.RequestedRangeNotSatisfiable)
            }
            val from = start ?: 0
            var body = content.copyOfRange(from, content.size)
            cutNextAfter?.let { cut -> body = body.copyOf(minOf(cut, body.size)) }
            cutNextAfter = null
            val headers = buildList {
                add(HttpHeaders.ContentLength to listOf((content.size - from).toString()))
                etag?.let { add(HttpHeaders.ETag to listOf(it)) }
                if (start != null) add(HttpHeaders.ContentRange to listOf("bytes $from-${content.size - 1}/${content.size}"))
            }
            respond(
                ByteReadChannel(body),
                if (start != null) HttpStatusCode.PartialContent else HttpStatusCode.OK,
                headersOf(*headers.toTypedArray()),
            )
        }
    }

    private class FakeNetwork(var online: Boolean = true, var unmetered: Boolean = true) : NetworkStatus {
        override fun isOnline() = online
        override fun isUnmetered() = unmetered
    }

    private fun TestScope.delivery(
        server: FakeServer,
        network: NetworkStatus = AssumeUnmeteredNetwork,
        url: String? = "https://models.example/v1/helper.gguf",
    ) = HttpModelDelivery(
        urlFor = { url },
        dir = dir,
        fileSystem = fs,
        client = HttpClient(server.engine) { expectSuccess = false },
        network = network,
        io = StandardTestDispatcher(testScheduler),
        progressStepBytes = 16_384,
    )

    private fun assertDeliveredIntact(events: List<DeliveryEvent>) {
        assertEquals(DeliveryEvent.Delivered(target.toString()), events.last())
        assertContentEquals(bytes, fs.read(target) { readByteArray() })
        assertFalse(fs.exists(part))
        assertFalse(fs.exists(tag))
        val progress = events.filterIsInstance<DeliveryEvent.Progress>().map { it.bytes }
        assertEquals(progress.sorted(), progress, "progress never goes back within one transfer")
        if (progress.isNotEmpty()) assertEquals(entry.sizeBytes, progress.last())
    }

    @Test
    fun freshDownload_writesThePartFile_thenMovesItIntoPlace() = runTest {
        val server = FakeServer()
        val events = delivery(server).fetch(entry, wifiOnly = false).toList()

        assertDeliveredIntact(events)
        val req = server.requests.single()
        assertNull(req.headers[HttpHeaders.Range])
        assertEquals("identity", req.headers[HttpHeaders.AcceptEncoding])
        assertEquals(HttpModelDelivery.USER_AGENT, req.headers[HttpHeaders.UserAgent])
        assertNull(req.headers[HttpHeaders.Cookie])
        assertTrue(req.url.parameters.isEmpty(), "no query parameters, no identifiers")
    }

    @Test
    fun droppedConnection_continuesWithRangeAndIfRange() = runTest {
        val server = FakeServer().apply { cutNextAfter = 40_000 }
        val events = delivery(server).fetch(entry, wifiOnly = false).toList()

        assertDeliveredIntact(events)
        assertEquals(2, server.requests.size)
        assertEquals("bytes=40000-", server.requests[1].headers[HttpHeaders.Range])
        assertEquals("\"v1\"", server.requests[1].headers[HttpHeaders.IfRange])
    }

    @Test
    fun aPausedOrKilledDownload_keepsItsBytes_andTheNextFetchContinues() = runTest {
        fs.write(part) { write(bytes, 0, 70_000) }
        fs.write(tag) { writeUtf8("\"v1\"") }
        val server = FakeServer()
        val events = delivery(server).fetch(entry, wifiOnly = false).toList()

        assertDeliveredIntact(events)
        assertEquals("bytes=70000-", server.requests.single().headers[HttpHeaders.Range])
        assertEquals(DeliveryEvent.Progress(70_000, entry.sizeBytes), events.first())
    }

    @Test
    fun theFileChangedOnTheServer_startsAgainFromZero() = runTest {
        fs.write(part) { write(ByteArray(30_000) { 7 }) }
        fs.write(tag) { writeUtf8("\"v0\"") }
        val server = FakeServer(etag = "\"v1\"")
        val events = delivery(server).fetch(entry, wifiOnly = false).toList()

        assertDeliveredIntact(events)
        assertEquals("\"v0\"", server.requests.single().headers[HttpHeaders.IfRange])
    }

    @Test
    fun aServerThatIgnoresRange_rewritesTheWholeFile() = runTest {
        fs.write(part) { write(ByteArray(30_000) { 7 }) }
        val server = FakeServer(etag = null).apply { ignoreRange = true }
        assertDeliveredIntact(delivery(server).fetch(entry, wifiOnly = false).toList())
    }

    @Test
    fun aCompletePartFromBeforeACrash_isMovedWithoutDownloading() = runTest {
        fs.write(part) { write(bytes) }
        val server = FakeServer()
        assertDeliveredIntact(delivery(server).fetch(entry, wifiOnly = false).toList())
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun anInstalledFile_isDeliveredWithoutARequest() = runTest {
        fs.write(target) { write(bytes) }
        val server = FakeServer()
        val events = delivery(server).fetch(entry, wifiOnly = false).toList()
        assertEquals(listOf<DeliveryEvent>(DeliveryEvent.Delivered(target.toString())), events)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun aDifferentFileOnTheServer_failsAndKeepsNothing() = runTest {
        val server = FakeServer(content = bytes + ByteArray(10))
        val events = delivery(server).fetch(entry, wifiOnly = false).toList()
        assertEquals(DeliveryEvent.Failed(ModelFailure.CHECKSUM_MISMATCH), events.last())
        assertFalse(fs.exists(part))
        assertFalse(fs.exists(target))
    }

    @Test
    fun missingFile_fails_serverErrors_areRetriedThenReportedAsNoNetwork() = runTest {
        val gone = FakeServer().apply { forcedStatus = 404 }
        assertEquals(DeliveryEvent.Failed(ModelFailure.UNKNOWN), delivery(gone).fetch(entry, false).toList().last())
        assertEquals(1, gone.requests.size)

        val down = FakeServer().apply { forcedStatus = 503 }
        assertEquals(DeliveryEvent.Failed(ModelFailure.NO_NETWORK), delivery(down).fetch(entry, false).toList().last())
        assertEquals(5, down.requests.size, "first try + 4 retries")
    }

    @Test
    fun wifiOnly_waitsOnAMeteredNetwork_thenDownloads() = runTest {
        val network = FakeNetwork(unmetered = false)
        val server = FakeServer()
        delivery(server, network).fetch(entry, wifiOnly = true).test {
            assertEquals(DeliveryEvent.WaitingForWifi, awaitItem())
            assertTrue(server.requests.isEmpty())
            network.unmetered = true
            val rest = mutableListOf<DeliveryEvent>()
            while (true) {
                val e = awaitItem()
                rest += e
                if (e is DeliveryEvent.Delivered) break
            }
            awaitComplete()
            assertDeliveredIntact(rest)
        }
    }

    @Test
    fun mobileDataIsFine_whenWifiOnlyIsOff() = runTest {
        val server = FakeServer()
        assertDeliveredIntact(delivery(server, FakeNetwork(unmetered = false)).fetch(entry, wifiOnly = false).toList())
    }

    @Test
    fun offlineForTooLong_failsWithNoNetwork() = runTest {
        val server = FakeServer()
        val events = delivery(server, FakeNetwork(online = false)).fetch(entry, wifiOnly = false).toList()
        assertEquals(listOf<DeliveryEvent>(DeliveryEvent.Failed(ModelFailure.NO_NETWORK)), events)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun noUrl_failsAtOnce() = runTest {
        val events = delivery(FakeServer(), url = null).fetch(entry, wifiOnly = false).toList()
        assertEquals(listOf<DeliveryEvent>(DeliveryEvent.Failed(ModelFailure.UNKNOWN)), events)
    }

    @Test
    fun cancelDropsThePartialBytes_removeDropsEverything() = runTest {
        val server = FakeServer().apply { cutNextAfter = 20_000 }
        val d = delivery(server)
        // Stop after the first progress event: the part file holds what arrived.
        d.fetch(entry, wifiOnly = false).test {
            assertIs<DeliveryEvent.Progress>(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        d.cancel()
        assertFalse(fs.exists(part))
        assertFalse(fs.exists(tag))

        fs.write(target) { write(bytes) }
        assertEquals(target.toString(), d.locate(entry))
        d.remove(entry)
        assertNull(d.locate(entry))
    }

    @Test
    fun urls_andContentRange() {
        assertEquals("https://cdn.example/v1/helper.gguf", HttpModelDelivery.urlFor(entry, "https://cdn.example/v1/"))
        assertEquals("https://cdn.example/v1/helper.gguf", HttpModelDelivery.urlFor(entry, " https://cdn.example/v1 "))
        assertNull(HttpModelDelivery.urlFor(entry, ""))
        assertNull(HttpModelDelivery.urlFor(entry, null))
        val pinned = entry.copy(sources = listOf(ModelSource.Http("https://pinned.example/x.gguf")))
        assertEquals("https://pinned.example/x.gguf", HttpModelDelivery.urlFor(pinned, "https://cdn.example/v1"))

        assertEquals(100L to 1000L, HttpModelDelivery.parseContentRange("bytes 100-999/1000"))
        assertEquals(0L to null, HttpModelDelivery.parseContentRange("bytes 0-9/*"))
        assertNull(HttpModelDelivery.parseContentRange("items 0-9/10"))
        assertNull(HttpModelDelivery.parseContentRange(null))
    }
}

class DeliveryChoiceTest {
    private fun config(debug: Boolean, channel: app.hopcrumb.core.common.ModelDelivery, url: String?) =
        app.hopcrumb.core.common.AppConfig(
            isDebug = debug, versionName = "t", includeNano = false, localTierEnabled = true,
            modelDelivery = channel, modelBaseUrl = url,
        )

    @Test
    fun httpNeedsAUrl_debugFallsBackToSideLoad_releaseTurnsTheOfferOff() {
        val m = ModelManifest.CURRENT
        val http = app.hopcrumb.core.common.ModelDelivery.HTTP
        assertEquals(DeliveryChoice.HTTP, DeliveryChoice.from(config(false, http, "https://cdn.example/v1/"), m))
        assertEquals(DeliveryChoice.HTTP, DeliveryChoice.from(config(true, http, "http://127.0.0.1:8765/v1/"), m))
        assertEquals(DeliveryChoice.SIDE_LOAD, DeliveryChoice.from(config(true, http, null), m))
        assertEquals(DeliveryChoice.NONE, DeliveryChoice.from(config(false, http, " "), m))
        val aiPack = app.hopcrumb.core.common.ModelDelivery.AI_PACK
        assertEquals(DeliveryChoice.NONE, DeliveryChoice.from(config(false, aiPack, "https://cdn.example/v1/"), m))
        assertEquals(DeliveryChoice.SIDE_LOAD, DeliveryChoice.from(null, m))
    }

    @Test
    fun aiPack_onlyInAReleaseBuildOnAPlatformWithPacks() {
        val m = ModelManifest.CURRENT
        val aiPack = app.hopcrumb.core.common.ModelDelivery.AI_PACK
        assertEquals(DeliveryChoice.AI_PACK, DeliveryChoice.from(config(false, aiPack, null), m, aiPackAvailable = true))
        // iOS (no packs yet) release: no channel.
        assertEquals(DeliveryChoice.NONE, DeliveryChoice.from(config(false, aiPack, null), m, aiPackAvailable = false))
        // Debug builds are sideloaded and get no packs: the local test server, else the side-load.
        assertEquals(DeliveryChoice.SIDE_LOAD, DeliveryChoice.from(config(true, aiPack, null), m, aiPackAvailable = true))
        assertEquals(
            DeliveryChoice.HTTP,
            DeliveryChoice.from(config(true, aiPack, "http://127.0.0.1:8765/v1/"), m, aiPackAvailable = true),
        )
    }
}
