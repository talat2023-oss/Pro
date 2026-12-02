package com.example

import android.Manifest
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.notifications.AppSystemNotifier
import com.example.ui.MainViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.calendar.AttendanceCalendarScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.employees.EmployeesScreen
import com.example.ui.holidays.OfficialHolidaysScreen
import com.example.ui.leaves.LeavesScreen
import com.example.ui.navigation.Screen
import com.example.ui.navigation.employeeNavigationItems
import com.example.ui.navigation.navigationItems
import com.example.ui.overtime.OvertimeScreen
import com.example.ui.payroll.SalaryCalculatorScreen
import com.example.ui.payroll.SalaryHistoryScreen
import com.example.ui.payroll.SalarySettingsScreen
import com.example.ui.reports.ReportsScreen
import com.example.ui.settings.PinLockScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.AppLocaleConfig
import com.example.ui.theme.AttendanceProTheme
import com.example.ui.theme.LocalAppLocale

class MainActivity : FragmentActivity() {
    private lateinit var mainViewModel: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mainViewModel = ViewModelProvider(this)[MainViewModel::class.java]
        dispatchLaunchIntent(intent)
        enableEdgeToEdge()
        setContent {
            val viewModel = mainViewModel
            val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val useDynamicColor by viewModel.useDynamicColor.collectAsStateWithLifecycle()
            val themePreset by viewModel.themePreset.collectAsStateWithLifecycle()
            val isScreenshotBlocked by viewModel.isScreenshotBlocked.collectAsStateWithLifecycle()
            val isDark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            val layoutDir = if (appLanguage == "en") LayoutDirection.Ltr else LayoutDirection.Rtl

            LaunchedEffect(isScreenshotBlocked) {
                if (isScreenshotBlocked) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(isDark) {
                runCatching {
                    val statusStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    val navStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = statusStyle, navigationBarStyle = navStyle)
                }
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides layoutDir,
                LocalAppLocale provides AppLocaleConfig(appLanguage)
            ) {
                AttendanceProTheme(
                    darkTheme = isDark,
                    dynamicColor = useDynamicColor,
                    themePresetKey = themePreset
                ) {
                    AttendanceProApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchLaunchIntent(intent)
    }

    private fun dispatchLaunchIntent(intent: Intent?) {
        if (intent == null) return
        mainViewModel.handleNotificationLaunchExtras(
            uri = intent.data,
            notifId = intent.getStringExtra(AppSystemNotifier.EXTRA_NOTIF_ID),
            tab = intent.getStringExtra(AppSystemNotifier.EXTRA_NOTIF_TAB),
            empCode = intent.getStringExtra(AppSystemNotifier.EXTRA_NOTIF_EMP_CODE),
            date = intent.getStringExtra(AppSystemNotifier.EXTRA_NOTIF_DATE)
        )
    }
}

@Composable
fun AttendanceProApp(viewModel: MainViewModel = viewModel()) {
    val currentUser by viewModel.currentFirebaseUser.collectAsStateWithLifecycle()
    val cloudRole by viewModel.cloudRole.collectAsStateWithLifecycle()
    val cloudBoundCode by viewModel.cloudBoundCode.collectAsStateWithLifecycle()
    val isPinEnabled by viewModel.isPinEnabled.collectAsStateWithLifecycle()
    val pinCode by viewModel.pinCode.collectAsStateWithLifecycle()
    val isBiometricEnabled by viewModel.isBiometricEnabled.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val autoLockSeconds by viewModel.autoLockSeconds.collectAsStateWithLifecycle()
    val pinLockoutUntil by viewModel.pinLockoutUntil.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var backgroundedAtMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPinEnabled, currentUser?.uid, cloudRole) {
        if (currentUser != null && cloudRole.isNotEmpty() && isPinEnabled) {
            viewModel.setAppLocked(true)
        }
    }

    DisposableEffect(lifecycleOwner, isPinEnabled, autoLockSeconds, currentUser?.uid, cloudRole) {
        val observer = LifecycleEventObserver { _, event ->
            if (currentUser != null && cloudRole.isNotEmpty() && isPinEnabled && autoLockSeconds >= 0) {
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        backgroundedAtMs = System.currentTimeMillis()
                    }
                    Lifecycle.Event.ON_START -> {
                        if (backgroundedAtMs > 0L) {
                            val elapsed = System.currentTimeMillis() - backgroundedAtMs
                            if (elapsed >= autoLockSeconds * 1000L) {
                                viewModel.setAppLocked(true)
                            }
                            backgroundedAtMs = 0L
                        }
                    }
                    else -> {}
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (currentUser == null || cloudRole.isEmpty()) {
        AuthScreen(
            viewModel = viewModel,
            currentUser = currentUser
        )
        return
    }

    if (isPinEnabled && isAppLocked) {
        PinLockScreen(
            correctPin = pinCode,
            isBiometricEnabled = isBiometricEnabled,
            lockoutUntilMs = pinLockoutUntil,
            onLockoutUntilChanged = { viewModel.setPinLockoutUntil(it) },
            onUnlocked = { viewModel.setAppLocked(false) }
        )
        return
    }

    key(currentUser?.uid, cloudRole, cloudBoundCode) {
        AuthenticatedWorkspace(viewModel = viewModel, cloudRole = cloudRole)
    }
}

@Composable
private fun AuthenticatedWorkspace(
    viewModel: MainViewModel,
    cloudRole: String
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isAr = LocalAppLocale.current.isArabic
    val isEmployee = (cloudRole == com.example.data.cloud.CloudAuthCrypto.ROLE_EMPLOYEE)
    val activeNavItems = if (isEmployee) employeeNavigationItems else navigationItems
    val isMainTabRoute = activeNavItems.any { it.route == currentRoute }
    val pendingDeepLinkTab by viewModel.pendingDeepLinkTab.collectAsStateWithLifecycle()
    val pendingLeaveRequestsCount by viewModel.pendingLeaveRequestsCount.collectAsStateWithLifecycle()
    val unreadNotificationsByTab by viewModel.unreadNotificationsByTab.collectAsStateWithLifecycle()

    var requestedNotifPerm by remember { mutableStateOf(false) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.syncNotificationTrayAfterPermissionGrant()
        }
    }

    LaunchedEffect(cloudRole) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !requestedNotifPerm) {
            if (!AppSystemNotifier.hasNotificationPermission(context)) {
                requestedNotifPerm = true
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(pendingDeepLinkTab, isEmployee) {
        val targetRoute = pendingDeepLinkTab ?: return@LaunchedEffect
        val isAdminOnlyRoute = targetRoute == Screen.Employees.route || targetRoute == Screen.Overtime.route
        if (!isEmployee || !isAdminOnlyRoute) {
            navController.navigate(targetRoute) {
                launchSingleTop = true
            }
        }
        viewModel.consumePendingDeepLinkTab()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Top
        ),
        bottomBar = {
            if (isMainTabRoute || currentRoute == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                ) {
                    androidx.compose.foundation.layout.Column {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            modifier = Modifier.testTag("bottom_nav_bar")
                        ) {
                            activeNavItems.forEach { screen ->
                                val isSelected = currentRoute == screen.route
                                val labelText = if (isEmployee && screen == Screen.SalarySettings) {
                                    if (isAr) "المرتب" else "Salary"
                                } else if (isEmployee && screen == Screen.Calendar) {
                                    if (isAr) "حضوري" else "My Days"
                                } else {
                                    screen.label(isAr)
                                }
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = {
                                        if (currentRoute != screen.route) {
                                            navController.navigate(screen.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    icon = {
                                        val tabBadgeCount = when (screen) {
                                            Screen.Leaves -> if (!isEmployee) {
                                                maxOf(pendingLeaveRequestsCount, unreadNotificationsByTab[Screen.Leaves.route] ?: 0)
                                            } else {
                                                unreadNotificationsByTab[Screen.Leaves.route] ?: 0
                                            }
                                            Screen.Calendar -> unreadNotificationsByTab[Screen.Calendar.route] ?: 0
                                            Screen.SalarySettings -> if (isEmployee) {
                                                (unreadNotificationsByTab[Screen.SalarySettings.route] ?: 0) +
                                                    (unreadNotificationsByTab[Screen.SalaryHistory.route] ?: 0)
                                            } else 0
                                            Screen.Dashboard -> if (!isSelected) {
                                                unreadNotificationsByTab[Screen.Dashboard.route] ?: 0
                                            } else 0
                                            else -> 0
                                        }
                                        if (tabBadgeCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(
                                                        modifier = Modifier.testTag(
                                                            if (screen == Screen.Leaves) "leaves_tab_badge" else "tab_badge_${screen.route}"
                                                        )
                                                    ) {
                                                        Text(
                                                            text = if (tabBadgeCount > 99) "99+" else tabBadgeCount.toString(),
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = screen.icon,
                                                    contentDescription = labelText,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = screen.icon,
                                                contentDescription = labelText,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = labelText,
                                            fontSize = 9.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.secondary,
                                        selectedTextColor = MaterialTheme.colorScheme.secondary,
                                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_item_${screen.route}")
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Dashboard.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Dashboard.route) {
                DashboardScreen(
                    viewModel = viewModel,
                    onNavigateToCalendar = {
                        navController.navigate(Screen.Calendar.route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToOvertime = {
                        if (!isEmployee) {
                            navController.navigate(Screen.Overtime.route) {
                                launchSingleTop = true
                            }
                        } else {
                            navController.navigate(Screen.Calendar.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onNavigateToSalarySettings = {
                        navController.navigate(Screen.SalarySettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToSalaryCalculator = {
                        navController.navigate(Screen.SalaryCalculator.route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToSalaryHistory = {
                        navController.navigate(Screen.SalaryHistory.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            if (!isEmployee) {
                composable(Screen.Employees.route) {
                    EmployeesScreen(
                        viewModel = viewModel,
                        onNavigateToCalendar = { emp ->
                            viewModel.setSelectedEmployee(emp)
                            navController.navigate(Screen.Calendar.route) {
                                launchSingleTop = true
                            }
                        },
                        onNavigateToSalarySettings = { emp ->
                            viewModel.setSalarySettingsTarget(emp.id)
                            navController.navigate(Screen.SalarySettings.route) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(Screen.Overtime.route) {
                    OvertimeScreen(
                        viewModel = viewModel,
                        onOpenSalaryCalculator = {
                            navController.navigate(Screen.SalaryCalculator.route) {
                                launchSingleTop = true
                            }
                        }
                    )
                }
            }

            composable(Screen.Calendar.route) {
                AttendanceCalendarScreen(
                    viewModel = viewModel,
                    onOpenSalaryCalculator = {
                        navController.navigate(Screen.SalaryCalculator.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Screen.Leaves.route) {
                LeavesScreen(
                    viewModel = viewModel,
                    onOpenOfficialHolidays = {
                        navController.navigate(Screen.OfficialHolidays.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Screen.Reports.route) {
                ReportsScreen(
                    viewModel = viewModel,
                    onOpenSalaryHistory = {
                        navController.navigate(Screen.SalaryHistory.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenCalendar = {
                        navController.navigate(Screen.Calendar.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Screen.Settings.route) {
                SettingsScreen(
                    viewModel = viewModel,
                    onOpenSalarySettings = {
                        navController.navigate(Screen.SalarySettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenSalaryHistory = {
                        navController.navigate(Screen.SalaryHistory.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenOfficialHolidays = {
                        navController.navigate(Screen.OfficialHolidays.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Screen.OfficialHolidays.route) {
                OfficialHolidaysScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.SalarySettings.route) {
                SalarySettingsScreen(
                    viewModel = viewModel,
                    onBack = if (isEmployee) {
                        { navController.navigate(Screen.Dashboard.route) { launchSingleTop = true } }
                    } else {
                        { navController.popBackStack() }
                    }
                )
            }

            composable(Screen.SalaryCalculator.route) {
                SalaryCalculatorScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenSalarySettings = {
                        navController.navigate(Screen.SalarySettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenSalaryHistory = {
                        navController.navigate(Screen.SalaryHistory.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Screen.SalaryHistory.route) {
                SalaryHistoryScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
