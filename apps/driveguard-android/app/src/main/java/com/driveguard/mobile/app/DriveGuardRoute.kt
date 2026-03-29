package com.driveguard.mobile.app

sealed class DriveGuardRoute(val route: String) {
    data object Home : DriveGuardRoute("home")
    data object Settings : DriveGuardRoute("settings")
}
