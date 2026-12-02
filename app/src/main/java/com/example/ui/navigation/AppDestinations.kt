package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(
    val route: String,
    val titleAr: String,
    val titleEn: String,
    val icon: ImageVector
) {
    object Dashboard : Screen("dashboard", "الرئيسية", "Dashboard", Icons.Default.Dashboard)
    object Employees : Screen("employees", "الموظفون", "Employees", Icons.Default.People)
    object Calendar : Screen("calendar", "الحضور", "Attendance", Icons.Default.CalendarMonth)
    object Leaves : Screen("leaves", "الإجازات", "Leaves", Icons.Default.EventAvailable)
    object Overtime : Screen("overtime", "الإضافي", "Overtime", Icons.Default.NightsStay)
    object Reports : Screen("reports", "التقارير", "Reports", Icons.Default.Assessment)
    object Settings : Screen("settings", "الإعدادات", "Settings", Icons.Default.Settings)

    // Payroll & Tax Sub-screens
    object SalarySettings : Screen("salary_settings", "إعدادات المرتب", "Salary Settings", Icons.Default.AccountBalanceWallet)
    object SalaryCalculator : Screen("salary_calculator", "حاسبة المرتب والضريبة", "Salary & Tax", Icons.Default.Calculate)
    object SalaryHistory : Screen("salary_history", "السجل ومطابقة المفردات", "History & Payslip", Icons.Default.History)

    // Official Egypt Holidays Smart Auto-Sync & Management Dashboard
    object OfficialHolidays : Screen("official_holidays", "العطلات الرسمية", "Official Holidays", Icons.Default.Event)

    fun label(isArabic: Boolean): String = if (isArabic) titleAr else titleEn
}

val navigationItems = listOf(
    Screen.Dashboard,
    Screen.Employees,
    Screen.Calendar,
    Screen.Leaves,
    Screen.Overtime,
    Screen.Reports,
    Screen.Settings
)

val employeeNavigationItems = listOf(
    Screen.Dashboard,
    Screen.Calendar,
    Screen.Leaves,
    Screen.SalarySettings,
    Screen.Reports,
    Screen.Settings
)
