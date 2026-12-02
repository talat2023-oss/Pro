package com.example.ui.leaves

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.cloud.CloudLeaveRequest
import com.example.data.leaves.LeaveCalculator
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.Employee
import com.example.data.model.EmployeeYearLeaveBalance
import com.example.data.model.LeaveTypeBalanceCardData
import com.example.ui.components.EmployeeAvatar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BlueInfo
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.t

@Composable
fun BalanceEmployeePickerCard(
    employees: List<Employee>,
    selectedEmployee: Employee?,
    onSelectEmployee: (Employee) -> Unit,
    isAr: Boolean,
    modifier: Modifier = Modifier,
    allowAllOption: Boolean = false,
    onSelectAll: (() -> Unit)? = null,
    testTag: String = "balances_employee_picker_btn"
) {
    var showPickerDialog by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { showPickerDialog = true }
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (selectedEmployee != null) {
                    EmployeeAvatar(
                        name = selectedEmployee.name,
                        code = selectedEmployee.code,
                        photoBase64 = selectedEmployee.photoBase64,
                        size = 44.dp,
                        enablePhotoZoom = false
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = t("اختر الموظف", "Select Employee", isAr),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = TealAccent
                        )
                        Text(
                            text = selectedEmployee.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${t("الرقم الوظيفي:", "Job ID:", isAr)} ${selectedEmployee.code}${if (selectedEmployee.department.isNotBlank()) " • ${selectedEmployee.department}" else ""}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (allowAllOption) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = t("تصفية الموظف", "Employee Filter", isAr),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = TealAccent
                        )
                        Text(
                            text = t("كل الموظفين (${employees.size})", "All Employees (${employees.size})", isAr),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = t(
                                "اضغط لاختيار موظف محدد بالاسم أو الكود",
                                "Tap to filter by specific employee",
                                isAr
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonSearch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = t("اختر الموظف", "Select Employee", isAr),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = t(
                                "اضغط لاختيار الموظف بالاسم أو الرقم الوظيفي",
                                "Tap to search & choose by name or job ID",
                                isAr
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = t("فتح قائمة الموظفين", "Open employee list", isAr),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }

    if (showPickerDialog) {
        SearchableEmployeePickerDialog(
            employees = employees,
            selectedEmployeeCode = selectedEmployee?.code,
            isAr = isAr,
            onDismiss = { showPickerDialog = false },
            onSelect = { emp ->
                onSelectEmployee(emp)
                showPickerDialog = false
            },
            allowAllOption = allowAllOption,
            onSelectAll = if (onSelectAll != null) {
                {
                    onSelectAll()
                    showPickerDialog = false
                }
            } else null
        )
    }
}

@Composable
fun SearchableEmployeePickerDialog(
    employees: List<Employee>,
    selectedEmployeeCode: String?,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Employee) -> Unit,
    allowAllOption: Boolean = false,
    onSelectAll: (() -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(employees, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) employees
        else employees.filter {
            it.name.lowercase().contains(q) ||
                it.code.lowercase().contains(q) ||
                it.department.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = t("اختر الموظف (${employees.size})", "Select Employee (${employees.size})", isAr),
                fontSize = 16.sp,
                fontWeight = FontWeight.Black
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            text = t("ابحث بالاسم أو الرقم الوظيفي...", "Search by name or job ID...", isAr),
                            fontSize = 12.sp
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = t("مسح", "Clear", isAr))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("balances_employee_search_input")
                )

                if (filtered.isEmpty() && !(allowAllOption && onSelectAll != null && query.isBlank())) {
                    Text(
                        text = t("لا يوجد موظف مطابق لنتائج البحث", "No matching employees found", isAr),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (allowAllOption && onSelectAll != null && query.isBlank()) {
                            item(key = "all_employees_option") {
                                val allSelected = selectedEmployeeCode.isNullOrBlank()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (allSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                        )
                                        .border(
                                            width = if (allSelected) 1.5.dp else 1.dp,
                                            color = if (allSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onSelectAll() }
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                        .testTag("balances_picker_emp_all"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Groups,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = t("كل الموظفين (${employees.size})", "All Employees (${employees.size})", isAr),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Black,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = t("عرض بيانات جميع الموظفين", "Show all employees", isAr),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        items(filtered, key = { it.id }) { emp ->
                            val isSelected = selectedEmployeeCode != null &&
                                LeaveCalculator.normalizeCode(selectedEmployeeCode) == LeaveCalculator.normalizeCode(emp.code)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelect(emp) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("balances_picker_emp_${emp.code}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                EmployeeAvatar(
                                    name = emp.name,
                                    code = emp.code,
                                    photoBase64 = emp.photoBase64,
                                    size = 42.dp,
                                    enablePhotoZoom = false
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = emp.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${t("الرقم الوظيفي:", "ID:", isAr)} ${emp.code} • ${emp.department}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(t("إغلاق", "Close", isAr), fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun EmptyEmployeeBalancePromptCard(isAr: Boolean) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("balances_empty_prompt_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PersonSearch,
                contentDescription = null,
                tint = TealAccent,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = t("اختر موظفاً لعرض ملف الإجازات", "Select an Employee to View Leave Profile", isAr),
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = t(
                    "استخدم خانة «اختر الموظف» بالأعلى للبحث بالاسم أو الرقم الوظيفي وعرض الرصيد التفصيلي لكل نوع وسجل الإجازات.",
                    "Use the «Select Employee» dropdown above to search by name or job ID and view per-type quotas & leave history.",
                    isAr
                ),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmployeeLeaveProfileSection(
    employee: Employee?,
    balance: EmployeeYearLeaveBalance,
    typeCards: List<LeaveTypeBalanceCardData>,
    employeeLeaves: List<CloudLeaveRequest>,
    configuredSymbols: List<AttendanceSymbolItem>,
    isAdmin: Boolean,
    isAr: Boolean,
    onYearChange: (Int) -> Unit,
    onEditQuotaClick: (() -> Unit)? = null,
    onAddAdjustmentClick: (() -> Unit)? = null,
    onAddDirectLeaveClick: (() -> Unit)? = null,
    onDeleteAdjustment: ((String) -> Unit)? = null,
    onApproveOrEditLeave: (CloudLeaveRequest) -> Unit = {},
    onRejectLeave: (CloudLeaveRequest) -> Unit = {},
    onCancelApprovedLeave: (CloudLeaveRequest) -> Unit = {},
    onDeleteLeave: (CloudLeaveRequest) -> Unit = {}
) {
    val empName = employee?.name?.ifBlank { balance.employeeCode } ?: balance.employeeName.ifBlank { balance.employeeCode }
    val empCode = employee?.code ?: balance.employeeCode
    val empDept = employee?.department?.ifBlank { t("عام", "General", isAr) } ?: t("عام", "General", isAr)
    val empPhoto = employee?.photoBase64 ?: ""

    val totalEntitled = balance.annualEffectiveQuota + balance.casualEffectiveQuota
    val totalUsedQuota = balance.annualTotalDeducted + balance.casualUsedDays
    val totalRemaining = balance.annualRemaining + balance.casualRemaining

    // Filters state for employee leave history table
    var filterType by remember(empCode) { mutableStateOf("ALL") }
    var filterMonth by remember(empCode) { mutableStateOf("ALL") }
    var filterYear by remember(empCode) { mutableStateOf("ALL") }
    var filterStatus by remember(empCode) { mutableStateOf("ALL") }
    var selectedDetailRequest by remember { mutableStateOf<CloudLeaveRequest?>(null) }

    val availableYears = remember(employeeLeaves, balance.year) {
        (employeeLeaves.mapNotNull { it.startDate.take(4).toIntOrNull() } + balance.year)
            .distinct()
            .sortedDescending()
    }

    val availableTypeFilters = remember(employeeLeaves, configuredSymbols) {
        val codes = linkedSetOf<String>()
        configuredSymbols
            .filter { it.resolveCategory() in LeaveCalculator.LEAVE_CATEGORIES }
            .sortedWith(compareBy<AttendanceSymbolItem> { it.sortOrder }.thenBy { it.code })
            .forEach { sym ->
                val c = sym.code.trim()
                if (c.isNotBlank()) codes.add(c)
            }
        employeeLeaves.forEach { req ->
            val c = req.leaveType.trim()
            if (c.isNotBlank() && codes.none { it.equals(c, ignoreCase = true) }) {
                codes.add(c)
            }
        }
        codes.toList()
    }

    val filteredHistory = remember(employeeLeaves, filterType, filterMonth, filterYear, filterStatus) {
        employeeLeaves.filter { req ->
            val matchType = filterType == "ALL" || req.leaveType.equals(filterType, ignoreCase = true)
            val reqYear = req.startDate.take(4)
            val reqMonth = req.startDate.drop(5).take(2)
            val matchYear = filterYear == "ALL" || reqYear == filterYear || req.endDate.startsWith(filterYear)
            val matchMonth = filterMonth == "ALL" || reqMonth == filterMonth || req.endDate.drop(5).take(2) == filterMonth
            val matchStatus = filterStatus == "ALL" || req.status == filterStatus
            matchType && matchYear && matchMonth && matchStatus
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("employee_leave_profile_${empCode}"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Employee Profile & Overall Quota Header Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = CardDefaults.outlinedCardBorder()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EmployeeAvatar(
                            name = empName,
                            code = empCode,
                            photoBase64 = empPhoto,
                            size = 58.dp,
                            borderColor = TealAccent,
                            enablePhotoZoom = true
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = empName,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${t("الرقم الوظيفي:", "Job ID:", isAr)} $empCode",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TealAccent
                            )
                            Text(
                                text = "${t("القسم / الإدارة:", "Department:", isAr)} $empDept",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onYearChange((balance.year - 1).coerceIn(2020, 2100)) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = t("السنة السابقة", "Prev Year", isAr))
                        }
                        Text(
                            text = "${balance.year}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = { onYearChange((balance.year + 1).coerceIn(2020, 2100)) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = t("السنة التالية", "Next Year", isAr))
                        }
                    }
                }

                // 3 Profile Summary Metrics (Entitled, Used, Remaining)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileSummaryMetricTile(
                        title = t("إجمالي الرصيد المستحق", "Total Entitled", isAr),
                        value = "${LeaveCalculator.formatDaysText(totalEntitled)} ${t("ي", "d", isAr)}",
                        accent = NavyPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileSummaryMetricTile(
                        title = t("الإجازات المستخدمة", "Used Quota", isAr),
                        value = "${LeaveCalculator.formatDaysText(totalUsedQuota.toDouble())} ${t("ي", "d", isAr)}",
                        accent = BlueInfo,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileSummaryMetricTile(
                        title = t("الرصيد المتبقي", "Remaining", isAr),
                        value = "${LeaveCalculator.formatDaysText(totalRemaining)} ${t("ي", "d", isAr)}",
                        accent = if (totalRemaining < 0) RedCrimson else GreenEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }

                val exclCount = balance.excludedWeekendDays + balance.excludedOfficialHolidayDays
                if (balance.totalLeaveDays > 0 || balance.sickUsedDays > 0) {
                    Text(
                        text = t(
                            "إجمالي الإجازات (${balance.year}): ${balance.totalLeaveDays} يوم • مخصوم رصيد: ${balance.totalDeductedDays} عمل" +
                                (if (exclCount > 0) " • مستبعد $exclCount راحة/عطلة رسمية" else "") +
                                (if (balance.sickUsedDays > 0) " • مرضي: ${balance.sickBillableDays}/${balance.sickUsedDays} يوم" else ""),
                            "Leaves (${balance.year}): ${balance.totalLeaveDays}d total • ${balance.totalDeductedDays} work d deducted" +
                                (if (exclCount > 0) " • $exclCount rest/hol excluded" else "") +
                                (if (balance.sickUsedDays > 0) " • Sick: ${balance.sickBillableDays}/${balance.sickUsedDays}d" else ""),
                            isAr
                        ),
                        fontSize = 11.sp,
                        color = if (balance.sickUsedDays > 0) AmberWarning else TealAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (isAdmin && (onEditQuotaClick != null || onAddAdjustmentClick != null || onAddDirectLeaveClick != null)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onEditQuotaClick != null) {
                            OutlinedButton(
                                onClick = onEditQuotaClick,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_quota_btn_$empCode")
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("تعديل الأرصدة", "Quotas", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (onAddAdjustmentClick != null) {
                            OutlinedButton(
                                onClick = onAddAdjustmentClick,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("adjust_balance_btn_$empCode")
                            ) {
                                Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("تسوية يدوية", "Adjust +/-", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (onAddDirectLeaveClick != null) {
                            Button(
                                onClick = onAddDirectLeaveClick,
                                colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("direct_leave_btn_$empCode")
                            ) {
                                Text(t("+ إجازة", "+ Leave", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 2. Per-Leave-Type Independent Breakdown Cards
        Text(
            text = t("تفصيل أرصدة كل نوع إجازة (${typeCards.size})", "Leave Types Breakdown (${typeCards.size})", isAr),
            fontSize = 14.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 2.dp)
        )

        typeCards.forEach { card ->
            LeaveTypeBreakdownCard(card = card, isAr = isAr)
        }

        // Manual Adjustments Log (if any)
        if (balance.adjustments.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t("سجل التسويات اليدوية (${balance.adjustments.size})", "Manual Adjustments (${balance.adjustments.size})", isAr),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    balance.adjustments.forEach { adj ->
                        val signColor = if (adj.deltaDays >= 0) GreenEmerald else RedCrimson
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val adjSym = configuredSymbols.firstOrNull { it.code.equals(adj.leaveType, ignoreCase = true) }
                                val adjTypeText = adjSym?.let { "${it.displayTitle(isAr)} (${it.code})" }
                                    ?: if (LeaveCalculator.resolveCanonicalLeaveBucket(adj.leaveType, configuredSymbols) == LeaveCalculator.TYPE_CASUAL) {
                                        t("عارضة", "Casual", isAr)
                                    } else {
                                        t("سنوية", "Annual", isAr)
                                    }
                                Text(
                                    text = "${if (adj.deltaDays >= 0) "+" else ""}${LeaveCalculator.formatDaysText(adj.deltaDays)} ${t("يوم", "d", isAr)} • $adjTypeText",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = signColor
                                )
                                Text(
                                    text = "${adj.reason} • ${adj.adjustmentDate} (${adj.adminName})",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isAdmin && onDeleteAdjustment != null) {
                                IconButton(
                                    onClick = { onDeleteAdjustment(adj.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = t("حذف التسوية", "Delete adjustment", isAr),
                                        tint = RedCrimson,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Employee Leave History Table + Filters
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("employee_leave_history_table_card"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = CardDefaults.outlinedCardBorder()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.EventAvailable, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = t(
                                "سجل إجازات الموظف (${filteredHistory.size})",
                                "Employee Leave History (${filteredHistory.size})",
                                isAr
                            ),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (filterType != "ALL" || filterMonth != "ALL" || filterYear != "ALL" || filterStatus != "ALL") {
                        TextButton(
                            onClick = {
                                filterType = "ALL"
                                filterMonth = "ALL"
                                filterYear = "ALL"
                                filterStatus = "ALL"
                            }
                        ) {
                            Text(t("إعادة ضبط", "Reset", isAr), fontSize = 11.sp, color = RedCrimson, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Filters Grid (Type, Month, Year, Status)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = t("تصفية السجل:", "Filter History:", isAr),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactDropdownFilterChip(
                        label = t("النوع", "Type", isAr),
                        selectedValueText = if (filterType == "ALL") t("الكل", "All", isAr) else leaveTypeDisplayLabel(filterType, isAr, configuredSymbols),
                        options = listOf("ALL" to t("كل الأنواع", "All Types", isAr)) +
                            availableTypeFilters.map { code -> code to leaveTypeDisplayLabel(code, isAr, configuredSymbols) },
                        onSelected = { filterType = it },
                        testTag = "history_filter_type_btn"
                    )
                    CompactDropdownFilterChip(
                        label = t("الشهر", "Month", isAr),
                        selectedValueText = if (filterMonth == "ALL") t("الكل", "All", isAr) else filterMonth,
                        options = listOf("ALL" to t("كل الشهور", "All Months", isAr)) +
                            (1..12).map { m ->
                                val mKey = m.toString().padStart(2, '0')
                                mKey to mKey
                            },
                        onSelected = { filterMonth = it },
                        testTag = "history_filter_month_btn"
                    )
                    CompactDropdownFilterChip(
                        label = t("السنة", "Year", isAr),
                        selectedValueText = if (filterYear == "ALL") t("الكل", "All", isAr) else filterYear,
                        options = listOf("ALL" to t("كل السنوات", "All Years", isAr)) +
                            availableYears.map { y -> y.toString() to y.toString() },
                        onSelected = { filterYear = it },
                        testTag = "history_filter_year_btn"
                    )
                    CompactDropdownFilterChip(
                        label = t("الحالة", "Status", isAr),
                        selectedValueText = when (filterStatus) {
                            LeaveCalculator.STATUS_APPROVED -> t("مقبول", "Approved", isAr)
                            LeaveCalculator.STATUS_REJECTED -> t("مرفوض", "Rejected", isAr)
                            LeaveCalculator.STATUS_PENDING -> t("قيد المراجعة", "Pending", isAr)
                            LeaveCalculator.STATUS_CANCELLED -> t("ملغى", "Cancelled", isAr)
                            else -> t("الكل", "All", isAr)
                        },
                        options = listOf(
                            "ALL" to t("كل الحالات", "All Statuses", isAr),
                            LeaveCalculator.STATUS_APPROVED to t("مقبول", "Approved", isAr),
                            LeaveCalculator.STATUS_PENDING to t("قيد المراجعة", "Pending", isAr),
                            LeaveCalculator.STATUS_REJECTED to t("مرفوض", "Rejected", isAr),
                            LeaveCalculator.STATUS_CANCELLED to t("ملغى", "Cancelled", isAr)
                        ),
                        onSelected = { filterStatus = it },
                        testTag = "history_filter_status_btn"
                    )
                }

                if (filteredHistory.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = t("لا توجد إجازات مطابقة للفلاتر المحددة.", "No leave records match these filters.", isAr),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    ) {
                        // Table Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NavyPrimary)
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(t("النوع", "Type", isAr), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1.1f))
                            Text(t("من → إلى", "Start → End", isAr), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(1.3f))
                            Text(t("أيام", "Days", isAr), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.55f))
                            Text(t("الحالة", "Status", isAr), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.95f))
                            Text(t("ملاحظات", "Notes", isAr), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.End, modifier = Modifier.weight(1.0f))
                        }

                        filteredHistory.forEachIndexed { idx, req ->
                            val statusColor = when (req.status) {
                                LeaveCalculator.STATUS_APPROVED -> GreenEmerald
                                LeaveCalculator.STATUS_REJECTED -> RedCrimson
                                LeaveCalculator.STATUS_CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> AmberWarning
                            }
                            val statusLabel = when (req.status) {
                                LeaveCalculator.STATUS_APPROVED -> t("مقبول", "Approved", isAr)
                                LeaveCalculator.STATUS_REJECTED -> t("مرفوض", "Rejected", isAr)
                                LeaveCalculator.STATUS_CANCELLED -> t("ملغى", "Cancelled", isAr)
                                else -> t("مراجعة", "Pending", isAr)
                            }
                            val daysCount = if (req.daysCount > 0) req.daysCount
                            else LeaveCalculator.countDaysInclusive(req.startDate, req.endDate.ifBlank { req.startDate }).coerceAtLeast(1)
                            val dedCount = if (req.deductedDays > 0 || req.weekendDaysCount > 0 || req.officialHolidayDaysCount > 0) {
                                req.deductedDays
                            } else daysCount
                            val rowBg = if (idx % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .clickable { selectedDetailRequest = req }
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                                    .testTag("balance_history_row_${req.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = leaveTypeDisplayLabel(req.leaveType, isAr, configuredSymbols),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1.1f)
                                )
                                Column(
                                    modifier = Modifier.weight(1.3f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(req.startDate, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    if (req.endDate.isNotBlank() && req.endDate != req.startDate) {
                                        Text(req.endDate, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(0.55f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "$daysCount",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        textAlign = TextAlign.Center
                                    )
                                    if (dedCount != daysCount) {
                                        Text(
                                            text = t("-$dedCount ع", "-${dedCount}w", isAr),
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TealAccent,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier.weight(0.95f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(statusColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.weight(1.0f),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (req.attachmentImageBase64.isNotBlank()) {
                                        Icon(
                                            imageVector = Icons.Default.AttachFile,
                                            contentDescription = t("مرفق", "Attachment", isAr),
                                            tint = TealAccent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                    }
                                    Text(
                                        text = req.reason.ifBlank { "-" },
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                            if (idx < filteredHistory.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            }
                        }
                    }

                    Text(
                        text = t("اضغط على أي صف في الجدول لعرض التفاصيل والمستندات المرفقة.", "Tap any row to inspect details & attachments.", isAr),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    selectedDetailRequest?.let { req ->
        LeaveHistoryDetailDialog(
            request = req,
            employeePhotoBase64 = empPhoto,
            isAdmin = isAdmin,
            isAr = isAr,
            symbols = configuredSymbols,
            onDismiss = { selectedDetailRequest = null },
            onApproveOrEdit = {
                selectedDetailRequest = null
                onApproveOrEditLeave(req)
            },
            onReject = {
                selectedDetailRequest = null
                onRejectLeave(req)
            },
            onCancelApproved = {
                selectedDetailRequest = null
                onCancelApprovedLeave(req)
            },
            onDelete = {
                selectedDetailRequest = null
                onDeleteLeave(req)
            }
        )
    }
}

@Composable
private fun ProfileSummaryMetricTile(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Black,
            color = accent
        )
        Text(
            text = title,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LeaveTypeBreakdownCard(
    card: LeaveTypeBalanceCardData,
    isAr: Boolean
) {
    val parsedColor = remember(card.colorHex) {
        runCatching { Color(android.graphics.Color.parseColor(card.colorHex)) }.getOrNull()
    }
    val accent = parsedColor ?: when (card.typeCode.uppercase()) {
        LeaveCalculator.TYPE_ANNUAL -> TealAccent
        LeaveCalculator.TYPE_CASUAL -> BlueInfo
        LeaveCalculator.TYPE_SICK -> AmberWarning
        LeaveCalculator.TYPE_FACTORY -> PurpleAccent
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("leave_type_card_${card.typeCode}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = card.typeCode,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = accent
                        )
                    }
                    Text(
                        text = t(card.titleAr, card.titleEn, isAr),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = t("${card.approvedRequestsCount} طلب معتمد", "${card.approvedRequestsCount} approved", isAr),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }

            val note = if (isAr) card.ruleNoteAr else card.ruleNoteEn
            if (note.isNotBlank()) {
                Text(
                    text = note,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TypeMiniStat(
                    label = t("الرصيد المستحق", "Entitled", isAr),
                    value = t(card.entitledTextAr, card.entitledTextEn, isAr),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TypeMiniStat(
                    label = t("المخصوم / الإجمالي", "Deducted / Total", isAr),
                    value = if (card.totalCalendarDays != card.usedDays) {
                        t("${card.usedDays} عمل / ${card.totalCalendarDays} ي", "${card.usedDays}w / ${card.totalCalendarDays}d", isAr)
                    } else {
                        t("${card.usedDays} يوم", "${card.usedDays}d", isAr)
                    },
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TypeMiniStat(
                    label = t("الرصيد المتبقي", "Remaining", isAr),
                    value = t(card.remainingTextAr, card.remainingTextEn, isAr),
                    color = if (card.isNegativeRemaining) RedCrimson else accent,
                    modifier = Modifier.weight(1f)
                )
                TypeMiniStat(
                    label = t("الطلبات المعتمدة", "Approved Req.", isAr),
                    value = "${card.approvedRequestsCount}",
                    color = GreenEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TypeMiniStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Text(text = value, fontSize = 11.sp, fontWeight = FontWeight.Black, color = color, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CompactDropdownFilterChip(
    label: String,
    selectedValueText: String,
    options: List<Pair<String, String>>,
    onSelected: (String) -> Unit,
    testTag: String
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(testTag)
        ) {
            Text(
                text = "$label: $selectedValueText",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (key, title) ->
                DropdownMenuItem(
                    text = { Text(title, fontSize = 12.sp) },
                    onClick = {
                        onSelected(key)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun LeaveHistoryDetailDialog(
    request: CloudLeaveRequest,
    employeePhotoBase64: String,
    isAdmin: Boolean,
    isAr: Boolean,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
    onDismiss: () -> Unit,
    onApproveOrEdit: () -> Unit,
    onReject: () -> Unit,
    onCancelApproved: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (request.status) {
        LeaveCalculator.STATUS_APPROVED -> GreenEmerald
        LeaveCalculator.STATUS_REJECTED -> RedCrimson
        LeaveCalculator.STATUS_CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> AmberWarning
    }
    val statusLabel = when (request.status) {
        LeaveCalculator.STATUS_APPROVED -> t("مقبول ✓", "Approved ✓", isAr)
        LeaveCalculator.STATUS_REJECTED -> t("مرفوض ✕", "Rejected ✕", isAr)
        LeaveCalculator.STATUS_CANCELLED -> t("ملغى", "Cancelled", isAr)
        else -> t("قيد المراجعة", "Pending Review", isAr)
    }
    val days = if (request.daysCount > 0) request.daysCount
    else LeaveCalculator.countDaysInclusive(request.startDate, request.endDate.ifBlank { request.startDate }).coerceAtLeast(1)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EmployeeAvatar(
                    name = request.employeeName.ifBlank { request.employeeCode },
                    code = request.employeeCode,
                    photoBase64 = employeePhotoBase64,
                    size = 42.dp,
                    enablePhotoZoom = true
                )
                Column {
                    Text(
                        text = t("تفاصيل طلب الإجازة", "Leave Request Details", isAr),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "${request.employeeName.ifBlank { request.employeeCode }} (${request.employeeCode})",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailRow(t("نوع الإجازة:", "Leave Type:", isAr), leaveTypeDisplayLabel(request.leaveType, isAr, symbols))
                DetailRow(t("تاريخ البداية:", "Start Date:", isAr), request.startDate)
                DetailRow(t("تاريخ النهاية:", "End Date:", isAr), request.endDate.ifBlank { request.startDate })
                val dedDays = if (request.deductedDays > 0 || request.weekendDaysCount > 0 || request.officialHolidayDaysCount > 0) {
                    request.deductedDays
                } else days
                DetailRow(t("إجمالي المدة:", "Total Duration:", isAr), t("$days يوم", "$days day(s)", isAr))
                DetailRow(
                    t("الأيام المخصومة (عمل):", "Deducted Working Days:", isAr),
                    t(
                        "$dedDays يوم (جمعة/سبت: ${request.weekendDaysCount} • عطلات: ${request.officialHolidayDaysCount})",
                        "$dedDays work d (Rest: ${request.weekendDaysCount} • Holidays: ${request.officialHolidayDaysCount})",
                        isAr
                    )
                )
                DetailRow(t("الحالة:", "Status:", isAr), statusLabel, valueColor = statusColor)

                if (request.reviewedByName.isNotBlank()) {
                    val date = formatReviewTimestamp(request.reviewedAtMs)
                    DetailRow(
                        t("المعتمد بواسطة:", "Reviewed By:", isAr),
                        "${request.reviewedByName}${if (date.isNotBlank()) " • $date" else ""}"
                    )
                }

                if (request.reason.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(10.dp)
                    ) {
                        Text(t("ملاحظات الإجازة:", "Notes:", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(request.reason, fontSize = 12.sp)
                    }
                }

                if (request.adminReply.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(statusColor.copy(alpha = 0.1f))
                            .padding(10.dp)
                    ) {
                        Text(t("رد المسؤول:", "Admin Reply:", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = statusColor)
                        Text(request.adminReply, fontSize = 12.sp)
                    }
                }

                if (request.attachmentImageBase64.isNotBlank()) {
                    LeaveAttachmentPreviewStrip(base64 = request.attachmentImageBase64, isAr = isAr)
                }

                if (isAdmin) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onApproveOrEdit,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (request.status == LeaveCalculator.STATUS_PENDING) t("اعتماد", "Approve", isAr)
                                else t("تعديل", "Edit", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (request.status == LeaveCalculator.STATUS_PENDING) {
                            OutlinedButton(
                                onClick = onReject,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RedCrimson),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(t("رفض", "Reject", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        } else if (request.status == LeaveCalculator.STATUS_APPROVED) {
                            OutlinedButton(
                                onClick = onCancelApproved,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RedCrimson),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(t("إلغاء", "Cancel", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = t("حذف", "Delete", isAr), tint = RedCrimson)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(t("إغلاق", "Close", isAr), fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = valueColor)
    }
}
