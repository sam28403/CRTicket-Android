package cc.samlab.ticket.railway

import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.appString

/** Mirrors the ticket validation in web/src/utils/trainNumberRules.js. */
object TrainNumberRules {
    private val trainNumber = Regex("[A-Z][1-9][0-9]{0,3}")

    fun isValid(train: String): Boolean {
        val code = train.uppercase()
        if (!trainNumber.matches(code)) return false
        val number = code.drop(1).toInt()
        return when (code.first()) {
            'G', 'D', 'T', 'K', 'X' -> number <= 9998
            'Y' -> number <= 998 || number in 1001..9998
            'C' -> number <= 2998 || number in 7001..7798
            'S' -> number <= 2998
            'Z', 'N' -> number <= 1998
            'V' -> number in 1..5998 || number in 6001..6998 || number in 7001..7998
            else -> false
        }
    }

    fun error(value: String): String = when {
        value.isEmpty() -> appString(R.string.train_error_required)
        isValid(value) -> ""
        else -> appString(R.string.train_error_invalid)
    }
}
