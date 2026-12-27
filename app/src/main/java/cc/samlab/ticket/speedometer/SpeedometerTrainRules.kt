package cc.samlab.ticket.speedometer

private val trainNumber = Regex("[A-Z][1-9][0-9]{0,3}")

internal fun isSpeedometerTrainValid(train: String): Boolean {
    val code = train.uppercase()
    if (!trainNumber.matches(code)) return false
    val number = code.drop(1).toInt()
    return when (code.first()) {
        'G', 'D', 'T', 'K', 'Y', 'X' -> number <= 9998
        'C' -> number <= 2998 || number in 7001..7798
        'S' -> number <= 2998
        'Z', 'N' -> number <= 1998
        'V' -> number in 1..5998 || number in 6001..6998 || number in 7001..7998
        else -> false
    }
}

internal fun speedometerMaximum(train: String): Int = when (train.firstOrNull()?.uppercaseChar()) {
    'X' -> 400
    'G' -> 350
    'T' -> 300
    'K' -> 250
    'C' -> 200
    'D' -> if (train.drop(1).toIntOrNull() in 2001..3000) 200 else 160
    'S', 'Z' -> 160
    'Y' -> when (train.drop(1).toIntOrNull()) {
        in 1..300, in 9001..9998 -> 160
        else -> 120
    }
    'N' -> 140
    else -> 120
}
