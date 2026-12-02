package com.example.ui.employees

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.cloud.CloudAuthCrypto
import com.example.data.leaves.LeaveImageHelper
import com.example.data.model.Employee
import com.example.ui.components.EmployeeAvatar
import com.example.ui.theme.LocalAppLocale
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.t
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditEmployeeDialog(
    employee: Employee? = null,
    onDismiss: () -> Unit,
    onSave: (Employee) -> Unit
) {
    val isEdit = employee != null
    val context = LocalContext.current
    val isAr = LocalAppLocale.current.isArabic
    val coroutineScope = rememberCoroutineScope()

    var code by remember { mutableStateOf(employee?.code ?: "") }
    var name by remember { mutableStateOf(employee?.name ?: "") }
    var department by remember { mutableStateOf(employee?.department ?: "") }
    var section by remember { mutableStateOf(employee?.section ?: "") }
    var jobTitle by remember { mutableStateOf(employee?.jobTitle ?: "") }
    var phone by remember { mutableStateOf(employee?.phone ?: "") }
    var nationalId by remember { mutableStateOf(employee?.nationalId ?: "") }
    var hireDate by remember { mutableStateOf(employee?.hireDate ?: "") }
    var baseSalary by remember { mutableStateOf(if (employee != null && employee.baseSalary > 0) employee.baseSalary.toString() else "") }
    var overtimeRate by remember { mutableStateOf(if (employee != null && employee.hourlyOvertimeRate > 0) employee.hourlyOvertimeRate.toString() else "") }
    var nightShiftRate by remember { mutableStateOf(if (employee != null && employee.hourlyNightShiftRate > 0) employee.hourlyNightShiftRate.toString() else "") }
    var isActive by remember { mutableStateOf(employee?.isActive ?: true) }
    var notes by remember { mutableStateOf(employee?.notes ?: "") }
    var photoBase64 by remember(employee?.id, employee?.code) { mutableStateOf(employee?.photoBase64 ?: "") }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    val handlePhotoUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            isProcessingPhoto = true
            coroutineScope.launch {
                val result = LeaveImageHelper.compressAvatarUriToBase64(context, uri)
                isProcessingPhoto = false
                result.fold(
                    onSuccess = { encoded -> photoBase64 = encoded },
                    onFailure = { err ->
                        Toast.makeText(
                            context,
                            err.localizedMessage ?: t("تعذر معالجة الصورة المختارة", "Could not process selected photo", isAr),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handlePhotoUri
    )
    val galleryFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handlePhotoUri
    )
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            if (success) {
                handlePhotoUri(pendingCameraUri)
            }
        }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEdit) t("تعديل بيانات الموظف", "Edit Employee", isAr) else t("إضافة موظف جديد", "Add New Employee", isAr),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Employee Photo Section ("صورة الموظف")
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = t("صورة الموظف", "Employee Photo", isAr),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Box(contentAlignment = Alignment.Center) {
                        EmployeeAvatar(
                            name = name.ifBlank { employee?.name ?: "م" },
                            code = code,
                            photoBase64 = photoBase64,
                            size = 84.dp,
                            borderColor = TealAccent,
                            enablePhotoZoom = photoBase64.isNotBlank(),
                            modifier = Modifier.testTag("emp_dialog_avatar_preview")
                        )
                        if (isProcessingPhoto) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                strokeWidth = 3.dp
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    galleryPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }.onFailure {
                                    runCatching { galleryFallbackLauncher.launch("image/*") }
                                }
                            },
                            enabled = !isProcessingPhoto,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("emp_photo_gallery_btn")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = TealAccent)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (photoBase64.isBlank()) t("من المعرض", "Gallery", isAr)
                                else t("تغيير الصورة", "Change", isAr),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val camUri = LeaveImageHelper.createCameraPhotoUri(context)
                                if (camUri == null) {
                                    Toast.makeText(context, t("تعذر فتح الكاميرا", "Unable to open camera", isAr), Toast.LENGTH_SHORT).show()
                                } else {
                                    pendingCameraUri = camUri
                                    runCatching { cameraLauncher.launch(camUri) }.onFailure {
                                        Toast.makeText(context, t("لا يوجد تطبيق كاميرا متاح", "No camera app available", isAr), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isProcessingPhoto,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("emp_photo_camera_btn")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t("الكاميرا", "Camera", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        if (photoBase64.isNotBlank()) {
                            TextButton(
                                onClick = { photoBase64 = "" },
                                enabled = !isProcessingPhoto,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("emp_photo_delete_btn")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = RedCrimson, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("حذف الصورة", "Delete Photo", isAr), fontSize = 11.sp, color = RedCrimson, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("كود الموظف *") },
                        placeholder = { Text("EMP-101") },
                        supportingText = { Text("يستخدمه الموظف للدخول (كود مخصص غير كود الإدارة)", fontSize = 9.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("emp_code_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم الموظف *") },
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("emp_name_input"),
                        singleLine = true
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text("الإدارة / القسم") },
                        placeholder = { Text("الإنتاج") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = jobTitle,
                        onValueChange = { jobTitle = it },
                        label = { Text("المسمى الوظيفي") },
                        placeholder = { Text("فني تشغيل") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                OutlinedTextField(
                    value = section,
                    onValueChange = { section = it },
                    label = { Text(t("القسم الفرعي / الوردية (اختياري)", "Sub-section / Shift (Optional)", isAr)) },
                    placeholder = { Text(t("مثال: الوردية أ", "e.g. Shift A", isAr)) },
                    modifier = Modifier.fillMaxWidth().testTag("emp_section_input"),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("رقم الهاتف") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = nationalId,
                        onValueChange = { nationalId = it },
                        label = { Text("رقم الهوية / الإقامة") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = baseSalary,
                        onValueChange = { baseSalary = it },
                        label = { Text("الراتب الأساسي") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = hireDate,
                        onValueChange = { hireDate = it },
                        label = { Text("تاريخ التعيين") },
                        placeholder = { Text("YYYY-MM-DD") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = overtimeRate,
                        onValueChange = { overtimeRate = it },
                        label = { Text("أجر ساعة الإضافي") },
                        placeholder = { Text("0.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = nightShiftRate,
                        onValueChange = { nightShiftRate = it },
                        label = { Text("أجر ساعة السهر") },
                        placeholder = { Text("0.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات إضافية") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isActive) "الموظف على رأس العمل (نشط)" else "الموظف غير نشط",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Switch(
                        checked = isActive,
                        onCheckedChange = { isActive = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank() || code.isBlank()) {
                        errorMessage = "يرجى إدخال اسم الموظف وكود الموظف"
                        return@Button
                    }
                    val normalizedCode = CloudAuthCrypto.normalizeEmployeeCode(code)
                    if (normalizedCode == CloudAuthCrypto.ADMIN_CODE) {
                        errorMessage = "هذا الكود محجوز حصرياً للأدمن ولا يمكن منحه لموظف"
                        return@Button
                    }
                    if (!CloudAuthCrypto.isValidEmployeeCodeFormat(normalizedCode)) {
                        errorMessage = "كود الموظف يجب أن يحتوي على حروف إنجليزية أو أرقام أو (- / _) فقط بدون مسافات"
                        return@Button
                    }
                    val updated = Employee(
                        id = employee?.id ?: 0L,
                        code = normalizedCode,
                        name = name.trim(),
                        department = department.trim().ifBlank { "عام" },
                        section = section.trim(),
                        jobTitle = jobTitle.trim().ifBlank { "موظف" },
                        phone = phone.trim(),
                        nationalId = nationalId.trim(),
                        hireDate = hireDate.trim(),
                        baseSalary = baseSalary.toDoubleOrNull() ?: 0.0,
                        hourlyOvertimeRate = overtimeRate.toDoubleOrNull() ?: 0.0,
                        hourlyNightShiftRate = nightShiftRate.toDoubleOrNull() ?: 0.0,
                        isActive = isActive,
                        notes = notes.trim(),
                        photoBase64 = photoBase64,
                        createdAt = employee?.createdAt ?: System.currentTimeMillis()
                    )
                    onSave(updated)
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("save_employee_btn")
            ) {
                Text(if (isEdit) "حفظ التعديلات" else "إضافة الموظف")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("إلغاء")
            }
        }
    )
}
