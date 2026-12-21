package cc.samlab.ticket.announcement

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import cc.samlab.ticket.R
import cc.samlab.ticket.notifications.NotificationAccess
import cc.samlab.ticket.ui.welcome.WelcomeActivity
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val ID = 78231
private const val CHANNEL = "announcements"

@SuppressLint("MissingPermission")
internal fun announceChange(context: Context, body: String) {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (body.isBlank()) {
        manager.cancel(ID)
        return
    }
    val title = context.getString(R.string.announcement_title)
    manager.createNotificationChannel(
        NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_DEFAULT),
    )
    if (!NotificationAccess.enabled(context, CHANNEL)) return
    val open = PendingIntent.getActivity(
        context, ID, WelcomeActivity.announcementIntent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    manager.notify(
        ID,
        Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_ticket)
            .setContentTitle(title)
            .setContentText(body.lineSequence().first().trimStart('#', ' ').take(150))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build(),
    )
}

internal fun checkAnnouncements(context: Context) {
    val app = context.applicationContext
    CoroutineScope(Dispatchers.IO).launch {
        val scheduler = app.getSystemService(JobScheduler::class.java)
        Announcements.load(app)
        if (!Announcements.enabled) {
            scheduler.cancel(ID)
            return@launch
        }
        if (scheduler.getPendingJob(ID) == null) {
            scheduler.schedule(
                JobInfo.Builder(ID, ComponentName(app, AnnouncementJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(TimeUnit.HOURS.toMillis(6))
                    .setPersisted(true)
                    .build(),
            )
        }
        Announcements.refresh(app)
    }
}

class AnnouncementJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = CoroutineScope(Dispatchers.IO).launch {
            Announcements.refresh(applicationContext)
            jobFinished(params, false)
            if (!Announcements.enabled) getSystemService(JobScheduler::class.java).cancel(ID)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return false
    }
}
