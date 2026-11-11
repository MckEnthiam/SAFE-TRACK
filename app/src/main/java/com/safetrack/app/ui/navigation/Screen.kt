package com.safetrack.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Login : Screen("login")
    object Register : Screen("register")
    object Otp : Screen("otp/{email}/{type}") {
        fun createRoute(email: String, type: String) = "otp/$email/$type"
    }
    object ForgotPassword : Screen("forgot_password")
    object Consent : Screen("consent")

    // Bottom Navigation Screens
    object Home : Screen("home")
    object Map : Screen("map")
    object Contacts : Screen("contacts")
    object History : Screen("history")
    object Profile : Screen("profile")

    // Extra Screens
    object ActiveAlert : Screen("active_alert/{alertId}") {
        fun createRoute(alertId: String) = "active_alert/$alertId"
    }
    object AlertDetail : Screen("alert_detail/{alertId}") {
        fun createRoute(alertId: String) = "alert_detail/$alertId"
    }
    object Trackers : Screen("trackers")
    object Settings : Screen("settings")
    object Legal : Screen("legal/{type}") {
        fun createRoute(type: String) = "legal/$type"
    }
    object About : Screen("about")
    object Authority : Screen("authority")
}

data class BottomNavItem(
    val titleRes: Int,
    val route: String,
    val icon: ImageVector,
    val contentDescriptionRes: Int
)
