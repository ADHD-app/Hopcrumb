package app.hopcrumb.platform

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import org.robolectric.RuntimeEnvironment
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.testing.FakeAppForegroundState
import app.hopcrumb.core.testing.FakeClock
import app.hopcrumb.core.testing.FakeLocalTimeCalculator
import app.hopcrumb.core.testing.InMemoryDatabase
import app.hopcrumb.core.testing.InMemoryDeviceStateRepository
import app.hopcrumb.core.testing.InMemoryFocusSessionRepository
import app.hopcrumb.core.testing.InMemoryReminderRepository
import app.hopcrumb.core.testing.InMemorySettingsRepository
import app.hopcrumb.core.testing.InMemoryTaskRepository
import app.hopcrumb.platform.notifications.AlarmScheduler
import app.hopcrumb.platform.notifications.AndroidFocusTimerSurface
import app.hopcrumb.platform.notifications.AndroidNotificationScheduler
import app.hopcrumb.platform.notifications.HopcrumbNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.bind
import org.koin.dsl.module
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowNotificationManager

/**
 * Koin graph with the real Android notification/alarm classes over in-memory repositories, as the receivers see it in
 * the app. Local time is UTC ([FakeLocalTimeCalculator]); the clock starts at 10:00 on the fixture day.
 */
class PlatformTestRule : TestWatcher() {
    val context: Context get() = RuntimeEnvironment.getApplication()
    lateinit var db: InMemoryDatabase
    lateinit var clock: FakeClock
    lateinit var foreground: FakeAppForegroundState
    lateinit var deviceState: InMemoryDeviceStateRepository

    val alarms: ShadowAlarmManager get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    val notifications: ShadowNotificationManager get() = shadowOf(context.getSystemService(NotificationManager::class.java))

    override fun starting(description: Description) {
        db = InMemoryDatabase()
        clock = FakeClock(FakeLocalTimeCalculator.at(day = 0, hour = 10))
        foreground = FakeAppForegroundState(foreground = false)
        deviceState = InMemoryDeviceStateRepository()
        val app = context as Application
        startKoin {
            modules(
                commonPlatformModule,
                module {
                    single<Clock> { clock }
                    single { PlatformScope(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)) }
                    single<TaskRepository> { InMemoryTaskRepository(db) }
                    single<ReminderRepository> { InMemoryReminderRepository(db) }
                    single<FocusSessionRepository> { InMemoryFocusSessionRepository(db) }
                    single<SettingsRepository> { InMemorySettingsRepository(db) }
                    single<DeviceStateRepository> { deviceState }
                    single<AppForegroundState> { foreground }
                    single<LocalTimeCalculator> { FakeLocalTimeCalculator() }
                    single { AlarmScheduler(app) }
                    single { HopcrumbNotifier(app) }
                    single {
                        AndroidNotificationScheduler(app, get(), get(), get(), get(), get<PlatformScope>().scope)
                    } bind NotificationScheduler::class
                    single { AndroidFocusTimerSurface(app, get(), get(), get()) } bind FocusTimerSurface::class
                },
            )
            allowOverride(true)
        }
    }

    override fun finished(description: Description) {
        stopKoin()
        ShadowAlarmManager.reset()
    }
}
