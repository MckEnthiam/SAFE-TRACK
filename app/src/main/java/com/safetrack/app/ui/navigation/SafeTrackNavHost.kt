package com.safetrack.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.safetrack.app.R
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.service.EmergencyTrigger
import com.safetrack.app.ui.components.CountdownDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import com.safetrack.app.ui.screens.about.AboutScreen
import com.safetrack.app.ui.screens.alert.ActiveAlertScreen
import com.safetrack.app.ui.screens.auth.*
import com.safetrack.app.ui.screens.authority.AuthorityScreen
import com.safetrack.app.ui.screens.consent.ConsentScreen
import com.safetrack.app.ui.screens.contacts.ContactsScreen
import com.safetrack.app.ui.screens.history.AlertDetailScreen
import com.safetrack.app.ui.screens.history.HistoryScreen
import com.safetrack.app.ui.screens.home.HomeScreen
import com.safetrack.app.ui.screens.legal.LegalScreen
import com.safetrack.app.ui.screens.map.MapScreen
import com.safetrack.app.ui.screens.profile.ProfileScreen
import com.safetrack.app.ui.screens.settings.SettingsScreen
import com.safetrack.app.ui.screens.tracker.TrackerScreen

@HiltViewModel
class MainViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val emergencyTrigger: EmergencyTrigger
) : ViewModel() {
    /** Décompte en cours avant l'envoi d'une alerte (bouton, secousse, chute, notification). */
    val pending = emergencyTrigger.pending
    /** Identifiant de l'alerte qui vient de démarrer. */
    val alertStarted = emergencyTrigger.started
    fun cancelCountdown() = emergencyTrigger.cancel()

    /** Écran de départ : la session locale est conservée entre deux lancements. */
    fun startDestination(): String = when {
        !sessionManager.isLoggedIn() -> Screen.Login.route
        !sessionManager.consentDone -> Screen.Consent.route
        else -> Screen.Home.route
    }
}

@Composable
fun SafeTrackNavHost(mainViewModel: MainViewModel = hiltViewModel()) {
    val startDestination = remember { mainViewModel.startDestination() }
    val navController = rememberNavController()

    // Le décompte est global : visible depuis n'importe quel écran, annulable d'un geste
    val pending by mainViewModel.pending.collectAsState()
    pending?.let { p ->
        CountdownDialog(type = p.type, secondsRemaining = p.secondsRemaining, onCancel = { mainViewModel.cancelCountdown() })
    }
    // Dès qu'une alerte démarre, on ouvre l'écran de suivi
    LaunchedEffect(Unit) {
        mainViewModel.alertStarted.collect { alertId ->
            navController.navigate(Screen.ActiveAlert.createRoute(alertId)) { launchSingleTop = true }
        }
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val bottomNavItems = listOf(
        BottomNavItem(R.string.nav_accueil, Screen.Home.route, Icons.Default.Home, R.string.cd_accueil_icon),
        BottomNavItem(R.string.nav_carte, Screen.Map.route, Icons.Default.Map, R.string.cd_carte_icon),
        BottomNavItem(R.string.nav_contacts, Screen.Contacts.route, Icons.Default.People, R.string.cd_contacts_icon),
        BottomNavItem(R.string.nav_historique, Screen.History.route, Icons.Default.History, R.string.cd_historique_icon),
        BottomNavItem(R.string.nav_profil, Screen.Profile.route, Icons.Default.Person, R.string.cd_profil_icon)
    )

    val showBottomBar = currentRoute in bottomNavItems.map { it.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavItems.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (currentRoute != item.route) {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = stringResource(item.contentDescriptionRes)
                                )
                            },
                            label = { Text(stringResource(item.titleRes)) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
            // Auth flow
            composable(Screen.Login.route) {
                LoginScreen(
                    onNavigateToRegister = { navController.navigate(Screen.Register.route) },
                    onNavigateToForgotPassword = { navController.navigate(Screen.ForgotPassword.route) },
                    onLoginSuccess = {
                        navController.navigate(Screen.Consent.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                    },
                    onRequires2FA = { email ->
                        navController.navigate(Screen.Otp.createRoute(email, "2fa"))
                    }
                )
            }

            composable(Screen.Register.route) {
                RegisterScreen(
                    onNavigateToLogin = { navController.popBackStack() },
                    onRegistered = {
                        navController.navigate(Screen.Consent.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(
                route = Screen.Otp.route,
                arguments = listOf(
                    navArgument("email") { type = NavType.StringType },
                    navArgument("type") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val email = backStackEntry.arguments?.getString("email") ?: ""
                val type = backStackEntry.arguments?.getString("type") ?: "verification"
                OtpScreen(
                    email = email,
                    type = type,
                    onSuccess = {
                        navController.navigate(Screen.Consent.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.ForgotPassword.route) {
                ForgotPasswordScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Consent.route) {
                ConsentScreen(
                    onConsentGiven = {
                        if (!navController.popBackStack(Screen.Profile.route, inclusive = false)) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                )
            }

            // Main Bottom Bar Screens
            composable(Screen.Home.route) {
                HomeScreen(
                    onNavigateToActiveAlert = { alertId ->
                        navController.navigate(Screen.ActiveAlert.createRoute(alertId)) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToContacts = {
                        navController.navigate(Screen.Contacts.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(Screen.Map.route) {
                MapScreen(onNavigateToTrackers = { navController.navigate(Screen.Trackers.route) })
            }

            composable(Screen.Contacts.route) {
                ContactsScreen()
            }

            composable(Screen.History.route) {
                HistoryScreen(
                    onNavigateToDetail = { alertId ->
                        navController.navigate(Screen.AlertDetail.createRoute(alertId))
                    }
                )
            }

            composable(Screen.Profile.route) {
                ProfileScreen(
                    onNavigateToTrackers = { navController.navigate(Screen.Trackers.route) },
                    onNavigateToConsent = { navController.navigate(Screen.Consent.route) },
                    onNavigateToLegal = { type -> navController.navigate(Screen.Legal.createRoute(type)) },
                    onNavigateToAbout = { navController.navigate(Screen.About.route) },
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToAuthority = { navController.navigate(Screen.Authority.route) },
                    onLogout = {
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            // Sub Screens
            composable(
                route = Screen.ActiveAlert.route,
                arguments = listOf(navArgument("alertId") { type = NavType.StringType })
            ) { backStackEntry ->
                val alertId = backStackEntry.arguments?.getString("alertId") ?: ""
                ActiveAlertScreen(
                    alertId = alertId,
                    onAlertEnded = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                route = Screen.AlertDetail.route,
                arguments = listOf(navArgument("alertId") { type = NavType.StringType })
            ) { backStackEntry ->
                val alertId = backStackEntry.arguments?.getString("alertId") ?: ""
                AlertDetailScreen(
                    alertId = alertId,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Trackers.route) {
                TrackerScreen(onBack = { navController.popBackStack() })
            }

            composable(Screen.Settings.route) {
                SettingsScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = Screen.Legal.route,
                arguments = listOf(navArgument("type") { type = NavType.StringType })
            ) { backStackEntry ->
                val type = backStackEntry.arguments?.getString("type") ?: "cgu"
                LegalScreen(type = type, onBack = { navController.popBackStack() })
            }

            composable(Screen.About.route) {
                AboutScreen(onBack = { navController.popBackStack() })
            }

            composable(Screen.Authority.route) {
                AuthorityScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAlert = { id -> navController.navigate(Screen.AlertDetail.createRoute(id)) }
                )
            }
        }
    }
}
