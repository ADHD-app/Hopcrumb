package app.hopcrumb.shared

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import app.hopcrumb.feature.navigation.About
import app.hopcrumb.feature.navigation.BrainDump
import app.hopcrumb.feature.navigation.DoneMoment
import app.hopcrumb.feature.navigation.EvalRunner
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.Home
import app.hopcrumb.feature.navigation.HowItWorks
import app.hopcrumb.feature.navigation.Licences
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.ReviewTasks
import app.hopcrumb.feature.navigation.Screen
import app.hopcrumb.feature.navigation.SettingsAi
import app.hopcrumb.feature.navigation.SettingsAppearance
import app.hopcrumb.feature.navigation.SettingsData
import app.hopcrumb.feature.navigation.SettingsHome
import app.hopcrumb.feature.navigation.SettingsNotifications
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.navigation.Welcome
import app.hopcrumb.feature.navigation.featureEntries
import app.hopcrumb.feature.navigation.screenSerializersModule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Plan §7.3 navigation rules: every key has an entry and a serializer; back-stack moves never dead-end. */
class NavigationTest {
    private val allKeys: List<Screen> = listOf(
        Welcome, HowItWorks(), Home, BrainDump, ReviewTasks(dumpId = "d1"), TaskDetail("t1"), Focus("t1"),
        DoneMoment("t1"), SettingsHome, SettingsAi, SettingsNotifications, SettingsAppearance, SettingsData, About,
        Licences, EvalRunner, app.hopcrumb.feature.navigation.Routines, app.hopcrumb.feature.navigation.DumpPreview,
    )

    @Test
    fun everyScreenKeyHasAnEntryAndASerializer() {
        val subclasses = Screen.serializer().descriptor.getElementDescriptor(1).elementsCount
        assertEquals(subclasses, allKeys.size, "a Screen key was added: list it here")
        val provider = entryProvider<NavKey> { featureEntries {} }
        allKeys.forEach { key ->
            provider(key) // throws when no entry is registered for the key
            assertNotNull(screenSerializersModule.getPolymorphic(NavKey::class, key as NavKey), "serializer for $key")
        }
    }

    @Test
    fun coreLoopStackMoves() {
        val stack = mutableListOf<NavKey>(Home)
        applyNavAction(stack, NavAction.Push(BrainDump))
        applyNavAction(stack, NavAction.Push(ReviewTasks(dumpId = "d1")))
        applyNavAction(stack, NavAction.PopToHome) // "Save n tasks" → H1
        assertEquals(listOf<NavKey>(Home), stack)

        applyNavAction(stack, NavAction.Push(BrainDump))
        applyNavAction(stack, NavAction.ReplaceTop(TaskDetail("t1", autoBreakdown = true))) // fast path: Back → H1
        assertEquals(listOf<NavKey>(Home, TaskDetail("t1", autoBreakdown = true)), stack)

        applyNavAction(stack, NavAction.Push(Focus("t1")))
        applyNavAction(stack, NavAction.Back) // F1 → T1
        assertEquals(listOf<NavKey>(Home, TaskDetail("t1", autoBreakdown = true)), stack)

        applyNavAction(stack, NavAction.Push(Focus("t1")))
        applyNavAction(stack, NavAction.ResetTo(listOf(Home, DoneMoment("t1")))) // last step → C1, Back → H1
        assertEquals(listOf<NavKey>(Home, DoneMoment("t1")), stack)
        applyNavAction(stack, NavAction.PopToHome)
        assertEquals(listOf<NavKey>(Home), stack)
    }

    @Test
    fun backNeverEmptiesTheStackAndPushIgnoresDuplicates() {
        val stack = mutableListOf<NavKey>(Home)
        applyNavAction(stack, NavAction.Back)
        assertEquals(listOf<NavKey>(Home), stack)
        applyNavAction(stack, NavAction.Push(SettingsHome))
        applyNavAction(stack, NavAction.Push(SettingsHome)) // double tap
        assertEquals(listOf<NavKey>(Home, SettingsHome), stack)
    }

    @Test
    fun onboardingAndDeleteAllResetTheStack() {
        val stack = mutableListOf<NavKey>(Welcome, HowItWorks())
        applyNavAction(stack, NavAction.ResetTo(listOf(Home, BrainDump))) // O2 → D1 with H1 underneath
        assertEquals(listOf<NavKey>(Home, BrainDump), stack)

        val settings = mutableListOf<NavKey>(Home, SettingsHome, SettingsData)
        applyNavAction(settings, NavAction.ResetTo(listOf(Welcome))) // delete all → O1
        assertEquals(listOf<NavKey>(Welcome), settings)

        val noHome = mutableListOf<NavKey>(Welcome)
        applyNavAction(noHome, NavAction.PopToHome)
        assertEquals(listOf<NavKey>(Home), noHome)
    }

    @Test
    fun howItWorksFromSettingsReturnsToSettings() {
        val stack = mutableListOf<NavKey>(Home, SettingsHome, Welcome, HowItWorks(fromSettings = true))
        applyNavAction(stack, NavAction.Back)
        applyNavAction(stack, NavAction.Back)
        assertEquals(listOf<NavKey>(Home, SettingsHome), stack)
    }
}
