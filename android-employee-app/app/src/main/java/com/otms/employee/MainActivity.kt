package com.otms.employee

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.otms.employee.data.OtmsApiClient
import com.otms.employee.data.SessionManager
import com.otms.employee.ui.screens.*
import com.otms.employee.ui.theme.OtmsTheme

private data class NavItem(val label: String, val icon: ImageVector)

private val navItems = listOf(
    NavItem("Home",    Icons.Default.Home),
    NavItem("History", Icons.Default.DateRange),
    NavItem("Leave",   Icons.Default.EventNote),
    NavItem("Profile", Icons.Default.Person),
)

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = SessionManager(applicationContext)
        val api     = OtmsApiClient(session)

        setContent {
            OtmsTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    var loggedIn     by remember { mutableStateOf(session.isLoggedIn()) }
                    var activeRole   by remember { mutableStateOf(session.activeRole) }
                    var selectedTab  by remember { mutableStateOf(0) }
                    var appLocked    by remember { mutableStateOf(false) }

                    // Lock the app when it goes to background (ON_STOP is reliable)
                    val lifecycleOwner = LocalLifecycleOwner.current
                    DisposableEffect(lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_STOP) {
                                if (loggedIn) appLocked = true
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }

                    when {
                        // App lock screen takes priority when logged in and backgrounded
                        loggedIn && appLocked -> {
                            AppLockScreen(
                                session = session,
                                api = api,
                                onUnlocked = { appLocked = false },
                                onLogout = {
                                    session.clearSession()
                                    loggedIn = false
                                    activeRole = null
                                    appLocked = false
                                }
                            )
                        }

                        !loggedIn -> {
                            LoginScreen(
                                session = session,
                                api     = api,
                                onLoginSuccess = {
                                    activeRole  = session.activeRole
                                    loggedIn    = true
                                    selectedTab = 0
                                }
                            )
                        }

                        activeRole == SessionManager.ROLE_ADMIN -> {
                            AdminMobileScreen(
                                session   = session,
                                api       = api,
                                onLoggedOut = {
                                    session.clearSession()
                                    activeRole = null
                                    loggedIn   = false
                                }
                            )
                        }

                        else -> {
                            Scaffold(
                                bottomBar = {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 0.dp
                                    ) {
                                        navItems.forEachIndexed { index, item ->
                                            NavigationBarItem(
                                                selected = selectedTab == index,
                                                onClick  = { selectedTab = index },
                                                icon     = { Icon(item.icon, contentDescription = item.label) },
                                                label    = { Text(item.label) },
                                                colors   = NavigationBarItemDefaults.colors(
                                                    selectedIconColor       = MaterialTheme.colorScheme.primary,
                                                    selectedTextColor       = MaterialTheme.colorScheme.primary,
                                                    indicatorColor          = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                    unselectedIconColor     = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    unselectedTextColor     = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            )
                                        }
                                    }
                                }
                            ) { innerPadding ->
                                Box(modifier = Modifier.padding(innerPadding)) {
                                    when (selectedTab) {
                                        0 -> DashboardScreen(
                                            api              = api,
                                            session          = session,
                                            onSessionExpired = {
                                                session.clearSession()
                                                activeRole = null
                                                loggedIn   = false
                                            }
                                        )
                                        1 -> AttendanceScreen(api = api)
                                        2 -> LeaveScreen(api = api)
                                        else -> ProfileMoreScreen(
                                            api       = api,
                                            session   = session,
                                            onLoggedOut = {
                                                activeRole = null
                                                loggedIn   = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
