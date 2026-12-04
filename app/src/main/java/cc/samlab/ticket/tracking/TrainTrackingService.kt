package cc.samlab.ticket.tracking

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.ResultReceiver
import android.os.SystemClock
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.appString
import cc.samlab.ticket.network.NetworkFeatures

class TrainTrackingService : Service() {
    companion object {
        const val PAYLOAD = "schedule"
        const val RESULT = "result"
        internal const val DELAY_REFRESH_INTERVAL = 10 * 60_000L

        @Volatile
        private var runningSession: String? = null

        fun isRunning(sessionId: String): Boolean = runningSession == sessionId

        fun stop(context: Context) {
            TrainTrackingStore.clear(context)
            pause(context)
        }

        private fun pause(context: Context) {
            context.stopService(Intent(context, TrainTrackingService::class.java))
            TrainTrackingNotifications(context).cancel()
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var notifications: TrainTrackingNotifications
    private var timeline: TrainTimeline? = null
    private var session: TrainTrackingSession? = null
    private var schedulePayload: String? = null
    private var delayEnabled = false
    private var delayRefreshAt = 0L
    private var refreshingDelay = false
    private var destroyed = false
    private val tick = Runnable { update() }
    private val clockChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            update()
        }
    }

    override fun onCreate() {
        super.onCreate()
        notifications = TrainTrackingNotifications(this)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(clockChanges, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(clockChanges, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        @Suppress("DEPRECATION")
        val receiver = intent?.getParcelableExtra<ResultReceiver>(RESULT)
        try {
            val requested = intent?.getStringExtra(PAYLOAD)
            var payload = requested ?: TrainTrackingStore.read(this)
            require(payload != null) { appString(R.string.tracking_error_no_train) }
            var next = try {
                TrainTrackingStore.parse(payload)
            } catch (error: Exception) {
                if (requested == null) TrainTrackingStore.clear(this)
                throw error
            }
            require(notifications.enabled()) { appString(R.string.tracking_error_system_permission) }
            val now = System.currentTimeMillis()
            val previous = timeline
            val sameJourney = requested != null && previous != null && session != null &&
                previous.train == next.train && previous.date == next.date &&
                previous.queryTrain == next.queryTrain && previous.querySource == next.querySource
            if (sameJourney) {
                val merged = TrainTrackingDelayUpdate.mergePageUpdate(
                    checkNotNull(schedulePayload), payload, TrainTrackingDelayUpdate.today(),
                )
                if (merged != payload) {
                    next = TrainTrackingStore.parse(merged)
                    payload = merged
                }
            }
            val nextSession = if (sameJourney) session!!.copy(
                expiresAt = session!!.expiresAt + next.end - previous.end,
            ) else if (requested != null) TrainTrackingSession.start(next.end, now)
                else TrainTrackingStore.session(this) ?: TrainTrackingSession.restoreLegacy(next.end)
            if (nextSession.expired(now) ||
                (requested == null && !nextSession.canResume(next.end, now))) {
                stop(this)
                return START_NOT_STICKY
            }
            val notification = notifications.build(next, now, session = nextSession)
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    TrainTrackingNotifications.NOTIFICATION_ID,
                    notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(TrainTrackingNotifications.NOTIFICATION_ID, notification)
            }
            timeline = next
            schedulePayload = payload
            val updatesEnabled = TrainTrackingDelayUpdate.enabled(payload)
            if (!sameJourney || !delayEnabled) delayRefreshAt = 0L
            delayEnabled = updatesEnabled
            session = nextSession
            runningSession = nextSession.id
            TrainTrackingStore.save(this, payload, nextSession)
            update()
            receiver?.send(1, Bundle().apply {
                putBoolean("finished", next.status(System.currentTimeMillis()).phase == TrainPhase.ARRIVED)
            })
            return if (next.status(now).phase == TrainPhase.ARRIVED) START_NOT_STICKY else START_STICKY
        } catch (error: Exception) {
            receiver?.send(0, Bundle().apply {
                putString("message", error.message ?: appString(R.string.tracking_error_start))
            })
            // Temporary notification or foreground-start restrictions must not erase
            // the saved journey. Opening the app can retry it while the train is running.
            runningSession = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
    }

    private fun update() {
        handler.removeCallbacks(tick)
        val current = timeline ?: return
        try {
            if (!notifications.enabled()) {
                pause(this)
                return
            }
            val now = System.currentTimeMillis()
            val elapsed = SystemClock.elapsedRealtime()
            refreshDelay(elapsed)
            val currentSession = session ?: return
            if (currentSession.expired(now)) {
                stop(this)
                return
            }
            val status = current.status(now)
            if (status.phase == TrainPhase.ARRIVED) {
                // Retain the terminal chip until the persisted deadline; no foreground timer remains.
                stopForeground(STOP_FOREGROUND_DETACH)
                notifications.publish(notifications.build(current, now,
                    quietUpdate = true, session = currentSession))
                // A queued clock broadcast must not repost this notice while destruction
                // is pending and replace a newer system timeout for the same session.
                timeline = null
                runningSession = null
                stopSelf()
                return
            }
            notifications.publish(notifications.build(current, now,
                quietUpdate = true, session = currentSession))
            val minuteBoundary = 60_000 - now % 60_000
            val eventDelay = (status.nextEvent!! - now).coerceAtLeast(1)
            val chipDelay = if (Build.VERSION.SDK_INT >= 36 &&
                status.phase == TrainPhase.AT_STATION &&
                getSystemService(PowerManager::class.java).isInteractive) {
                val stationStop = current.stops.first { it.departure == status.nextEvent }
                TrainStationChip.nextFrameDelay(status.station, stationStop.arrival!!, now)
            } else {
                null
            }
            val delayRefresh = if (delayEnabled && !refreshingDelay && NetworkFeatures.isAllowed()) {
                (delayRefreshAt - elapsed).coerceAtLeast(1)
            } else Long.MAX_VALUE
            handler.postDelayed(tick, minOf(minuteBoundary, eventDelay, chipDelay ?: Long.MAX_VALUE, delayRefresh))
        } catch (_: SecurityException) {
            pause(this)
        }
    }

    override fun onDestroy() {
        destroyed = true
        if (runningSession == session?.id) runningSession = null
        handler.removeCallbacks(tick)
        unregisterReceiver(clockChanges)
        super.onDestroy()
    }

    private fun refreshDelay(elapsed: Long) {
        if (!delayEnabled || refreshingDelay || elapsed < delayRefreshAt || !NetworkFeatures.isAllowed()) return
        val payload = schedulePayload ?: return
        val requestDay = TrainTrackingDelayUpdate.today()
        refreshingDelay = true
        delayRefreshAt = elapsed + DELAY_REFRESH_INTERVAL
        Thread {
            val result = runCatching { TrainDelayRepository.query(payload) }.getOrNull()
            handler.post {
                refreshingDelay = false
                val currentSession = session
                if (destroyed || !NetworkFeatures.isAllowed() || timeline == null || currentSession == null) return@post
                if (schedulePayload != payload) {
                    update()
                    return@post
                }
                val today = TrainTrackingDelayUpdate.today()
                if (requestDay != today) delayRefreshAt = 0L
                runCatching {
                    val updated = TrainTrackingDelayUpdate.merge(payload, result.takeIf { requestDay == today }, today)
                        .toString()
                    updated to TrainTrackingStore.parse(updated)
                }.onSuccess { (updated, next) ->
                    val previousEnd = timeline!!.end
                    timeline = next
                    schedulePayload = updated
                    session = currentSession.copy(expiresAt = currentSession.expiresAt + next.end - previousEnd)
                    TrainTrackingStore.save(this, updated, session)
                }
                update()
            }
        }.start()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
