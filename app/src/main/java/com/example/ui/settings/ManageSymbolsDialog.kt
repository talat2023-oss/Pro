package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AttendanceSymbolItem
import com.example.ui.components.AttendanceBadge
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.t

@Composable
fun ManageSymbolsDialog(
    symbols: List<AttendanceSymbolItem>,
    onDismiss: () -> Unit,
    onSaveSymbol: (oldCode: String?, newSymbol: AttendanceSymbolItem) -> Unit,
    onDeleteSymbol: (String) -> Unit,
    onResetDefaults: () -> Unit
) {
    val isAr = LocalAppLocale.current.isArabic
    var editingSymbol by remember { mutableStateOf<AttendanceSymbolItem?>(null) }
    var isAddingNew by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = t("إدارة وتعديل رموز الحضور والإجازات", "Manage Attendance & Leave Symbols", isAr),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onResetDefaults,
                    modifier = Modifier.testTag("reset_symbols_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = t("استعادة الرموز الافتراضية", "Reset default symbols", isAr),
                        tint = NavyPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = t("الرموز المتاحة (${symbols.size}):", "Available Symbols (${symbols.size}):", isAr),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            isAddingNew = true
                            editingSymbol = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("add_custom_symbol_btn")
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("إضافة رمز جديد", "New Symbol", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = t(
                        "يمكنك تعديل رمز أي إجازة أو غياب أو حضور (الحرف أو الرقم واللون والاسم) وسيتم تحديث السجلات تلقائياً.",
                        "You can rename any leave, absence, or attendance code, color, or title; existing records update automatically.",
                        isAr
                    ),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 14.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(symbols, key = { it.code }) { symbol ->
                        val catLabel = AttendanceSymbolItem.CATEGORY_OPTIONS.find { it.first == symbol.resolveCategory() }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            border = CardDefaults.outlinedCardBorder()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    AttendanceBadge(symbolCode = symbol.code, symbolsList = symbols, size = 28.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "${symbol.displayTitle(isAr)} (${symbol.code})",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (catLabel != null) {
                                            Text(
                                                text = if (isAr) catLabel.second else catLabel.third,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (symbol.descriptionAr.isNotBlank()) {
                                            Text(
                                                text = symbol.descriptionAr,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Row {
                                    IconButton(
                                        onClick = {
                                            editingSymbol = symbol
                                            isAddingNew = false
                                        },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("edit_symbol_btn_${symbol.code}")
                                    ) {
                                        Icon(imageVector = Icons.Default.Edit, contentDescription = t("تعديل", "Edit", isAr), tint = NavyPrimary, modifier = Modifier.size(16.dp))
                                    }
                                    if (symbols.size > 1) {
                                        IconButton(
                                            onClick = { onDeleteSymbol(symbol.code) },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .testTag("delete_symbol_btn_${symbol.code}")
                                        ) {
                                            Icon(imageVector = Icons.Default.Delete, contentDescription = t("حذف", "Delete", isAr), tint = RedCrimson, modifier = Modifier.size(16.dp))
                                        }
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
                Text(t("إغلاق", "Close", isAr))
            }
        }
    )

    // Add / Edit Symbol Dialog
    if (isAddingNew || editingSymbol != null) {
        val originalCode = editingSymbol?.code
        AddEditSymbolSubDialog(
            symbol = editingSymbol,
            existingCodes = symbols.map { it.code }.toSet(),
            isAr = isAr,
            onDismiss = {
                editingSymbol = null
                isAddingNew = false
            },
            onSave = { saved ->
                onSaveSymbol(originalCode, saved)
                editingSymbol = null
                isAddingNew = false
            }
        )
    }
}

@Composable
fun AddEditSymbolSubDialog(
    symbol: AttendanceSymbolItem?,
    existingCodes: Set<String> = emptySet(),
    isAr: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (AttendanceSymbolItem) -> Unit
) {
    val isEdit = symbol != null
    var code by remember(symbol) { mutableStateOf(symbol?.code ?: "") }
    var titleAr by remember(symbol) { mutableStateOf(symbol?.titleAr ?: "") }
    var titleEn by remember(symbol) { mutableStateOf(symbol?.titleEn ?: "") }
    var descriptionAr by remember(symbol) { mutableStateOf(symbol?.descriptionAr ?: "") }
    var selectedColorHex by remember(symbol) { mutableStateOf(symbol?.colorHex ?: "#10B981") }
    var selectedCategory by remember(symbol) {
        mutableStateOf(symbol?.resolveCategory() ?: AttendanceSymbolItem.CAT_CUSTOM_WORK)
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val presetColors = listOf(
        "#10B981", "#EF4444", "#F59E0B", "#3B82F6",
        "#6366F1", "#0D9488", "#EA580C", "#8B5CF6",
        "#EC4899", "#64748B", "#059669", "#DC2626"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEdit) t("تعديل الرمز (${symbol?.code})", "Edit Symbol (${symbol?.code})", isAr)
                else t("إضافة رمز حضور / إجازة جديد", "Add New Attendance / Leave Symbol", isAr),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorMsg != null) {
                    Text(errorMsg!!, color = RedCrimson, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { if (it.length <= 5) code = it.uppercase() },
                    label = { Text(t("الرمز المختصر (حرف أو رقم)", "Symbol Code (char or short text)", isAr)) },
                    placeholder = { Text(t("مثال: 1، غ، م، WFH، M...", "e.g. 1, A, M, WFH...", isAr)) },
                    modifier = Modifier.fillMaxWidth().testTag("symbol_code_input"),
                    singleLine = true
                )

                OutlinedTextField(
                    value = titleAr,
                    onValueChange = { titleAr = it },
                    label = { Text(t("الاسم بالعربية", "Arabic Title", isAr)) },
                    placeholder = { Text(t("مثال: مأمورية خارجية / إجازة بدون راتب", "e.g. Unpaid Leave / Mission", isAr)) },
                    modifier = Modifier.fillMaxWidth().testTag("symbol_title_input"),
                    singleLine = true
                )

                OutlinedTextField(
                    value = titleEn,
                    onValueChange = { titleEn = it },
                    label = { Text(t("الاسم بالإنجليزية (اختياري)", "English Title (Optional)", isAr)) },
                    placeholder = { Text("Mission / Unpaid Leave") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = descriptionAr,
                    onValueChange = { descriptionAr = it },
                    label = { Text(t("الوصف / المعنى", "Description", isAr)) },
                    placeholder = { Text(t("مثال: إجازة خاصة معتمدة من الإدارة", "e.g. Approved leave", isAr)) },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = t("تصنيف الرمز في الحسابات والمرتب:", "Payroll & Leave Behavior:", isAr),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AttendanceSymbolItem.CATEGORY_OPTIONS) { (catKey, labelAr, labelEn) ->
                        val isSel = selectedCategory == catKey
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedCategory = catKey },
                            label = {
                                Text(
                                    text = if (isAr) labelAr else labelEn,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("symbol_cat_$catKey")
                        )
                    }
                }

                Text(t("اختر لون الرمز:", "Symbol Color:", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presetColors) { hex ->
                        val color = try { Color(hex.removePrefix("#").toLong(16) or 0x00000000FF000000) } catch (e: Exception) { Color.Gray }
                        val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(if (isSelected) 3.dp else 1.dp, if (isSelected) Color.White else Color.Transparent, CircleShape)
                                .clickable { selectedColorHex = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanCode = code.trim()
                    if (cleanCode.isBlank() || titleAr.isBlank()) {
                        errorMsg = t("يرجى إدخال الرمز والاسم", "Please enter both code and title", isAr)
                        return@Button
                    }
                    val colliding = existingCodes.any {
                        it.equals(cleanCode, ignoreCase = true) &&
                            (symbol == null || !it.equals(symbol.code, ignoreCase = true))
                    }
                    if (colliding) {
                        errorMsg = t("هذا الرمز ($cleanCode) مستخدم بالفعل لرمز آخر", "Code ($cleanCode) already exists", isAr)
                        return@Button
                    }
                    val item = AttendanceSymbolItem(
                        code = cleanCode,
                        titleAr = titleAr.trim(),
                        titleEn = titleEn.trim().ifBlank { symbol?.titleEn ?: "" },
                        descriptionAr = descriptionAr.trim(),
                        colorHex = selectedColorHex,
                        isSystem = symbol?.isSystem ?: false,
                        sortOrder = symbol?.sortOrder ?: 20,
                        category = selectedCategory
                    )
                    onSave(item)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                modifier = Modifier.testTag("save_symbol_confirm_btn")
            ) {
                Text(if (isEdit) t("حفظ التعديل", "Save Changes", isAr) else t("إضافة الرمز", "Add Symbol", isAr))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(t("إلغاء", "Cancel", isAr))
            }
        }
    )
}
