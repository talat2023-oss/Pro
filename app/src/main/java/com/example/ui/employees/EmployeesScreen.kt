package com.example.ui.employees

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.CloudAuthCrypto
import com.example.data.cloud.CloudEmployeeAccount
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.leaves.LeaveCalculator
import com.example.data.model.Employee
import com.example.data.model.SalaryProfile
import com.example.data.repository.AttendanceRepository
import com.example.ui.MainViewModel
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmployeeAvatar
import com.example.ui.leaves.EmployeeLeaveHistoryDialog
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BlueInfo
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import com.google.firebase.Timestamp
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeesScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    onNavigateToCalendar: (Employee) -> Unit,
    onNavigateToSalarySettings: (Employee) -> Unit = {}
) {
    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val employees by viewModel.filteredEmployees.collectAsStateWithLifecycle()
    val allDepartments by viewModel.allDepartments.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedDepartment by viewModel.selectedDepartment.collectAsStateWithLifecycle()
    val allSalaryProfiles by viewModel.allSalaryProfiles.collectAsStateWithLifecycle()
    val cloudAccountsByCode by viewModel.cloudAccountsByCode.collectAsStateWithLifecycle()
    val cloudSyncBusy by viewModel.cloudSyncBusy.collectAsStateWithLifecycle()
    val adminAnnouncement by viewModel.adminAnnouncement.collectAsStateWithLifecycle()
    val cloudLeaveRequests by viewModel.leaveRequests.collectAsStateWithLifecycle()
    val localLeaveRecords by viewModel.allLocalLeaveRecords.collectAsStateWithLifecycle()
    val allSymbols by viewModel.allSymbols.collectAsStateWithLifecycle()

    var showAddDialog by remember { mutableStateOf(false) }
    var employeeToEdit by remember { mutableStateOf<Employee?>(null) }
    var employeeToDelete by remember { mutableStateOf<Employee?>(null) }
    var employeeToResetPassword by remember { mutableStateOf<Employee?>(null) }
    var employeeToUnbind by remember { mutableStateOf<Employee?>(null) }
    var employeeForLeaveHistory by remember { mutableStateOf<Employee?>(null) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier.testTag("add_employee_fab")
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = t("إضافة موظف", "Add Employee", isAr))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Search Bar & Filter Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.searchQuery.value = it },
                    placeholder = { Text(t("البحث باسم الموظف، الكود، القسم، الهاتف...", "Search name, code, dept, phone...", isAr)) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.searchQuery.value = "" }) {
                                Icon(imageVector = Icons.Default.Clear, contentDescription = "مسح")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("employee_search_field"),
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Departments Filter Chips
                val departmentList = listOf("الكل") + allDepartments
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(departmentList) { dept ->
                        val isSelected = selectedDepartment == dept
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.selectedDepartment.value = dept },
                            label = { Text(if (dept == "الكل" && !isAr) "All" else dept, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }

            // Employee List Header + Bulk Admin Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = t("سجل الموظفين (${employees.size})", "Employees (${employees.size})", isAr),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                TextButton(
                    onClick = {
                        viewModel.syncAllAdminDataToCloud { res ->
                            res.fold(
                                onSuccess = { count ->
                                    Toast.makeText(
                                        context,
                                        t("تمت مزامنة $count موظف وجداولهم للسحابة", "Synced $count employees to cloud", isAr),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onFailure = { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Sync error", Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    },
                    enabled = !cloudSyncBusy,
                    modifier = Modifier.testTag("employees_cloud_sync_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = TealAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (cloudSyncBusy) t("جاري المزامنة...", "Syncing...", isAr)
                        else t("مزامنة للسحابة", "Cloud Sync", isAr),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TealAccent
                    )
                }
            }

            // Admin Bulk Control Strip
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = false,
                        onClick = {
                            viewModel.setAllEmployeesSalaryEditPermission(true) { res ->
                                res.fold(
                                    onSuccess = { n ->
                                        Toast.makeText(
                                            context,
                                            t("تم فتح تعديل المرتب لـ $n موظف", "Unlocked salary editing for $n employees", isAr),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onFailure = { err ->
                                        Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(Icons.Default.LockOpen, contentDescription = null, tint = GreenEmerald, modifier = Modifier.size(15.dp))
                        },
                        label = { Text(t("السماح بالمرتب للجميع", "Allow All Salaries", isAr), fontSize = 11.sp) },
                        modifier = Modifier.testTag("bulk_allow_salary_btn")
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = {
                            viewModel.setAllEmployeesSalaryEditPermission(false) { res ->
                                res.fold(
                                    onSuccess = { n ->
                                        Toast.makeText(
                                            context,
                                            t("تم قفل تعديل المرتب عن $n موظف", "Locked salary editing for $n employees", isAr),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onFailure = { err ->
                                        Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(15.dp))
                        },
                        label = { Text(t("قفل المرتب للجميع", "Lock All Salaries", isAr), fontSize = 11.sp) },
                        modifier = Modifier.testTag("bulk_lock_salary_btn")
                    )
                }
                item {
                    FilterChip(
                        selected = adminAnnouncement.isNotBlank(),
                        onClick = { showAnnouncementDialog = true },
                        leadingIcon = {
                            Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                        },
                        label = {
                            Text(
                                text = if (adminAnnouncement.isBlank()) t("نشر تعميم إداري", "Admin Notice", isAr)
                                else t("تعديل التعميم", "Edit Notice", isAr),
                                fontSize = 11.sp
                            )
                        },
                        modifier = Modifier.testTag("employees_announcement_btn")
                    )
                }
            }

            if (employees.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = t("لا يوجد موظفون مطابقون حالياً. اضغط (+) لإضافة موظف.", "No matching employees. Tap (+) to add one.", isAr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(employees, key = { it.id }) { employee ->
                        val resolvedProfile = AttendanceRepository.resolveProfileForEmployee(employee, allSalaryProfiles)
                        val cloudAcc = cloudAccountsByCode[CloudAuthCrypto.normalizeEmployeeCode(employee.code)]
                        EmployeeCard(
                            employee = employee,
                            salaryProfile = resolvedProfile,
                            cloudAccount = cloudAcc,
                            isAr = isAr,
                            onEdit = { employeeToEdit = employee },
                            onDelete = { employeeToDelete = employee },
                            onResetPassword = { employeeToResetPassword = employee },
                            onUnbindDevice = { employeeToUnbind = employee },
                            onCopyDirectLink = {
                                val deepLink = "attendancepro://open?code=${employee.code}"
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Employee Link", deepLink))
                                Toast.makeText(
                                    context,
                                    t("تم نسخ رابط دخول ${employee.name} المباشر", "Copied direct link for ${employee.name}", isAr),
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onToggleActiveStatus = { active ->
                                viewModel.toggleEmployeeActiveStatus(employee, active) { res ->
                                    res.fold(
                                        onSuccess = {
                                            Toast.makeText(
                                                context,
                                                if (active) t("تم تفعيل حساب ${employee.name}", "${employee.name} activated", isAr)
                                                else t("تم إيقاف حساب ${employee.name} مؤقتاً", "${employee.name} suspended", isAr),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        onFailure = { err ->
                                            Toast.makeText(context, err.localizedMessage ?: "Status error", Toast.LENGTH_LONG).show()
                                        }
                                    )
                                }
                            },
                            onToggleSalaryEditPermission = { allowed ->
                                viewModel.setEmployeeSalaryEditPermission(employee, allowed) { res ->
                                    res.fold(
                                        onSuccess = {
                                            Toast.makeText(
                                                context,
                                                if (allowed) {
                                                    t("تم السماح لـ ${employee.name} بتعديل مرتبه", "Salary editing enabled for ${employee.name}", isAr)
                                                } else {
                                                    t("تم قفل تعديل المرتب عن ${employee.name}", "Salary editing locked for ${employee.name}", isAr)
                                                },
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        onFailure = { err ->
                                            Toast.makeText(context, err.localizedMessage ?: "Permission update failed", Toast.LENGTH_LONG).show()
                                        }
                                    )
                                }
                            },
                            onOpenCalendar = {
                                viewModel.setSelectedEmployee(employee)
                                onNavigateToCalendar(employee)
                            },
                            onOpenSalarySettings = {
                                onNavigateToSalarySettings(employee)
                            },
                            onOpenLeaveHistory = {
                                employeeForLeaveHistory = employee
                            },
                            onCall = {
                                if (employee.phone.isNotBlank()) {
                                    val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${employee.phone}"))
                                    context.startActivity(callIntent)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditEmployeeDialog(
            onDismiss = { showAddDialog = false },
            onSave = { newEmp ->
                viewModel.saveEmployee(
                    employee = newEmp,
                    onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() },
                    onComplete = { showAddDialog = false }
                )
            }
        )
    }

    if (employeeToEdit != null) {
        AddEditEmployeeDialog(
            employee = employeeToEdit,
            onDismiss = { employeeToEdit = null },
            onSave = { updated ->
                viewModel.saveEmployee(
                    employee = updated,
                    onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() },
                    onComplete = { employeeToEdit = null }
                )
            }
        )
    }

    if (employeeToDelete != null) {
        ConfirmDeleteDialog(
            title = t("حذف الموظف", "Delete Employee", isAr),
            message = t(
                "هل أنت متأكد من رغبتك في حذف الموظف \"${employeeToDelete!!.name}\" وجميع سجلات الحضور والمرتب الخاصة به؟ لا يمكن التراجع عن هذا الإجراء.",
                "Delete \"${employeeToDelete!!.name}\" and all their attendance and salary data?",
                isAr
            ),
            onConfirm = {
                viewModel.deleteEmployee(employeeToDelete!!) {
                    employeeToDelete = null
                }
            },
            onDismiss = { employeeToDelete = null }
        )
    }

    if (employeeToResetPassword != null) {
        ResetEmployeePasswordDialog(
            employee = employeeToResetPassword!!,
            isAr = isAr,
            onDismiss = { employeeToResetPassword = null },
            onConfirmReset = { tempPass ->
                val target = employeeToResetPassword!!
                viewModel.resetEmployeeCloudPassword(target.code, tempPass) { res ->
                    res.fold(
                        onSuccess = {
                            Toast.makeText(
                                context,
                                if (tempPass.isNullOrBlank()) {
                                    t("تم تصفير كلمة مرور ${target.name}. سيضع كلمة سر جديدة عند الدخول.", "Password cleared for ${target.name}.", isAr)
                                } else {
                                    t("تم تعيين كلمة مرور مؤقتة لـ ${target.name} بنجاح.", "Temporary password set for ${target.name}.", isAr)
                                },
                                Toast.LENGTH_LONG
                            ).show()
                            employeeToResetPassword = null
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Reset failed", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        )
    }

    if (employeeToUnbind != null) {
        val target = employeeToUnbind!!
        ConfirmDeleteDialog(
            title = t("فك ربط جهاز الموظف", "Unbind Employee Device", isAr),
            message = t(
                "هل تريد فك ربط حساب جوجل/الجهاز عن \"${target.name}\" (${target.code}) ليتمكن من التسجيل على هاتف جديد بنفس كلمته؟",
                "Unbind Google/device lock for \"${target.name}\" (${target.code}) so they can sign in on a new phone?",
                isAr
            ),
            onConfirm = {
                viewModel.unbindEmployeeCloudDevice(target.code) { res ->
                    res.fold(
                        onSuccess = {
                            Toast.makeText(
                                context,
                                t("تم فك ربط جهاز ${target.name} بنجاح", "Unbound device for ${target.name}", isAr),
                                Toast.LENGTH_SHORT
                            ).show()
                            employeeToUnbind = null
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Unbind failed", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            },
            onDismiss = { employeeToUnbind = null }
        )
    }

    if (showAnnouncementDialog) {
        var textInput by remember(adminAnnouncement) { mutableStateOf(adminAnnouncement) }
        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(t("نشر تعميم إداري للموظفين", "Publish Admin Notice", isAr), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t(
                            "يظهر هذا التعميم فورياً أعلى لوحة كل موظف بعد المزامنة.",
                            "Displayed at the top of every employee's dashboard.",
                            isAr
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { if (it.length <= 500) textInput = it },
                        label = { Text(t("نص التعميم (حتى 500 حرف)", "Announcement text", isAr)) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("employees_announcement_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.publishAdminAnnouncement(textInput) { res ->
                            res.fold(
                                onSuccess = {
                                    Toast.makeText(
                                        context,
                                        if (textInput.isBlank()) t("تم مسح التعميم", "Notice cleared", isAr)
                                        else t("تم نشر التعميم بنجاح", "Notice published", isAr),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    showAnnouncementDialog = false
                                },
                                onFailure = { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    },
                    modifier = Modifier.testTag("employees_announcement_save_btn")
                ) {
                    Text(t("نشر وحفظ", "Publish", isAr))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (adminAnnouncement.isNotBlank()) {
                        TextButton(
                            onClick = {
                                viewModel.publishAdminAnnouncement("") {
                                    showAnnouncementDialog = false
                                }
                            }
                        ) {
                            Text(t("مسح التعميم", "Clear", isAr), color = RedCrimson)
                        }
                    }
                    OutlinedButton(onClick = { showAnnouncementDialog = false }) {
                        Text(t("إلغاء", "Cancel", isAr))
                    }
                }
            }
        )
    }

    employeeForLeaveHistory?.let { emp ->
        val normCode = LeaveCalculator.normalizeCode(emp.code)
        val empLeaves = remember(cloudLeaveRequests, localLeaveRecords, normCode) {
            val cloudMap = cloudLeaveRequests.associateBy { it.id }
            val localMap = localLeaveRecords.map { rec ->
                CloudLeaveRequest(
                    id = rec.id,
                    employeeCode = rec.employeeCode,
                    employeeName = rec.employeeName,
                    employeeUid = rec.employeeUid,
                    startDate = rec.startDate,
                    endDate = rec.endDate,
                    daysCount = rec.daysCount,
                    leaveType = rec.leaveType,
                    reason = rec.reason,
                    attachmentImageBase64 = rec.attachmentImageBase64,
                    status = rec.status,
                    adminReply = rec.adminReply,
                    reviewedByUid = rec.reviewedByUid,
                    reviewedByName = rec.reviewedByName,
                    reviewedAtMs = rec.reviewedAtMs,
                    exceptionOverride = rec.exceptionOverride,
                    lastEditedByName = rec.lastEditedByName,
                    lastEditedAtMs = rec.lastEditedAtMs,
                    editHistory = rec.editHistory,
                    createdByRole = rec.createdByRole,
                    updatedAt = Timestamp(Date(rec.updatedAtMs.coerceAtLeast(1L)))
                )
            }.associateBy { it.id }
            (localMap + cloudMap).values
                .filter { LeaveCalculator.normalizeCode(it.employeeCode) == normCode }
                .sortedByDescending { it.startDate }
        }
        EmployeeLeaveHistoryDialog(
            employeeCode = emp.code,
            employeeName = emp.name,
            employeePhotoBase64 = emp.photoBase64,
            leaves = empLeaves,
            symbols = allSymbols,
            isAdmin = true,
            isAr = isAr,
            onDismiss = { employeeForLeaveHistory = null },
            onDeleteLeave = { req ->
                viewModel.deleteLeaveRequest(req.id) { res ->
                    res.fold(
                        onSuccess = {
                            Toast.makeText(context, t("تم حذف الإجازة وتحديث السجل", "Leave deleted", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmployeeCard(
    employee: Employee,
    salaryProfile: SalaryProfile? = null,
    cloudAccount: CloudEmployeeAccount? = null,
    isAr: Boolean = true,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onResetPassword: () -> Unit = {},
    onUnbindDevice: () -> Unit = {},
    onCopyDirectLink: () -> Unit = {},
    onToggleActiveStatus: (Boolean) -> Unit = {},
    onToggleSalaryEditPermission: (Boolean) -> Unit = {},
    onOpenCalendar: () -> Unit,
    onOpenSalarySettings: () -> Unit = {},
    onOpenLeaveHistory: () -> Unit = {},
    onCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalAllowances = (salaryProfile?.fixedAllowances ?: 0.0) +
        (salaryProfile?.workAllowance ?: 0.0) +
        (salaryProfile?.mealAllowance ?: 0.0) +
        (salaryProfile?.specialAllowance ?: 0.0) +
        (salaryProfile?.attendanceBonus ?: 0.0) +
        (salaryProfile?.otherFixedEarnings ?: 0.0)
    val effectiveBasic = salaryProfile?.basicSalary?.takeIf { it > 0.0 } ?: employee.baseSalary

    val cloudStatusText = when {
        cloudAccount == null -> t("محلي فقط", "Local Only", isAr)
        cloudAccount.claimedUid.isNotBlank() -> t("مربوط ببصمة/حساب", "Bound", isAr)
        cloudAccount.passwordHash.isBlank() -> t("بانتظار تسجيل الموظف", "Needs Password Setup", isAr)
        else -> t("كلمة سر مؤقتة جاهزة", "Temp Password Ready", isAr)
    }
    val cloudStatusColor = when {
        cloudAccount == null -> MaterialTheme.colorScheme.onSurfaceVariant
        cloudAccount.claimedUid.isNotBlank() -> GreenEmerald
        cloudAccount.passwordHash.isBlank() -> AmberWarning
        else -> BlueInfo
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    EmployeeAvatar(
                        name = employee.name,
                        code = employee.code,
                        photoBase64 = employee.photoBase64,
                        size = 46.dp,
                        enablePhotoZoom = true,
                        modifier = Modifier.testTag("employee_card_avatar_${employee.code}")
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = employee.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = employee.code,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${employee.department} • ${employee.jobTitle}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = cloudStatusColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = cloudStatusText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = cloudStatusColor
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (employee.isActive) GreenEmerald.copy(alpha = 0.15f)
                            else RedCrimson.copy(alpha = 0.14f)
                        )
                        .clickable { onToggleActiveStatus(!employee.isActive) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("emp_active_toggle_${employee.code}")
                ) {
                    Text(
                        text = if (employee.isActive) t("نشط • اضغط للإيقاف", "Active", isAr)
                        else t("متوقف • اضغط للتفعيل", "Suspended", isAr),
                        color = if (employee.isActive) GreenEmerald else RedCrimson,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Per-employee Salary & Allowances summary strip
            if (effectiveBasic > 0 || totalAllowances > 0 || employee.hourlyOvertimeRate > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (effectiveBasic > 0) {
                        Text(
                            text = "${t("الأساسي:", "Basic:", isAr)} ${formatEgp(effectiveBasic, isAr, 0)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${t("اليوم:", "Day:", isAr)} ${formatEgp(effectiveBasic / 30.0, isAr, 0)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (totalAllowances > 0) {
                        Text(
                            text = "${t("البدلات:", "Allowances:", isAr)} ${formatEgp(totalAllowances, isAr, 0)}",
                            fontSize = 11.sp,
                            color = TealAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (effectiveBasic <= 0 && employee.hourlyOvertimeRate > 0) {
                        Text(
                            text = "${t("ساعة الإضافي:", "OT Hr:", isAr)} ${employee.hourlyOvertimeRate} ج.م",
                            fontSize = 11.sp,
                            color = TealAccent,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Per-employee Salary Edit Permission Switch (Admin Control)
            val canEditSalary = cloudAccount?.canEditSalary ?: false
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (canEditSalary) GreenEmerald.copy(alpha = 0.09f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (canEditSalary) Icons.Default.LockOpen else Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (canEditSalary) GreenEmerald else AmberWarning,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (canEditSalary) {
                            t("تعديل الموظف للمرتب: مسموح", "Employee Salary Edit: Allowed", isAr)
                        } else {
                            t("تعديل الموظف للمرتب: مقفل", "Employee Salary Edit: Locked", isAr)
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canEditSalary) GreenEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = canEditSalary,
                    onCheckedChange = onToggleSalaryEditPermission,
                    modifier = Modifier.testTag("emp_salary_edit_switch_${employee.code}")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                            .clickable(onClick = onOpenCalendar)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = t("الحضور", "Calendar", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f))
                            .clickable(onClick = onOpenSalarySettings)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("employee_salary_btn_${employee.id}")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = t("المرتب والبدلات", "Salary", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(TealAccent.copy(alpha = 0.12f))
                            .clickable(onClick = onOpenLeaveHistory)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("employee_leaves_btn_${employee.code}")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.EventAvailable,
                                contentDescription = null,
                                tint = TealAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = t("الإجازات", "Leaves", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TealAccent
                            )
                        }
                    }

                    if (employee.phone.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(GreenEmerald.copy(alpha = 0.12f))
                                .clickable(onClick = onCall)
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Phone,
                                contentDescription = t("اتصال", "Call", isAr),
                                tint = GreenEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Row {
                    IconButton(
                        onClick = onCopyDirectLink,
                        modifier = Modifier.size(34.dp).testTag("copy_emp_link_btn_${employee.code}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = t("نسخ رابط الدخول المباشر", "Copy Direct Link", isAr),
                            tint = BlueInfo,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    if (cloudAccount != null && cloudAccount.claimedUid.isNotBlank()) {
                        IconButton(
                            onClick = onUnbindDevice,
                            modifier = Modifier.size(34.dp).testTag("unbind_device_btn_${employee.code}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.LinkOff,
                                contentDescription = t("فك ربط الجهاز", "Unbind Device", isAr),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onResetPassword,
                        modifier = Modifier.size(34.dp).testTag("reset_password_btn_${employee.code}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockReset,
                            contentDescription = t("إعادة ضبط كلمة المرور", "Reset Password", isAr),
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "تعديل",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "حذف",
                            tint = RedCrimson,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResetEmployeePasswordDialog(
    employee: Employee,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onConfirmReset: (String?) -> Unit
) {
    var tempPassword by remember { mutableStateOf("") }
    var useOpenReset by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LockReset, contentDescription = null, tint = AmberWarning)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = t("إعادة ضبط كلمة مرور الموظف", "Reset Employee Password", isAr),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = t(
                        "الموظف: ${employee.name} (كود: ${employee.code})\nسيتم فك ربط الجهاز السابق ليتمكن الموظف من الدخول بكلمة مرور جديدة.",
                        "Employee: ${employee.name} (Code: ${employee.code})\nClears device lock so employee can sign in again.",
                        isAr
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = useOpenReset,
                        onClick = { useOpenReset = true; errorMsg = null },
                        label = { Text(t("يختار هو كلمة جديدة", "Employee Picks New", isAr), fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = !useOpenReset,
                        onClick = { useOpenReset = false; errorMsg = null },
                        label = { Text(t("تعيين كلمة مؤقتة", "Set Temp Password", isAr), fontSize = 11.sp) }
                    )
                }

                if (!useOpenReset) {
                    OutlinedTextField(
                        value = tempPassword,
                        onValueChange = { tempPassword = it; errorMsg = null },
                        label = { Text(t("كلمة المرور المؤقتة (4 أحرف/أرقام فأكثر)", "Temporary Password (4+ chars)", isAr), fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_temp_password_input")
                    )
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, color = RedCrimson, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!useOpenReset && tempPassword.trim().length < 4) {
                        errorMsg = t("أدخل كلمة مرور من 4 أحرف أو أرقام على الأقل", "Enter at least 4 characters", isAr)
                        return@Button
                    }
                    onConfirmReset(if (useOpenReset) null else tempPassword.trim())
                },
                colors = ButtonDefaults.buttonColors(containerColor = AmberWarning),
                modifier = Modifier.testTag("confirm_reset_password_btn")
            ) {
                Text(t("تأكيد إعادة الضبط", "Reset Password", isAr), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(t("إلغاء", "Cancel", isAr))
            }
        }
    )
}

