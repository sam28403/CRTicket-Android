package cc.samlab.ticket.backup

import android.content.Context
import cc.samlab.ticket.arrival.ArrivalAccess
import cc.samlab.ticket.notifications.NotificationAccess
import cc.samlab.ticket.sale.SaleAlarmNotification
import cc.samlab.ticket.sale.SaleReminderAlarms
import cc.samlab.ticket.sale.SaleReminderPreferences
import org.json.JSONObject

/** Permission-dependent switches are restored only when this device can use them. */
internal data class BackupPermissionAccess(
    val arrival: Boolean,
    val saleAlarm: Boolean,
    val monitor: Boolean = false,
) {
    fun filter(requested: JSONObject, welcome: Boolean = false): JSONObject = JSONObject(requested.toString()).apply {
        // The wizard already offered access. Leave skipped settings and active services untouched.
        if (welcome) {
            if (!arrival) remove("arrivalEnabled")
            if (!saleAlarm) remove("saleAlarmEnabled")
            if (!monitor) remove("monitorConfig")
            return@apply
        }
        if (has("arrivalEnabled")) put("arrivalEnabled", getBoolean("arrivalEnabled") && arrival)
        if (has("saleAlarmEnabled")) put("saleAlarmEnabled", getBoolean("saleAlarmEnabled") && saleAlarm)
    }

    companion object {
        fun read(context: Context) = BackupPermissionAccess(
            arrival = ArrivalAccess.ready(context),
            monitor = NotificationAccess.enabled(context, "ticket-monitor-running") &&
                NotificationAccess.enabled(context, "ticket-availability"),
            saleAlarm = SaleReminderAlarms.allowed(context) &&
                SaleReminderPreferences.alarmAccess(context) &&
                NotificationAccess.enabled(context, SaleAlarmNotification.CHANNEL),
        )
    }
}
