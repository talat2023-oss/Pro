package com.example.ui.calendar

import android.app.TimePickerDialog
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.leaves.ShinshinExitPermissionRenderer
import com.example.data.leaves.ShinshinFormHelper
import com.example.data.model.ShinshinExitPermissionCalibration
import com.example.data.model.ShinshinExitPermissionData
import com.example.data.repository.AttendanceRepository
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private fun openExitTimePicker(
    context: Context,
    currentValue: String,
    fallbackValue: String,
    onPicked: (String) -> Unit
) {
    val parsed = AttendanceRepository.parseTimeMinutes(currentValue)
        ?: AttendanceRepository.parseTimeMinutes(fallbackValue)
        ?: (12 * 60)
    TimePickerDialog(
        context,
        { _, hour, minute ->
            onPicked(String.format(Locale.US, "%02d:%02d", hour, minute))
        },
        (parsed / 60).coerceIn(0, 23),
        (parsed % 60).coerceIn(0, 59),
        false
    ).show()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShinshinExitPermissionDialog(
    initialData: ShinshinExitPermissionData,
    isAr: Boolean,
    calibration: ShinshinExitPermissionCalibration = ShinshinExitPermissionCalibration.default(),
    onUpdateExitTimesAndReason: (timeFrom: String, reason: String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var timeFrom by remember(initialData) { mutableStateOf(initialData.timeFrom.ifBlank { "12:00" }) }
    var timeTo by remember(initialData) { mutableStateOf(initialData.timeTo.ifBlank { "17:00" }) }
    var reason by remember(initialData) {
        mutableStateOf(initialData.reason.ifBlank { "إذن خروج نصف يوم" })
    }

    val liveData = remember(initialData, timeFrom, timeTo, reason) {
        initialData.copy(
            timeFrom = timeFrom,
            timeTo = timeTo,
            reason = reason.ifBlank { "إذن خروج نصف يوم" }
        )
    }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val previewBitmap by produceState<Bitmap?>(initialValue = null, liveData, calibration) {
        value = withContext(Dispatchers.IO) {
            ShinshinExitPermissionRenderer.renderPreviewBitmap(
                context = context,
                data = liveData,
                calibration = calibration
            )
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val res = ShinshinExitPermissionRenderer.writePdfToUri(context, uri, liveData, calibration)
                withContext(Dispatchers.Main) {
                    res.fold(
                        onSuccess = {
                            Toast.makeText(
                                context,
                                t("تم حفظ إذن الخروج بصيغة PDF", "Exit Permission saved as PDF", isAr),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "PDF Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 16.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = t("نموذج إذن خروج نصف يوم SHINSHIN", "SHINSHIN Exit / Late Permission", isAr),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = NavyPrimary
                        )
                        Text(
                            text = "${liveData.employeeName} (${liveData.employeeCode}) • ${ShinshinFormHelper.formatDmySlash(liveData.date)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = t("إغلاق", "Close", isAr))
                    }
                }

                // Inline quick editors for Time From / Time To / Reason
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = timeFrom,
                        onValueChange = {
                            timeFrom = it
                            onUpdateExitTimesAndReason(it, reason)
                        },
                        label = { Text(t("الوقت من", "Time From", isAr), fontSize = 11.sp) },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    openExitTimePicker(context, timeFrom, "12:00") { picked ->
                                        timeFrom = picked
                                        onUpdateExitTimesAndReason(picked, reason)
                                    }
                                },
                                modifier = Modifier.testTag("exit_perm_from_picker")
                            ) {
                                Icon(Icons.Default.AccessTime, contentDescription = t("اختر وقت الخروج", "Pick exit time", isAr))
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("exit_perm_from_input")
                    )
                    OutlinedTextField(
                        value = timeTo,
                        onValueChange = { timeTo = it },
                        label = { Text(t("إلى", "To", isAr), fontSize = 11.sp) },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    openExitTimePicker(context, timeTo, "17:00") { picked ->
                                        timeTo = picked
                                    }
                                },
                                modifier = Modifier.testTag("exit_perm_to_picker")
                            ) {
                                Icon(Icons.Default.AccessTime, contentDescription = t("اختر وقت النهاية", "Pick end time", isAr))
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("exit_perm_to_input")
                    )
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it
                        onUpdateExitTimesAndReason(timeFrom, it)
                    },
                    label = { Text(t("سبب الإذن", "Permission Reason", isAr), fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("exit_perm_reason_input")
                )

                // Zoom Controls Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                zoomScale = (zoomScale - 0.35f).coerceAtLeast(1f)
                                if (zoomScale <= 1.05f) {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = t("تصغير", "Zoom out", isAr))
                        }
                        Text(
                            text = "${(zoomScale * 100).toInt()}%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { zoomScale = (zoomScale + 0.35f).coerceAtMost(3f) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = t("تكبير", "Zoom in", isAr))
                        }
                    }
                    if (zoomScale > 1f) {
                        TextButton(onClick = { zoomScale = 1f; offsetX = 0f; offsetY = 0f }) {
                            Text("100%", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Live Preview over exact official template
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFE5E7EB))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextZoom = (zoomScale * zoom).coerceIn(1f, 3f)
                                zoomScale = nextZoom
                                if (nextZoom > 1f) {
                                    offsetX = (offsetX + pan.x).coerceIn(-650f, 650f)
                                    offsetY = (offsetY + pan.y).coerceIn(-900f, 900f)
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = t("نموذج إذن خروج SHINSHIN", "SHINSHIN Exit Permission Form", isAr),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = offsetX
                                    translationY = offsetY
                                }
                        )
                    } else {
                        Text(
                            text = t("جاري تجهيز نموذج إذن الخروج...", "Rendering Exit Permission...", isAr),
                            fontSize = 13.sp,
                            color = Color.DarkGray
                        )
                    }
                }

                // Action Buttons Row (Print A4 & Download PDF)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val jobName = "SHINSHIN_Exit_${liveData.employeeCode}_${liveData.date}"
                            ShinshinExitPermissionRenderer.printForm(context, liveData, calibration, jobName)
                                .onFailure { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Print error", Toast.LENGTH_LONG).show()
                                }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("exit_permission_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("طباعة A4", "Print A4", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val defaultName = "SHINSHIN_Exit_${liveData.employeeCode}_${liveData.date}.pdf"
                            runCatching { pdfExportLauncher.launch(defaultName) }.onFailure { err ->
                                Toast.makeText(context, err.localizedMessage ?: "PDF Error", Toast.LENGTH_LONG).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RedCrimson, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("exit_permission_download_pdf_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("تحميل PDF", "Save PDF", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
