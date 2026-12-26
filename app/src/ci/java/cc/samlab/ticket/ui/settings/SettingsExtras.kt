package cc.samlab.ticket.ui.settings

import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import cc.samlab.ticket.R
import cc.samlab.ticket.network.NetworkFeatures
import cc.samlab.ticket.ui.planner.TripPlannerScreen
import cc.samlab.ticket.ui.comparison.TrainComparisonLookup
import cc.samlab.ticket.ui.comparison.TrainComparisonScreen
import org.json.JSONObject

internal class SettingsExtras(activity: ComponentActivity, private val web: WebView) {
    val developer = DeveloperOptionsState(activity)
    val timetable = TimetableSettingsController(activity, web)
    val debugTickets = DebugTicketsController(activity, web)
    private val trainComparison = TrainComparisonLookup(web)

    init { web.addJavascriptInterface(CiSettingsBridge(activity), "CRTicketDeveloper") }

    fun receive(result: JSONObject): Boolean {
        val id = result.optString("id")
        if (id.startsWith("train-comparison:")) {
            trainComparison.receive(result)
            return true
        }
        if (!id.startsWith("timetable:")) return false
        timetable.receive(result)
        return true
    }

    @Composable
    fun renderDestination(
        page: SettingsPage,
        dark: Boolean,
        pureBlack: Boolean,
        embedded: Boolean,
        active: Boolean,
        onBack: () -> Unit,
        onNavigate: (String) -> Unit,
    ): Boolean {
        when (page) {
            SettingsPage.TRIP_PLANNER -> TripPlannerScreen(web, dark, pureBlack, active, onBack)
            SettingsPage.TRAIN_COMPARISON -> TrainComparisonScreen(
                dark, pureBlack, embedded, active, trainComparison, onBack, onNavigate,
            )
            else -> return false
        }
        return true
    }

    fun close() = timetable.close()
}

internal val NativeSettingsController.developer get() = extras.developer
internal val NativeSettingsController.timetable get() = extras.timetable
internal val NativeSettingsController.debugTickets get() = extras.debugTickets

private const val TRIP_PLANNER_ROUTE = "/settings/developer/trip-planner"
internal const val TRAIN_COMPARISON_ROUTE = "/settings/developer/train-comparison"

internal val extraSettingsRoutes = setOf(
    "/settings/developer", "/settings/developer/tickets", "/settings/developer/timetable",
    TRIP_PLANNER_ROUTE,
    TRAIN_COMPARISON_ROUTE,
)

internal fun extraSettingsRoute(page: SettingsPage): String = when (page) {
    SettingsPage.DEVELOPER -> "/settings/developer"
    SettingsPage.DEBUG_TICKETS -> "/settings/developer/tickets"
    SettingsPage.LLT_IMPORT -> "/settings/developer/timetable"
    SettingsPage.TRIP_PLANNER -> TRIP_PLANNER_ROUTE
    SettingsPage.TRAIN_COMPARISON -> TRAIN_COMPARISON_ROUTE
    else -> "/settings"
}

internal fun extraSettingsPage(route: String): SettingsPage? = when (route) {
    "/settings/developer" -> SettingsPage.DEVELOPER
    "/settings/developer/tickets" -> SettingsPage.DEBUG_TICKETS
    "/settings/developer/timetable" -> SettingsPage.LLT_IMPORT
    TRIP_PLANNER_ROUTE -> SettingsPage.TRIP_PLANNER
    TRAIN_COMPARISON_ROUTE -> SettingsPage.TRAIN_COMPARISON
    else -> null
}

@Composable
internal fun ExtraSettingsEntry(controller: NativeSettingsController) {
    if (!controller.developer.visible) return
    SettingsGroup(stringResource(R.string.settings_developer)) {
        SettingsRow(stringResource(R.string.settings_developer), "", 0, 1, true, controller.ui::openDeveloper)
    }
}

@Composable
internal fun ExtraSettingsContent(
    controller: NativeSettingsController,
    page: SettingsPage,
    visible: Boolean,
    embedded: Boolean,
) {
    when (page) {
        SettingsPage.LLT_IMPORT -> TimetableImportContent(controller.timetable, visible)
        SettingsPage.DEBUG_TICKETS -> DebugTicketsContent(controller.debugTickets, visible)
        SettingsPage.DEVELOPER -> {
            LaunchedEffect(Unit) { controller.developer.reveal() }
            SettingsPanel(rememberScrollState(), "settings-developer", embedded) {
                SettingsGroup(stringResource(R.string.debug_tickets_title), first = true) {
                    SettingsRow(stringResource(R.string.debug_tickets_title), "", 0, 1, true,
                        controller.ui::openDebugTickets)
                }
                TimetableVisibilityGroup(controller)
                NetworkSettingsGroup(controller)
                TimetableDeveloperGroup(controller.timetable, controller.ui::openLltImport)
                SettingsGroup(stringResource(R.string.settings_unreleased_features)) {
                    SettingsRow(
                        stringResource(R.string.trip_planner_title), "", 0, 1, true,
                        controller.ui::openTripPlanner,
                    )
                }
                SettingsGroup(stringResource(R.string.settings_deprecated_features)) {
                    SettingsRow(
                        stringResource(R.string.train_comparison_title), "", 0, 1, true,
                        controller.ui::openTrainComparison,
                    )
                }
                SettingsDiagnostics()
            }
        }
        else -> Unit
    }
}

internal class CiSettingsBridge(private val activity: ComponentActivity) {
    private val preferences = activity.getSharedPreferences(DEVELOPER_OPTIONS_PREFERENCES, 0)
    @JavascriptInterface fun networkEnabled(): Boolean = NetworkFeatures.isAllowed()
    @JavascriptInterface fun lltAutoUpdate(): Boolean =
        NetworkFeatures.isAllowed() && preferences.getBoolean("lltAutoUpdate", true)
    @JavascriptInterface fun showNonRunningTrains(): Boolean =
        preferences.getBoolean("showNonRunningTrains", false)
    @JavascriptInterface fun unrestrictedDateSelection(): Boolean =
        unrestrictedDateSelectionEnabled(activity)
}
