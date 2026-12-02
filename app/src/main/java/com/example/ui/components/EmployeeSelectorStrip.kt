package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Employee
import com.example.data.model.SalaryProfile
import com.example.data.repository.AttendanceRepository
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.formatEgp
import com.example.ui.theme.t

@Composable
fun EmployeeSalarySelectorStrip(
    employees: List<Employee>,
    allProfiles: List<SalaryProfile>,
    selectedTargetId: Long,
    onSelectTarget: (Long) -> Unit,
    includeDefaultTemplateChip: Boolean = false,
    isAr: Boolean = true,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = t("اختر الموظف لعرض أو تحديد مرتبه:", "Select Employee for Salary & Allowances:", isAr),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            if (includeDefaultTemplateChip) {
                item(key = "template_0") {
                    val isSelected = selectedTargetId == 0L
                    val defaultBasic = allProfiles.find { it.employeeId == 0L }?.basicSalary ?: 0.0
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.surface
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectTarget(0L) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("salary_target_template_chip")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = if (isSelected) Color.White else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = t("مرتبي (الأدمن)", "My Salary (Admin)", isAr),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (defaultBasic > 0) formatEgp(defaultBasic, isAr, 0) else t("القواعد العامة", "Base Rules", isAr),
                                fontSize = 10.sp,
                                color = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(employees, key = { it.id }) { emp ->
                val isSelected = selectedTargetId == emp.id
                val resolved = AttendanceRepository.resolveProfileForEmployee(emp, allProfiles)
                val hasCustom = allProfiles.any { it.employeeId == emp.id }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface
                        )
                        .border(
                            width = 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectTarget(emp.id) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("salary_target_emp_${emp.id}")
                ) {
                    EmployeeAvatar(
                        name = emp.name,
                        code = emp.code,
                        photoBase64 = emp.photoBase64,
                        size = 30.dp,
                        backgroundColor = if (isSelected) Color.White.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        letterColor = if (isSelected) Color.White else MaterialTheme.colorScheme.primary,
                        enablePhotoZoom = false
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = emp.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                        val salaryBadge = if (resolved.basicSalary > 0) {
                            "${formatEgp(resolved.basicSalary, isAr, 0)}${if (hasCustom) " ✓" else ""}"
                        } else {
                            t("غير محدد", "Not Set", isAr)
                        }
                        Text(
                            text = salaryBadge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) GreenEmerald else MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}
