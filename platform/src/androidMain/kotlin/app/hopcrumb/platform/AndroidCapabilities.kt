package app.hopcrumb.platform

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.app.NotificationManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.content.getSystemService
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.platform.notifications.AndroidNotificationScheduler
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Predefined vibration effects (API 29+), a short one-shot before (plan §8.7). Needs `VIBRATE`. */
class AndroidHaptics(context: Context) : Haptics {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService<VibratorManager>()?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService<Vibrator>()
    }

    override fun stepDone() = vibrate(VibrationEffect.EFFECT_CLICK, fallbackMs = 20)
    override fun taskDone() = vibrate(VibrationEffect.EFFECT_HEAVY_CLICK, fallbackMs = 40)
    override fun tick() = vibrate(VibrationEffect.EFFECT_TICK, fallbackMs = 10)

    private fun vibrate(predefined: Int, fallbackMs: Long) {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(predefined)
        } else {
            VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        runCatching { v.vibrate(effect) }
    }
}

/**
 * In-app chimes through `SoundPool` with `USAGE_ASSISTANCE_SONIFICATION` (plan §8.7). Foreground only; skipped when
 * the ringer is not in normal mode or Do Not Disturb filters sounds.
 */
class AndroidSoundPlayer(context: Context, private val foreground: AppForegroundState) : SoundPlayer {
    private val context = context.applicationContext
    private val audio: AudioManager? = context.getSystemService()
    private val notifications: NotificationManager? = context.getSystemService()
    private val pool: SoundPool by lazy {
        SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
            .also { p ->
                p.setOnLoadCompleteListener { pool, id, status ->
                    val volume = playWhenLoaded[id]
                    if (status == 0 && volume != null) play(pool, id, volume)
                }
            }
    }
    private val loaded = mutableMapOf<Int, Int>()
    private val playWhenLoaded = mutableMapOf<Int, Float>()

    override fun playTimerEnd() = play(R.raw.hopcrumb_chime)
    override fun playCelebration() = play(R.raw.hopcrumb_celebration)
    override fun playCheckIn() = play(R.raw.hopcrumb_chime, CHECK_IN_VOLUME)

    @Synchronized
    private fun play(resId: Int, volume: Float = VOLUME) {
        if (!foreground.isForeground.value || !soundAllowed()) return
        val soundId = loaded[resId]
        if (soundId != null) {
            play(pool, soundId, volume)
        } else {
            val id = pool.load(context, resId, 1)
            loaded[resId] = id
            playWhenLoaded[id] = volume
        }
    }

    private fun play(pool: SoundPool, soundId: Int, volume: Float) {
        playWhenLoaded -= soundId
        pool.play(soundId, volume, volume, 1, 0, 1f)
    }

    private fun soundAllowed(): Boolean {
        if (audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
        val filter = notifications?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return filter == NotificationManager.INTERRUPTION_FILTER_ALL || filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private companion object {
        const val VOLUME = 0.6f
        const val CHECK_IN_VOLUME = 0.3f
    }
}

/**
 * Room sound (docs/plans/FOCUS_COMPANION.md C8): `MediaPlayer` looping an OGG Opus loop (gapless), media usage, with
 * transient audio focus that lets others duck us: another app's sound lowers it to 20 %, a call or music pauses it.
 * Not started while the ringer is silent or vibrate, or Do Not Disturb filters sounds (AC-V2-3-3).
 */
class AndroidAmbientSoundPlayer(context: Context) : AmbientSoundPlayer {
    private val context = context.applicationContext
    private val audio: AudioManager? = context.getSystemService()
    private val notifications: NotificationManager? = context.getSystemService()
    private var player: android.media.MediaPlayer? = null
    private var current: app.hopcrumb.core.domain.model.AmbientSound? = null
    private var volume = 0.5f
    private var ducked = false
    private var focusRequest: android.media.AudioFocusRequest? = null
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> { ducked = true; applyVolume() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> player?.takeIf { it.isPlaying }?.pause()
            AudioManager.AUDIOFOCUS_LOSS -> stop()
            AudioManager.AUDIOFOCUS_GAIN -> { ducked = false; applyVolume(); player?.takeIf { !it.isPlaying }?.start() }
        }
    }

    @Synchronized
    override fun play(sound: app.hopcrumb.core.domain.model.AmbientSound, volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
        if (current == sound && player != null) return applyVolume()
        stop()
        if (!soundAllowed()) return
        // Direct R references, so resource shrinking keeps the files.
        val resId = when (sound) {
            app.hopcrumb.core.domain.model.AmbientSound.RAIN -> R.raw.hc_ambient_rain
            app.hopcrumb.core.domain.model.AmbientSound.CAFE -> R.raw.hc_ambient_cafe
            app.hopcrumb.core.domain.model.AmbientSound.BROWN_NOISE -> R.raw.hc_ambient_brown
            app.hopcrumb.core.domain.model.AmbientSound.LIBRARY -> R.raw.hc_ambient_library
        }
        if (!requestFocus()) return
        player = runCatching {
            android.media.MediaPlayer.create(context, resId, attributes, audio?.generateAudioSessionId() ?: 0)
        }.getOrNull()?.apply {
            isLooping = true
            start()
        }
        current = sound.takeIf { player != null }
        applyVolume()
    }

    @Synchronized
    override fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
        applyVolume()
    }

    override val mutedByPhone: Boolean get() = !soundAllowed()

    @Synchronized
    override fun stop() {
        player?.runCatching { stop(); release() }
        player = null
        current = null
        ducked = false
        focusRequest?.let { audio?.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    private fun applyVolume() {
        val v = if (ducked) volume * DUCKED else volume
        player?.setVolume(v, v)
    }

    private fun requestFocus(): Boolean {
        val am = audio ?: return true
        val request = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(focusListener)
            .setWillPauseWhenDucked(false)
            .build()
        focusRequest = request
        return am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun soundAllowed(): Boolean {
        if (audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
        val filter = notifications?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return filter == NotificationManager.INTERRUPTION_FILTER_ALL || filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private companion object {
        const val DUCKED = 0.2f
    }
}

class AndroidKeepScreenOn(private val holder: CurrentActivityHolder) : KeepScreenOn {
    override fun set(enabled: Boolean) = holder.setKeepScreenOn(enabled)
}

/** Storage Access Framework create-document (AC-F11-4): no storage permission; copies the written file to the URI. */
class AndroidFileExporter(context: Context, private val holder: CurrentActivityHolder) : FileExporter {
    private val context = context.applicationContext

    override suspend fun export(sourcePath: String, suggestedName: String, mimeType: String): ExportOutcome {
        val source = File(sourcePath)
        if (!source.isFile) return ExportOutcome.FAILED
        val uri = holder.createDocument(suggestedName, mimeType).getOrElse { return ExportOutcome.FAILED }
            ?: return ExportOutcome.CANCELLED
        return try {
            withContext(Dispatchers.IO) {
                val out = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext ExportOutcome.FAILED
                out.use { stream -> source.inputStream().use { it.copyTo(stream) } }
                ExportOutcome.SAVED
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ExportOutcome.FAILED
        }
    }
}

/**
 * Storage Access Framework open-document: no storage permission, read access to the one picked file only. JSON files
 * often arrive as text/plain or application/octet-stream (Drive, some file managers), so those are offered too; the
 * importer checks the content.
 */
class AndroidFileImporter(context: Context, private val holder: CurrentActivityHolder) : FileImporter {
    private val context = context.applicationContext

    override suspend fun pickText(maxBytes: Long): ImportPick {
        val uri = holder.openDocument(arrayOf("application/json", "text/*", "application/octet-stream"))
            .getOrElse { return ImportPick.Failed } ?: return ImportPick.Cancelled
        return try {
            withContext(Dispatchers.IO) {
                val input = context.contentResolver.openInputStream(uri) ?: return@withContext ImportPick.Failed
                val bytes = input.use { stream ->
                    val buffer = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = stream.read(chunk)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) return@withContext ImportPick.TooLarge
                        buffer.write(chunk, 0, n)
                    }
                    buffer.toByteArray()
                }
                ImportPick.Picked(bytes.decodeToString())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ImportPick.Failed
        }
    }
}

/** Intents in try/catch; no `<queries>` and no `CALL_PHONE` needed (plan §8.9). */
/** The Quick Settings tile class in `androidApp` (docs/plans/WIDGETS.md W4). */
internal const val CAPTURE_TILE_CLASS = "app.hopcrumb.widget.DumpTileService"

class AndroidExternalActions(context: Context, private val holder: CurrentActivityHolder) : ExternalActions {
    private val context = context.applicationContext

    override val canOfferCaptureTile: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** `StatusBarManager.requestAddTileService` for the tile in `androidApp` (named, so this module needs no reference). */
    override fun offerCaptureTile(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val statusBar = context.getSystemService(android.app.StatusBarManager::class.java) ?: return false
        return runCatching {
            statusBar.requestAddTileService(
                android.content.ComponentName(context.packageName, CAPTURE_TILE_CLASS),
                context.getString(R.string.hc_capture_tile_label),
                android.graphics.drawable.Icon.createWithResource(context, R.drawable.hc_ic_capture_tile),
                context.mainExecutor,
            ) { }
        }.isSuccess
    }

    override fun dial(number: String) = start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

    override fun sms(number: String) = start(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

    override fun email(to: String, subject: String, body: String) = start(
        Intent(Intent.ACTION_SENDTO, Uri.parse(mailtoUri(to, subject, body)))
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, body),
    )

    override fun openUrl(url: String) = start(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))

    override fun openNotificationSettings() = start(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    ) || openAppDetails()

    override fun openExactAlarmSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return start(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null)))
    }

    /** The app's details page, where Android 12+ shows "App battery usage" → Unrestricted (plan §8.1 help line). */
    override fun openBatterySettings() = openAppDetails() || start(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    override fun openAppStoreListing(): Boolean {
        val id = context.packageName.removeSuffix(".debug")
        return start(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))) ||
            start(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id")))
    }

    private fun openAppDetails() =
        start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))

    private fun start(intent: Intent): Boolean = try {
        holder.startActivity(context, intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

/**
 * POST_NOTIFICATIONS through the Activity Result API (Android 13+); below 13 there is no prompt and the current
 * state is returned. Records `DeviceState.notificationsAsked` so the scheduler can tell NOT_ASKED from DENIED.
 */
class AndroidPermissionRequester(
    private val holder: CurrentActivityHolder,
    private val scheduler: AndroidNotificationScheduler,
    private val deviceState: DeviceStateRepository,
) : PermissionRequester {
    override suspend fun requestNotifications(): Boolean {
        scheduler.refresh()
        if (scheduler.permission.value == app.hopcrumb.core.domain.port.NotificationPermission.GRANTED) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val granted = holder.requestPermission(Manifest.permission.POST_NOTIFICATIONS)
        scheduler.markAsked()
        deviceState.update { it.copy(notificationsAsked = true) }
        return granted
    }
}

class AndroidClipboard(context: Context) : Clipboard {
    private val manager: android.content.ClipboardManager? = context.getSystemService()

    override fun copy(text: String) {
        manager?.setPrimaryClip(ClipData.newPlainText("Hopcrumb", text))
    }
}
