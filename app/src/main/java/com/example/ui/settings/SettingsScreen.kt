package com.example.ui.settings

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import com.example.BuildConfig
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.cloud.CloudAuthCrypto
import com.example.data.export.AutoBackupEntry
import com.example.data.export.DriveBackupItem
import com.example.data.export.DriveSilentTokenResult
import com.example.data.export.ExcelExportHelper
import com.example.data.export.GoogleDriveBackupHelper
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Tune
import com.example.security.BiometricAuthManager
import com.example.ui.MainViewModel
import com.example.ui.components.AttendanceBadge
import com.example.ui.leaves.ShinshinArchiveListDialog
import com.example.ui.leaves.ShinshinCalibrationDialog
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onOpenSalarySettings: () -> Unit = {},
    onOpenSalaryHistory: () -> Unit = {},
    onOpenOfficialHolidays: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isAr = LocalAppLocale.current.isArabic
    val isEmployeeMode by viewModel.isEmployeeMode.collectAsStateWithLifecycle()
    val cloudRole by viewModel.cloudRole.collectAsStateWithLifecycle()
    val cloudBoundCode by viewModel.cloudBoundCode.collectAsStateWithLifecycle()
    val currentFirebaseUser by viewModel.currentFirebaseUser.collectAsStateWithLifecycle()
    val cloudSyncBusy by viewModel.cloudSyncBusy.collectAsStateWithLifecycle()
    val lastCloudSyncTime by viewModel.lastCloudSyncTime.collectAsStateWithLifecycle()

    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val useDynamicColor by viewModel.useDynamicColor.collectAsStateWithLifecycle()
    val themePreset by viewModel.themePreset.collectAsStateWithLifecycle()
    val appIconPreset by viewModel.appIconPreset.collectAsStateWithLifecycle()
    val salaryProfile by viewModel.salaryProfile.collectAsStateWithLifecycle()
    val selectedEmployee by viewModel.selectedEmployee.collectAsStateWithLifecycle()

    val autoBackupEnabled by viewModel.autoBackupEnabled.collectAsStateWithLifecycle()
    val autoBackupFrequency by viewModel.autoBackupFrequency.collectAsStateWithLifecycle()
    val lastAutoBackupTime by viewModel.lastAutoBackupTime.collectAsStateWithLifecycle()
    val savedBackups by viewModel.savedBackups.collectAsStateWithLifecycle()

    val driveLinked by viewModel.driveLinked.collectAsStateWithLifecycle()
    val driveAccountEmail by viewModel.driveAccountEmail.collectAsStateWithLifecycle()
    val driveAutoBackupEnabled by viewModel.driveAutoBackupEnabled.collectAsStateWithLifecycle()
    val lastDriveBackupTime by viewModel.lastDriveBackupTime.collectAsStateWithLifecycle()
    val lastDriveBackupStatus by viewModel.lastDriveBackupStatus.collectAsStateWithLifecycle()

    val companyName by viewModel.companyName.collectAsStateWithLifecycle()
    val companyPhone by viewModel.companyPhone.collectAsStateWithLifecycle()
    val companyAddress by viewModel.companyAddress.collectAsStateWithLifecycle()
    val dailyHours by viewModel.dailyWorkHours.collectAsStateWithLifecycle()

    val isPinEnabled by viewModel.isPinEnabled.collectAsStateWithLifecycle()
    val currentPin by viewModel.pinCode.collectAsStateWithLifecycle()
    val isBiometricEnabled by viewModel.isBiometricEnabled.collectAsStateWithLifecycle()
    val autoLockSeconds by viewModel.autoLockSeconds.collectAsStateWithLifecycle()
    val isScreenshotBlocked by viewModel.isScreenshotBlocked.collectAsStateWithLifecycle()

    val holidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val symbols by viewModel.allSymbols.collectAsStateWithLifecycle()
    val weeklyRestDays by viewModel.weeklyRestDays.collectAsStateWithLifecycle()
    val standardCheckOut by viewModel.standardCheckOutTime.collectAsStateWithLifecycle()

    var showChangePinDialog by remember { mutableStateOf(false) }
    var showConfirmDisablePinDialog by remember { mutableStateOf(false) }
    var showChangeOwnPasswordDialog by remember { mutableStateOf(false) }
    var showEditCompanyDialog by remember { mutableStateOf(false) }
    var showManageHolidaysDialog by remember { mutableStateOf(false) }
    var showManageSymbolsDialog by remember { mutableStateOf(false) }
    var showClearDataConfirmDialog by remember { mutableStateOf(false) }
    var showShinshinCalibrationDialog by remember { mutableStateOf(false) }
    var showShinshinArchiveDialog by remember { mutableStateOf(false) }
    val shinshinCalibration by viewModel.shinshinCalibration.collectAsStateWithLifecycle()
    val allLeaveFormArchives by viewModel.allLeaveFormArchives.collectAsStateWithLifecycle()
    val allEmployeesList by viewModel.allEmployees.collectAsStateWithLifecycle()
    val employeePhotosByCode = remember(allEmployeesList) {
        allEmployeesList.associate { it.code.trim().uppercase(Locale.US) to it.photoBase64 }
    }
    var backupEntryToRestore by remember { mutableStateOf<AutoBackupEntry?>(null) }

    var driveBusy by remember { mutableStateOf(false) }
    var pendingDriveAction by remember { mutableStateOf<String?>(null) }
    var driveAccessToken by remember { mutableStateOf<String?>(null) }
    var driveBackupsList by remember { mutableStateOf<List<DriveBackupItem>>(emptyList()) }
    var showDriveBackupsDialog by remember { mutableStateOf(false) }

    // Map day int to Arabic name
    val restDaysText = remember(weeklyRestDays) {
        val names = mutableListOf<String>()
        if (weeklyRestDays.contains(Calendar.FRIDAY)) names.add("الجمعة")
        if (weeklyRestDays.contains(Calendar.SATURDAY)) names.add("السبت")
        if (weeklyRestDays.contains(Calendar.SUNDAY)) names.add("الأحد")
        if (weeklyRestDays.contains(Calendar.MONDAY)) names.add("الإثنين")
        if (weeklyRestDays.contains(Calendar.TUESDAY)) names.add("الثلاثاء")
        if (weeklyRestDays.contains(Calendar.WEDNESDAY)) names.add("الأربعاء")
        if (weeklyRestDays.contains(Calendar.THURSDAY)) names.add("الخميس")
        if (names.isEmpty()) "لم يتم تحديد أيام راحة" else names.joinToString("، ")
    }

    // Backup restore & SAF direct save launchers
    val restoreFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.restoreBackup(uri) { result ->
                result.fold(
                    onSuccess = { count ->
                        Toast.makeText(context, t("تمت استعادة البيانات بنجاح ($count موظف)", "Restored successfully ($count employees)", isAr), Toast.LENGTH_LONG).show()
                    },
                    onFailure = { err ->
                        Toast.makeText(context, t("فشل استعادة النسخة: ${err.message}", "Restore failed: ${err.message}", isAr), Toast.LENGTH_LONG).show()
                    }
                )
            }
        }
    }

    val saveBackupToDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri) { res ->
                res.fold(
                    onSuccess = {
                        Toast.makeText(
                            context,
                            t("تم حفظ النسخة الاحتياطية في المسار المختار بنجاح", "Backup saved to selected Drive/device location", isAr),
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    onFailure = { err ->
                        Toast.makeText(
                            context,
                            t("تعذر الحفظ: ${err.message}", "Save failed: ${err.message}", isAr),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

    fun executeDriveAction(action: String, token: String, resolvedEmail: String) {
        driveAccessToken = token
        val effectiveEmail = resolvedEmail.ifBlank {
            driveAccountEmail.ifBlank { currentFirebaseUser?.email.orEmpty() }
        }
        viewModel.onDriveLinked(
            email = effectiveEmail,
            accessToken = token,
            runInitialIfDue = (action == "LINK")
        )
        when (action) {
            "LINK" -> {
                driveBusy = false
                Toast.makeText(
                    context,
                    t(
                        "تم ربط Google Drive وتفعيل النسخ التلقائي اليومي${if (effectiveEmail.isNotBlank()) " ($effectiveEmail)" else ""}",
                        "Google Drive linked & daily auto-backup enabled",
                        isAr
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
            "UPLOAD" -> {
                driveBusy = true
                viewModel.uploadBackupToDrive(token, effectiveEmail) { res ->
                    driveBusy = false
                    res.fold(
                        onSuccess = { item ->
                            Toast.makeText(
                                context,
                                t("تم رفع النسخة إلى Google Drive: ${item.name}", "Uploaded to Google Drive: ${item.name}", isAr),
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(
                                context,
                                t("فشل الرفع إلى Drive: ${err.message}", "Drive upload failed: ${err.message}", isAr),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    )
                }
            }
            "LIST" -> {
                driveBusy = true
                viewModel.listDriveBackups(token) { res ->
                    driveBusy = false
                    res.fold(
                        onSuccess = { list ->
                            driveBackupsList = list
                            showDriveBackupsDialog = true
                        },
                        onFailure = { err ->
                            Toast.makeText(
                                context,
                                t("تعذر جلب نسخ Drive: ${err.message}", "Failed to list Drive backups: ${err.message}", isAr),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    )
                }
            }
            else -> driveBusy = false
        }
    }

    var driveEmailInFlight by remember { mutableStateOf("") }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val action = pendingDriveAction
        val chosenEmail = driveEmailInFlight
        if (result.resultCode == Activity.RESULT_OK && action != null) {
            coroutineScope.launch {
                when (val tokenRes = GoogleDriveBackupHelper.acquireSilentAccessToken(context, chosenEmail)) {
                    is DriveSilentTokenResult.Success -> {
                        pendingDriveAction = null
                        executeDriveAction(action, tokenRes.token, tokenRes.email)
                    }
                    is DriveSilentTokenResult.Failure -> {
                        pendingDriveAction = null
                        driveBusy = false
                        Toast.makeText(context, tokenRes.message, Toast.LENGTH_LONG).show()
                    }
                    is DriveSilentTokenResult.NeedsConsentIntent -> {
                        pendingDriveAction = null
                        driveBusy = false
                        Toast.makeText(
                            context,
                            t("لم تكتمل الموافقة على صلاحية Google Drive", "Google Drive consent incomplete", isAr),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        } else {
            pendingDriveAction = null
            driveBusy = false
        }
    }

    lateinit var runGoogleAuthUtilFallback: (String, String) -> Unit

    val driveAccountPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pickedEmail = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty().trim()
        val action = pendingDriveAction
        if (result.resultCode == Activity.RESULT_OK && pickedEmail.isNotBlank() && action != null) {
            driveEmailInFlight = pickedEmail
            runGoogleAuthUtilFallback(action, pickedEmail)
        } else {
            pendingDriveAction = null
            driveBusy = false
        }
    }

    runGoogleAuthUtilFallback = { action, targetEmail ->
        val emailToUse = targetEmail.trim().ifBlank {
            driveAccountEmail.ifBlank { currentFirebaseUser?.email.orEmpty() }
        }
        if (emailToUse.isBlank()) {
            val pickIntent = AccountManager.newChooseAccountIntent(
                null,
                null,
                arrayOf("com.google"),
                null,
                null,
                null,
                null
            )
            driveAccountPickerLauncher.launch(pickIntent)
        } else {
            driveEmailInFlight = emailToUse
            coroutineScope.launch {
                when (val res = GoogleDriveBackupHelper.acquireSilentAccessToken(context, emailToUse)) {
                    is DriveSilentTokenResult.Success -> {
                        pendingDriveAction = null
                        executeDriveAction(action, res.token, res.email)
                    }
                    is DriveSilentTokenResult.NeedsConsentIntent -> {
                        driveConsentLauncher.launch(res.intent)
                    }
                    is DriveSilentTokenResult.Failure -> {
                        pendingDriveAction = null
                        driveBusy = false
                        Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val act = findActivity(context)
        val action = pendingDriveAction
        if (activityResult.resultCode == Activity.RESULT_OK && activityResult.data != null && act != null) {
            val fallbackEmail = driveEmailInFlight.ifBlank {
                driveAccountEmail.ifBlank { currentFirebaseUser?.email.orEmpty() }
            }
            val token = runCatching {
                Identity.getAuthorizationClient(act).getAuthorizationResultFromIntent(activityResult.data).accessToken
            }.getOrNull()
            if (!token.isNullOrBlank() && action != null) {
                pendingDriveAction = null
                executeDriveAction(action, token, fallbackEmail)
            } else if (action != null) {
                runGoogleAuthUtilFallback(action, fallbackEmail)
            } else {
                pendingDriveAction = null
                driveBusy = false
            }
        } else {
            driveBusy = false
            pendingDriveAction = null
            val msg = t(
                "لم تكتمل صلاحية Google Drive. إذا ظهر خطأ 403 access_denied: أضف بريدك في Test users بمشروع Cloud أو استخدم زر (حفظ مباشر على Drive / الجهاز) بالأسفل.",
                "Google Drive authorization did not complete. If 403 access_denied appeared, add your email to Test Users or use Direct Save below.",
                isAr
            )
            viewModel.recordDriveLinkFailure(msg)
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    fun startDriveAuthorizedAction(action: String, forceChooser: Boolean = false) {
        val act = findActivity(context)
        if (act == null) {
            Toast.makeText(context, t("تعذر فتح نافذة الصلاحيات", "Unable to start authorization", isAr), Toast.LENGTH_SHORT).show()
            return
        }
        driveBusy = true
        pendingDriveAction = action
        val targetEmail = if (forceChooser) {
            ""
        } else {
            driveAccountEmail.ifBlank { currentFirebaseUser?.email.orEmpty() }
        }
        driveEmailInFlight = targetEmail

        if (forceChooser) {
            runGoogleAuthUtilFallback(action, "")
            return
        }

        val reqBuilder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(GoogleDriveBackupHelper.DRIVE_FILE_SCOPE)))
        if (targetEmail.isNotBlank()) {
            reqBuilder.setAccount(Account(targetEmail, "com.google"))
        }

        Identity.getAuthorizationClient(act)
            .authorize(reqBuilder.build())
            .addOnSuccessListener { result ->
                val pi = result.pendingIntent
                if (result.hasResolution() && pi != null) {
                    driveAuthLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        pendingDriveAction = null
                        executeDriveAction(action, token, targetEmail)
                    } else {
                        runGoogleAuthUtilFallback(action, targetEmail)
                    }
                }
            }
            .addOnFailureListener {
                // Seamless fallback to GoogleAuthUtil + Android Google Account Picker
                runGoogleAuthUtilFallback(action, targetEmail)
            }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Cloud Account, Role & Sign Out Section
        item {
            Text(
                text = t("الحساب السحابي والمزامنة", "Cloud Account & Session", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, tint = TealAccent, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val roleLabel = if (cloudRole == CloudAuthCrypto.ROLE_ADMIN) {
                                t("النسخة الأساسية — الأدمن (كود: ${CloudAuthCrypto.ADMIN_CODE})", "Primary Admin (Code: ${CloudAuthCrypto.ADMIN_CODE})", isAr)
                            } else {
                                t("نسخة الموظف (كود: $cloudBoundCode)", "Employee Account (Code: $cloudBoundCode)", isAr)
                            }
                            Text(roleLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = currentFirebaseUser?.email ?: t("متصل بحساب جوجل", "Google Connected", isAr),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val syncStr = if (lastCloudSyncTime > 0L) {
                                SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(lastCloudSyncTime))
                            } else {
                                t("غير مزامن بعد", "Not synced yet", isAr)
                            }
                            Text(
                                text = t("آخر مزامنة: $syncStr", "Last sync: $syncStr", isAr),
                                fontSize = 10.sp,
                                color = TealAccent
                            )
                        }
                    }

                    if (!isEmployeeMode) {
                        Button(
                            onClick = {
                                viewModel.syncAllAdminDataToCloud { res ->
                                    res.fold(
                                        onSuccess = { count ->
                                            Toast.makeText(context, t("تمت مزامنة $count موظف وجداولهم للسحابة", "Synced $count employees", isAr), Toast.LENGTH_SHORT).show()
                                        },
                                        onFailure = { err ->
                                            Toast.makeText(context, err.localizedMessage ?: "Sync error", Toast.LENGTH_LONG).show()
                                        }
                                    )
                                }
                            },
                            enabled = !cloudSyncBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = TealAccent),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("settings_cloud_sync_btn")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (cloudSyncBusy) t("جاري المزامنة...", "Syncing...", isAr) else t("مزامنة كافة البيانات للسحابة الآن", "Sync All Data to Cloud Now", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { showChangeOwnPasswordDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("employee_change_password_btn")
                        ) {
                            Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("تغيير كلمة مرور حسابي", "Change My Password", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                try {
                                    CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                                } catch (_: Exception) {
                                }
                                viewModel.logoutCloudSession()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("cloud_sign_out_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp), tint = RedCrimson)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("تسجيل الخروج / تبديل الحساب", "Sign Out / Switch Account", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RedCrimson)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    val webAppUrl = remember(context) { context.getString(R.string.web_app_shared_url) }
                    val appDeepLink = remember(cloudRole, cloudBoundCode) {
                        val codeParam = if (cloudBoundCode.isNotBlank()) "?code=$cloudBoundCode" else ""
                        "attendancepro://open$codeParam"
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = t("روابط فتح التطبيق والمشاركة", "App Deep Links & Sharing", isAr),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = t(
                            "النسخة الحالية تطبيق أندرويد (APK) وتفتح في المتصفح فقط عبر معاينة AI Studio، بينما الرابط المباشر (attendancepro://) يفتح التطبيق تلقائياً بالكود على أي هاتف مثبّت عليه التطبيق.",
                            "This build is a native Android APK. Browser access uses AI Studio's interactive preview, while the direct link (attendancepro://) opens the installed APK with the code pre-filled.",
                            isAr
                        ),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 14.sp
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Attendance Pro Preview URL", webAppUrl))
                                Toast.makeText(context, t("تم نسخ رابط المعاينة", "Preview URL copied", isAr), Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("copy_browser_url_btn")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("نسخ رابط المعاينة", "Copy Preview URL", isAr), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Attendance Pro Link", appDeepLink))
                                Toast.makeText(context, t("تم نسخ الرابط المباشر: $appDeepLink", "Copied: $appDeepLink", isAr), Toast.LENGTH_LONG).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("copy_deep_link_btn")
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("نسخ رابط التطبيق", "Copy App Link", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Payroll & Tax Settings Shortcuts (Per-Employee + Default Policy)
        item {
            Text(
                text = t("إعدادات المرتب والضرائب والمقارنة", "Salary, Tax & Payslip Settings", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            val hourly = if (salaryProfile.monthlyWorkingHours > 0) salaryProfile.basicSalary / salaryProfile.monthlyWorkingHours else 0.0
                            val totalAllowances = salaryProfile.fixedAllowances + salaryProfile.workAllowance + salaryProfile.mealAllowance + salaryProfile.specialAllowance + salaryProfile.attendanceBonus + salaryProfile.otherFixedEarnings
                            val targetLabel = selectedEmployee?.name ?: t("القالب الافتراضي", "Default Template", isAr)
                            Text(
                                text = t("مرتب وبدلات ($targetLabel)", "Salary & Allowances ($targetLabel)", isAr),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = t(
                                    "الأساسي: ${formatEgp(salaryProfile.basicSalary, isAr, 0)} | الساعة: ${formatEgp(hourly, isAr)} | البدلات: ${formatEgp(totalAllowances, isAr, 0)}",
                                    "Basic: ${formatEgp(salaryProfile.basicSalary, isAr, 0)} | Hour: ${formatEgp(hourly, isAr)} | Allow.: ${formatEgp(totalAllowances, isAr, 0)}",
                                    isAr
                                ),
                                fontSize = 11.sp,
                                color = TealAccent
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenSalarySettings,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("settings_open_salary_btn")
                        ) {
                            Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isEmployeeMode) t("إعداد مرتبي وبدلاتي", "My Salary Settings", isAr)
                                else t("تحديد مرتب لكل فرد", "Per-Employee Salary", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenSalaryHistory,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("settings_open_history_btn")
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("السجل والمقارنة", "History & Match", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }

        // Language & Appearance Section
        item {
            Text(
                text = t("اللغة والمظهر والألوان", "Language, Theme & Colors", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(t("لغة التطبيق واتجاه الواجهة", "App Language & Direction", isAr), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = appLanguage == "ar",
                            onClick = { viewModel.setAppLanguage("ar") },
                            label = { Text("العربية (RTL)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("lang_ar_chip")
                        )
                        FilterChip(
                            selected = appLanguage == "en",
                            onClick = { viewModel.setAppLanguage("en") },
                            label = { Text("English (LTR)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("lang_en_chip")
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(t("مظهر التطبيق", "Theme Mode", isAr), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = themeMode == "system",
                            onClick = { viewModel.setThemeMode("system") },
                            label = { Text(t("تلقائي", "System", isAr)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                            )
                        )
                        FilterChip(
                            selected = themeMode == "light",
                            onClick = { viewModel.setThemeMode("light") },
                            label = { Text(t("نهاري", "Light", isAr)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                            )
                        )
                        FilterChip(
                            selected = themeMode == "dark",
                            onClick = { viewModel.setThemeMode("dark") },
                            label = { Text(t("ليلي", "Dark", isAr)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                            )
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(t("ثيمات وألوان البرنامج", "App Color Themes", isAr), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(AppThemePreset.entries, key = { it.key }) { preset ->
                            val isSelected = themePreset == preset.key
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable {
                                        viewModel.setThemePreset(preset.key)
                                        if (useDynamicColor) viewModel.setUseDynamicColor(false)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("theme_preset_${preset.key}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(preset.swatchPrimary, preset.swatchAccent))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isAr) preset.titleAr else preset.titleEn,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(t("تغيير شكل أيقونة البرنامج", "App Icon Style", isAr), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = t("اختر شكل الأيقونة المفضلة للشاشة الرئيسية", "Choose your preferred home launcher icon", isAr),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(AppIconPreset.entries, key = { it.key }) { iconPreset ->
                            val isIconSelected = appIconPreset == iconPreset.key
                            val previewVector = when (iconPreset) {
                                AppIconPreset.DEFAULT -> Icons.Default.Apps
                                AppIconPreset.EMERALD -> Icons.Default.CalendarMonth
                                AppIconPreset.GOLD -> Icons.Default.WorkspacePremium
                                AppIconPreset.CRIMSON -> Icons.Default.Shield
                                AppIconPreset.CYAN -> Icons.Default.Schedule
                                AppIconPreset.VIOLET -> Icons.Default.Workspaces
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isIconSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    )
                                    .border(
                                        width = if (isIconSelected) 2.dp else 1.dp,
                                        color = if (isIconSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable {
                                        viewModel.setAppIconPreset(iconPreset.key)
                                        val applied = AppIconManager.applyAppIcon(context, iconPreset.key)
                                        Toast.makeText(
                                            context,
                                            if (applied) {
                                                t(
                                                    "تم تغيير أيقونة البرنامج إلى: ${iconPreset.titleAr} (قد يستغرق الشاشة الرئيسية ثوانٍ للتحديث)",
                                                    "App icon changed to: ${iconPreset.titleEn}",
                                                    isAr
                                                )
                                            } else {
                                                t("تم حفظ اختيار الأيقونة", "Icon selection saved", isAr)
                                            },
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("app_icon_preset_${iconPreset.key}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            androidx.compose.ui.graphics.Brush.linearGradient(
                                                listOf(iconPreset.bgStart, iconPreset.bgEnd)
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = previewVector,
                                        contentDescription = if (isAr) iconPreset.titleAr else iconPreset.titleEn,
                                        tint = iconPreset.accent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isAr) iconPreset.titleAr else iconPreset.titleEn,
                                    fontSize = 11.sp,
                                    fontWeight = if (isIconSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isIconSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Palette, contentDescription = null, tint = TealAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(t("ألوان النظام الديناميكية (Material You)", "Dynamic System Colors (Material You)", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(t("استخدام ألوان خلفية الهاتف على أندرويد 12+", "Adapt theme to Android 12+ wallpaper", isAr), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = useDynamicColor,
                                onCheckedChange = { viewModel.setUseDynamicColor(it) },
                                modifier = Modifier.testTag("dynamic_color_switch")
                            )
                        }
                    }
                }
            }
        }

        // App Security & Biometric Section
        item {
            Text(
                text = t("الأمان المتقدم والدخول بالبصمة", "Advanced Security & Biometric Lock", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Biometric Toggle as primary
                    val isHardwareBiometricAvailable = BiometricAuthManager.isBiometricAvailable(context)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(imageVector = Icons.Default.Fingerprint, contentDescription = null, tint = GreenEmerald, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(t("تسجيل الدخول ببصمة الإصبع", "Biometric Unlock", isAr), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (isHardwareBiometricAvailable) t("متاح على جهازك — يتم طلب البصمة فور فتح التطبيق", "Available — prompts immediately on app open", isAr)
                                    else t("البصمة غير مسجلة أو غير مدعومة على هذا الجهاز", "No biometric enrolled or unsupported", isAr),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isBiometricEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSecuritySettings(isPinEnabled, currentPin, enabled)
                            },
                            modifier = Modifier.testTag("biometric_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    // PIN Toggle (masked + verification on disable)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(t("قفل التطبيق برمز PIN (بديل البصمة)", "PIN Lock Protection", isAr), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (isPinEnabled) t("الحالة: مفعل ومشفر (••••) • حظر 30ث بعد 5 محاولات", "Enabled (••••) • 30s lockout after 5 wrong tries", isAr)
                                    else t("الحالة: معطل", "Status: Disabled", isAr),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isPinEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    viewModel.updateSecuritySettings(true, currentPin, isBiometricEnabled)
                                } else {
                                    showConfirmDisablePinDialog = true
                                }
                            },
                            modifier = Modifier.testTag("pin_lock_switch")
                        )
                    }

                    if (isPinEnabled) {
                        Text(
                            text = t("القفل التلقائي عند مغادرة التطبيق:", "Auto-lock when leaving app:", isAr),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val lockOptions = listOf(
                                0 to t("فوري", "Immediate", isAr),
                                60 to t("بعد ١ د", "1 min", isAr),
                                300 to t("بعد ٥ د", "5 min", isAr),
                                -1 to t("عند الفتح فقط", "Launch Only", isAr)
                            )
                            items(lockOptions, key = { it.first }) { (sec, label) ->
                                FilterChip(
                                    selected = autoLockSeconds == sec,
                                    onClick = { viewModel.setAutoLockSeconds(sec) },
                                    label = { Text(label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("autolock_chip_$sec")
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showChangePinDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).testTag("change_pin_btn")
                            ) {
                                Text(t("تغيير رمز PIN", "Change PIN", isAr), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            Button(
                                onClick = { viewModel.setAppLocked(true) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).testTag("lock_app_now_btn")
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("قفل الآن", "Lock Now", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    // Screenshot & App Switcher Privacy (FLAG_SECURE)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = TealAccent, modifier = Modifier.size(21.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(t("منع تصوير الشاشة وإخفاء المعاينة", "Block Screenshots & Hide Preview", isAr), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = t("يمنع لقطات الشاشة (Screenshot) ويخفي شاشة الرواتب في التطبيقات المفتوحة", "Applies FLAG_SECURE to hide sensitive payroll data", isAr),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isScreenshotBlocked,
                            onCheckedChange = { viewModel.setScreenshotBlocked(it) },
                            modifier = Modifier.testTag("screenshot_block_switch")
                        )
                    }
                }
            }
        }

        // Automatic OT & Night Shift System Section
        item {
            Text(
                text = t("نظام الإضافي والسهر التلقائي ومواعيد الدوام", "Auto Overtime, Night Shift & Work Hours", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(t("قواعد الحساب التلقائي للإضافي (OT) والسهر (O)", "Auto Overtime (OT) & Night Shift (O) Rules", isAr), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }

                    Text(
                        text = t(
                            "• موعد الانصراف الطبيعي: $standardCheckOut (أي انصراف بعده يُحسب تلقائياً يوم سهر O)",
                            "• Standard Check-Out: $standardCheckOut (departures after count as Night Shift O)",
                            isAr
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = t(
                            "• أيام الراحة الأسبوعية: $restDaysText (الحضور فيها يُحسب تلقائياً يوم إضافي OT)",
                            "• Weekly Rest Days: $restDaysText (working on rest days counts as Overtime OT)",
                            isAr
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val confirmedHolidays = holidays.count { it.isConfirmed() }
                    val expectedHolidays = holidays.count { it.isExpected() }
                    Text(
                        text = t(
                            "• الإجازات الرسمية المسجلة: ${holidays.size} إجازة ($confirmedHolidays مؤكدة • $expectedHolidays متوقعة)",
                            "• Registered Official Holidays: ${holidays.size} ($confirmedHolidays confirmed • $expectedHolidays expected)",
                            isAr
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onOpenOfficialHolidays,
                        colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_official_holidays_btn")
                    ) {
                        Icon(imageVector = Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("إدارة العطلات الرسمية (التحديث التلقائي لمصر)", "Manage Official Holidays (Egypt Auto-Sync)", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    if (!isEmployeeMode) {
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { showManageHolidaysDialog = true },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manage_holidays_btn")
                        ) {
                            Icon(imageVector = Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("تعديل مواعيد الدوام وأيام الراحة السريعة", "Edit Work Hours & Quick Rest Days", isAr), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Attendance Symbols Management Section (Read-Only for Employee)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = t("رموز الحضور الرسمية والمخصصة", "Official & Custom Attendance Symbols", isAr),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Text(
                    text = t("(${symbols.size} رمز متاح)", "(${symbols.size} symbols)", isAr),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isEmployeeMode) t("رموز الحضور المعتمدة في الشركة:", "Approved company attendance symbols:", isAr)
                        else t("يمكنك تغيير مسميات الرموز، ألوانها، أو إضافة رموز جديدة في أي وقت:", "Rename symbols, customize colors, or add new statuses anytime:", isAr),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Display active symbols in a horizontal row
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(symbols, key = { it.code }) { s ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                AttendanceBadge(symbolCode = s.code, symbolsList = symbols, size = 22.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isAr) s.titleAr else s.titleEn.ifBlank { s.titleAr }, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (!isEmployeeMode) {
                        Button(
                            onClick = { showManageSymbolsDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manage_symbols_btn")
                        ) {
                            Icon(imageVector = Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("إدارة وتعديل وإضافة رموز الحضور", "Manage, Edit & Add Attendance Symbols", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Company Profile Section (Edit button Admin-only)
        item {
            Text(
                text = t("بيانات المنشأة وساعات العمل", "Company Profile & Work Hours", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (companyName.isNotBlank()) companyName else t("لم يتم تحديد اسم المنشأة بعد", "Company name not set yet", isAr),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (companyName.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (companyPhone.isNotBlank()) {
                                Text(t("الهاتف: $companyPhone", "Phone: $companyPhone", isAr), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (companyAddress.isNotBlank()) {
                                Text(t("العنوان: $companyAddress", "Address: $companyAddress", isAr), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(t("ساعات العمل اليومية: $dailyHours ساعة", "Daily Work Hours: $dailyHours hrs", isAr), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        }

                        if (!isEmployeeMode) {
                            Button(
                                onClick = { showEditCompanyDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(if (companyName.isBlank()) t("تعيين", "Set", isAr) else t("تعديل", "Edit", isAr), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        if (!isEmployeeMode) {

        // Manual & Automatic Local Backup Section
        item {
            Text(
                text = t("النسخ الاحتياطي التلقائي واليدوي", "Automatic & Manual Backup", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(imageVector = Icons.Default.Backup, contentDescription = null, tint = TealAccent, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = t("النسخ الاحتياطي التلقائي على الجهاز", "Automatic Local Backup", isAr),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val formattedLastBackup = if (lastAutoBackupTime > 0L) {
                                    SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(lastAutoBackupTime))
                                } else {
                                    t("لم يتم بعد", "Never", isAr)
                                }
                                Text(
                                    text = t("آخر نسخة تلقائية: $formattedLastBackup", "Last auto backup: $formattedLastBackup", isAr),
                                    fontSize = 11.sp,
                                    color = TealAccent
                                )
                            }
                        }
                        Switch(
                            checked = autoBackupEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateAutoBackupConfig(enabled)
                            },
                            modifier = Modifier.testTag("auto_backup_switch")
                        )
                    }

                    if (autoBackupEnabled) {
                        Text(
                            text = t("تكرار النسخ التلقائي (يحتفظ بآخر 7 نسخ):", "Backup Frequency (keeps last 7):", isAr),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = autoBackupFrequency == "ON_CHANGE",
                                onClick = { viewModel.updateAutoBackupConfig(true, "ON_CHANGE") },
                                label = { Text(t("عند كل تعديل", "On Change", isAr), fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("auto_backup_freq_on_change")
                            )
                            FilterChip(
                                selected = autoBackupFrequency == "DAILY",
                                onClick = { viewModel.updateAutoBackupConfig(true, "DAILY") },
                                label = { Text(t("يومياً", "Daily", isAr), fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("auto_backup_freq_daily")
                            )
                            FilterChip(
                                selected = autoBackupFrequency == "WEEKLY",
                                onClick = { viewModel.updateAutoBackupConfig(true, "WEEKLY") },
                                label = { Text(t("أسبوعياً", "Weekly", isAr), fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("auto_backup_freq_weekly")
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.runAutoBackupNow { file ->
                                Toast.makeText(
                                    context,
                                    if (file != null) t("تم حفظ نسخة احتياطية تلقائية على الجهاز", "Auto-backup saved locally", isAr)
                                    else t("فشل إنشاء النسخة التلقائية", "Auto-backup failed", isAr),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("run_auto_backup_now_btn")
                    ) {
                        Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = TealAccent)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("أخذ نسخة تلقائية الآن", "Run Auto Backup Now", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Text(
                        text = t("يمكنك أيضاً تصدير نسخة احتياطية ومشاركتها أو استعادتها من ملف:", "Export, share, or restore from an external JSON file:", isAr),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.createBackup { file ->
                                    if (file != null) {
                                        ExcelExportHelper.shareExportedFile(context, file, "application/json")
                                    } else {
                                        Toast.makeText(context, t("فشل إنشاء النسخة الاحتياطية", "Backup creation failed", isAr), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("create_backup_btn")
                        ) {
                            Icon(imageVector = Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("تصدير ومشاركة", "Export Backup", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                restoreFileLauncher.launch("application/json")
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restore_backup_btn")
                        ) {
                            Icon(imageVector = Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("استعادة من ملف", "Restore File", isAr), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = t("النسخ الاحتياطي السحابي على Google Drive", "Google Drive Cloud Backup", isAr),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (driveLinked) {
                                        val mail = driveAccountEmail.ifBlank { currentFirebaseUser?.email.orEmpty() }
                                        t("الحالة: مربوط${if (mail.isNotBlank()) " ($mail)" else ""}", "Linked${if (mail.isNotBlank()) " ($mail)" else ""}", isAr)
                                    } else {
                                        t("الحالة: غير مربوط بعد — اضغط ربط لتفعيل النسخ التلقائي يومياً", "Not linked yet — tap Link for daily auto-backup", isAr)
                                    },
                                    fontSize = 11.sp,
                                    color = if (driveLinked) TealAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val formattedDriveTime = if (lastDriveBackupTime > 0L) {
                                    SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(lastDriveBackupTime))
                                } else {
                                    t("لم يتم الرفع بعد", "Not uploaded yet", isAr)
                                }
                                Text(
                                    text = t("آخر رفع لـ Drive: $formattedDriveTime", "Last Drive upload: $formattedDriveTime", isAr),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (lastDriveBackupStatus.isNotBlank() && lastDriveBackupStatus != "OK") {
                                    Text(
                                        text = lastDriveBackupStatus,
                                        fontSize = 10.sp,
                                        color = RedCrimson
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = t("نسخ احتياطي تلقائي يومياً إلى Google Drive", "Automatic Daily Backup to Google Drive", isAr),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = t("يرفع نسخة تلقائياً كل 24 ساعة في مجلد Attendance Pro Backups", "Automatically uploads once every 24h in background", isAr),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = driveAutoBackupEnabled,
                                onCheckedChange = { enabled ->
                                    viewModel.setDriveAutoBackupEnabled(enabled)
                                    if (enabled && !driveLinked) {
                                        startDriveAuthorizedAction("LINK")
                                    }
                                },
                                modifier = Modifier.testTag("drive_auto_backup_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { startDriveAuthorizedAction("LINK", forceChooser = driveLinked) },
                                enabled = !driveBusy,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("link_drive_account_btn")
                            ) {
                                Icon(imageVector = Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp), tint = TealAccent)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (driveLinked) t("تغيير / إعادة ربط الحساب", "Relink Drive Account", isAr)
                                    else t("ربط حساب Google Drive", "Link Google Drive", isAr),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TealAccent
                                )
                            }
                            if (driveLinked) {
                                TextButton(
                                    onClick = { viewModel.disconnectDriveLink() },
                                    enabled = !driveBusy,
                                    modifier = Modifier.testTag("unlink_drive_account_btn")
                                ) {
                                    Text(t("فك الربط", "Unlink", isAr), fontSize = 11.sp, color = RedCrimson, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { startDriveAuthorizedAction("UPLOAD") },
                                enabled = !driveBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("upload_drive_backup_btn")
                            ) {
                                if (driveBusy && (pendingDriveAction == "UPLOAD" || pendingDriveAction == "LINK")) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onSecondary
                                    )
                                } else {
                                    Icon(imageVector = Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(t("رفع إلى Drive الآن", "Upload to Drive", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { startDriveAuthorizedAction("LIST") },
                                enabled = !driveBusy,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("restore_drive_backup_btn")
                            ) {
                                if (driveBusy && pendingDriveAction == "LIST") {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(imageVector = Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(t("استعادة من Drive", "Restore Drive", isAr), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
                                saveBackupToDocumentLauncher.launch("AttendancePro_Backup_$stamp.json")
                            },
                            enabled = !driveBusy,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_drive_saf_btn")
                        ) {
                            Icon(imageVector = Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp), tint = TealAccent)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = t("حفظ مباشر عبر تطبيق Drive / الملفات (بديل فوري)", "Save directly via Drive / Files app", isAr),
                                fontSize = 11.sp,
                                color = TealAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (savedBackups.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Text(
                            text = t("النسخ المحفوظة محلياً (${savedBackups.size}):", "Saved Local Backups (${savedBackups.size}):", isAr),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            savedBackups.take(5).forEach { entry ->
                                val timeText = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(entry.timestamp))
                                val sizeKb = ((entry.sizeBytes + 1023) / 1024).coerceAtLeast(1)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (entry.isAuto) t("نسخة تلقائية • $timeText", "Auto • $timeText", isAr)
                                            else t("نسخة يدوية • $timeText", "Manual • $timeText", isAr),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "$sizeKb KB • ${entry.fileName}",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    Row {
                                        IconButton(
                                            onClick = { backupEntryToRestore = entry },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.Restore, contentDescription = t("استعادة", "Restore", isAr), tint = TealAccent, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { ExcelExportHelper.shareExportedFile(context, entry.file, "application/json") },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = t("مشاركة", "Share", isAr), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteBackupEntry(entry) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = t("حذف", "Delete", isAr), tint = RedCrimson, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Danger Zone: Clear all names and data
        item {
            Text(
                text = t("تفريغ ومسح البيانات", "Danger Zone: Reset Data", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = RedCrimson
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = RedCrimson.copy(alpha = 0.05f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, RedCrimson.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = RedCrimson, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(t("مسح وتفريغ كافة الأسماء والسجلات", "Clear All Employees & Records", isAr), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = RedCrimson)
                    }

                    Text(
                        text = t(
                            "يقوم هذا الإجراء بحذف جميع الموظفين وسجلات الحضور والغياب لتتمكن من إدخال بياناتك يدويًا من الصفر.",
                            "This action deletes all employees and attendance records so you can start fresh.",
                            isAr
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = { showClearDataConfirmDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = RedCrimson),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_all_data_btn")
                    ) {
                        Icon(imageVector = Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("تفريغ البرنامج والبدء من الصفر", "Clear All & Start Fresh", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        }

        if (!isEmployeeMode) {
            item {
                Text(
                    text = t("نموذج الإجازة الرسمي SHINSHIN", "SHINSHIN Official Vacation Form", isAr),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Description, contentDescription = null, tint = TealAccent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(t("معايرة المواضع وأرشيف نماذج SHINSHIN", "SHINSHIN Coordinates & Archive", isAr), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = t(
                                        "ضبط إحداثيات الكتابة فوق النموذج الأصلي والوصول إلى النماذج المؤرشفة (${allLeaveFormArchives.size})",
                                        "Calibrate overlay coordinates over original form & view archive (${allLeaveFormArchives.size})",
                                        isAr
                                    ),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showShinshinCalibrationDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).testTag("settings_shinshin_calibration_btn")
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("معايرة المواضع", "Calibrate", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { showShinshinArchiveDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).testTag("settings_shinshin_archive_btn")
                            ) {
                                Text(t("الأرشيف (${allLeaveFormArchives.size})", "Archive (${allLeaveFormArchives.size})", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // About Application Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_about_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Attendance Pro v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) | Android 16 Ready",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = t(
                            "نظام متكامل لإدارة حضور الموظفين، المزامنة السحابية بين الأدمن والموظف، حساب المرتب والضرائب، ونماذج إجازات SHINSHIN الرسمية.",
                            "Complete employee attendance, cloud sync, payroll & tax calculation, and official SHINSHIN leave forms.",
                            isAr
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_app_version_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = t("رقم الإصدار:", "App Version:", isAr),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_developer_credit"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = t("المبرمج والمطور:", "Developed by:", isAr),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "M.Tal3t",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    // Manage Holidays & Work Hours Dialog
    if (showManageHolidaysDialog) {
        ManageHolidaysDialog(
            holidays = holidays,
            weeklyRestDays = weeklyRestDays,
            standardCheckOutTime = standardCheckOut,
            onDismiss = { showManageHolidaysDialog = false },
            onUpdateRestDays = { updatedDays ->
                viewModel.updateWeeklyRestDays(updatedDays)
            },
            onUpdateStandardCheckOut = { newTime ->
                viewModel.updateStandardCheckOutTime(newTime)
            },
            onAddHoliday = { date, name ->
                viewModel.addHoliday(date, name)
            },
            onDeleteHoliday = { holiday ->
                viewModel.deleteHoliday(holiday)
            }
        )
    }

    // Manage Attendance Symbols Dialog
    if (showManageSymbolsDialog) {
        ManageSymbolsDialog(
            symbols = symbols,
            onDismiss = { showManageSymbolsDialog = false },
            onSaveSymbol = { oldCode, symbolItem ->
                viewModel.saveOrRenameSymbol(oldCode, symbolItem)
            },
            onDeleteSymbol = { code ->
                viewModel.deleteSymbol(code)
            },
            onResetDefaults = {
                viewModel.resetDefaultSymbols()
            }
        )
    }

    // Clear Data Confirmation Dialog
    if (showClearDataConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataConfirmDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = RedCrimson)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(t("تأكيد تفريغ البرنامج بالكامل", "Confirm Full Data Wipe", isAr), fontWeight = FontWeight.Bold, color = RedCrimson)
                }
            },
            text = {
                Text(
                    text = t(
                        "هل أنت متأكد من مسح جميع الموظفين وسجلات الحضور؟\nسيتم تفريغ البرنامج بالكامل لتبدأ بإدخال أسماء موظفيك يدويًا.",
                        "Are you sure you want to delete all employees and attendance records?\nEverything will be reset so you can start entering employees manually.",
                        isAr
                    ),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllUserData()
                        showClearDataConfirmDialog = false
                        Toast.makeText(context, t("تم تفريغ البرنامج من كافة الأسماء والبيانات بنجاح", "All names and data cleared successfully", isAr), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedCrimson)
                ) {
                    Text(t("نعم، تفريغ الآن", "Yes, Wipe All", isAr))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearDataConfirmDialog = false }) {
                    Text(t("إلغاء", "Cancel", isAr))
                }
            }
        )
    }

    // Confirm Disabling PIN Dialog (requires old PIN verification)
    if (showConfirmDisablePinDialog) {
        var oldPinInput by remember { mutableStateOf("") }
        var pinErr by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showConfirmDisablePinDialog = false },
            title = { Text(t("تأكيد إيقاف رمز PIN", "Confirm Disable PIN", isAr), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t("أدخل رمز PIN الحالي لتأكيد إيقاف الحماية:", "Enter current PIN to disable lock:", isAr),
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = oldPinInput,
                        onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) { oldPinInput = it; pinErr = null } },
                        label = { Text(t("رمز PIN الحالي", "Current PIN", isAr)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinErr != null) {
                        Text(pinErr!!, color = RedCrimson, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (oldPinInput != currentPin) {
                            pinErr = t("رمز PIN الحالي غير صحيح", "Incorrect current PIN", isAr)
                            return@Button
                        }
                        viewModel.updateSecuritySettings(false, currentPin, isBiometricEnabled)
                        showConfirmDisablePinDialog = false
                        Toast.makeText(context, t("تم إيقاف قفل PIN", "PIN lock disabled", isAr), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedCrimson)
                ) {
                    Text(t("إيقاف القفل", "Disable", isAr))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showConfirmDisablePinDialog = false }) {
                    Text(t("إلغاء", "Cancel", isAr))
                }
            }
        )
    }

    // Change PIN Dialog (requires current PIN verification)
    if (showChangePinDialog) {
        var oldPinInput by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text(t("تغيير رمز PIN", "Change PIN", isAr), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oldPinInput,
                        onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) { oldPinInput = it; pinError = null } },
                        label = { Text(t("رمز PIN الحالي", "Current PIN", isAr)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) { newPin = it; pinError = null } },
                        label = { Text(t("رمز PIN الجديد (4 أرقام)", "New PIN (4 digits)", isAr)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) { confirmPin = it; pinError = null } },
                        label = { Text(t("تأكيد رمز PIN الجديد", "Confirm New PIN", isAr)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError != null) {
                        Text(pinError!!, color = RedCrimson, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (oldPinInput != currentPin) {
                            pinError = t("رمز PIN الحالي غير صحيح", "Current PIN is incorrect", isAr)
                            return@Button
                        }
                        if (newPin.length != 4) {
                            pinError = t("يجب أن يتكون الرمز الجديد من 4 أرقام", "New PIN must be exactly 4 digits", isAr)
                            return@Button
                        }
                        if (newPin != confirmPin) {
                            pinError = t("كلمتا PIN غير متطابقتين", "PIN entries do not match", isAr)
                            return@Button
                        }
                        viewModel.updateSecuritySettings(true, newPin, isBiometricEnabled)
                        showChangePinDialog = false
                        Toast.makeText(context, t("تم تحديث رمز PIN بنجاح", "PIN updated successfully", isAr), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(t("حفظ الرمز", "Save PIN", isAr))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showChangePinDialog = false }) {
                    Text(t("إلغاء", "Cancel", isAr))
                }
            }
        )
    }

    // Edit Company Dialog
    if (showEditCompanyDialog) {
        var name by remember { mutableStateOf(companyName) }
        var phone by remember { mutableStateOf(companyPhone) }
        var address by remember { mutableStateOf(companyAddress) }
        var hours by remember { mutableStateOf(dailyHours.toString()) }

        AlertDialog(
            onDismissRequest = { showEditCompanyDialog = false },
            title = { Text("تعديل بيانات المنشأة", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المنشأة") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("ساعات الدوام اليومية") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val hoursVal = hours.toDoubleOrNull() ?: 8.0
                        viewModel.updateCompanyProfile(name.trim(), phone.trim(), address.trim(), hoursVal)
                        showEditCompanyDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEditCompanyDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    // Confirm Restore Local Backup Dialog
    if (backupEntryToRestore != null) {
        val targetEntry = backupEntryToRestore!!
        val timeText = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(targetEntry.timestamp))
        AlertDialog(
            onDismissRequest = { backupEntryToRestore = null },
            title = { Text(t("استعادة النسخة الاحتياطية", "Restore Backup", isAr), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    t(
                        "هل تريد استعادة البيانات من نسخة ($timeText)؟ سيتم تحديث الموظفين والمرتبات وسجلات الحضور من هذه النسخة.",
                        "Restore data from backup ($timeText)? Current employees, salaries, and attendance records will be replaced.",
                        isAr
                    ),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.restoreFromBackupFile(targetEntry.file) { res ->
                            res.fold(
                                onSuccess = { count ->
                                    Toast.makeText(context, t("تمت الاستعادة بنجاح ($count موظف)", "Restored ($count employees)", isAr), Toast.LENGTH_LONG).show()
                                },
                                onFailure = { err ->
                                    Toast.makeText(context, t("فشلت الاستعادة: ${err.message}", "Restore failed: ${err.message}", isAr), Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                        backupEntryToRestore = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TealAccent)
                ) {
                    Text(t("استعادة الآن", "Restore Now", isAr), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { backupEntryToRestore = null }) {
                    Text(t("إلغاء", "Cancel", isAr))
                }
            }
        )
    }

    // Employee Change Own Password Dialog
    if (showChangeOwnPasswordDialog) {
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        var passErr by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showChangeOwnPasswordDialog = false },
            title = { Text(t("تغيير كلمة مرور حسابي", "Change My Password", isAr), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it; passErr = null },
                        label = { Text(t("كلمة المرور الجديدة (4+ أحرف/أرقام)", "New Password (4+ chars)", isAr)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it; passErr = null },
                        label = { Text(t("تأكيد كلمة المرور", "Confirm Password", isAr)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (passErr != null) {
                        Text(passErr!!, color = RedCrimson, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPass.trim().length < 4) {
                            passErr = t("يجب أن لا تقل عن 4 أحرف أو أرقام", "Minimum 4 characters required", isAr)
                            return@Button
                        }
                        if (newPass.trim() != confirmPass.trim()) {
                            passErr = t("كلمتا المرور غير متطابقتين", "Passwords do not match", isAr)
                            return@Button
                        }
                        viewModel.changeOwnEmployeePassword(newPass.trim()) { res ->
                            res.fold(
                                onSuccess = {
                                    Toast.makeText(context, t("تم تحديث كلمة المرور بنجاح", "Password updated", isAr), Toast.LENGTH_SHORT).show()
                                    showChangeOwnPasswordDialog = false
                                },
                                onFailure = { err ->
                                    passErr = err.localizedMessage ?: "Failed"
                                }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(t("حفظ", "Save", isAr))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showChangeOwnPasswordDialog = false }) {
                    Text(t("إلغاء", "Cancel", isAr))
                }
            }
        )
    }

    if (showDriveBackupsDialog) {
        AlertDialog(
            onDismissRequest = { showDriveBackupsDialog = false },
            title = {
                Text(
                    t("النسخ الاحتياطية على Google Drive", "Google Drive Backups", isAr),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                if (driveBackupsList.isEmpty()) {
                    Text(
                        t("لا توجد نسخ احتياطية مرفوعة حتى الآن في مجلد Attendance Pro Backups.", "No backups found in Attendance Pro Backups folder yet.", isAr),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        driveBackupsList.take(8).forEach { item ->
                            val sizeKb = ((item.sizeBytes + 1023L) / 1024L).coerceAtLeast(1L)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                    Text("$sizeKb KB • ${item.modifiedTime.take(16).replace('T', ' ')}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(
                                    onClick = {
                                        val token = driveAccessToken ?: return@TextButton
                                        driveBusy = true
                                        viewModel.restoreBackupFromDrive(token, item.id) { res ->
                                            driveBusy = false
                                            showDriveBackupsDialog = false
                                            res.fold(
                                                onSuccess = { count ->
                                                    Toast.makeText(
                                                        context,
                                                        t("تمت الاستعادة من Google Drive ($count موظف)", "Restored from Drive ($count employees)", isAr),
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                },
                                                onFailure = { err ->
                                                    Toast.makeText(
                                                        context,
                                                        t("فشلت الاستعادة: ${err.message}", "Restore failed: ${err.message}", isAr),
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            )
                                        }
                                    },
                                    enabled = !driveBusy
                                ) {
                                    Text(t("استعادة", "Restore", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(onClick = { showDriveBackupsDialog = false }) {
                    Text(t("إغلاق", "Close", isAr))
                }
            }
        )
    }

    if (showShinshinCalibrationDialog && !isEmployeeMode) {
        ShinshinCalibrationDialog(
            initialCalibration = shinshinCalibration,
            activeSnapshot = null,
            isAr = isAr,
            onDismiss = { showShinshinCalibrationDialog = false },
            onSaveCalibration = { updated ->
                viewModel.saveShinshinCalibration(updated) { res ->
                    res.fold(
                        onSuccess = {
                            showShinshinCalibrationDialog = false
                            Toast.makeText(context, t("تم حفظ إحداثيات النموذج", "Calibration saved", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            },
            onResetDefaultCalibration = {
                viewModel.resetShinshinCalibration {
                    Toast.makeText(context, t("تمت استعادة الإحداثيات الافتراضية", "Defaults restored", isAr), Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showShinshinArchiveDialog && !isEmployeeMode) {
        ShinshinArchiveListDialog(
            archives = allLeaveFormArchives,
            employeePhotosByCode = employeePhotosByCode,
            calibration = shinshinCalibration,
            isAdmin = true,
            isAr = isAr,
            onDismiss = { showShinshinArchiveDialog = false },
            onDeleteArchive = { arch ->
                viewModel.deleteLeaveFormArchive(arch) { res ->
                    res.fold(
                        onSuccess = { Toast.makeText(context, t("تم حذف السجل من الأرشيف", "Archive entry deleted", isAr), Toast.LENGTH_SHORT).show() },
                        onFailure = { err -> Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                    )
                }
            }
        )
    }
}

private fun findActivity(context: Context): Activity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
