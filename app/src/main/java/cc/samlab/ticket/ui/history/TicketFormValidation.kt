package cc.samlab.ticket.ui.history

import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.appString
import cc.samlab.ticket.railway.TrainNumberRules
import java.time.LocalDate

internal data class OriginalTicketTrain(val train: String, val date: String) {
    fun canKeep(value: String, newDate: String): Boolean =
        value == train && legacy.matches(train) && historical(date) && historical(newDate)

    private fun historical(value: String): Boolean {
        val dateText = if (chineseDate.matches(value)) {
            value.replace('年', '-').replace('月', '-').removeSuffix("日")
        } else value
        val day = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return false
        return day.year in 0..2026 && day <= cutoff
    }

    private companion object {
        val cutoff = LocalDate.of(2026, 12, 27)
        val chineseDate = Regex("[0-9]{4}年[0-9]{2}月[0-9]{2}日")
        val legacy = Regex("[0-9]{4}|5[0-9]{4}|[GCDZTKYS][0-9]{1,4}", RegexOption.IGNORE_CASE)
    }
}

/** Mirrors historyValidation.js and the local API's ticketValidation.js field limits. */
internal fun validateTicketFields(
    fields: Map<String, String>,
    credit: Boolean = false,
    original: OriginalTicketTrain? = null,
): Map<String, String> {
    val errors = linkedMapOf<String, String>()
    val required = mapOf(
        "number" to appString(R.string.ticket_error_number),
        "trainNo" to appString(R.string.train_error_required),
        "from" to appString(R.string.ticket_error_from),
        "to" to appString(R.string.ticket_error_to),
        "date" to appString(R.string.ticket_error_date),
        "time" to appString(R.string.ticket_error_time),
        "seatType" to appString(R.string.ticket_error_seat_type),
        "seatNo" to appString(R.string.ticket_error_seat_number),
        "sellPlace" to appString(R.string.ticket_error_sell_place),
    )
    required.forEach { (key, message) ->
        if (fields[key].isNullOrBlank()) errors[key] = message
    }
    val train = fields["trainNo"].orEmpty()
    if (train.isNotBlank() && original?.canKeep(train, fields["date"].orEmpty()) != true) {
        TrainNumberRules.error(train).takeIf { it.isNotEmpty() }?.let {
            errors["trainNo"] = it
        }
    }
    ticketPriceError(fields["price"].orEmpty(), credit)?.let { errors["price"] = it }
    ticketDistanceError(fields["distance"].orEmpty())?.let { errors["distance"] = it }
    val date = Regex("^(\\d{4})(?:年|-|/)(\\d{1,2})(?:月|-|/)(\\d{1,2})日?$")
        .matchEntire(fields["date"].orEmpty())
    val validDate = date != null && runCatching {
        val (year, month, day) = date.destructured
        LocalDate.of(year.toInt(), month.toInt(), day.toInt())
    }.isSuccess
    if (!validDate) errors["date"] = appString(R.string.ticket_error_date)
    if (!Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(fields["time"].orEmpty())) {
        errors["time"] = appString(R.string.ticket_error_time)
    }
    val textFields = listOf(
        "number", "trainNo", "from", "to", "date", "time", "seatType", "seatNo",
        "sellPlace", "gate", "theme", "message",
    )
    textFields.forEach { key ->
        val limit = if (key == "message") 2000 else 200
        if (fields[key].orEmpty().length > limit) {
            errors[key] = appString(R.string.ticket_error_length, limit)
        }
    }
    return errors
}
