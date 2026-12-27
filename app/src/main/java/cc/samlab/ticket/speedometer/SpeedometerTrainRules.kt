package cc.samlab.ticket.speedometer

import cc.samlab.ticket.railway.TrainNumberRules

internal fun isSpeedometerTrainValid(train: String) = TrainNumberRules.isValid(train)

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
