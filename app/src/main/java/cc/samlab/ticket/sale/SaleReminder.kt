package cc.samlab.ticket.sale

import cc.samlab.ticket.ui.sale.saleZone
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

internal data class SaleReminder(val station: String, val saleAt: Long, val bureau: String) {
    val id: String get() = "$station@$saleAt"
    val instant: Instant get() = Instant.ofEpochMilli(saleAt)
    val time: LocalTime get() = instant.atZone(saleZone).toLocalTime()
}

internal fun reminderStart(saleAt: Long, minutes: Int): Long =
    saleAt - minutes * 60_000L

internal fun reminderDue(saleAt: Long, minutes: Int, now: Long = System.currentTimeMillis()): Boolean =
    now >= reminderStart(saleAt, minutes) && now < saleAt

internal fun reservationDate(now: Instant): LocalDate {
    val local = now.atZone(saleZone)
    return if (local.hour >= 20) local.toLocalDate().plusDays(1) else local.toLocalDate()
}

internal fun reservableSaleAt(time: LocalTime, now: Instant): Long? {
    if (time !in LocalTime.of(8, 0)..LocalTime.of(18, 0)) return null
    val sale = reservationDate(now).atTime(time).atZone(saleZone).toInstant()
    return sale.takeIf { it.isAfter(now) }?.toEpochMilli()
}

internal fun reminderBookingAt(time: LocalTime, now: Instant, leadMinutes: Int): Long? =
    reservableSaleAt(time, now)?.takeIf { saleAt ->
        now.toEpochMilli() < reminderStart(saleAt, leadMinutes)
    }

internal fun isPendingSale(row: SaleReminder, now: Instant): Boolean =
    row.saleAt == reservableSaleAt(row.time, now)

internal fun reminderGroups(rows: List<SaleReminder>): Map<Long, List<SaleReminder>> =
    rows.distinctBy { it.id }.sortedWith(compareBy<SaleReminder> { it.saleAt }.thenBy { it.station })
        .groupBy { it.saleAt }
