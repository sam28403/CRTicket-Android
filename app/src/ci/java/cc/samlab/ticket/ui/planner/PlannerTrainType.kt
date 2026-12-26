package cc.samlab.ticket.ui.planner

import cc.samlab.ticket.R

internal enum class PlannerTrainType(
    val label: Int,
    val hint: Int,
    private val prefixes: String,
) {
    HIGH_SPEED(R.string.monitor_train_high_speed, R.string.trip_high_speed_hint, "XGTKCS"),
    POWER_CONCENTRATED(R.string.trip_power_concentrated, R.string.trip_power_concentrated_hint, "D"),
    CONVENTIONAL(R.string.trip_green_train, R.string.trip_green_train_hint, "ZNVY");

    companion object {
        fun classify(train: String): PlannerTrainType? {
            val prefix = train.trimStart().firstOrNull()?.uppercaseChar() ?: return null
            return entries.firstOrNull { prefix in it.prefixes }
        }
    }
}
