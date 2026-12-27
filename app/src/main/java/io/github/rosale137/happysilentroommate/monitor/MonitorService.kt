package io.github.rosale137.happysilentroommate.monitor

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.SystemClock
import io.github.rosale137.happysilentroommate.ui.SQUARE_VIEW
import io.github.rosale137.happysilentroommate.ui.ScenePicture
import io.github.rosale137.happysilentroommate.ui.WIDE_VIEW
import io.github.rosale137.happysilentroommate.ui.renderScenePicture
import io.github.rosale137.happysilentroommate.ui.scenePicture
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.rosale137.happysilentroommate.MainActivity
import io.github.rosale137.happysilentroommate.R
import io.github.rosale137.happysilentroommate.schedule.QuietSchedule
import io.github.rosale137.happysilentroommate.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Listens with the screen off. Two modes:
 * - by hand ("Start listening"): listens until Stop;
 * - automatic: listens during the quiet time. In standby mode it waits in the background the rest
 *   of the day with the microphone off; in reminder mode it only runs during the quiet time.
 *
 * Must be started while the app is on screen: Android lets a service use the microphone in the
 * background only if it was started from the foreground. Once running, it may switch the
 * microphone on and off by itself (tested on Android 15).
 */
class MonitorService : Service() {

    private enum class Mode { Manual, Auto }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mode: Mode? = null
    private var inForeground = false
    private var listenJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    /** Reminder tapped: listen through the current quiet time, until this time. */
    private var confirmedUntilMs = 0L

    /** While a quiet time listens: when it ends. 0 otherwise. */
    private var quietEndMs = 0L

    /** The profile the running quiet time asked for, so the user may still switch meanwhile. */
    private var appliedQuietProfile: Int? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        MonitorEngine.init(this)
        Notifications.createChannels(this)
        // Re-check whenever the settings change (quiet time, mode, switched off).
        scope.launch { MonitorEngine.settings.collect { if (mode != null) evaluate() } }
        scope.launch {
            combine(MonitorEngine.state, MonitorEngine.serviceStatus, MonitorEngine.settings) { state, status, s ->
                NotificationContent(
                    status, state.aboveLimit, state.alertCount, state.lastAlertAt, state.micError,
                    quietTimeTexts(s),
                    micLost = if (state.showLost && status.listening) state.micNote else null,
                    picture = if (!s.showElephant) null else scenePicture(
                        status.listening, state.aboveLimit, state.urgencyStage, state.loudStretch,
                        state.quietSinceMs, SystemClock.elapsedRealtime(),
                    ),
                )
            }.distinctUntilChanged().collect { if (inForeground) notify(buildNotification(it)) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_MANUAL -> {
                if (!goForeground()) return START_NOT_STICKY
                mode = Mode.Manual
                evaluate()
            }
            ACTION_START_AUTO -> {
                if (!goForeground()) return START_NOT_STICKY
                if (mode == null) mode = Mode.Auto
                val confirm = intent.getBooleanExtra(EXTRA_CONFIRM, false)
                // A tap for a quiet time that began after Stop must not bring back the stopped one.
                if (!confirm || currentBlock(MonitorEngine.settings.value) == null) setStoppedAt(0L)
                if (confirm) {
                    confirmedUntilMs = currentBlock(MonitorEngine.settings.value)?.endMs ?: 0L
                }
                evaluate()
            }
            ACTION_RECHECK -> if (mode != null) evaluate() else stopSelf()
            ACTION_STOP -> stopByHand()
            ACTION_STOP_TONIGHT -> {
                mode = Mode.Auto
                stopRunningQuietTimes()
                evaluate()
            }
            ACTION_TURN_OFF -> {
                MonitorEngine.updateSettings(MonitorEngine.settings.value.copy(autoEnabled = false))
                endService()
            }
            else -> if (mode == null) stopSelf()
        }
        // Not restarted by the system if it gets killed: it could not use the mic from the background.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        stopListening()
        MonitorEngine.leaveQuietProfile()
        MonitorEngine.serviceStatus.value = ServiceStatus.Off
        super.onDestroy()
    }

    private fun currentBlock(s: Settings) = s.schedule.blockAt(System.currentTimeMillis(), TimeZone.getDefault())

    /** Stop pressed: back to standby if a quiet time waits for it, otherwise end the service. */
    private fun stopByHand() {
        val s = MonitorEngine.settings.value
        if (mode != null && s.schedule.usesStandby) {
            mode = Mode.Auto
            stopRunningQuietTimes()
            evaluate()
        } else {
            endService()
        }
    }

    /**
     * Ends the service and removes its notification. Listening and notification updates stop
     * first: an update arriving after Android removed the notification would bring it back for good.
     * If a quiet time ran to its end, a short silent message says so. Safe to call twice.
     */
    private fun endService() {
        val endMs = quietEndMs
        quietEndMs = 0L
        mode = null
        inForeground = false
        stopListening()
        MonitorEngine.serviceStatus.value = ServiceStatus.Off
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (endMs != 0L && System.currentTimeMillis() >= endMs) {
            Notifications.showEnded(this, endMs, MonitorEngine.state.value.alertCount)
        }
        stopSelf()
    }

    /** All quiet times running now are over; one that starts later still starts. */
    private fun stopRunningQuietTimes() {
        confirmedUntilMs = 0L
        setStoppedAt(System.currentTimeMillis())
    }

    private fun setStoppedAt(ms: Long) =
        MonitorEngine.updateSettings(MonitorEngine.settings.value.copy(quietStoppedAtMs = ms))

    /** Decide from mode, settings and clock whether to listen, wait, or stop. */
    private fun evaluate() {
        val s = MonitorEngine.settings.value
        val now = System.currentTimeMillis()
        val block = currentBlock(s)
        // In a quiet time: Standby listens by itself, Reminder only after the tap.
        val quietListen = mode == Mode.Auto && block != null &&
            (block.startsByItself(now) || now < confirmedUntilMs)
        val listen = mode == Mode.Manual || quietListen
        val keepRunning = mode == Mode.Manual || (mode == Mode.Auto && (s.schedule.usesStandby || listen))

        // A quiet time with its own profile switches to it, and back once it is over.
        val quietProfile = if (quietListen) block?.profileAt(now) else null
        // Only when the wish changes: a switch by hand during the quiet time stays.
        val profileChanged = quietProfile != appliedQuietProfile
        appliedQuietProfile = quietProfile
        if (quietProfile == null) {
            if ((!quietListen || profileChanged) && s.profileReturnId != null) MonitorEngine.leaveQuietProfile()
        } else if (profileChanged && s.activeProfileId != quietProfile && s.profileName(quietProfile) != null) {
            // From one quiet time straight to the next: still go back to the profile before both.
            if (s.profileReturnId == null) MonitorEngine.enterQuietProfile(quietProfile)
            else MonitorEngine.switchProfile(quietProfile)
        }

        if (!keepRunning) {
            endService()
            return
        }
        quietEndMs = if (quietListen) block?.endMs ?: 0L else 0L
        if (listen) {
            MonitorEngine.serviceStatus.value =
                if (mode == Mode.Manual) ServiceStatus.ListeningManual else ServiceStatus.ListeningAuto
            Notifications.cancelReminder(this)
            Notifications.cancelEnded(this)
            startListening()
        } else {
            stopListening()
            MonitorEngine.serviceStatus.value = ServiceStatus.Waiting
        }
    }

    private fun startListening() {
        if (listenJob?.isActive == true) return
        // Keep the CPU running with the screen off, so the level keeps being checked.
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HappySilentRoommate:listening")
            .apply { acquire(MAX_LISTEN_MS) }
        listenJob = scope.launch { MonitorEngine.listen() }
    }

    private fun stopListening() {
        listenJob?.cancel()
        listenJob = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    /** Returns false (and stops) if Android refuses, e.g. when started from the background. */
    private fun goForeground(): Boolean {
        if (inForeground) return true
        try {
            val s = MonitorEngine.settings.value
            val notification = buildNotification(
                NotificationContent(
                    ServiceStatus.Waiting, false, 0, null, null, quietTimeTexts(s),
                    picture = if (s.showElephant) ScenePicture.Sleeping else null,
                ),
            )
            // The microphone service type exists from Android 11; older versions take no type.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(Notifications.ID_SERVICE, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(Notifications.ID_SERVICE, notification)
            }
            inForeground = true
            return true
        } catch (e: Exception) {
            Log.w(TAG, "Could not start listening in the background", e)
            stopSelf()
            return false
        }
    }

    private data class NotificationContent(
        val status: ServiceStatus,
        val aboveLimit: Boolean,
        val alertCount: Int,
        val lastAlertAt: Long?,
        val micError: String?,
        val quietTimes: QuietTimeTexts,
        /** The elephant picture, null while the elephant is hidden. */
        val picture: ScenePicture?,
        /** "Bluetooth microphone lost – …" while the chosen microphone is gone. */
        val micLost: String? = null,
    )

    /** Each picture is drawn once and then reused: icon (collapsed) and wide (expanded). */
    private val pictures = HashMap<ScenePicture, Pair<Bitmap, Bitmap>>()

    private fun picturesFor(picture: ScenePicture) = pictures.getOrPut(picture) {
        Pair(
            renderScenePicture(this, picture, ICON_PX, ICON_PX, SQUARE_VIEW),
            renderScenePicture(this, picture, WIDE_W_PX, WIDE_H_PX, WIDE_VIEW),
        )
    }

    /** The elephant in the notification: small at the side, big when expanded. */
    private fun NotificationCompat.Builder.withPicture(picture: ScenePicture?, summary: String) = apply {
        if (picture == null) return@apply
        val (icon, wide) = picturesFor(picture)
        setLargeIcon(icon)
        setStyle(
            NotificationCompat.BigPictureStyle()
                .bigPicture(wide)
                .bigLargeIcon(null as Bitmap?)
                .setSummaryText(summary),
        )
    }

    private fun buildNotification(c: NotificationContent): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (c.status == ServiceStatus.Waiting || c.status == ServiceStatus.Off) {
            val next = c.quietTimes.next?.let { "Next: $it" } ?: "No quiet time ahead"
            return NotificationCompat.Builder(this, Notifications.CHANNEL_WAITING)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Waiting for quiet time")
                .setContentText("$next. Microphone off until then.")
                .withPicture(c.picture, next)
                .setContentIntent(openApp)
                .addAction(0, "Turn off", command(ACTION_TURN_OFF, 3))
                .setOngoing(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }

        val auto = c.status == ServiceStatus.ListeningAuto
        val title = when {
            c.micError != null -> "Microphone problem"
            c.micLost != null -> c.micLost
            c.aboveLimit -> "Too loud – please speak quieter"
            auto -> c.quietTimes.end?.let { "Listening until $it" } ?: "Listening"
            else -> "Listening"
        }
        val text = c.micError ?: if (c.lastAlertAt == null) {
            "No buzz yet"
        } else {
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(c.lastAlertAt))
            val count = if (c.alertCount == 1) "1 buzz" else "${c.alertCount} buzzes"
            "$count · last at $time"
        }
        return NotificationCompat.Builder(this, Notifications.CHANNEL_LISTENING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .withPicture(c.picture, text)
            .setContentIntent(openApp)
            .addAction(
                0,
                if (auto) "Stop until next time" else "Stop",
                command(if (auto) ACTION_STOP_TONIGHT else ACTION_STOP, 1),
            )
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setColor(if (c.aboveLimit) CORAL else AMBER)
            .setColorized(c.aboveLimit)
            .build()
    }

    /** The texts about the quiet times: the next one ("Fri 23:30–09:00") and the current end. */
    private data class QuietTimeTexts(val next: String?, val end: String?)

    private fun quietTimeTexts(s: Settings): QuietTimeTexts {
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        val next = s.schedule.nextStart(now, zone)?.let {
            "${QuietSchedule.dayClock(it.startMs, now, zone)}–${QuietSchedule.clock(it.endMs, zone)}"
        }
        val end = s.schedule.blockAt(now, zone)?.let { QuietSchedule.clock(it.endMs, zone) }
        return QuietTimeTexts(next, end)
    }

    private fun command(action: String, requestCode: Int) = PendingIntent.getService(
        this, requestCode,
        Intent(this, MonitorService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @Suppress("MissingPermission") // Without the permission the update is simply not shown.
    private fun notify(notification: Notification) {
        val manager = NotificationManagerCompat.from(this)
        if (manager.areNotificationsEnabled()) manager.notify(Notifications.ID_SERVICE, notification)
    }

    companion object {
        private const val TAG = "MonitorService"
        private const val ACTION_START_MANUAL = "io.github.rosale137.happysilentroommate.START_MANUAL"
        private const val ACTION_START_AUTO = "io.github.rosale137.happysilentroommate.START_AUTO"
        private const val ACTION_RECHECK = "io.github.rosale137.happysilentroommate.RECHECK"
        private const val ACTION_STOP = "io.github.rosale137.happysilentroommate.STOP"
        private const val ACTION_STOP_TONIGHT = "io.github.rosale137.happysilentroommate.STOP_TONIGHT"
        private const val ACTION_TURN_OFF = "io.github.rosale137.happysilentroommate.TURN_OFF"
        private const val EXTRA_CONFIRM = "confirm"

        /** Safety net: the wake lock is released after this even if listening never stops. */
        private const val MAX_LISTEN_MS = 12 * 60 * 60 * 1000L

        private const val CORAL = 0xFFFF8A7A.toInt()
        private const val ICON_PX = 256
        private const val WIDE_W_PX = 1024
        private const val WIDE_H_PX = 512
        private const val AMBER = 0xFFF5B454.toInt()

        /** "Start listening" by hand. Call only while the app is on screen. */
        fun startManual(context: Context) = startForeground(context, ACTION_START_MANUAL)

        /** Quiet times: standby, or listen now if a Standby one runs. Call only while the app is on screen. */
        fun startAuto(context: Context) = startForeground(context, ACTION_START_AUTO)

        /** The reminder was tapped: listen through the current quiet time. Only while on screen. */
        fun startQuietTimeNow(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, MonitorService::class.java).setAction(ACTION_START_AUTO).putExtra(EXTRA_CONFIRM, true),
            )
        }

        /** Stop listening by hand (back to standby if the quiet time is on). */
        fun stop(context: Context) = send(context, ACTION_STOP)

        fun stopForTonight(context: Context) = send(context, ACTION_STOP_TONIGHT)

        /** Switch the quiet time off and end the service. */
        fun turnOff(context: Context) = send(context, ACTION_TURN_OFF)

        /** Re-check the clock and settings. Only works while the service runs. */
        fun recheck(context: Context) = send(context, ACTION_RECHECK)

        private fun startForeground(context: Context, action: String) {
            ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java).setAction(action))
        }

        private fun send(context: Context, action: String) {
            try {
                context.startService(Intent(context, MonitorService::class.java).setAction(action))
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Service not reachable for $action", e)
            }
        }
    }
}
