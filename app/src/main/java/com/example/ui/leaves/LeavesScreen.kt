package com.example.ui.leaves

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Tune
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.export.ExcelExportHelper
import androidx.compose.material.icons.filled.Event
import com.example.data.repository.AttendanceRepository
import com.example.data.leaves.LeaveCalculator
import com.example.data.leaves.LeaveCalculator.toLocalLeaveRecord
import com.example.data.leaves.LeaveImageHelper
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.ShinshinFormSnapshot
import com.example.ui.MainViewModel
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.LocalThemeHeroGradient
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.t
import com.google.firebase.Timestamp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class LeavesSubTab { REQUESTS, BALANCES, REPORTS_OR_HISTORY }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LeavesScreen(
    viewModel: MainViewModel,
    onOpenOfficialHolidays: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val isEmployeeMode by viewModel.isEmployeeMode.collectAsStateWithLifecycle()
    val cloudBoundCode by viewModel.cloudBoundCode.collectAsStateWithLifecycle()
    val cloudLeaveRequests by viewModel.leaveRequests.collectAsStateWithLifecycle()
    val localLeaveRecords by viewModel.allLocalLeaveRecords.collectAsStateWithLifecycle()
    val leaveBalances by viewModel.allLeaveBalances.collectAsStateWithLifecycle()
    val leaveAdjustments by viewModel.allLeaveAdjustments.collectAsStateWithLifecycle()
    val allEmployees by viewModel.allEmployees.collectAsStateWithLifecycle()
    val activeEmployees by viewModel.activeEmployees.collectAsStateWithLifecycle()
    val selectedEmployee by viewModel.selectedEmployee.collectAsStateWithLifecycle()
    val allAttendanceRecords by viewModel.allAttendanceRecords.collectAsStateWithLifecycle()
    val allSalaryProfiles by viewModel.allSalaryProfiles.collectAsStateWithLifecycle()
    val allSymbols by viewModel.allSymbols.collectAsStateWithLifecycle()
    val allHolidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val weeklyRestDays by viewModel.weeklyRestDays.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingLeaveRequestsCount.collectAsStateWithLifecycle()
    val allLeaveFormArchives by viewModel.allLeaveFormArchives.collectAsStateWithLifecycle()
    val shinshinCalibration by viewModel.shinshinCalibration.collectAsStateWithLifecycle()

    // Merge Cloud + Room Local Leave Records (authoritative view)
    val mergedCloudRequests = remember(cloudLeaveRequests, localLeaveRecords, isEmployeeMode, cloudBoundCode) {
        val cloudMap = cloudLeaveRequests.associateBy { it.id }
        val localAsCloud = localLeaveRecords.map { rec ->
            CloudLeaveRequest(
                id = rec.id,
                employeeCode = rec.employeeCode,
                employeeName = rec.employeeName,
                employeeUid = rec.employeeUid,
                startDate = rec.startDate,
                endDate = rec.endDate,
                daysCount = rec.daysCount,
                deductedDays = rec.deductedDays,
                weekendDaysCount = rec.weekendDaysCount,
                officialHolidayDaysCount = rec.officialHolidayDaysCount,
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
                replacingEmployeeName = rec.replacingEmployeeName,
                directManagerName = rec.directManagerName,
                directSupervisorName = rec.directSupervisorName,
                returnToWorkDate = rec.returnToWorkDate,
                updatedAt = Timestamp(Date(rec.updatedAtMs.coerceAtLeast(1L)))
            )
        }.associateBy { it.id }

        val targetCode = LeaveCalculator.normalizeCode(cloudBoundCode)
        (localAsCloud + cloudMap).values
            .filter { !isEmployeeMode || targetCode.isBlank() || LeaveCalculator.normalizeCode(it.employeeCode) == targetCode }
            .sortedWith(
                compareBy<CloudLeaveRequest> { if (it.status == LeaveCalculator.STATUS_PENDING) 0 else 1 }
                    .thenByDescending { it.updatedAt?.toDate()?.time ?: it.reviewedAtMs }
                    .thenByDescending { it.startDate }
            )
    }

    val mergedLocalRecords = remember(mergedCloudRequests, weeklyRestDays, allHolidays) {
        mergedCloudRequests.map { it.toLocalLeaveRecord(weeklyRestDays, allHolidays) }
    }

    val approvedCount = remember(mergedCloudRequests) { mergedCloudRequests.count { it.status == LeaveCalculator.STATUS_APPROVED } }
    val rejectedCount = remember(mergedCloudRequests) { mergedCloudRequests.count { it.status == LeaveCalculator.STATUS_REJECTED } }
    val cancelledCount = remember(mergedCloudRequests) { mergedCloudRequests.count { it.status == LeaveCalculator.STATUS_CANCELLED } }

    var activeSubTab by remember { mutableStateOf(LeavesSubTab.REQUESTS) }
    var statusFilter by remember { mutableStateOf("ALL") }
    val filteredRequests = remember(mergedCloudRequests, statusFilter) {
        if (statusFilter == "ALL") mergedCloudRequests
        else mergedCloudRequests.filter { it.status == statusFilter }
    }

    // Employee Submission State (Full-Month Calendar + Photo Attachment + NO Leave Type selector!)
    val coroutineScope = rememberCoroutineScope()
    var calendarMonth by remember(selectedMonth, viewModel.todayDate) {
        mutableStateOf(viewModel.todayDate.take(7).ifBlank { selectedMonth })
    }
    var selectedLeaveDates by remember { mutableStateOf<Set<String>>(setOf(viewModel.todayDate)) }
    var notesInput by remember { mutableStateOf("") }
    var attachedImageBase64 by remember { mutableStateOf("") }
    var isCompressingImage by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val handlePickedImageUri: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) {
            isCompressingImage = true
            coroutineScope.launch {
                val res = LeaveImageHelper.compressImageUriToBase64(context, uri)
                isCompressingImage = false
                res.fold(
                    onSuccess = { encoded ->
                        attachedImageBase64 = encoded
                        Toast.makeText(
                            context,
                            t("تم إرفاق الصورة وجاهزة للإرسال", "Photo attached and ready", isAr),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onFailure = { err ->
                        Toast.makeText(
                            context,
                            err.localizedMessage ?: t("تعذّر قراءة الصورة أو حجمها كبير جداً", "Could not process image or file too large", isAr),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handlePickedImageUri
    )

    val fallbackImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handlePickedImageUri
    )

    // Balance & Report State
    val currentYear = remember(viewModel.todayDate) { viewModel.todayDate.take(4).toIntOrNull() ?: 2026 }
    var balanceYear by remember(currentYear) { mutableIntStateOf(currentYear) }
    var selectedBalanceEmpCode by remember { mutableStateOf<String?>(null) }

    val photosByCode = remember(allEmployees) {
        allEmployees.associate { LeaveCalculator.normalizeCode(it.code) to it.photoBase64 }
    }

    // Reports State (Admin)
    var reportAnnualMode by remember { mutableStateOf(false) }
    var reportMonth by remember(selectedMonth) { mutableStateOf(selectedMonth) }
    var reportYear by remember(currentYear) { mutableIntStateOf(currentYear) }
    var reportEmployeeFilter by remember { mutableStateOf<String?>(null) }

    // Admin Dialogs & SHINSHIN Form State
    var approvingOrEditingRequest by remember { mutableStateOf<CloudLeaveRequest?>(null) }
    var isSubmittingApproveLeave by remember { mutableStateOf(false) }
    var showDirectLeaveDialog by remember { mutableStateOf(false) }
    var isSubmittingDirectLeave by remember { mutableStateOf(false) }
    var quotaAdjustDialogState by remember { mutableStateOf<Pair<String, Triple<String, String, Pair<Double, Double>>>?>(null) } // mode to (code, name, (annual, casual))
    var pendingDeleteRequest by remember { mutableStateOf<CloudLeaveRequest?>(null) }
    var historyDialogEmp by remember { mutableStateOf<Pair<String, String>?>(null) }
    var shinshinPreviewSnapshot by remember { mutableStateOf<ShinshinFormSnapshot?>(null) }
    var showShinshinArchiveDialog by remember { mutableStateOf(false) }
    var showShinshinCalibrationDialog by remember { mutableStateOf(false) }
    var adminCalEmpCode by remember { mutableStateOf<String?>(null) }

    val roleFilteredArchives = remember(allLeaveFormArchives, isEmployeeMode, cloudBoundCode) {
        if (!isEmployeeMode) allLeaveFormArchives
        else {
            val norm = LeaveCalculator.normalizeCode(cloudBoundCode)
            if (norm.isBlank()) allLeaveFormArchives
            else allLeaveFormArchives.filter { LeaveCalculator.normalizeCode(it.employeeCode) == norm }
        }
    }

    shinshinPreviewSnapshot?.let { snap ->
        ShinshinFormPreviewDialog(
            snapshot = snap,
            calibration = shinshinCalibration,
            isAdmin = !isEmployeeMode,
            isAr = isAr,
            symbols = allSymbols,
            onDismiss = { shinshinPreviewSnapshot = null },
            onArchiveClick = {
                viewModel.archiveShinshinForm(snap, snap.requestId) { res ->
                    res.fold(
                        onSuccess = {
                            Toast.makeText(
                                context,
                                t("تم حفظ نموذج الإجازة في الأرشيف غير القابل للتعديل", "Form archived immutably", isAr),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Archive error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            },
            onOpenCalibration = if (!isEmployeeMode) {
                { showShinshinCalibrationDialog = true }
            } else null
        )
    }

    if (showShinshinCalibrationDialog && !isEmployeeMode) {
        ShinshinCalibrationDialog(
            initialCalibration = shinshinCalibration,
            activeSnapshot = shinshinPreviewSnapshot,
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

    if (showShinshinArchiveDialog) {
        ShinshinArchiveListDialog(
            archives = roleFilteredArchives,
            employeePhotosByCode = photosByCode,
            calibration = shinshinCalibration,
            isAdmin = !isEmployeeMode,
            isAr = isAr,
            symbols = allSymbols,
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

    pendingDeleteRequest?.let { reqToDelete ->
        ConfirmDeleteDialog(
            title = t("حذف الإجازة", "Delete Leave", isAr),
            message = t(
                "هل تريد حذف إجازة ${reqToDelete.employeeName.ifBlank { reqToDelete.employeeCode }} (${reqToDelete.startDate} → ${reqToDelete.endDate}) نهائياً؟ سيتم حذفها أيضاً من سجل الحضور والرصيد إن كانت معتمدة.",
                "Permanently delete this leave (${reqToDelete.startDate} → ${reqToDelete.endDate})? Synced attendance & salary deductions will also be removed.",
                isAr
            ),
            onConfirm = {
                viewModel.deleteLeaveRequest(reqToDelete.id) { res ->
                    pendingDeleteRequest = null
                    res.fold(
                        onSuccess = {
                            Toast.makeText(context, t("تم حذف الإجازة وتحديث السجل", "Leave deleted", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            },
            onDismiss = { pendingDeleteRequest = null }
        )
    }

    historyDialogEmp?.let { (empCode, empName) ->
        val empLeaves = remember(mergedCloudRequests, empCode) {
            mergedCloudRequests.filter { LeaveCalculator.normalizeCode(it.employeeCode) == empCode }
        }
        EmployeeLeaveHistoryDialog(
            employeeCode = empCode,
            employeeName = empName,
            employeePhotoBase64 = photosByCode[LeaveCalculator.normalizeCode(empCode)] ?: "",
            leaves = empLeaves,
            isAdmin = !isEmployeeMode,
            isAr = isAr,
            onDismiss = { historyDialogEmp = null },
            symbols = allSymbols,
            onApproveOrEdit = { req ->
                historyDialogEmp = null
                approvingOrEditingRequest = req
            },
            onDeleteLeave = { req ->
                viewModel.deleteLeaveRequest(req.id) { res ->
                    res.fold(
                        onSuccess = { Toast.makeText(context, t("تم حذف الإجازة", "Leave deleted", isAr), Toast.LENGTH_SHORT).show() },
                        onFailure = { err -> Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                    )
                }
            }
        )
    }

    approvingOrEditingRequest?.let { targetReq ->
        val reqEmp = allEmployees.find { LeaveCalculator.normalizeCode(it.code) == LeaveCalculator.normalizeCode(targetReq.employeeCode) }
        val reqSickRate = AttendanceRepository.resolveProfileForEmployee(reqEmp, allSalaryProfiles).sickLeaveDeductionRate
        LeaveApprovalEditDialog(
            request = targetReq,
            employees = allEmployees,
            allLeaves = mergedLocalRecords,
            balances = leaveBalances,
            adjustments = leaveAdjustments,
            attendanceRecords = allAttendanceRecords,
            symbols = allSymbols,
            weeklyRestDays = weeklyRestDays,
            holidays = allHolidays,
            sickLeaveDeductionRate = reqSickRate,
            isAr = isAr,
            isSubmitting = isSubmittingApproveLeave,
            onDismiss = {
                if (!isSubmittingApproveLeave) approvingOrEditingRequest = null
            },
            onPreviewShinshinForm = { type, sDate, eDate, repName, mgrName, supName, retDate ->
                shinshinPreviewSnapshot = viewModel.buildShinshinSnapshotForRequest(
                    request = targetReq,
                    overrideLeaveType = type,
                    overrideStartDate = sDate,
                    overrideEndDate = eDate,
                    overrideReplacingName = repName,
                    overrideDirectManagerName = mgrName,
                    overrideDirectSupervisorName = supName,
                    overrideReturnDate = retDate
                )
            },
            onConfirm = { type, sDate, eDate, notes, reply, override, repName, mgrName, supName, retDate ->
                isSubmittingApproveLeave = true
                viewModel.approveOrEditLeaveRequest(
                    request = targetReq,
                    assignedLeaveType = type,
                    startDate = sDate,
                    endDate = eDate,
                    notes = notes,
                    adminReply = reply,
                    allowNegativeOverride = override,
                    replacingEmployeeName = repName,
                    directManagerName = mgrName,
                    directSupervisorName = supName,
                    returnToWorkDate = retDate,
                    autoArchiveForm = true
                ) { res ->
                    isSubmittingApproveLeave = false
                    res.fold(
                        onSuccess = {
                            approvingOrEditingRequest = null
                            Toast.makeText(
                                context,
                                t("تم اعتماد الإجازة وأرشفة نموذج SHINSHIN تلقائياً", "Leave approved & SHINSHIN form archived", isAr),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        )
    }

    if (showDirectLeaveDialog && !isEmployeeMode) {
        val directEmployees = activeEmployees.ifEmpty { allEmployees }
        val defaultDirectRate = AttendanceRepository.resolveProfileForEmployee(
            directEmployees.find { LeaveCalculator.normalizeCode(it.code) == LeaveCalculator.normalizeCode(selectedBalanceEmpCode.orEmpty()) },
            allSalaryProfiles
        ).sickLeaveDeductionRate
        DirectAdminLeaveDialog(
            employees = directEmployees,
            initialEmployeeCode = selectedBalanceEmpCode,
            todayDate = viewModel.todayDate,
            allLeaves = mergedLocalRecords,
            balances = leaveBalances,
            adjustments = leaveAdjustments,
            attendanceRecords = allAttendanceRecords,
            symbols = allSymbols,
            weeklyRestDays = weeklyRestDays,
            holidays = allHolidays,
            sickLeaveDeductionRate = defaultDirectRate,
            isAr = isAr,
            isSubmitting = isSubmittingDirectLeave,
            onDismiss = {
                if (!isSubmittingDirectLeave) showDirectLeaveDialog = false
            },
            onPreviewShinshinForm = { emp, type, sDate, eDate, repName, mgrName, supName, retDate ->
                shinshinPreviewSnapshot = viewModel.buildShinshinSnapshotDirect(
                    employee = emp,
                    employeeCodeFallback = emp.code,
                    employeeNameFallback = emp.name,
                    leaveType = type,
                    startDate = sDate,
                    endDate = eDate,
                    replacingEmployeeName = repName,
                    directManagerName = mgrName,
                    directSupervisorName = supName,
                    returnToWorkDateOverride = retDate
                )
            },
            onConfirm = { emp, type, sDate, eDate, notes, override, repName, mgrName, supName, retDate ->
                isSubmittingDirectLeave = true
                viewModel.createDirectAdminLeave(
                    employee = emp,
                    leaveType = type,
                    startDate = sDate,
                    endDate = eDate,
                    notes = notes,
                    allowNegativeOverride = override,
                    replacingEmployeeName = repName,
                    directManagerName = mgrName,
                    directSupervisorName = supName,
                    returnToWorkDate = retDate,
                    autoArchiveForm = true
                ) { res ->
                    isSubmittingDirectLeave = false
                    res.fold(
                        onSuccess = {
                            showDirectLeaveDialog = false
                            Toast.makeText(
                                context,
                                t("تم تسجيل الإجازة وأرشفة نموذج SHINSHIN تلقائياً", "Direct leave saved & SHINSHIN form archived", isAr),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        )
    }

    quotaAdjustDialogState?.let { (mode, meta) ->
        val (empCode, empName, quotas) = meta
        AdjustLeaveBalanceDialog(
            mode = mode,
            employeeCode = empCode,
            employeeName = empName,
            year = balanceYear,
            currentAnnualQuota = quotas.first,
            currentCasualQuota = quotas.second,
            todayDate = viewModel.todayDate,
            isAr = isAr,
            symbols = allSymbols,
            onDismiss = { quotaAdjustDialogState = null },
            onSaveQuotas = { annual, casual ->
                viewModel.saveEmployeeLeaveQuotas(empCode, balanceYear, annual, casual) { res ->
                    res.fold(
                        onSuccess = {
                            quotaAdjustDialogState = null
                            Toast.makeText(context, t("تم تحديث الحصص بنجاح", "Quotas saved", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            },
            onAddAdjustment = { type, delta, reason, date ->
                viewModel.addManualLeaveAdjustment(empCode, balanceYear, type, delta, reason, date) { res ->
                    res.fold(
                        onSuccess = {
                            quotaAdjustDialogState = null
                            Toast.makeText(context, t("تم تسجيل التسوية اليدوية", "Adjustment recorded", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        )
    }

    val groupedDateRanges = remember(selectedLeaveDates) {
        LeaveCalculator.groupConsecutiveDates(selectedLeaveDates)
    }
    val empCodeForView = LeaveCalculator.normalizeCode(selectedEmployee?.code ?: cloudBoundCode)
    val myEmployeeYearBalance = remember(
        empCodeForView,
        selectedEmployee?.name,
        balanceYear,
        leaveBalances,
        leaveAdjustments,
        mergedLocalRecords,
        allAttendanceRecords,
        allSymbols,
        weeklyRestDays,
        allHolidays
    ) {
        val empAtt = selectedEmployee?.let { emp -> allAttendanceRecords.filter { it.employeeId == emp.id } }.orEmpty()
        LeaveCalculator.calculateEmployeeYearBalance(
            employeeCode = empCodeForView,
            employeeName = selectedEmployee?.name ?: empCodeForView,
            year = balanceYear,
            balances = leaveBalances,
            adjustments = leaveAdjustments,
            leaves = mergedLocalRecords,
            attendanceRecords = empAtt,
            symbols = allSymbols,
            weeklyRestDays = weeklyRestDays,
            holidays = allHolidays
        )
    }

    val empBalanceTargets = remember(activeEmployees, allEmployees) {
        activeEmployees.ifEmpty { allEmployees }
    }

    val adminReportSummary = remember(
        reportAnnualMode,
        reportMonth,
        reportYear,
        allEmployees,
        mergedLocalRecords,
        allAttendanceRecords,
        leaveBalances,
        leaveAdjustments,
        allSalaryProfiles,
        allSymbols,
        reportEmployeeFilter,
        weeklyRestDays,
        allHolidays
    ) {
        val period = if (reportAnnualMode) reportYear.toString() else reportMonth
        LeaveCalculator.buildLeaveReport(
            periodLabel = period,
            employees = allEmployees,
            leaves = mergedLocalRecords,
            attendanceRecords = allAttendanceRecords,
            balances = leaveBalances,
            adjustments = leaveAdjustments,
            salaryProfiles = allSalaryProfiles,
            symbols = allSymbols,
            employeeCodeFilter = reportEmployeeFilter,
            weeklyRestDays = weeklyRestDays,
            holidays = allHolidays
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("leaves_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(LocalThemeHeroGradient.current))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.EventAvailable, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = t("نظام إدارة الإجازات", "Leave Management System", isAr),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                                Text(
                                    text = if (isEmployeeMode) {
                                        t(
                                            "قدّم طلب إجازة وتابع الرصيد وسجل الإجازات المعتمد",
                                            "Submit leave requests and track balances & history",
                                            isAr
                                        )
                                    } else {
                                        t(
                                            "إدارة الطلبات، تحديد نوع الإجازة، الأرصدة والتقارير الشهرية والسنوية",
                                            "Manage requests, assign types, balances & monthly/annual reports",
                                            isAr
                                        )
                                    },
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        if (pendingCount > 0) {
                            Badge(
                                containerColor = AmberWarning,
                                contentColor = Color.White,
                                modifier = Modifier.testTag("leaves_hero_pending_badge")
                            ) {
                                Text(
                                    text = t("$pendingCount جديد", "$pendingCount Pending", isAr),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroMetricChip(t("قيد المراجعة", "Pending", isAr), pendingCount.toString(), Color(0xFFFDE68A), Modifier.weight(1f))
                        HeroMetricChip(t("مقبول", "Approved", isAr), approvedCount.toString(), Color(0xFF6EE7B7), Modifier.weight(1f))
                        HeroMetricChip(t("مرفوض", "Rejected", isAr), rejectedCount.toString(), Color(0xFFFCA5A5), Modifier.weight(1f))
                        if (isEmployeeMode) {
                            HeroMetricChip(
                                t("متبقي سنوي", "Ann. Left", isAr),
                                LeaveCalculator.formatDaysText(myEmployeeYearBalance.annualRemaining),
                                Color(0xFF5EEAD4),
                                Modifier.weight(1f)
                            )
                        } else {
                            HeroMetricChip(t("ملغى", "Cancelled", isAr), cancelledCount.toString(), Color.White, Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Role-specific Sub-Tabs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = if (isEmployeeMode) {
                    listOf(
                        LeavesSubTab.REQUESTS to t("طلب إجازة وطلباتي", "Request & Track", isAr),
                        LeavesSubTab.BALANCES to t("رصيد الإجازات", "Balances", isAr),
                        LeavesSubTab.REPORTS_OR_HISTORY to t("سجل الإجازات", "History", isAr)
                    )
                } else {
                    listOf(
                        LeavesSubTab.REQUESTS to t("الطلبات ($pendingCount)", "Requests ($pendingCount)", isAr),
                        LeavesSubTab.BALANCES to t("الأرصدة", "Balances", isAr),
                        LeavesSubTab.REPORTS_OR_HISTORY to t("التقارير", "Reports", isAr)
                    )
                }
                tabs.forEach { (tabKey, label) ->
                    FilterChip(
                        selected = activeSubTab == tabKey,
                        onClick = { activeSubTab = tabKey },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NavyPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("leaves_subtab_${tabKey.name}")
                    )
                }
            }
        }

        // ==================== SUBTAB 1: REQUESTS ====================
        if (activeSubTab == LeavesSubTab.REQUESTS) {
            if (isEmployeeMode) {
                // Employee Submission Form ("طلب إجازة") — Full-Month Interactive Calendar + Photo Attachment (NO LEAVE TYPE PICKER!)
                item {
                    val empScopedLeaves = remember(mergedLocalRecords, empCodeForView) {
                        mergedLocalRecords.filter { LeaveCalculator.normalizeCode(it.employeeCode) == empCodeForView }
                    }
                    val empOverlapCheck = remember(groupedDateRanges, empScopedLeaves, empCodeForView, weeklyRestDays, allHolidays) {
                        groupedDateRanges.firstNotNullOfOrNull { (sDate, eDate) ->
                            val check = LeaveCalculator.validateLeaveAction(
                                employeeCode = empCodeForView,
                                employeeName = selectedEmployee?.name ?: empCodeForView,
                                startDate = sDate,
                                endDate = eDate,
                                assignedLeaveType = LeaveCalculator.TYPE_UNASSIGNED,
                                existingLeaves = empScopedLeaves,
                                balances = leaveBalances,
                                adjustments = leaveAdjustments,
                                weeklyRestDays = weeklyRestDays,
                                holidays = allHolidays
                            )
                            if (!check.valid) check else null
                        }
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = t("طلب إجازة", "Leave Request", isAr),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = t("المحدد: ${selectedLeaveDates.size} يوم", "Selected: ${selectedLeaveDates.size}d", isAr),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TealAccent
                                )
                            }

                            EmployeeLeaveMonthCalendar(
                                displayedMonth = calendarMonth,
                                onMonthChanged = { calendarMonth = it },
                                selectedDates = selectedLeaveDates,
                                onSelectedDatesChanged = { selectedLeaveDates = it },
                                existingLeaves = empScopedLeaves,
                                holidays = allHolidays,
                                weeklyRestDays = weeklyRestDays,
                                todayDate = viewModel.todayDate,
                                isAr = isAr,
                                symbols = allSymbols,
                                onBlockedDayTapped = { dateStr, existing ->
                                    val resolvedSym = LeaveCalculator.resolveAttendanceStatusForLeaveType(existing.leaveType, allSymbols)
                                    val statusTxt = if (existing.status == LeaveCalculator.STATUS_APPROVED) {
                                        val symPart = resolvedSym ?: if (existing.leaveType == LeaveCalculator.TYPE_OTHER) t("أخرى", "Other", isAr) else ""
                                        if (symPart.isNotBlank()) t("معتمد ($symPart)", "Approved ($symPart)", isAr)
                                        else t("معتمد مسبقاً", "already approved", isAr)
                                    } else {
                                        t("قيد المراجعة", "already pending", isAr)
                                    }
                                    Toast.makeText(
                                        context,
                                        t("يوم $dateStr مسجل كإجازة ($statusTxt)", "$dateStr is $statusTxt", isAr),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )

                            val selectedWeekendCount = remember(selectedLeaveDates, weeklyRestDays) {
                                selectedLeaveDates.count { LeaveCalculator.isWeeklyRestDate(it, weeklyRestDays) }
                            }
                            val selectedHolidayCount = remember(selectedLeaveDates, weeklyRestDays, allHolidays) {
                                selectedLeaveDates.count {
                                    !LeaveCalculator.isWeeklyRestDate(it, weeklyRestDays) &&
                                        LeaveCalculator.isConfirmedOfficialHolidayDate(it, allHolidays)
                                }
                            }
                            val selectedWorkingCount = (selectedLeaveDates.size - selectedWeekendCount - selectedHolidayCount).coerceAtLeast(0)
                            if (selectedLeaveDates.isNotEmpty()) {
                                LeaveWorkingDayBreakdownBanner(
                                    totalDays = selectedLeaveDates.size,
                                    workingDeductibleDays = selectedWorkingCount,
                                    weekendDays = selectedWeekendCount,
                                    officialHolidayDays = selectedHolidayCount,
                                    assignedLeaveType = null,
                                    symbols = allSymbols,
                                    isAr = isAr
                                )
                            }

                            val configuredLeaveTypesHintAr = remember(allSymbols) {
                                allSymbols
                                    .filter { it.resolveCategory() in LeaveCalculator.LEAVE_CATEGORIES && it.code.isNotBlank() }
                                    .sortedWith(compareBy<AttendanceSymbolItem> { it.sortOrder }.thenBy { it.code })
                                    .joinToString(" / ") { "${it.titleAr.ifBlank { it.code }} (${it.code})" }
                            }
                            Text(
                                text = t(
                                    if (configuredLeaveTypesHintAr.isNotBlank()) {
                                        "ملاحظة: يتم تحديد نوع الإجازة ($configuredLeaveTypesHintAr) بواسطة المسؤول عند مراجعة الطلب."
                                    } else {
                                        "ملاحظة: يتم تحديد نوع الإجازة بواسطة المسؤول عند مراجعة الطلب."
                                    },
                                    "Note: Leave type is assigned exclusively by Admin upon review.",
                                    isAr
                                ),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = notesInput,
                                onValueChange = { notesInput = it },
                                label = { Text(t("ملاحظات (اختياري)", "Notes (optional)", isAr)) },
                                placeholder = { Text(t("اكتب أي تفاصيل إضافية إن وجدت...", "Optional notes...", isAr)) },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth().testTag("leave_reason_input")
                            )

                            // Optional Photo / Medical Certificate Attachment (Zero-Permission Photo Picker)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }.onFailure {
                                            runCatching { fallbackImageLauncher.launch("image/*") }
                                        }
                                    },
                                    enabled = !isCompressingImage && !isSubmitting,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("attach_leave_image_btn")
                                ) {
                                    if (isCompressingImage) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(t("جاري تجهيز الصورة...", "Processing image...", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(17.dp), tint = TealAccent)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (attachedImageBase64.isBlank()) {
                                                t("إرفاق صورة أو روشتة للمراجعة (اختياري)", "Attach Image / Document (Optional)", isAr)
                                            } else {
                                                t("تغيير الصورة المرفقة", "Change Attached Image", isAr)
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TealAccent
                                        )
                                    }
                                }

                                if (attachedImageBase64.isNotBlank()) {
                                    LeaveAttachmentPreviewStrip(
                                        base64 = attachedImageBase64,
                                        isAr = isAr
                                    )
                                    TextButton(
                                        onClick = { attachedImageBase64 = "" },
                                        modifier = Modifier.align(Alignment.End).testTag("remove_leave_image_btn")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = RedCrimson, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(t("إزالة الصورة المرفقة", "Remove Image", isAr), fontSize = 11.sp, color = RedCrimson, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (empOverlapCheck != null) {
                                Text(
                                    text = t(empOverlapCheck.errorMessageAr, empOverlapCheck.errorMessageEn, isAr),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = RedCrimson
                                )
                            }

                            Button(
                                onClick = {
                                    isSubmitting = true
                                    viewModel.submitEmployeeSelectedDatesLeaveRequests(
                                        selectedDates = selectedLeaveDates,
                                        notes = notesInput.trim(),
                                        attachmentImageBase64 = attachedImageBase64
                                    ) { res ->
                                        isSubmitting = false
                                        res.fold(
                                            onSuccess = { sentCount ->
                                                notesInput = ""
                                                attachedImageBase64 = ""
                                                selectedLeaveDates = emptySet()
                                                Toast.makeText(
                                                    context,
                                                    if (sentCount > 1) {
                                                        t("تم إرسال $sentCount طلبات إجازة للمراجعة", "$sentCount leave requests submitted", isAr)
                                                    } else {
                                                        t("تم إرسال طلب الإجازة للمراجعة", "Leave request submitted for review", isAr)
                                                    },
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            onFailure = { err ->
                                                Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                                            }
                                        )
                                    }
                                },
                                enabled = !isSubmitting && !isCompressingImage && selectedLeaveDates.isNotEmpty() && empOverlapCheck == null,
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("submit_leave_request_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isSubmitting) t("جاري الإرسال...", "Sending...", isAr)
                                    else t("تقديم طلب الإجازة (${selectedLeaveDates.size} يوم)", "Submit Leave Request (${selectedLeaveDates.size}d)", isAr),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            } else {
                // Admin Leave Calendar + Direct Leave + SHINSHIN Archive & Calibration Bar
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("admin_leave_calendar_card"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = t("تقويم الإجازات (المعتمد بالرمز)", "Leaves Calendar (With Leave Symbols)", isAr),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary
                            )
                            AdminLeaveMonthCalendar(
                                displayedMonth = calendarMonth,
                                onMonthChanged = { calendarMonth = it },
                                employees = empBalanceTargets,
                                selectedEmployeeCode = adminCalEmpCode,
                                onSelectEmployeeCode = { adminCalEmpCode = it },
                                leaves = mergedLocalRecords,
                                holidays = allHolidays,
                                weeklyRestDays = weeklyRestDays,
                                todayDate = viewModel.todayDate,
                                symbols = allSymbols,
                                isAr = isAr,
                                onDayTapped = { dateStr, dayLeaves ->
                                    if (dayLeaves.isEmpty()) {
                                        if (!adminCalEmpCode.isNullOrBlank()) {
                                            selectedBalanceEmpCode = adminCalEmpCode
                                        }
                                        showDirectLeaveDialog = true
                                    } else {
                                        val firstCloud = mergedCloudRequests.find { it.id == dayLeaves.first().id }
                                        if (dayLeaves.size == 1 && firstCloud != null) {
                                            approvingOrEditingRequest = firstCloud
                                        } else {
                                            val summary = dayLeaves.joinToString(" • ") { lv ->
                                                val sym = LeaveCalculator.resolveAttendanceStatusForLeaveType(lv.leaveType, allSymbols)
                                                    ?: if (lv.status == LeaveCalculator.STATUS_PENDING) "⏳" else "أخرى"
                                                "${lv.employeeName.ifBlank { lv.employeeCode }} ($sym)"
                                            }
                                            Toast.makeText(context, "$dateStr: $summary", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showDirectLeaveDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_direct_leave_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("إضافة إجازة مباشرة + نموذج SHINSHIN", "Add Direct Leave + SHINSHIN Form", isAr), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showShinshinArchiveDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_shinshin_archive_btn")
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = NavyPrimary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    t("أرشيف النماذج (${roleFilteredArchives.size})", "Form Archive (${roleFilteredArchives.size})", isAr),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NavyPrimary
                                )
                            }
                            OutlinedButton(
                                onClick = { showShinshinCalibrationDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_shinshin_calibration_btn")
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = TealAccent)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("معايرة النموذج", "Calibrate Form", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenOfficialHolidays,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("leaves_open_official_holidays_btn")
                        ) {
                            Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp), tint = TealAccent)
                            Spacer(modifier = Modifier.width(6.dp))
                            val confirmedHol = allHolidays.count { it.isConfirmed() }
                            Text(
                                text = t(
                                    "إدارة العطلات الرسمية لمصر ($confirmedHol مؤكدة)",
                                    "Manage Egypt Official Holidays ($confirmedHol confirmed)",
                                    isAr
                                ),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TealAccent
                            )
                        }
                    }
                }
            }

            if (isEmployeeMode && roleFilteredArchives.isNotEmpty()) {
                item {
                    OutlinedButton(
                        onClick = { showShinshinArchiveDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_emp_shinshin_archive_btn")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = NavyPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            t("أرشيف نماذج SHINSHIN الخاصة بي (${roleFilteredArchives.size})", "My SHINSHIN Forms Archive (${roleFilteredArchives.size})", isAr),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                    }
                }
            }

            // Status Filter Strip
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "ALL" to t("الكل (${mergedCloudRequests.size})", "All (${mergedCloudRequests.size})", isAr),
                        LeaveCalculator.STATUS_PENDING to t("قيد المراجعة ($pendingCount)", "Pending ($pendingCount)", isAr),
                        LeaveCalculator.STATUS_APPROVED to t("مقبول ($approvedCount)", "Approved ($approvedCount)", isAr),
                        LeaveCalculator.STATUS_REJECTED to t("مرفوض ($rejectedCount)", "Rejected ($rejectedCount)", isAr),
                        LeaveCalculator.STATUS_CANCELLED to t("ملغى ($cancelledCount)", "Cancelled ($cancelledCount)", isAr)
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("leave_filter_$key")
                        )
                    }
                }
            }

            if (filteredRequests.isEmpty()) {
                item { EmptyLeavesCard(isAr) }
            } else {
                items(filteredRequests, key = { it.id }) { req ->
                    val reqEmp = allEmployees.find { LeaveCalculator.normalizeCode(it.code) == LeaveCalculator.normalizeCode(req.employeeCode) }
                    val reqSickRate = AttendanceRepository.resolveProfileForEmployee(reqEmp, allSalaryProfiles).sickLeaveDeductionRate
                    LeaveRequestItemCard(
                        request = req,
                        employeePhotoBase64 = photosByCode[LeaveCalculator.normalizeCode(req.employeeCode)] ?: "",
                        isAdmin = !isEmployeeMode,
                        isAr = isAr,
                        symbols = allSymbols,
                        weeklyRestDays = weeklyRestDays,
                        holidays = allHolidays,
                        sickLeaveDeductionRate = reqSickRate,
                        onOpenApproveOrEdit = { approvingOrEditingRequest = req },
                        onReject = {
                            viewModel.respondToLeaveRequest(req, approve = false, adminReply = t("تم رفض الطلب من المسؤول", "Rejected by Admin", isAr)) { res ->
                                res.fold(
                                    onSuccess = { Toast.makeText(context, t("تم رفض الطلب", "Request rejected", isAr), Toast.LENGTH_SHORT).show() },
                                    onFailure = { err -> Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                                )
                            }
                        },
                        onCancelApproved = {
                            viewModel.cancelApprovedLeaveRequest(req) { res ->
                                res.fold(
                                    onSuccess = { Toast.makeText(context, t("تم إلغاء الإجازة واسترجاع الرصيد والخصم", "Cancelled & balance restored", isAr), Toast.LENGTH_SHORT).show() },
                                    onFailure = { err -> Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                                )
                            }
                        },
                        onDelete = {
                            pendingDeleteRequest = req
                        },
                        onOpenShinshinForm = {
                            shinshinPreviewSnapshot = viewModel.buildShinshinSnapshotForRequest(req)
                        }
                    )
                }
            }
        }

        // ==================== SUBTAB 2: BALANCES (Revamped Profile & Per-Type View) ====================
        if (activeSubTab == LeavesSubTab.BALANCES) {
            if (isEmployeeMode) {
                item {
                    val myEmpAtt = remember(selectedEmployee?.id, allAttendanceRecords) {
                        selectedEmployee?.let { emp -> allAttendanceRecords.filter { it.employeeId == emp.id } }.orEmpty()
                    }
                    val typeCards = remember(empCodeForView, balanceYear, myEmployeeYearBalance, mergedLocalRecords, myEmpAtt, allSymbols, weeklyRestDays, allHolidays) {
                        LeaveCalculator.buildLeaveTypeBalanceCards(
                            employeeCode = empCodeForView,
                            year = balanceYear,
                            balance = myEmployeeYearBalance,
                            leaves = mergedLocalRecords,
                            attendanceRecords = myEmpAtt,
                            symbols = allSymbols,
                            weeklyRestDays = weeklyRestDays,
                            holidays = allHolidays
                        )
                    }
                    EmployeeLeaveProfileSection(
                        employee = selectedEmployee,
                        balance = myEmployeeYearBalance,
                        typeCards = typeCards,
                        employeeLeaves = mergedCloudRequests,
                        configuredSymbols = allSymbols,
                        isAdmin = false,
                        isAr = isAr,
                        onYearChange = { balanceYear = it.coerceIn(2020, 2100) }
                    )
                }
            } else {
                item {
                    val selectedBalanceEmp = remember(empBalanceTargets, selectedBalanceEmpCode) {
                        val norm = selectedBalanceEmpCode?.let { LeaveCalculator.normalizeCode(it) }
                        if (norm.isNullOrBlank()) null
                        else empBalanceTargets.find { LeaveCalculator.normalizeCode(it.code) == norm }
                    }
                    BalanceEmployeePickerCard(
                        employees = empBalanceTargets,
                        selectedEmployee = selectedBalanceEmp,
                        onSelectEmployee = { emp ->
                            selectedBalanceEmpCode = LeaveCalculator.normalizeCode(emp.code)
                        },
                        isAr = isAr
                    )
                }

                val selectedBalanceEmp = empBalanceTargets.find { emp ->
                    selectedBalanceEmpCode != null &&
                        LeaveCalculator.normalizeCode(emp.code) == LeaveCalculator.normalizeCode(selectedBalanceEmpCode!!)
                }

                if (selectedBalanceEmp == null) {
                    item {
                        EmptyEmployeeBalancePromptCard(isAr = isAr)
                    }
                } else {
                    item(key = "balance_profile_${selectedBalanceEmp.id}_$balanceYear") {
                        val code = LeaveCalculator.normalizeCode(selectedBalanceEmp.code)
                        val empAtt = remember(selectedBalanceEmp.id, allAttendanceRecords) {
                            allAttendanceRecords.filter { it.employeeId == selectedBalanceEmp.id }
                        }
                        val bal = remember(
                            code,
                            selectedBalanceEmp.name,
                            balanceYear,
                            leaveBalances,
                            leaveAdjustments,
                            mergedLocalRecords,
                            empAtt,
                            allSymbols,
                            weeklyRestDays,
                            allHolidays
                        ) {
                            LeaveCalculator.calculateEmployeeYearBalance(
                                employeeCode = code,
                                employeeName = selectedBalanceEmp.name,
                                year = balanceYear,
                                balances = leaveBalances,
                                adjustments = leaveAdjustments,
                                leaves = mergedLocalRecords,
                                attendanceRecords = empAtt,
                                symbols = allSymbols,
                                weeklyRestDays = weeklyRestDays,
                                holidays = allHolidays
                            )
                        }
                        val empLeaves = remember(mergedCloudRequests, code) {
                            mergedCloudRequests.filter { LeaveCalculator.normalizeCode(it.employeeCode) == code }
                        }
                        val empLocalLeaves = remember(mergedLocalRecords, code) {
                            mergedLocalRecords.filter { LeaveCalculator.normalizeCode(it.employeeCode) == code }
                        }
                        val typeCards = remember(code, balanceYear, bal, empLocalLeaves, empAtt, allSymbols, weeklyRestDays, allHolidays) {
                            LeaveCalculator.buildLeaveTypeBalanceCards(
                                employeeCode = code,
                                year = balanceYear,
                                balance = bal,
                                leaves = empLocalLeaves,
                                attendanceRecords = empAtt,
                                symbols = allSymbols,
                                weeklyRestDays = weeklyRestDays,
                                holidays = allHolidays
                            )
                        }

                        EmployeeLeaveProfileSection(
                            employee = selectedBalanceEmp,
                            balance = bal,
                            typeCards = typeCards,
                            employeeLeaves = empLeaves,
                            configuredSymbols = allSymbols,
                            isAdmin = true,
                            isAr = isAr,
                            onYearChange = { balanceYear = it.coerceIn(2020, 2100) },
                            onEditQuotaClick = {
                                quotaAdjustDialogState = "QUOTA" to Triple(code, selectedBalanceEmp.name, bal.annualQuota to bal.casualQuota)
                            },
                            onAddAdjustmentClick = {
                                quotaAdjustDialogState = "ADJUSTMENT" to Triple(code, selectedBalanceEmp.name, bal.annualQuota to bal.casualQuota)
                            },
                            onAddDirectLeaveClick = {
                                selectedBalanceEmpCode = code
                                showDirectLeaveDialog = true
                            },
                            onDeleteAdjustment = { adjId ->
                                viewModel.deleteLeaveAdjustment(adjId) { res ->
                                    res.onFailure { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                                }
                            },
                            onApproveOrEditLeave = { req ->
                                approvingOrEditingRequest = req
                            },
                            onRejectLeave = { req ->
                                viewModel.respondToLeaveRequest(
                                    req,
                                    approve = false,
                                    adminReply = t("تم رفض الطلب من المسؤول", "Rejected by Admin", isAr)
                                ) { res ->
                                    res.fold(
                                        onSuccess = { Toast.makeText(context, t("تم رفض الطلب", "Request rejected", isAr), Toast.LENGTH_SHORT).show() },
                                        onFailure = { err -> Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                                    )
                                }
                            },
                            onCancelApprovedLeave = { req ->
                                viewModel.cancelApprovedLeaveRequest(req) { res ->
                                    res.fold(
                                        onSuccess = { Toast.makeText(context, t("تم إلغاء الإجازة واسترجاع الرصيد والخصم", "Cancelled & balance restored", isAr), Toast.LENGTH_SHORT).show() },
                                        onFailure = { err -> Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show() }
                                    )
                                }
                            },
                            onDeleteLeave = { req ->
                                pendingDeleteRequest = req
                            }
                        )
                    }
                }
            }
        }

        // ==================== SUBTAB 3: HISTORY (Employee) or REPORTS (Admin) ====================
        if (activeSubTab == LeavesSubTab.REPORTS_OR_HISTORY) {
            if (isEmployeeMode) {
                if (mergedCloudRequests.isEmpty()) {
                    item { EmptyLeavesCard(isAr) }
                } else {
                    items(mergedCloudRequests, key = { "hist_${it.id}" }) { req ->
                        val reqEmp = allEmployees.find { LeaveCalculator.normalizeCode(it.code) == LeaveCalculator.normalizeCode(req.employeeCode) }
                        val reqSickRate = AttendanceRepository.resolveProfileForEmployee(reqEmp, allSalaryProfiles).sickLeaveDeductionRate
                        LeaveRequestItemCard(
                            request = req,
                            employeePhotoBase64 = photosByCode[LeaveCalculator.normalizeCode(req.employeeCode)] ?: "",
                            isAdmin = false,
                            isAr = isAr,
                            symbols = allSymbols,
                            weeklyRestDays = weeklyRestDays,
                            holidays = allHolidays,
                            sickLeaveDeductionRate = reqSickRate,
                            onOpenApproveOrEdit = {},
                            onReject = {},
                            onCancelApproved = {},
                            onDelete = { pendingDeleteRequest = req },
                            onOpenShinshinForm = if (req.status == LeaveCalculator.STATUS_APPROVED) {
                                { shinshinPreviewSnapshot = viewModel.buildShinshinSnapshotForRequest(req) }
                            } else null
                        )
                    }
                }
            } else {
                item {
                    LeaveReportsSection(
                        summary = adminReportSummary,
                        isAnnualMode = reportAnnualMode,
                        onToggleAnnualMode = { reportAnnualMode = it },
                        onPrevPeriod = {
                            if (reportAnnualMode) {
                                reportYear = (reportYear - 1).coerceAtLeast(2020)
                            } else {
                                val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
                                val cal = Calendar.getInstance().apply {
                                    time = sdf.parse(reportMonth) ?: Date()
                                    add(Calendar.MONTH, -1)
                                }
                                reportMonth = sdf.format(cal.time)
                            }
                        },
                        onNextPeriod = {
                            if (reportAnnualMode) {
                                reportYear = (reportYear + 1).coerceAtMost(2100)
                            } else {
                                val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
                                val cal = Calendar.getInstance().apply {
                                    time = sdf.parse(reportMonth) ?: Date()
                                    add(Calendar.MONTH, 1)
                                }
                                reportMonth = sdf.format(cal.time)
                            }
                        },
                        selectedEmployeeFilter = reportEmployeeFilter,
                        employeeOptions = (activeEmployees.ifEmpty { allEmployees }).map { LeaveCalculator.normalizeCode(it.code) to it.name },
                        employeePhotosByCode = photosByCode,
                        employees = empBalanceTargets,
                        onSelectEmployeeFilter = { reportEmployeeFilter = it },
                        onExportPdf = {
                            viewModel.exportLeaveReportPdf(adminReportSummary) { file ->
                                if (file != null) ExcelExportHelper.shareExportedFile(context, file, "application/pdf")
                                else Toast.makeText(context, t("خطأ في تصدير PDF", "PDF Export Error", isAr), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onExportCsv = {
                            viewModel.exportLeaveReportCsv(adminReportSummary) { file ->
                                if (file != null) ExcelExportHelper.shareExportedFile(context, file, "text/csv")
                                else Toast.makeText(context, t("خطأ في تصدير Excel", "CSV Export Error", isAr), Toast.LENGTH_SHORT).show()
                            }
                        },
                        isAr = isAr,
                        symbols = allSymbols
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLeavesCard(isAr: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.EventAvailable, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
            Text(
                text = t("لا توجد إجازات مسجلة في هذا القسم", "No leave records here yet", isAr),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
