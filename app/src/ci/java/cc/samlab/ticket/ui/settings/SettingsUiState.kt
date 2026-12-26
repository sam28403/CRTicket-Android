package cc.samlab.ticket.ui.settings

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.samlab.ticket.R

/** Keep an in-progress edit when the window moves between standalone and embedded settings. */
internal enum class SettingsPage(@androidx.annotation.StringRes val title: Int) {
    MAIN(R.string.home_settings),
    PERMISSIONS(R.string.settings_permissions),
    ARRIVAL(R.string.settings_arrival),
    SALE_REMINDERS(R.string.settings_sale_reminders),
    LANGUAGE(R.string.settings_language),
    MAP(R.string.settings_map),
    DEVELOPER(R.string.settings_developer),
    LLT_IMPORT(R.string.llt_import_title),
    DEBUG_TICKETS(R.string.debug_tickets_title),
    TRIP_PLANNER(R.string.trip_planner_title),
    TRAIN_COMPARISON(R.string.train_comparison_title),
    STORAGE(R.string.settings_storage),
}

internal class SettingsUiState {
    var onPageChanged: ((SettingsPage, Boolean) -> Unit)? = null
    var dialog by mutableStateOf("")
        private set
    var nameDraft by mutableStateOf<String?>(null)
    var page by mutableStateOf(SettingsPage.MAIN)
        private set
    val hasDetail: Boolean get() = page != SettingsPage.MAIN
    private var permissionsParent = SettingsPage.MAIN
    var backProgress by mutableStateOf(0f)

    fun openPermissions() {
        permissionsParent = if (page == SettingsPage.ARRIVAL) SettingsPage.ARRIVAL else SettingsPage.MAIN
        showPage(SettingsPage.PERMISSIONS)
    }

    fun openSaleReminders() {
        showPage(SettingsPage.SALE_REMINDERS)
    }

    fun openArrival() {
        showPage(SettingsPage.ARRIVAL)
    }

    fun openLanguage() {
        showPage(SettingsPage.LANGUAGE)
    }

    fun openStorage() {
        showPage(SettingsPage.STORAGE)
    }

    fun openLltImport() {
        showPage(SettingsPage.LLT_IMPORT)
    }

    fun openDebugTickets() {
        showPage(SettingsPage.DEBUG_TICKETS)
    }

    fun openTripPlanner() {
        showPage(SettingsPage.TRIP_PLANNER)
    }

    fun openTrainComparison() {
        showPage(SettingsPage.TRAIN_COMPARISON)
    }

    fun openDeveloper() {
        showPage(SettingsPage.DEVELOPER)
    }

    fun openMap() {
        showPage(SettingsPage.MAP)
    }

    private fun showPage(value: SettingsPage) {
        dismiss()
        page = value
        backProgress = 0f
        onPageChanged?.invoke(value, false)
    }

    fun showDestination(value: SettingsPage) {
        page = value
        backProgress = 0f
    }

    fun closeDetail(): Boolean {
        if (!hasDetail) return false
        page = when (page) {
            SettingsPage.PERMISSIONS -> permissionsParent
            SettingsPage.DEBUG_TICKETS, SettingsPage.LLT_IMPORT,
            SettingsPage.TRIP_PLANNER, SettingsPage.TRAIN_COMPARISON -> SettingsPage.DEVELOPER
            else -> SettingsPage.MAIN
        }
        permissionsParent = SettingsPage.MAIN
        backProgress = 0f
        onPageChanged?.invoke(page, true)
        return true
    }

    fun resetPage() {
        showPage(SettingsPage.MAIN)
        permissionsParent = SettingsPage.MAIN
    }

    fun save(state: Bundle) {
        state.putString("settingsPage", page.name)
        state.putString("settingsPermissionsParent", permissionsParent.name)
    }

    fun restore(state: Bundle?) {
        page = SettingsPage.entries.firstOrNull { it.name == state?.getString("settingsPage") }
            ?: if (state?.getBoolean("settingsPermissionsPage") == true) SettingsPage.PERMISSIONS
            else SettingsPage.MAIN
        permissionsParent = if (state?.getString("settingsPermissionsParent") == SettingsPage.ARRIVAL.name) {
            SettingsPage.ARRIVAL
        } else SettingsPage.MAIN
    }

    fun open(value: String) {
        nameDraft = null
        dialog = value
    }

    fun dismiss() = open("")
}
