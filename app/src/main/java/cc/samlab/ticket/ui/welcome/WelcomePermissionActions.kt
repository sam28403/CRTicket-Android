package cc.samlab.ticket.ui.welcome

import android.Manifest.permission.*
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.settings.PermissionSettingsController

internal data class WelcomePermission(
    val title: Int,
    val icon: ImageVector,
    val granted: Boolean,
    val status: Int = if (granted) R.string.permissions_allowed else R.string.permissions_not_allowed,
    val open: () -> Unit,
)

@Composable
internal fun welcomePermissions(): List<WelcomePermission> {
    val activity = LocalActivity.current as ComponentActivity
    val controller = remember(activity) { PermissionSettingsController(activity) }
    DisposableEffect(controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) controller.refresh()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    val request = rememberLauncherForActivityResult(RequestMultiplePermissions()) { controller.refresh() }
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    var askedLocation by rememberSaveable { mutableStateOf(false) }
    var askedBackground by rememberSaveable { mutableStateOf(false) }
    val state = controller.state
    val location: () -> Unit = {
        if (!state.fineLocation && !askedLocation) {
            askedLocation = true
            request.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
        } else controller.openLocationPermissions()
    }
    return buildList {
        add(WelcomePermission(R.string.permissions_notifications, Icons.Rounded.Notifications, state.notifications) {
            if (Build.VERSION.SDK_INT >= 33 && !state.notifications && !askedNotifications) {
                askedNotifications = true
                request.launch(arrayOf(POST_NOTIFICATIONS))
            } else controller.openNotifications()
        })
        state.promotedNotifications?.let {
            add(WelcomePermission(R.string.permissions_live_updates, Icons.Rounded.Sensors, it,
                open = controller::openPromotedNotifications))
        }
        val precision = when {
            state.fineLocation -> R.string.permissions_location_precise
            state.coarseLocation -> R.string.permissions_location_approximate
            else -> R.string.permissions_not_allowed
        }
        add(WelcomePermission(R.string.permissions_location, Icons.Rounded.MyLocation,
            state.fineLocation, precision, location))
        if (Build.VERSION.SDK_INT >= 29) {
            add(WelcomePermission(R.string.permissions_background_location, Icons.Rounded.LocationOn,
                state.backgroundLocation) {
                when {
                    !state.fineLocation -> location()
                    Build.VERSION.SDK_INT == 29 && !state.backgroundLocation && !askedBackground -> {
                        askedBackground = true
                        request.launch(arrayOf(ACCESS_BACKGROUND_LOCATION))
                    }
                    else -> controller.openLocationPermissions()
                }
            })
        }
        if (Build.VERSION.SDK_INT >= 31) {
            add(WelcomePermission(R.string.permissions_exact_alarms, Icons.Rounded.Alarm, state.exactAlarms,
                open = controller::openExactAlarms))
        }
        if (Build.VERSION.SDK_INT >= 34) {
            add(WelcomePermission(R.string.sale_mode_alarm, Icons.Rounded.Fullscreen, state.fullScreen,
                open = controller::openFullScreen))
        }
        add(WelcomePermission(R.string.permissions_dnd, Icons.Rounded.DoNotDisturbOn, state.doNotDisturb,
            open = controller::openDoNotDisturb))
        add(WelcomePermission(R.string.permissions_battery, Icons.Rounded.BatterySaver, state.unrestrictedBattery,
            if (state.unrestrictedBattery) R.string.permissions_battery_unrestricted
            else R.string.permissions_battery_optimized, controller::openBatteryOptimization))
        add(WelcomePermission(R.string.welcome_install_updates, Icons.Rounded.SystemUpdate, state.installUpdates,
            open = controller::openInstallUpdates))
    }
}
