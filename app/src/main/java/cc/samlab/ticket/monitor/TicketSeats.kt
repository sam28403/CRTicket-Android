package cc.samlab.ticket.monitor

import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.appString

object TicketSeats {
    internal val otherLabels = linkedMapOf(
        '0' to R.string.monitor_seat_boxcar,
        '5' to R.string.monitor_seat_compartment_hard,
        'B' to R.string.monitor_seat_mixed_hard_seat,
        'C' to R.string.monitor_seat_mixed_hard_sleeper,
        'E' to R.string.monitor_seat_premium_soft,
        'G' to R.string.monitor_seat_double_compartment,
        'H' to R.string.monitor_seat_single_compartment,
        'K' to R.string.monitor_seat_mixed_soft_seat,
        'L' to R.string.monitor_seat_mixed_soft_sleeper,
        'Q' to R.string.monitor_seat_multi_function,
    )
    internal val labelOverrides = mapOf(
        "7" to R.string.monitor_seat_first_soft,
        "8" to R.string.monitor_seat_second_soft,
    )
    val columns get() = linkedMapOf(
        "second" to appString(R.string.seat_second_class),
        "first" to appString(R.string.seat_first_class),
        "premiumSleeper" to appString(R.string.seat_premium_first),
        "business" to appString(R.string.seat_business),
        "premium" to appString(R.string.seat_premium),
        "advancedSleeper" to appString(R.string.seat_advanced_sleeper),
        "softSleeper" to appString(R.string.seat_soft_sleeper),
        "hardSleeper" to appString(R.string.seat_hard_sleeper),
        "softSeat" to appString(R.string.seat_soft),
        "hardSeat" to appString(R.string.seat_hard),
        "standing" to appString(R.string.seat_standing),
        "other" to appString(R.string.seat_other),
    )
    private val indices = mapOf(
        "business" to 32, "premium" to 25, "first" to 31, "second" to 30,
        "advancedSleeper" to 21, "softSleeper" to 23, "hardSleeper" to 28,
        "softSeat" to 24, "hardSeat" to 29, "standing" to 26,
        "other" to 22, "premiumSleeper" to 20,
    )
    private val codes = mapOf(
        '9' to "business", 'P' to "premium", 'M' to "first", 'O' to "second",
        'S' to "second", '6' to "advancedSleeper", 'A' to "advancedSleeper",
        '4' to "softSleeper", 'I' to "softSleeper", 'F' to "softSleeper",
        '3' to "hardSleeper", 'J' to "hardSleeper", '2' to "softSeat",
        '1' to "hardSeat", 'D' to "premiumSleeper", '7' to "first", '8' to "second",
    )

    internal fun keyFor(code: Char): String? = codes[code]
        ?: code.takeIf(otherLabels::containsKey)?.toString()

    internal fun known(value: String?): Boolean = !value.isNullOrEmpty() &&
        value !in listOf("--", "—", "*", "null")

    fun available(value: String): Boolean = value in setOf("有", ">20") ||
        (Regex("\\d+").matches(value) && (value.toLongOrNull() ?: 0) > 0)

    fun parse(fields: List<String>): Map<String, String> = parse(fields, TicketSeatFares.details(fields))

    internal fun parse(fields: List<String>, details: List<TicketSeatDetail>): Map<String, String> {
        val counts = details.groupBy({ it.key }, { it.count })
        val seats = indices.mapValuesTo(linkedMapOf()) { (key, index) ->
            val raw = fields.getOrNull(index).orEmpty().ifEmpty { "--" }
            when (raw) {
                "无" -> "0"
                "有" -> {
                    val count = counts[key]?.singleOrNull()
                    if (count != null && count >= 21 && count < 3000 &&
                        (key == "standing" || count != 21)) count.toString() else ">20"
                }
                else -> raw
            }
        }
        if (known(seats["other"])) {
            for (code in otherLabels.keys) {
                val key = code.toString()
                val count = counts[key]?.distinct()?.singleOrNull() ?: continue
                seats[key] = if (count == 21) ">20" else count.toString()
            }
        }
        return seats
    }
}
