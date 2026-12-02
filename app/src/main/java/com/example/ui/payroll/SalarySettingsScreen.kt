package com.example.ui.payroll

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.CloudAuthCrypto
import com.example.data.model.SalaryItemEntity
import com.example.data.model.TaxBracketRule
import com.example.data.payroll.EgyptianTaxEngine
import com.example.ui.MainViewModel
import com.example.ui.components.EmployeeSalarySelectorStrip
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.NavyDark
import com.example.ui.theme.NavyLight
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalarySettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val isEmployeeMode by viewModel.isEmployeeMode.collectAsStateWithLifecycle()
    val employeeCanEditSalary by viewModel.employeeCanEditSalary.collectAsStateWithLifecycle()
    val cloudAccountsByCode by viewModel.cloudAccountsByCode.collectAsStateWithLifecycle()
    val allEmployees by viewModel.allEmployees.collectAsStateWithLifecycle()
    val allProfiles by viewModel.allSalaryProfiles.collectAsStateWithLifecycle()
    val targetId by viewModel.salarySettingsTargetId.collectAsStateWithLifecycle()
    val profile by viewModel.salarySettingsProfile.collectAsStateWithLifecycle()
    val allCustomItems by viewModel.allSalaryItems.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val currentSnapshot by viewModel.currentMonthSnapshot.collectAsStateWithLifecycle()

    val targetEmployee = allEmployees.find { it.id == targetId }
    val targetLabel = targetEmployee?.let { "${it.name} (${it.code})" }
        ?: t("مرتبي الشخصي (الأدمن) / القواعد العامة", "My Salary (Admin) / Default Policy", isAr)

    val customItems = remember(allCustomItems, targetId, isEmployeeMode) {
        if (targetId <= 0L && !isEmployeeMode) allCustomItems
        else allCustomItems.filter { it.employeeId == 0L || it.employeeId == targetId }
    }

    // Form states synced when target employee or profile updates
    var basicSalary by remember(targetId, profile) { mutableStateOf(formatField(profile.basicSalary)) }
    var socialInsurance by remember(targetId, profile) { mutableStateOf(formatField(profile.socialInsurance)) }
    var fixedAllowances by remember(targetId, profile) { mutableStateOf(formatField(profile.fixedAllowances)) }
    var workAllowance by remember(targetId, profile) { mutableStateOf(formatField(profile.workAllowance)) }
    var mealAllowance by remember(targetId, profile) { mutableStateOf(formatField(profile.mealAllowance)) }
    var specialAllowance by remember(targetId, profile) { mutableStateOf(formatField(profile.specialAllowance)) }
    var attendanceBonus by remember(targetId, profile) { mutableStateOf(formatField(profile.attendanceBonus)) }
    var otherFixedEarnings by remember(targetId, profile) { mutableStateOf(formatField(profile.otherFixedEarnings)) }
    var otherDeductions by remember(targetId, profile) { mutableStateOf(formatField(profile.otherDeductions)) }
    var monthlyWorkingHours by remember(targetId, profile) { mutableStateOf(formatField(profile.monthlyWorkingHours, 240.0)) }

    var isMealExempt by remember(targetId, profile) { mutableStateOf(profile.isMealAllowanceTaxExempt) }
    var isSpecialExempt by remember(targetId, profile) { mutableStateOf(profile.isSpecialAllowanceTaxExempt) }

    // Overtime Rules
    var nightShiftHours by remember(targetId, profile) { mutableStateOf(profile.nightShiftHours.toString()) }
    var nightShiftMultipliers by remember(targetId, profile) { mutableStateOf(profile.nightShiftMultipliers) }
    var overtimeMealAmount by remember(targetId, profile) { mutableStateOf(formatField(profile.overtimeMealAmount, 85.0)) }
    var saturdayHours by remember(targetId, profile) { mutableStateOf(formatField(profile.saturdayHours, 16.0)) }
    var saturdayNightHours by remember(targetId, profile) { mutableStateOf(formatField(profile.saturdayNightHours, 22.0)) }
    var overnightHours by remember(targetId, profile) { mutableStateOf(formatField(profile.overnightHours, 25.5)) }

    // Friday & Official Holiday configurable rules
    var fridayMode by remember(targetId, profile) { mutableStateOf(profile.fridayCalcMode) }
    var fridayHours by remember(targetId, profile) { mutableStateOf(formatField(profile.fridayHours)) }
    var fridayMultiplier by remember(targetId, profile) { mutableStateOf(formatField(profile.fridayMultiplier)) }
    var fridayIncludeMeal by remember(targetId, profile) { mutableStateOf(profile.fridayIncludeMeal) }

    var holidayMode by remember(targetId, profile) { mutableStateOf(profile.officialHolidayCalcMode) }
    var holidayHours by remember(targetId, profile) { mutableStateOf(formatField(profile.officialHolidayHours)) }
    var holidayMultiplier by remember(targetId, profile) { mutableStateOf(formatField(profile.officialHolidayMultiplier)) }
    var holidayIncludeMeal by remember(targetId, profile) { mutableStateOf(profile.officialHolidayIncludeMeal) }

    var sickLeaveRatePercent by remember(targetId, profile) {
        val pct = (profile.sickLeaveDeductionRate.coerceIn(0.0, 1.0) * 100.0)
        mutableStateOf(formatField(pct, 75.0))
    }

    // Tax Law configuration
    var taxYear by remember(targetId, profile) { mutableStateOf(profile.taxYear) }
    var personalExemption by remember(targetId, profile) { mutableStateOf(formatField(profile.personalExemptionAnnual, 20000.0)) }
    var customBracketsJson by remember(targetId, profile) { mutableStateOf(profile.customTaxBracketsJson) }

    var showAddEditItemDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<SalaryItemEntity?>(null) }
    var showCustomTaxDialog by remember { mutableStateOf(false) }

    val isAdminLockedForEmployee = isEmployeeMode && !employeeCanEditSalary
    val isLocked = profile.settingsLocked || isAdminLockedForEmployee

    // Live hourly rate & allowances preview
    val liveBasic = parseDecimalOrNull(basicSalary) ?: 0.0
    val liveTotalAllowances = (parseDecimalOrNull(fixedAllowances) ?: 0.0) +
        (parseDecimalOrNull(workAllowance) ?: 0.0) +
        (parseDecimalOrNull(mealAllowance) ?: 0.0) +
        (parseDecimalOrNull(specialAllowance) ?: 0.0) +
        (parseDecimalOrNull(attendanceBonus) ?: 0.0) +
        (parseDecimalOrNull(otherFixedEarnings) ?: 0.0)
    val liveMonthlyHours = (parseDecimalOrNull(monthlyWorkingHours) ?: 240.0).coerceAtLeast(1.0)
    val liveHourlyRate = liveBasic / liveMonthlyHours
    val liveMealOt = parseDecimalOrNull(overtimeMealAmount) ?: 85.0
    val liveNightMultSum = nightShiftMultipliers.split(",").mapNotNull { parseDecimalOrNull(it) }.sum().let { if (it > 0) it else 4.40 }
    val liveNightShiftValue = (liveHourlyRate * liveNightMultSum) + liveMealOt
    val liveSatValue = (liveHourlyRate * (parseDecimalOrNull(saturdayHours) ?: 16.0)) + liveMealOt
    val liveSatNightValue = (liveHourlyRate * (parseDecimalOrNull(saturdayNightHours) ?: 22.0)) + liveMealOt
    val liveOvernightValue = liveHourlyRate * (parseDecimalOrNull(overnightHours) ?: 25.5)

    fun saveAllSettings() {
        val updated = profile.copy(
            employeeId = targetId,
            basicSalary = parseDecimalOrNull(basicSalary) ?: 0.0,
            socialInsurance = parseDecimalOrNull(socialInsurance) ?: 0.0,
            fixedAllowances = parseDecimalOrNull(fixedAllowances) ?: 0.0,
            workAllowance = parseDecimalOrNull(workAllowance) ?: 0.0,
            mealAllowance = parseDecimalOrNull(mealAllowance) ?: 0.0,
            specialAllowance = parseDecimalOrNull(specialAllowance) ?: 0.0,
            attendanceBonus = parseDecimalOrNull(attendanceBonus) ?: 0.0,
            otherFixedEarnings = parseDecimalOrNull(otherFixedEarnings) ?: 0.0,
            otherDeductions = parseDecimalOrNull(otherDeductions) ?: 0.0,
            monthlyWorkingHours = (parseDecimalOrNull(monthlyWorkingHours) ?: 240.0).coerceAtLeast(1.0),
            isMealAllowanceTaxExempt = isMealExempt,
            isSpecialAllowanceTaxExempt = isSpecialExempt,
            nightShiftHours = (parseDecimalOrNull(nightShiftHours)?.toInt() ?: 3).coerceAtLeast(1),
            nightShiftMultipliers = nightShiftMultipliers.trim().ifBlank { "1.70,1.35,1.35" },
            overtimeMealAmount = parseDecimalOrNull(overtimeMealAmount) ?: 85.0,
            saturdayHours = parseDecimalOrNull(saturdayHours) ?: 16.0,
            saturdayNightHours = parseDecimalOrNull(saturdayNightHours) ?: 22.0,
            overnightHours = parseDecimalOrNull(overnightHours) ?: 25.5,
            fridayCalcMode = fridayMode,
            fridayHours = parseDecimalOrNull(fridayHours) ?: 0.0,
            fridayMultiplier = parseDecimalOrNull(fridayMultiplier) ?: 0.0,
            fridayIncludeMeal = fridayIncludeMeal,
            officialHolidayCalcMode = holidayMode,
            officialHolidayHours = parseDecimalOrNull(holidayHours) ?: 0.0,
            officialHolidayMultiplier = parseDecimalOrNull(holidayMultiplier) ?: 0.0,
            officialHolidayIncludeMeal = holidayIncludeMeal,
            sickLeaveDeductionRate = ((parseDecimalOrNull(sickLeaveRatePercent) ?: 75.0) / 100.0).coerceIn(0.0, 1.0),
            taxYear = taxYear,
            personalExemptionAnnual = parseDecimalOrNull(personalExemption) ?: 20000.0,
            customTaxBracketsJson = customBracketsJson
        )
        viewModel.saveSalaryProfile(
            profile = updated,
            onError = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            },
            onComplete = {
                Toast.makeText(
                    context,
                    t("تم حفظ مرتب وبدلات ($targetLabel) بنجاح", "Saved salary settings for $targetLabel", isAr),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = t("إعدادات المرتب والبدلات", "Salary & Allowances Settings", isAr),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = targetLabel,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!isAdminLockedForEmployee) {
                        IconButton(onClick = { viewModel.toggleSettingsLock(!profile.settingsLocked) }) {
                            Icon(
                                imageVector = if (profile.settingsLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = "Lock Protection",
                                tint = if (profile.settingsLocked) RedCrimson else GreenEmerald
                            )
                        }
                    }
                    if (!isLocked) {
                        IconButton(
                            onClick = { saveAllSettings() },
                            modifier = Modifier.testTag("save_salary_settings_top_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = "Save", tint = GreenEmerald)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Per-Employee Selector Strip (Admin) or Private Notice Banner (Employee)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!isEmployeeMode) {
                            EmployeeSalarySelectorStrip(
                                employees = allEmployees,
                                allProfiles = allProfiles,
                                selectedTargetId = targetId,
                                onSelectTarget = { viewModel.setSalarySettingsTarget(it) },
                                includeDefaultTemplateChip = true,
                                isAr = isAr
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isEmployeeMode || targetId > 0L) Icons.Default.Person else Icons.Default.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isEmployeeMode -> t(
                                        "بيانات راتبك الأساسية والبدلات هنا متزامنة تلقائياً مع الأدمن والسحابة (ويُطبق التعديل على كل أيام حضورك وغيابك).",
                                        "Your basic salary & allowances sync live with Admin and the cloud across all logged days.",
                                        isAr
                                    )
                                    targetId > 0L -> t(
                                        "تحديد الأساسي والبدلات الخاص بـ: ${targetEmployee?.name ?: ""} (منفصل عن باقي الموظفين)",
                                        "Editing individual basic salary & allowances for ${targetEmployee?.name ?: ""}",
                                        isAr
                                    )
                                    else -> t(
                                        "تعديل القالب الافتراضي المستخدم للموظفين الجدد الذين لم يُحدد لهم مرتب خاص",
                                        "Editing default template for employees without custom salary profiles",
                                        isAr
                                    )
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Settings Lock / Admin Permission Banner
            if (!isEmployeeMode && targetEmployee != null) {
                item {
                    val empCloudAcc = cloudAccountsByCode[CloudAuthCrypto.normalizeEmployeeCode(targetEmployee.code)]
                    val empCanEdit = empCloudAcc?.canEditSalary ?: false
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (empCanEdit) GreenEmerald.copy(alpha = 0.09f) else AmberWarning.copy(alpha = 0.09f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = if (empCanEdit) Icons.Default.LockOpen else Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (empCanEdit) GreenEmerald else AmberWarning,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (empCanEdit) {
                                            t("مسموح للموظف بتعديل مرتبه", "Employee Permitted to Edit Salary", isAr)
                                        } else {
                                            t("تعديل المرتب مقفل على الموظف", "Salary Edit Locked for Employee", isAr)
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (empCanEdit) GreenEmerald else AmberWarning
                                    )
                                    Text(
                                        text = t(
                                            "فعّل هذا الزر للسماح لـ ${targetEmployee.name} بتعديل راتبه على جهازه، أو أغلقه لمنع التعديل.",
                                            "Toggle to allow or lock ${targetEmployee.name} from editing their own salary.",
                                            isAr
                                        ),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = empCanEdit,
                                onCheckedChange = { allowed ->
                                    viewModel.setEmployeeSalaryEditPermission(targetEmployee, allowed) { res ->
                                        res.fold(
                                            onSuccess = {
                                                Toast.makeText(
                                                    context,
                                                    if (allowed) t("تم السماح بالتعديل للموظف", "Editing enabled", isAr)
                                                    else t("تم قفل التعديل عن الموظف", "Editing locked", isAr),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            onFailure = { err ->
                                                Toast.makeText(context, err.localizedMessage ?: "Error", Toast.LENGTH_LONG).show()
                                            }
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("salary_screen_emp_perm_switch")
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isLocked) RedCrimson.copy(alpha = 0.08f) else GreenEmerald.copy(alpha = 0.08f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = if (isLocked) RedCrimson else GreenEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = when {
                                        isAdminLockedForEmployee -> t("تعديل المرتب مقفل من الأدمن", "Salary Edit Locked by Admin", isAr)
                                        isEmployeeMode && employeeCanEditSalary -> t("الأدمن سمح لك بتعديل مرتبك", "Admin Permitted Salary Edits", isAr)
                                        isLocked -> t("الإعدادات محمية ومقفلة", "Settings Locked", isAr)
                                        else -> t("وضع التعديل مفتوح", "Editing Enabled", isAr)
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLocked) RedCrimson else GreenEmerald
                                )
                                Text(
                                    text = when {
                                        isAdminLockedForEmployee -> t(
                                            "لا يمكنك تعديل المرتب الآن. اطلب من الأدمن تفعيل صلاحية التعديل لك.",
                                            "Ask Admin to allow salary editing on your account.",
                                            isAr
                                        )
                                        else -> t("احمِ إعدادات المرتب من التعديل غير المقصود في أي وقت", "Protect salary rules from accidental edits", isAr)
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!isAdminLockedForEmployee) {
                            Switch(
                                checked = profile.settingsLocked,
                                onCheckedChange = { viewModel.toggleSettingsLock(it) }
                            )
                        }
                    }
                }
            }

            // Live Hourly Rate & Allowances Preview Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(NavyDark, NavyPrimary, NavyLight)))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = t("ملخص المرتب وسعر الساعة", "Salary & Hourly Rate Preview", isAr),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFA5B4FC)
                            )
                            Text(
                                text = "${t("البدلات:", "Allowances:", isAr)} ${formatEgp(liveTotalAllowances, isAr, 0)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GreenEmerald
                            )
                        }
                        Text(
                            text = "${t("سعر ساعة العمل:", "Hourly Rate:", isAr)} ${String.format(Locale.US, "%.3f", liveHourlyRate)} ${if (isAr) "ج.م" else "EGP"}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                        Text(
                            text = "= ${formatEgp(liveBasic, isAr, 0)} ÷ ${liveMonthlyHours.toInt()} ${t("ساعة", "hrs", isAr)}",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MiniRateBadge(t("السهرة (3س+وجبة)", "Night (3h+Meal)", isAr), formatEgp(liveNightShiftValue, isAr), Modifier.weight(1f))
                            Spacer(modifier = Modifier.width(6.dp))
                            MiniRateBadge(t("السبت (16س+وجبة)", "Sat (16h+Meal)", isAr), formatEgp(liveSatValue, isAr), Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MiniRateBadge(t("سبت+سهرة (22س)", "Sat+Night (22h)", isAr), formatEgp(liveSatNightValue, isAr), Modifier.weight(1f))
                            Spacer(modifier = Modifier.width(6.dp))
                            MiniRateBadge(t("بيات (25.5س/بدون وجبة)", "Overnight (25.5h)", isAr), formatEgp(liveOvernightValue, isAr), Modifier.weight(1f))
                        }
                    }
                }
            }

            // Section 1: Master Salary Inputs for Selected Employee
            item {
                SectionCard(title = t("1. البيانات الأساسية والبدلات الشهرية", "1. Basic Salary & Fixed Allowances", isAr)) {
                    NumericInput(t("الراتب الأساسي (Basic Salary)", "Basic Salary", isAr), basicSalary, { basicSalary = it }, enabled = !isLocked, testTag = "basic_salary_input")
                    NumericInput(t("التأمين الاجتماعي (Social Insurance)", "Social Insurance", isAr), socialInsurance, { socialInsurance = it }, enabled = !isLocked, testTag = "social_insurance_input")
                    NumericInput(t("البدلات الثابتة (Fixed Allowances)", "Fixed Allowances", isAr), fixedAllowances, { fixedAllowances = it }, enabled = !isLocked)
                    NumericInput(t("بدل العمل (Work Allowance)", "Work Allowance", isAr), workAllowance, { workAllowance = it }, enabled = !isLocked)
                    NumericInput(t("بدل الوجبة الثابت (Meal Allowance)", "Fixed Meal Allowance", isAr), mealAllowance, { mealAllowance = it }, enabled = !isLocked)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isMealExempt, onCheckedChange = { if (!isLocked) isMealExempt = it }, enabled = !isLocked)
                        Text(t("إعفاء بدل الوجبة الثابت من الضريبة", "Exempt fixed meal allowance from tax", isAr), fontSize = 12.sp)
                    }
                    NumericInput(t("البدل الخاص (Special Allowance)", "Special Allowance", isAr), specialAllowance, { specialAllowance = it }, enabled = !isLocked)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isSpecialExempt, onCheckedChange = { if (!isLocked) isSpecialExempt = it }, enabled = !isLocked)
                        Text(t("إعفاء البدل الخاص من الضريبة", "Exempt special allowance from tax", isAr), fontSize = 12.sp)
                    }
                    NumericInput(t("حافز الحضور (Attendance Bonus)", "Attendance Bonus", isAr), attendanceBonus, { attendanceBonus = it }, enabled = !isLocked)
                    NumericInput(t("مستحقات ثابتة أخرى (Other Fixed Earnings)", "Other Fixed Earnings", isAr), otherFixedEarnings, { otherFixedEarnings = it }, enabled = !isLocked)
                    NumericInput(t("خصومات أخرى (Other Deductions)", "Other Deductions", isAr), otherDeductions, { otherDeductions = it }, enabled = !isLocked)
                    NumericInput(t("ساعات العمل الشهرية (افتراضياً 240)", "Monthly Working Hours (default 240)", isAr), monthlyWorkingHours, { monthlyWorkingHours = it }, enabled = !isLocked)
                }
            }

            // Section 2: Configurable Overtime & Night Shift Rules
            item {
                SectionCard(title = t("2. قواعد السهرات والسبت والبيات والإجازات", "2. Night Shift, Weekend & Holiday Rules", isAr)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericInput(t("ساعات السهرة", "Night Shift Hrs", isAr), nightShiftHours, { nightShiftHours = it }, enabled = !isLocked, modifier = Modifier.weight(1f))
                        NumericInput(t("بدل الوجبة (ج.م)", "Meal Allowance", isAr), overtimeMealAmount, { overtimeMealAmount = it }, enabled = !isLocked, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(
                        value = nightShiftMultipliers,
                        onValueChange = { nightShiftMultipliers = it },
                        label = { Text(t("معاملات ساعات السهرة (مفصولة بفاصلة)", "Night Shift Multipliers (comma-sep)", isAr)) },
                        placeholder = { Text("1.70,1.35,1.35") },
                        enabled = !isLocked,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericInput(t("ساعات السبت العادي", "Saturday Hrs", isAr), saturdayHours, { saturdayHours = it }, enabled = !isLocked, modifier = Modifier.weight(1f))
                        NumericInput(t("ساعات السبت+سهرة", "Sat+Night Hrs", isAr), saturdayNightHours, { saturdayNightHours = it }, enabled = !isLocked, modifier = Modifier.weight(1f))
                    }
                    NumericInput(t("ساعات البيات (بدون وجبة)", "Overnight Hrs (No Meal)", isAr), overnightHours, { overnightHours = it }, enabled = !isLocked)

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(t("قاعدة عمل يوم الجمعة (يحددها المستخدم):", "Friday Work Calculation Rule:", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    SpecialDayRuleSelector(
                        mode = fridayMode,
                        hours = fridayHours,
                        multiplier = fridayMultiplier,
                        includeMeal = fridayIncludeMeal,
                        enabled = !isLocked,
                        isAr = isAr,
                        onModeChange = { fridayMode = it },
                        onHoursChange = { fridayHours = it },
                        onMultiplierChange = { fridayMultiplier = it },
                        onMealChange = { fridayIncludeMeal = it }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(t("قاعدة العمل في الإجازات الرسمية والمصنع:", "Official / Factory Holiday Work Rule:", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    SpecialDayRuleSelector(
                        mode = holidayMode,
                        hours = holidayHours,
                        multiplier = holidayMultiplier,
                        includeMeal = holidayIncludeMeal,
                        enabled = !isLocked,
                        isAr = isAr,
                        onModeChange = { holidayMode = it },
                        onHoursChange = { holidayHours = it },
                        onMultiplierChange = { holidayMultiplier = it },
                        onMealChange = { holidayIncludeMeal = it }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    NumericInput(
                        label = t(
                            "نسبة خصم الإجازة المرضية من اليوم الأساسي (% افتراضي 75)",
                            "Sick Leave Daily Basic Deduction Rate (% default 75)",
                            isAr
                        ),
                        value = sickLeaveRatePercent,
                        onValueChange = { sickLeaveRatePercent = it },
                        enabled = !isLocked,
                        testTag = "sick_leave_rate_input"
                    )
                    Text(
                        text = t(
                            "تُطبق نسبة الخصم على أيام العمل الفعلية فقط مع استبعاد الجمعة والسبت والعطلات الرسمية المؤكدة.",
                            "Applied strictly to working days; Friday/Saturday and Confirmed Official Holidays are excluded.",
                            isAr
                        ),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Section 3: Egyptian Tax Law Settings
            item {
                SectionCard(title = t("3. إعدادات الضرائب المصرية والشرائح", "3. Egyptian Payroll Tax Settings", isAr)) {
                    Text(t("السنة الضريبية / القانون المطبق:", "Tax Law Year:", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        val years = listOf(2025 to "2024-2026 (ق7)", 2023 to "2023 (ق30)", EgyptianTaxEngine.TAX_YEAR_CUSTOM to t("مخصص", "Custom", isAr))
                        years.forEach { (yr, label) ->
                            FilterChip(
                                selected = taxYear == yr,
                                onClick = {
                                    if (!isLocked) {
                                        taxYear = yr
                                        if (yr != EgyptianTaxEngine.TAX_YEAR_CUSTOM) {
                                            personalExemption = EgyptianTaxEngine.getDefaultPersonalExemption(yr).toInt().toString()
                                        }
                                    }
                                },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                    NumericInput(t("الإعفاء الشخصي السنوي (ج.م)", "Annual Personal Exemption (EGP)", isAr), personalExemption, { personalExemption = it }, enabled = !isLocked)

                    if (taxYear == EgyptianTaxEngine.TAX_YEAR_CUSTOM) {
                        OutlinedButton(
                            onClick = { if (!isLocked) showCustomTaxDialog = true },
                            enabled = !isLocked,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(t("تعديل الشرائح الضريبية المخصصة", "Edit Custom Tax Brackets", isAr))
                        }
                    }
                }
            }

            // Save Master Settings
            item {
                Button(
                    onClick = { saveAllSettings() },
                    enabled = !isLocked,
                    colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_salary_settings_btn")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (targetEmployee != null) {
                            t("حفظ مرتب وبدلات ${targetEmployee.name}", "Save ${targetEmployee.name}'s Salary", isAr)
                        } else {
                            t("حفظ إعدادات المرتب الافتراضية", "Save Default Salary Settings", isAr)
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            // Monthly Historical Snapshot Freeze
            item {
                val isSnapFinalized = currentSnapshot?.isFinalized ?: false
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${t("تثبيت إعدادات شهر", "Freeze Settings Snapshot for", isAr)} $selectedMonth",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = t("يحفظ نسخة تاريخية لهذا الشهر للموظف المحدد حتى لا يتأثر بأي تعديلات مستقبلية", "Preserves historical rates for this month against future edits", isAr),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isSnapFinalized,
                            enabled = !isLocked,
                            onCheckedChange = { viewModel.toggleMonthFinalized(selectedMonth, it) }
                        )
                    }
                }
            }

            // Custom Salary Items CRUD
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${t("4. بنود المرتب المخصصة", "4. Custom Salary Items", isAr)} (${customItems.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            if (!isLocked) {
                                editingItem = null
                                showAddEditItemDialog = true
                            }
                        },
                        enabled = !isLocked,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("add_salary_item_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("إضافة بند", "Add Item", isAr), fontSize = 12.sp)
                    }
                }
            }

            if (customItems.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = t("لا توجد بنود مخصصة مضافة. اضغط \"إضافة بند\" لإضافة مكافآت أو بدلات خاصة أو خصومات لهذا الموظف أو للجميع.", "No custom salary items yet. Tap Add Item to add bonuses, allowances, or deductions.", isAr),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(customItems, key = { it.id }) { item ->
                    val ownerEmp = allEmployees.find { it.id == item.employeeId }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.name, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (item.isDeduction) t("خصم", "Deduction", isAr) else t("استحقاق", "Earning", isAr),
                                        fontSize = 10.sp,
                                        color = if (item.isDeduction) RedCrimson else GreenEmerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${item.amount} (${item.calculationMethod}) • ${if (item.isFixed) t("ثابت", "Fixed", isAr) else t("متغير", "Variable", isAr)} • ${if (item.isTaxable) t("خاضع للضريبة", "Taxable", isAr) else t("معفى", "Exempt", isAr)}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (ownerEmp != null) {
                                        t("خاص بالموظف: ${ownerEmp.name}", "Employee: ${ownerEmp.name}", isAr)
                                    } else {
                                        t("ينطبق على جميع الموظفين", "Applies to all employees", isAr)
                                    },
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (item.monthScope.isNotBlank()) {
                                    Text("${t("لشهر:", "Month:", isAr)} ${item.monthScope}", fontSize = 10.sp, color = PurpleAccent)
                                }
                            }
                            if (!isLocked) {
                                Row {
                                    IconButton(onClick = {
                                        editingItem = item
                                        showAddEditItemDialog = true
                                    }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { viewModel.deleteSalaryItem(item) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = RedCrimson, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddEditItemDialog) {
        AddEditSalaryItemDialog(
            existing = editingItem,
            defaultMonth = selectedMonth,
            currentTargetEmployeeId = targetId,
            currentTargetEmployeeName = targetEmployee?.name,
            isAr = isAr,
            onDismiss = { showAddEditItemDialog = false },
            onSave = { item ->
                viewModel.saveSalaryItem(item) {
                    showAddEditItemDialog = false
                }
            }
        )
    }

    if (showCustomTaxDialog) {
        EditCustomTaxBracketsDialog(
            initialJson = customBracketsJson,
            isAr = isAr,
            onDismiss = { showCustomTaxDialog = false },
            onSave = { json ->
                customBracketsJson = json
                showCustomTaxDialog = false
            }
        )
    }
}

@Composable
private fun MiniRateBadge(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .padding(8.dp)
    ) {
        Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = GreenEmerald)
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun NumericInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    )
}

@Composable
private fun SpecialDayRuleSelector(
    mode: String,
    hours: String,
    multiplier: String,
    includeMeal: Boolean,
    enabled: Boolean,
    isAr: Boolean,
    onModeChange: (String) -> Unit,
    onHoursChange: (String) -> Unit,
    onMultiplierChange: (String) -> Unit,
    onMealChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val modes = listOf(
                "HOURS_MULTIPLIER" to t("ساعات×معامل", "Hrs×Mult", isAr),
                "FIXED_HOURS" to t("ساعات ثابتة", "Fixed Hrs", isAr),
                "DAY_MULTIPLE" to t("مضاعف يوم", "Day Mult", isAr)
            )
            modes.forEach { (key, lbl) ->
                FilterChip(
                    selected = mode == key,
                    onClick = { if (enabled) onModeChange(key) },
                    label = { Text(lbl, fontSize = 10.sp) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumericInput(t("عدد الساعات", "Hours", isAr), hours, onHoursChange, enabled, Modifier.weight(1f))
            if (mode != "FIXED_HOURS") {
                NumericInput(t("المعامل المالي", "Multiplier", isAr), multiplier, onMultiplierChange, enabled, Modifier.weight(1f))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = includeMeal, onCheckedChange = { if (enabled) onMealChange(it) }, enabled = enabled)
            Text(t("إضافة بدل وجبة لهذا اليوم", "Include meal allowance", isAr), fontSize = 11.sp)
        }
    }
}

@Composable
private fun AddEditSalaryItemDialog(
    existing: SalaryItemEntity?,
    defaultMonth: String,
    currentTargetEmployeeId: Long,
    currentTargetEmployeeName: String?,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSave: (SalaryItemEntity) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var amount by remember { mutableStateOf(existing?.amount?.toString() ?: "") }
    var isFixed by remember { mutableStateOf(existing?.isFixed ?: true) }
    var isTaxable by remember { mutableStateOf(existing?.isTaxable ?: true) }
    var isInsurable by remember { mutableStateOf(existing?.isInsurable ?: false) }
    var category by remember { mutableStateOf(existing?.category ?: "EARNING") }
    var calcMethod by remember { mutableStateOf(existing?.calculationMethod ?: "FIXED_AMOUNT") }
    var onlyCurrentMonth by remember { mutableStateOf(existing?.monthScope?.isNotBlank() ?: false) }
    var monthScope by remember { mutableStateOf(existing?.monthScope?.ifBlank { defaultMonth } ?: defaultMonth) }
    var onlyThisEmployee by remember {
        mutableStateOf(
            if (existing != null) existing.employeeId > 0L else currentTargetEmployeeId > 0L
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) t("إضافة بند مرتب", "Add Salary Item", isAr) else t("تعديل البند", "Edit Item", isAr), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(t("اسم البند", "Item Name", isAr)) }, modifier = Modifier.fillMaxWidth())
                NumericInput(t("القيمة", "Amount / Rate", isAr), amount, { amount = it }, true)

                if (currentTargetEmployeeId > 0L) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = onlyThisEmployee, onCheckedChange = { onlyThisEmployee = it })
                        Text(
                            text = t(
                                "مخصص لـ ${currentTargetEmployeeName ?: "هذا الموظف"} فقط",
                                "Only for ${currentTargetEmployeeName ?: "this employee"}",
                                isAr
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                Text(t("التصنيف:", "Category:", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("EARNING" to t("بدل", "Allowance", isAr), "BONUS" to t("مكافأة", "Bonus", isAr), "PRIOR_DUES" to t("متأخرات", "Prior Dues", isAr), "DEDUCTION" to t("خصم", "Deduct", isAr)).forEach { (k, l) ->
                        FilterChip(selected = category == k, onClick = { category = k }, label = { Text(l, fontSize = 10.sp) })
                    }
                }

                Text(t("طريقة الاحتساب:", "Calculation Method:", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("FIXED_AMOUNT" to t("مبلغ ثابت", "Fixed", isAr), "PERCENT_OF_BASIC" to t("% أساسي", "% Basic", isAr), "PER_ATTENDED_DAY" to t("لليوم", "Per Day", isAr)).forEach { (k, l) ->
                        FilterChip(selected = calcMethod == k, onClick = { calcMethod = k }, label = { Text(l, fontSize = 10.sp) })
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isFixed, onCheckedChange = { isFixed = it })
                    Text(t("بند ثابت شهرياً", "Fixed item", isAr), fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isTaxable, onCheckedChange = { isTaxable = it })
                    Text(t("خاضع للضريبة", "Taxable", isAr), fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isInsurable, onCheckedChange = { isInsurable = it })
                    Text(t("يدخل في حساب التأمين", "Included in Insurance", isAr), fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = onlyCurrentMonth, onCheckedChange = { onlyCurrentMonth = it })
                    Text(t("مرتبط بشهر محدد فقط", "Specific month only", isAr), fontSize = 12.sp)
                }
                if (onlyCurrentMonth) {
                    OutlinedTextField(value = monthScope, onValueChange = { monthScope = it }, label = { Text("YYYY-MM") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amount.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank()) {
                        val resolvedEmpId = when {
                            onlyThisEmployee && currentTargetEmployeeId > 0L -> currentTargetEmployeeId
                            onlyThisEmployee && existing != null && existing.employeeId > 0L -> existing.employeeId
                            else -> 0L
                        }
                        onSave(
                            SalaryItemEntity(
                                id = existing?.id ?: 0L,
                                employeeId = resolvedEmpId,
                                name = name.trim(),
                                amount = amt,
                                isFixed = isFixed,
                                isTaxable = isTaxable,
                                isInsurable = isInsurable,
                                isDeduction = category == "DEDUCTION",
                                category = category,
                                calculationMethod = calcMethod,
                                monthScope = if (onlyCurrentMonth) monthScope.trim() else "",
                                isEnabled = true
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(t("حفظ البند", "Save Item", isAr))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(t("إلغاء", "Cancel", isAr)) }
        }
    )
}

@Composable
private fun EditCustomTaxBracketsDialog(
    initialJson: String,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var rules by remember { mutableStateOf(EgyptianTaxEngine.parseBrackets(initialJson)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("تعديل الشرائح الضريبية المخصصة", "Edit Custom Tax Brackets", isAr), fontWeight = FontWeight.Bold, fontSize = 15.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rules.forEachIndexed { idx, rule ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = rule.fromAmount.toLong().toString(),
                            onValueChange = { v ->
                                rules = rules.toMutableList().also { list -> list[idx] = rule.copy(fromAmount = v.toDoubleOrNull() ?: 0.0) }
                            },
                            label = { Text(t("من", "From", isAr), fontSize = 10.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = rule.toAmount?.toLong()?.toString() ?: "",
                            onValueChange = { v ->
                                rules = rules.toMutableList().also { list -> list[idx] = rule.copy(toAmount = v.toDoubleOrNull()) }
                            },
                            label = { Text(t("إلى", "To", isAr), fontSize = 10.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = (rule.rate * 100).toString(),
                            onValueChange = { v ->
                                rules = rules.toMutableList().also { list -> list[idx] = rule.copy(rate = (v.toDoubleOrNull() ?: 0.0) / 100.0) }
                            },
                            label = { Text("%", fontSize = 10.sp) },
                            modifier = Modifier.weight(0.7f),
                            singleLine = true
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(EgyptianTaxEngine.serializeBrackets(rules)) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) { Text(t("حفظ الشرائح", "Save Brackets", isAr)) }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text(t("إلغاء", "Cancel", isAr)) } }
    )
}

private fun formatField(valDouble: Double, defaultIfZero: Double = 0.0): String {
    val v = if (valDouble == 0.0 && defaultIfZero != 0.0) defaultIfZero else valDouble
    return if (v == 0.0) "" else if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.2f", v)
}

private fun parseDecimalOrNull(raw: String): Double? {
    val normalized = buildString(raw.length) {
        for (ch in raw.trim()) {
            when (ch) {
                in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                '٫', ',' -> append('.')
                else -> append(ch)
            }
        }
    }
    return normalized.toDoubleOrNull()
}
