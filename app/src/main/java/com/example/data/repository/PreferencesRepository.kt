package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "attendance_prefs")

class PreferencesRepository(private val context: Context) {

    companion object {
        val KEY_PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val KEY_PIN_CODE = stringPreferencesKey("pin_code")
        val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val KEY_COMPANY_NAME = stringPreferencesKey("company_name")
        val KEY_COMPANY_PHONE = stringPreferencesKey("company_phone")
        val KEY_COMPANY_ADDRESS = stringPreferencesKey("company_address")
        val KEY_DAILY_WORK_HOURS = doublePreferencesKey("daily_work_hours")
        val KEY_WEEKLY_REST_DAYS = stringPreferencesKey("weekly_rest_days") // مثلاً "6,7" (الجمعة والسبت)
        val KEY_STANDARD_CHECK_OUT = stringPreferencesKey("standard_check_out") // موعد الانصراف الطبيعي مثل "17:00"
        val KEY_STANDARD_CHECK_IN = stringPreferencesKey("standard_check_in") // موعد الحضور الطبيعي مثل "08:00"
        val KEY_APP_LANGUAGE = stringPreferencesKey("app_language") // "ar" or "en"
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode") // "system" | "light" | "dark"
        val KEY_USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val KEY_AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val KEY_AUTO_BACKUP_FREQUENCY = stringPreferencesKey("auto_backup_frequency") // "ON_CHANGE" | "DAILY" | "WEEKLY"
        val KEY_LAST_AUTO_BACKUP_TIME = longPreferencesKey("last_auto_backup_time")
        val KEY_AUTO_BACKUP_MAX_KEEP = intPreferencesKey("auto_backup_max_keep")
        val KEY_CLOUD_ROLE = stringPreferencesKey("cloud_role") // "" | "ADMIN" | "EMPLOYEE"
        val KEY_CLOUD_BOUND_CODE = stringPreferencesKey("cloud_bound_code")
        val KEY_CLOUD_RESET_VERSION = longPreferencesKey("cloud_reset_version")
        val KEY_EMPLOYEE_SALARY_INIT_CODE = stringPreferencesKey("employee_salary_init_code")
        val KEY_EMPLOYEE_CAN_EDIT_SALARY = booleanPreferencesKey("employee_can_edit_salary")
        val KEY_LAST_CLOUD_SYNC_TIME = longPreferencesKey("last_cloud_sync_time")
        val KEY_THEME_PRESET = stringPreferencesKey("theme_preset") // ROYAL_NAVY | EMERALD_EXECUTIVE | GOLDEN_OBSIDIAN | CRIMSON_RUBY | OCEAN_CYAN | VIOLET_PULSE
        val KEY_AUTO_LOCK_SECONDS = intPreferencesKey("auto_lock_seconds") // 0 = immediate on background, 60, 300, -1 = launch only
        val KEY_SCREENSHOT_BLOCKED = booleanPreferencesKey("screenshot_blocked")
        val KEY_PIN_LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until")
        val KEY_ADMIN_ANNOUNCEMENT = stringPreferencesKey("admin_announcement")
        val KEY_APP_ICON_PRESET = stringPreferencesKey("app_icon_preset") // DEFAULT | EMERALD | GOLD | CRIMSON | CYAN | VIOLET
        val KEY_DRIVE_LINKED = booleanPreferencesKey("drive_linked")
        val KEY_DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
        val KEY_DRIVE_AUTO_BACKUP_ENABLED = booleanPreferencesKey("drive_auto_backup_enabled")
        val KEY_LAST_DRIVE_BACKUP_TIME = longPreferencesKey("last_drive_backup_time")
        val KEY_LAST_DRIVE_BACKUP_STATUS = stringPreferencesKey("last_drive_backup_status")
        val KEY_SHINSHIN_CALIBRATION_JSON = stringPreferencesKey("shinshin_calibration_json")
        val KEY_NOTIF_STATE_JSON = stringPreferencesKey("app_notif_state_json")
        val KEY_HOLIDAY_AUTO_SYNC_ENABLED = booleanPreferencesKey("holiday_auto_sync_enabled")
        val KEY_LAST_HOLIDAY_SYNC_MS = longPreferencesKey("last_holiday_sync_ms")
        val KEY_LAST_HOLIDAY_SYNC_SOURCE = stringPreferencesKey("last_holiday_sync_source")
        val KEY_LAST_HOLIDAY_SYNC_ERROR = stringPreferencesKey("last_holiday_sync_error")
        val KEY_DISMISSED_HOLIDAY_KEYS = stringPreferencesKey("dismissed_holiday_keys")
    }

    val appLanguage: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_APP_LANGUAGE] ?: "ar"
    }

    val themeMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_THEME_MODE] ?: "system"
    }

    val useDynamicColor: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_USE_DYNAMIC_COLOR] ?: false
    }

    val themePreset: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_THEME_PRESET] ?: "ROYAL_NAVY"
    }

    val appIconPreset: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_APP_ICON_PRESET] ?: "DEFAULT"
    }

    val autoLockSeconds: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[KEY_AUTO_LOCK_SECONDS] ?: 0
    }

    val isScreenshotBlocked: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_SCREENSHOT_BLOCKED] ?: false
    }

    val pinLockoutUntil: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_PIN_LOCKOUT_UNTIL] ?: 0L
    }

    val adminAnnouncement: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_ADMIN_ANNOUNCEMENT] ?: ""
    }

    val autoBackupEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_AUTO_BACKUP_ENABLED] ?: true
    }

    val autoBackupFrequency: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_AUTO_BACKUP_FREQUENCY] ?: "DAILY"
    }

    val lastAutoBackupTime: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_AUTO_BACKUP_TIME] ?: 0L
    }

    val autoBackupMaxKeep: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[KEY_AUTO_BACKUP_MAX_KEEP] ?: 7
    }

    val driveLinked: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DRIVE_LINKED] ?: false
    }

    val driveAccountEmail: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_DRIVE_ACCOUNT_EMAIL] ?: ""
    }

    val driveAutoBackupEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DRIVE_AUTO_BACKUP_ENABLED] ?: true
    }

    val lastDriveBackupTime: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_DRIVE_BACKUP_TIME] ?: 0L
    }

    val lastDriveBackupStatus: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_DRIVE_BACKUP_STATUS] ?: ""
    }

    val cloudRole: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_CLOUD_ROLE] ?: ""
    }

    val cloudBoundCode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_CLOUD_BOUND_CODE] ?: ""
    }

    val cloudResetVersion: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_CLOUD_RESET_VERSION] ?: 0L
    }

    val employeeSalaryInitCode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_EMPLOYEE_SALARY_INIT_CODE] ?: ""
    }

    val employeeCanEditSalary: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_EMPLOYEE_CAN_EDIT_SALARY] ?: false
    }

    val lastCloudSyncTime: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_CLOUD_SYNC_TIME] ?: 0L
    }

    val isPinEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_PIN_ENABLED] ?: true
    }

    val pinCode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_PIN_CODE] ?: "1234"
    }

    val isBiometricEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_BIOMETRIC_ENABLED] ?: true
    }

    val companyName: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_COMPANY_NAME] ?: ""
    }

    val companyPhone: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_COMPANY_PHONE] ?: ""
    }

    val companyAddress: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_COMPANY_ADDRESS] ?: ""
    }

    val dailyWorkHours: Flow<Double> = context.dataStore.data.map { prefs ->
        prefs[KEY_DAILY_WORK_HOURS] ?: 8.0
    }

    // Days of week: 1=Sun, 2=Mon, 3=Tue, 4=Wed, 5=Thu, 6=Fri, 7=Sat
    val weeklyRestDays: Flow<Set<Int>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_WEEKLY_REST_DAYS] ?: "6,7"
        raw.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }

    val standardCheckOutTime: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_STANDARD_CHECK_OUT] ?: "17:00"
    }

    val standardCheckInTime: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_STANDARD_CHECK_IN] ?: "08:00"
    }

    suspend fun setAppLanguage(lang: String) {
        context.dataStore.edit { it[KEY_APP_LANGUAGE] = lang }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[KEY_USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_BACKUP_ENABLED] = enabled }
    }

    suspend fun setAutoBackupFrequency(frequency: String) {
        context.dataStore.edit { it[KEY_AUTO_BACKUP_FREQUENCY] = frequency }
    }

    suspend fun setLastAutoBackupTime(timestamp: Long) {
        context.dataStore.edit { it[KEY_LAST_AUTO_BACKUP_TIME] = timestamp }
    }

    suspend fun setAutoBackupMaxKeep(count: Int) {
        context.dataStore.edit { it[KEY_AUTO_BACKUP_MAX_KEEP] = count.coerceIn(1, 30) }
    }

    suspend fun setPinEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_PIN_ENABLED] = enabled }
    }

    suspend fun setPinCode(pin: String) {
        context.dataStore.edit { it[KEY_PIN_CODE] = pin }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun updateCompanyInfo(name: String, phone: String, address: String, dailyHours: Double) {
        context.dataStore.edit {
            it[KEY_COMPANY_NAME] = name
            it[KEY_COMPANY_PHONE] = phone
            it[KEY_COMPANY_ADDRESS] = address
            it[KEY_DAILY_WORK_HOURS] = dailyHours
        }
    }

    suspend fun setWeeklyRestDays(restDays: Set<Int>) {
        context.dataStore.edit {
            it[KEY_WEEKLY_REST_DAYS] = restDays.joinToString(",")
        }
    }

    suspend fun setStandardTimes(checkIn: String, checkOut: String) {
        context.dataStore.edit {
            it[KEY_STANDARD_CHECK_IN] = checkIn
            it[KEY_STANDARD_CHECK_OUT] = checkOut
        }
    }

    suspend fun setCloudSession(role: String, boundCode: String, resetVersion: Long) {
        context.dataStore.edit {
            it[KEY_CLOUD_ROLE] = role
            it[KEY_CLOUD_BOUND_CODE] = boundCode
            it[KEY_CLOUD_RESET_VERSION] = resetVersion
        }
    }

    suspend fun clearCloudSession() {
        context.dataStore.edit {
            it[KEY_CLOUD_ROLE] = ""
            it[KEY_CLOUD_BOUND_CODE] = ""
            it[KEY_CLOUD_RESET_VERSION] = 0L
            it[KEY_EMPLOYEE_CAN_EDIT_SALARY] = false
        }
    }

    suspend fun setEmployeeSalaryInitCode(code: String) {
        context.dataStore.edit {
            it[KEY_EMPLOYEE_SALARY_INIT_CODE] = code
        }
    }

    suspend fun setEmployeeCanEditSalary(allowed: Boolean) {
        context.dataStore.edit {
            it[KEY_EMPLOYEE_CAN_EDIT_SALARY] = allowed
        }
    }

    suspend fun setLastCloudSyncTime(timestamp: Long) {
        context.dataStore.edit {
            it[KEY_LAST_CLOUD_SYNC_TIME] = timestamp
        }
    }

    suspend fun setThemePreset(preset: String) {
        context.dataStore.edit {
            it[KEY_THEME_PRESET] = preset
        }
    }

    suspend fun setAppIconPreset(preset: String) {
        context.dataStore.edit {
            it[KEY_APP_ICON_PRESET] = preset
        }
    }

    suspend fun setAutoLockSeconds(seconds: Int) {
        context.dataStore.edit {
            it[KEY_AUTO_LOCK_SECONDS] = seconds
        }
    }

    suspend fun setScreenshotBlocked(blocked: Boolean) {
        context.dataStore.edit {
            it[KEY_SCREENSHOT_BLOCKED] = blocked
        }
    }

    suspend fun setPinLockoutUntil(epochMs: Long) {
        context.dataStore.edit {
            it[KEY_PIN_LOCKOUT_UNTIL] = epochMs
        }
    }

    suspend fun setAdminAnnouncement(text: String) {
        context.dataStore.edit {
            it[KEY_ADMIN_ANNOUNCEMENT] = text.trim().take(500)
        }
    }

    suspend fun setDriveLinked(email: String, linked: Boolean = true) {
        context.dataStore.edit {
            it[KEY_DRIVE_LINKED] = linked
            if (email.isNotBlank()) {
                it[KEY_DRIVE_ACCOUNT_EMAIL] = email.trim()
            }
        }
    }

    suspend fun clearDriveLink() {
        context.dataStore.edit {
            it[KEY_DRIVE_LINKED] = false
            it[KEY_DRIVE_ACCOUNT_EMAIL] = ""
            it[KEY_LAST_DRIVE_BACKUP_STATUS] = ""
        }
    }

    suspend fun setDriveAutoBackupEnabled(enabled: Boolean) {
        context.dataStore.edit {
            it[KEY_DRIVE_AUTO_BACKUP_ENABLED] = enabled
        }
    }

    val shinshinCalibrationJson: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_SHINSHIN_CALIBRATION_JSON] ?: ""
    }

    suspend fun setShinshinCalibrationJson(json: String) {
        context.dataStore.edit {
            it[KEY_SHINSHIN_CALIBRATION_JSON] = json
        }
    }

    suspend fun setLastDriveBackupResult(timestamp: Long, status: String) {
        context.dataStore.edit {
            if (timestamp > 0L) {
                it[KEY_LAST_DRIVE_BACKUP_TIME] = timestamp
            }
            it[KEY_LAST_DRIVE_BACKUP_STATUS] = status.take(240)
        }
    }

    val notificationStateJson: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_NOTIF_STATE_JSON] ?: ""
    }

    suspend fun setNotificationStateJson(json: String) {
        context.dataStore.edit {
            it[KEY_NOTIF_STATE_JSON] = json
        }
    }

    val holidayAutoSyncEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_HOLIDAY_AUTO_SYNC_ENABLED] ?: true
    }

    val lastHolidaySyncMs: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_HOLIDAY_SYNC_MS] ?: 0L
    }

    val lastHolidaySyncSource: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_HOLIDAY_SYNC_SOURCE] ?: ""
    }

    val lastHolidaySyncError: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_HOLIDAY_SYNC_ERROR] ?: ""
    }

    val dismissedHolidayKeys: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_DISMISSED_HOLIDAY_KEYS].orEmpty()
        raw.split("\n").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    suspend fun setHolidayAutoSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_HOLIDAY_AUTO_SYNC_ENABLED] = enabled }
    }

    suspend fun setHolidaySyncResult(timestamp: Long, source: String, error: String = "") {
        context.dataStore.edit {
            if (timestamp > 0L) it[KEY_LAST_HOLIDAY_SYNC_MS] = timestamp
            if (source.isNotBlank()) it[KEY_LAST_HOLIDAY_SYNC_SOURCE] = source.take(200)
            it[KEY_LAST_HOLIDAY_SYNC_ERROR] = error.take(300)
        }
    }

    suspend fun addDismissedHolidayKey(uidKey: String) {
        val clean = uidKey.trim()
        if (clean.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_DISMISSED_HOLIDAY_KEYS].orEmpty()
                .split("\n").map { it.trim() }.filter { it.isNotBlank() }.toMutableSet()
            current.add(clean)
            prefs[KEY_DISMISSED_HOLIDAY_KEYS] = current.take(200).joinToString("\n")
        }
    }

    suspend fun setDismissedHolidayKeys(keys: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[KEY_DISMISSED_HOLIDAY_KEYS] = keys.map { it.trim() }.filter { it.isNotBlank() }.take(200).joinToString("\n")
        }
    }
}
