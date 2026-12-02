package com.example.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Holiday
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedCrimson
import java.util.Calendar

@Composable
fun ManageHolidaysDialog(
    holidays: List<Holiday>,
    weeklyRestDays: Set<Int>,
    standardCheckOutTime: String,
    onDismiss: () -> Unit,
    onUpdateRestDays: (Set<Int>) -> Unit,
    onUpdateStandardCheckOut: (String) -> Unit,
    onAddHoliday: (String, String) -> Unit,
    onDeleteHoliday: (Holiday) -> Unit
) {
    var checkOutTimeText by remember { mutableStateOf(standardCheckOutTime) }
    var newHolidayDate by remember { mutableStateOf("") }
    var newHolidayName by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // 1=Sunday, 2=Monday, 3=Tuesday, 4=Wednesday, 5=Thursday, 6=Friday, 7=Saturday
    val daysOfWeek = listOf(
        Pair(Calendar.FRIDAY, "الجمعة"),
        Pair(Calendar.SATURDAY, "السبت"),
        Pair(Calendar.SUNDAY, "الأحد"),
        Pair(Calendar.MONDAY, "الإثنين"),
        Pair(Calendar.TUESDAY, "الثلاثاء"),
        Pair(Calendar.WEDNESDAY, "الأربعاء"),
        Pair(Calendar.THURSDAY, "الخميس")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "نظام الإضافي والسهر التلقائي ومواعيد الدوام",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Weekly Rest Days
                Text(
                    text = "1. أيام الراحة الأسبوعية (يُحسب الحضور فيها تلقائياً كـ OT):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    daysOfWeek.take(4).forEach { (calDay, name) ->
                        val isSelected = weeklyRestDays.contains(calDay)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val updated = if (isSelected) weeklyRestDays - calDay else weeklyRestDays + calDay
                                onUpdateRestDays(updated)
                            },
                            label = { Text(name, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NavyPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    daysOfWeek.drop(4).forEach { (calDay, name) ->
                        val isSelected = weeklyRestDays.contains(calDay)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val updated = if (isSelected) weeklyRestDays - calDay else weeklyRestDays + calDay
                                onUpdateRestDays(updated)
                            },
                            label = { Text(name, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NavyPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // 2. Standard Check-out Time
                Text(
                    text = "2. موعد الانصراف الطبيعي (أي انصراف بعده يُحسب تلقائياً يوم سهر O):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = checkOutTimeText,
                        onValueChange = {
                            checkOutTimeText = it
                            onUpdateStandardCheckOut(it.trim())
                        },
                        label = { Text("موعد الانصراف (HH:mm)") },
                        placeholder = { Text("17:00") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("standard_checkout_input"),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // 3. Official & Exceptional Holidays
                Text(
                    text = "3. الإجازات الاستثنائية والرسمية (حضورها يُحسب تلقائياً OT):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newHolidayDate,
                        onValueChange = { newHolidayDate = it },
                        label = { Text("التاريخ YYYY-MM-DD") },
                        modifier = Modifier.weight(1.2f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newHolidayName,
                        onValueChange = { newHolidayName = it },
                        label = { Text("المناسبة") },
                        placeholder = { Text("اليوم الوطني") },
                        modifier = Modifier.weight(1.3f),
                        singleLine = true
                    )
                    IconButton(
                        onClick = {
                            if (newHolidayDate.isBlank() || newHolidayName.isBlank()) {
                                errorMsg = "أدخل التاريخ واسم الإجازة"
                                return@IconButton
                            }
                            onAddHoliday(newHolidayDate.trim(), newHolidayName.trim())
                            newHolidayDate = ""
                            newHolidayName = ""
                            errorMsg = null
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "إضافة", tint = NavyPrimary)
                    }
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, color = RedCrimson, fontSize = 11.sp)
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (holidays.isEmpty()) {
                        item {
                            Text("لا توجد إجازات رسمية مضافة حالياً.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        items(holidays, key = { it.id }) { h ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(imageVector = Icons.Default.Event, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val datePart = if (h.isMultiDay()) "${h.date}→${h.effectiveEndDate()}" else h.date
                                        val statusTxt = if (h.isConfirmed()) "مؤكدة" else "متوقعة"
                                        Text("$datePart - ${h.name} ($statusTxt)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    IconButton(onClick = { onDeleteHoliday(h) }, modifier = Modifier.size(32.dp)) {
                                        Icon(imageVector = Icons.Default.Delete, contentDescription = "حذف", tint = RedCrimson, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
            ) {
                Text("تم وحفظ الإعدادات")
            }
        }
    )
}
