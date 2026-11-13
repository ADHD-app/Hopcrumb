package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.NotificationPermission
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HelpersTest {
    @Test
    fun uuidsAreRandomV4Strings() {
        val ids = List(50) { UuidGenerator.newId() }
        assertEquals(50, ids.toSet().size)
        ids.forEach { assertTrue(Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$").matches(it), it) }
    }

    @Test
    fun mailtoEncodesSubjectAndBody() {
        assertEquals(
            "mailto:hello@hopcrumb.app?subject=Hopcrumb%20feedback&body=Line%201%0ALine%202%20%26%20more%3F",
            mailtoUri("hello@hopcrumb.app", "Hopcrumb feedback", "Line 1\nLine 2 & more?"),
        )
        assertEquals("mailto:a@b.c", mailtoUri("a@b.c", "", ""))
        assertEquals("caf%C3%A9", percentEncode("café"))
    }

    @Test
    fun androidPermissionMapping() {
        assertEquals(NotificationPermission.GRANTED, androidNotificationPermission(enabled = true, sdkInt = 35, asked = false))
        assertEquals(NotificationPermission.NOT_ASKED, androidNotificationPermission(enabled = false, sdkInt = 33, asked = false))
        assertEquals(NotificationPermission.DENIED, androidNotificationPermission(enabled = false, sdkInt = 33, asked = true))
        // Below 13 there is no prompt: disabled means the user turned them off.
        assertEquals(NotificationPermission.DENIED, androidNotificationPermission(enabled = false, sdkInt = 32, asked = false))
    }

    @Test
    fun pendingNavigationKeepsNewerTarget() {
        val nav = PendingNavigation()
        val first = LaunchTarget.Focus("t1")
        nav.post(first)
        nav.post(LaunchTarget.BrainDump)
        nav.consume(first)
        assertEquals(LaunchTarget.BrainDump, nav.target.value)
        nav.consume(LaunchTarget.BrainDump)
        assertNull(nav.target.value)
    }

    @Test
    fun stubsReportUnavailable() = runTest {
        val purchases = UnavailablePurchaseRepository()
        assertFalse(purchases.entitlement.value.plus)
        assertNull(purchases.loadProduct())
        assertEquals(app.hopcrumb.core.domain.port.PurchaseOutcome.StoreUnavailable, purchases.purchasePlus())
        assertEquals(app.hopcrumb.core.domain.port.PurchaseOutcome.StoreUnavailable, purchases.restore())
        assertFalse(UnavailableSpeechToText().isAvailable.value)
        assertEquals(SpeechResult.Unavailable, UnavailableSpeechToText().listen {})
    }
}
