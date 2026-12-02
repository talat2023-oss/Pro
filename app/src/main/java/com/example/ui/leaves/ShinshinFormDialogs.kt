package com.example.ui.leaves

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import com.example.data.leaves.LeaveCalculator
import com.example.data.leaves.ShinshinFormHelper
import com.example.data.leaves.ShinshinFormRenderer
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.LeaveFormArchiveEntity
import com.example.data.model.ShinshinFormCalibration
import com.example.data.model.ShinshinFormSnapshot
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmployeeAvatar
import com.example.ui.theme.BlueInfo
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.TealAccent
import com.example.ui.theme.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShinshinFormPreviewDialog(
    snapshot: ShinshinFormSnapshot,
    calibration: ShinshinFormCalibration,
    isAdmin: Boolean,
    isAr: Boolean,
    archivedPdfFilePath: String = "",
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
    onDismiss: () -> Unit,
    onArchiveClick: (() -> Unit)? = null,
    onOpenCalibration: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val previewBitmap by produceState<Bitmap?>(initialValue = null, snapshot, calibration, symbols) {
        value = withContext(Dispatchers.IO) {
            ShinshinFormRenderer.renderPreviewBitmap(
                context = context,
                snapshot = snapshot,
                calibration = calibration,
                symbols = symbols
            )
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val existingFile = archivedPdfFilePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                val res = if (existingFile != null) {
                    ShinshinFormRenderer.copyFileToUri(context, existingFile, uri)
                } else {
                    ShinshinFormRenderer.writePdfToUri(context, uri, snapshot, calibration, symbols)
                }
                withContext(Dispatchers.Main) {
                    res.fold(
                        onSuccess = {
                            Toast.makeText(
                                context,
                                t("تم حفظ نموذج الإجازة كملف PDF", "SHINSHIN Form saved as PDF", isAr),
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
                .padding(horizontal = 10.dp, vertical = 18.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = t("معاينة نموذج الإجازة الرسمي SHINSHIN", "SHINSHIN Official Leave Form", isAr),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = NavyPrimary
                        )
                        Text(
                            text = "${snapshot.employeeName} (${snapshot.employeeCode}) • ${leaveTypeDisplayLabel(snapshot.leaveType, isAr, symbols)} • ${t("العودة", "Return", isAr)}: ${ShinshinFormHelper.formatDmySlash(snapshot.returnToWorkDate)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = t("إغلاق", "Close", isAr))
                    }
                }

                // Zoom Controls Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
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

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (zoomScale > 1f) {
                            TextButton(onClick = { zoomScale = 1f; offsetX = 0f; offsetY = 0f }) {
                                Text("100%", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (isAdmin && onOpenCalibration != null) {
                            OutlinedButton(
                                onClick = onOpenCalibration,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("open_shinshin_calibration_from_preview")
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t("معايرة", "Calibrate", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Form Image Canvas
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
                            contentDescription = t("نموذج إجازة SHINSHIN", "SHINSHIN Leave Form", isAr),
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
                            text = t("جاري تجهيز النموذج...", "Rendering form...", isAr),
                            fontSize = 13.sp,
                            color = Color.DarkGray
                        )
                    }
                }

                // Action Buttons Row
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val existingFile = archivedPdfFilePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                            val jobName = "SHINSHIN_${snapshot.employeeCode}_${snapshot.startDate}"
                            val res = if (existingFile != null) {
                                ShinshinFormRenderer.printArchivedPdfFile(context, existingFile, jobName)
                            } else {
                                ShinshinFormRenderer.printForm(context, snapshot, calibration, jobName)
                            }
                            res.onFailure { err ->
                                Toast.makeText(context, err.localizedMessage ?: "Print error", Toast.LENGTH_LONG).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("shinshin_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("طباعة A4", "Print A4", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val defaultName = "SHINSHIN_${snapshot.employeeCode}_${snapshot.startDate}.pdf"
                            runCatching { pdfExportLauncher.launch(defaultName) }.onFailure { err ->
                                Toast.makeText(context, err.localizedMessage ?: "PDF Error", Toast.LENGTH_LONG).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RedCrimson, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("shinshin_download_pdf_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(t("تحميل PDF", "Save PDF", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    if (onArchiveClick != null) {
                        Button(
                            onClick = onArchiveClick,
                            colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("shinshin_archive_btn")
                        ) {
                            Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("حفظ بالأرشيف", "Archive", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Admin-only Coordinate Calibration Editor for fine-tuning X/Y & Font Size of any overlay field
 * over the exact official SHINSHIN PNG template. Strictly hidden for non-Admin users.
 */
@Composable
fun ShinshinCalibrationDialog(
    initialCalibration: ShinshinFormCalibration,
    activeSnapshot: ShinshinFormSnapshot?,
    isAr: Boolean,
    onDismiss: () -> Unit,
    onSaveCalibration: (ShinshinFormCalibration) -> Unit,
    onResetDefaultCalibration: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember(initialCalibration) { mutableStateOf(initialCalibration) }
    val allFields = remember(draft) { draft.activeFields() }
    var selectedFieldKey by remember { mutableStateOf(ShinshinFormCalibration.KEY_EMP_NAME) }
    var useSampleData by remember { mutableStateOf(activeSnapshot == null) }

    val previewSnapshot = remember(useSampleData, activeSnapshot) {
        if (useSampleData || activeSnapshot == null) ShinshinFormHelper.sampleSnapshot() else activeSnapshot
    }
    val selectedField = allFields.find { it.key == selectedFieldKey } ?: allFields.first()

    val previewBitmap by produceState<Bitmap?>(initialValue = null, previewSnapshot, draft, selectedFieldKey) {
        value = withContext(Dispatchers.IO) {
            ShinshinFormRenderer.renderPreviewBitmap(
                context = context,
                snapshot = previewSnapshot,
                calibration = draft,
                highlightFieldKey = selectedFieldKey
            )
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
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = t("معايرة مواضع نموذج SHINSHIN (للأدمن)", "SHINSHIN Coordinate Calibration (Admin)", isAr),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = NavyPrimary
                        )
                        Text(
                            text = t(
                                "اختر الحقل وعدّل X / Y وحجم الخط لتطابق الخطوط المنقوطة بدقة",
                                "Select a field and adjust X / Y & font size over the dotted slots",
                                isAr
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = t("إغلاق", "Close", isAr))
                    }
                }

                if (activeSnapshot != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = useSampleData,
                            onClick = { useSampleData = true },
                            label = { Text(t("بيانات تجريبية (أحمد 1045)", "Sample (Ahmed 1045)", isAr), fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = !useSampleData,
                            onClick = { useSampleData = false },
                            label = { Text(t("البيانات الحالية", "Current Form Data", isAr), fontSize = 11.sp) }
                        )
                    }
                }

                // Live Preview Thumbnail with Red Target Highlight on Selected Field
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp)
                        .aspectRatio(1055f / 1491f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF3F4F6))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .align(Alignment.CenterHorizontally),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = t("معايرة النموذج", "Calibration preview", isAr),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Horizontal Field Selector Strip
                Text(
                    text = t("اختر الحقل المراد ضبطه:", "Select Field:", isAr),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allFields.forEach { field ->
                        FilterChip(
                            selected = field.key == selectedFieldKey,
                            onClick = { selectedFieldKey = field.key },
                            label = {
                                Text(
                                    text = if (isAr) field.labelAr else field.labelEn,
                                    fontSize = 11.sp,
                                    fontWeight = if (field.key == selectedFieldKey) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NavyPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("calib_field_${field.key}")
                        )
                    }
                }

                // Coordinates Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${if (isAr) selectedField.labelAr else selectedField.labelEn}  •  X=${String.format(Locale.US, "%.4f", selectedField.x)}  Y=${String.format(Locale.US, "%.4f", selectedField.y)}  Size=${selectedField.fontSize.toInt()}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )

                        // X Fine Controls
                        Text(t("الموضع الأفقي (X):", "Horizontal (X):", isAr), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = selectedField.x.coerceIn(0.05f, 0.95f),
                            onValueChange = { newX ->
                                draft = draft.withUpdatedField(selectedField.copy(x = newX))
                            },
                            valueRange = 0.05f..0.95f
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(-0.01f to "-1%", -0.002f to "-0.2%", 0.002f to "+0.2%", 0.01f to "+1%").forEach { (delta, label) ->
                                OutlinedButton(
                                    onClick = {
                                        val nextX = (selectedField.x + delta).coerceIn(0.05f, 0.95f)
                                        draft = draft.withUpdatedField(selectedField.copy(x = nextX))
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Y Fine Controls
                        Text(t("الموضع الرأسي (Y):", "Vertical (Y):", isAr), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = selectedField.y.coerceIn(0.05f, 0.95f),
                            onValueChange = { newY ->
                                draft = draft.withUpdatedField(selectedField.copy(y = newY))
                            },
                            valueRange = 0.05f..0.95f
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(-0.01f to "↑ 1%", -0.002f to "↑ 0.2%", 0.002f to "↓ 0.2%", 0.01f to "↓ 1%").forEach { (delta, label) ->
                                OutlinedButton(
                                    onClick = {
                                        val nextY = (selectedField.y + delta).coerceIn(0.05f, 0.95f)
                                        draft = draft.withUpdatedField(selectedField.copy(y = nextY))
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Font Size Controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(t("حجم الخط:", "Font Size:", isAr), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = {
                                        val nextSize = (selectedField.fontSize - 1f).coerceIn(10f, 34f)
                                        draft = draft.withUpdatedField(selectedField.copy(fontSize = nextSize))
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("-1", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                Text("${selectedField.fontSize.toInt()}", fontSize = 13.sp, fontWeight = FontWeight.Black)
                                OutlinedButton(
                                    onClick = {
                                        val nextSize = (selectedField.fontSize + 1f).coerceIn(10f, 34f)
                                        draft = draft.withUpdatedField(selectedField.copy(fontSize = nextSize))
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("+1", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            draft = ShinshinFormCalibration.default()
                            onResetDefaultCalibration()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("calib_reset_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("استعادة الافتراضي", "Reset Default", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onSaveCalibration(draft) },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenEmerald, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("calib_save_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("حفظ المعايرة", "Save Calibration", isAr), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Immutable SHINSHIN Forms Archive Browser ("أرشيف نماذج SHINSHIN").
 * Re-renders/prints/exports historical forms directly from the frozen snapshotJson + archived PDF file.
 */
@Composable
fun ShinshinArchiveListDialog(
    archives: List<LeaveFormArchiveEntity>,
    employeePhotosByCode: Map<String, String>,
    calibration: ShinshinFormCalibration,
    isAdmin: Boolean,
    isAr: Boolean,
    symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS,
    onDismiss: () -> Unit,
    onDeleteArchive: (LeaveFormArchiveEntity) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var previewingArchive by remember { mutableStateOf<Pair<LeaveFormArchiveEntity, ShinshinFormSnapshot>?>(null) }
    var exportingArchive by remember { mutableStateOf<Pair<LeaveFormArchiveEntity, ShinshinFormSnapshot>?>(null) }
    var deletingArchive by remember { mutableStateOf<LeaveFormArchiveEntity?>(null) }

    val filtered = remember(archives, searchQuery) {
        if (searchQuery.isBlank()) archives
        else {
            val q = searchQuery.trim()
            archives.filter {
                it.employeeName.contains(q, ignoreCase = true) ||
                    it.employeeCode.contains(q, ignoreCase = true) ||
                    it.startDate.contains(q, ignoreCase = true)
            }
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val pair = exportingArchive
        exportingArchive = null
        if (uri != null && pair != null) {
            val (arch, snap) = pair
            coroutineScope.launch(Dispatchers.IO) {
                val file = arch.pdfFilePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                val res = if (file != null) {
                    ShinshinFormRenderer.copyFileToUri(context, file, uri)
                } else {
                    ShinshinFormRenderer.writePdfToUri(context, uri, snap, calibration, symbols)
                }
                withContext(Dispatchers.Main) {
                    res.fold(
                        onSuccess = {
                            Toast.makeText(context, t("تم حفظ PDF من الأرشيف", "Archived PDF saved", isAr), Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, err.localizedMessage ?: "PDF Error", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        }
    }

    deletingArchive?.let { target ->
        ConfirmDeleteDialog(
            title = t("حذف نموذج من الأرشيف", "Delete Archived Form", isAr),
            message = t(
                "هل تريد حذف النموذج المؤرشف للموظف ${target.employeeName} (${target.startDate})؟ لن يتأثر سجل الإجازة الأساسي.",
                "Delete this archived form for ${target.employeeName} (${target.startDate})?",
                isAr
            ),
            onConfirm = {
                onDeleteArchive(target)
                deletingArchive = null
            },
            onDismiss = { deletingArchive = null }
        )
    }

    previewingArchive?.let { (arch, snap) ->
        ShinshinFormPreviewDialog(
            snapshot = snap,
            calibration = calibration,
            isAdmin = isAdmin,
            isAr = isAr,
            archivedPdfFilePath = arch.pdfFilePath,
            symbols = symbols,
            onDismiss = { previewingArchive = null }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 18.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = t("أرشيف نماذج SHINSHIN (${archives.size})", "SHINSHIN Forms Archive (${archives.size})", isAr),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = NavyPrimary
                            )
                            Text(
                                text = t(
                                    "نسخ مؤرشفة غير قابلة للتغيير تلقائياً حتى لو تغيرت بيانات الموظف أو رصيده لاحقاً",
                                    "Immutable snapshots & PDFs preserved independently of future edits",
                                    isAr
                                ),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = t("إغلاق", "Close", isAr))
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text(t("ابحث باسم الموظف أو الكود أو التاريخ...", "Search name, code or date...", isAr), fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("shinshin_archive_search")
                )

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = t("لا توجد نماذج مؤرشفة بعد.", "No archived SHINSHIN forms yet.", isAr),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { arch ->
                            val snap = remember(arch.snapshotJson) {
                                ShinshinFormSnapshot.fromJson(arch.snapshotJson)
                                    ?: ShinshinFormSnapshot(
                                        requestId = arch.leaveRequestId,
                                        requestDate = arch.startDate,
                                        leaveType = arch.leaveType,
                                        employeeCode = arch.employeeCode,
                                        employeeName = arch.employeeName,
                                        jobTitle = "",
                                        department = "",
                                        startDate = arch.startDate,
                                        endDate = arch.endDate,
                                        daysCount = arch.daysCount,
                                        returnToWorkDate = arch.returnToWorkDate,
                                        annualBeforeText = "-",
                                        annualAfterText = "-",
                                        casualBeforeText = "-",
                                        casualAfterText = "-"
                                    )
                            }
                            val createdStamp = remember(arch.createdAtMs) {
                                runCatching {
                                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(arch.createdAtMs))
                                }.getOrDefault("")
                            }
                            val photo = employeePhotosByCode[LeaveCalculator.normalizeCode(arch.employeeCode)] ?: ""

                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("shinshin_archive_item_${arch.id}"),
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
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            EmployeeAvatar(
                                                name = arch.employeeName,
                                                code = arch.employeeCode,
                                                photoBase64 = photo,
                                                size = 38.dp,
                                                enablePhotoZoom = true
                                            )
                                            Column {
                                                Text(
                                                    text = "${arch.employeeName} (${arch.employeeCode})",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${leaveTypeDisplayLabel(arch.leaveType, isAr, symbols)} • ${arch.startDate} → ${arch.endDate} (${arch.daysCount} ${t("يوم", "d", isAr)})",
                                                    fontSize = 11.sp,
                                                    color = TealAccent,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        if (isAdmin) {
                                            IconButton(
                                                onClick = { deletingArchive = arch },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = t("حذف", "Delete", isAr), tint = RedCrimson)
                                            }
                                        }
                                    }

                                    Text(
                                        text = t(
                                            "العودة: ${ShinshinFormHelper.formatDmySlash(arch.returnToWorkDate)} • إعتيادي: ${snap.annualBeforeText} ← ${snap.annualAfterText} • عارضة: ${snap.casualBeforeText} ← ${snap.casualAfterText}",
                                            "Return: ${ShinshinFormHelper.formatDmySlash(arch.returnToWorkDate)} • Normal: ${snap.annualBeforeText} -> ${snap.annualAfterText} • Sudden: ${snap.casualBeforeText} -> ${snap.casualAfterText}",
                                            isAr
                                        ),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (createdStamp.isNotBlank() || arch.createdByName.isNotBlank()) {
                                        Text(
                                            text = t(
                                                "أُرشف في $createdStamp • بواسطة: ${arch.createdByName}",
                                                "Archived $createdStamp • by ${arch.createdByName}",
                                                isAr
                                            ),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { previewingArchive = arch to snap },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(t("معاينة", "View", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = {
                                                val file = arch.pdfFilePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                                                val jobName = "SHINSHIN_${arch.employeeCode}_${arch.startDate}"
                                                val res = if (file != null) {
                                                    ShinshinFormRenderer.printArchivedPdfFile(context, file, jobName)
                                                } else {
                                                    ShinshinFormRenderer.printForm(context, snap, calibration, jobName, symbols)
                                                }
                                                res.onFailure { err ->
                                                    Toast.makeText(context, err.localizedMessage ?: "Print error", Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(t("طباعة", "Print", isAr), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = {
                                                exportingArchive = arch to snap
                                                runCatching {
                                                    pdfExportLauncher.launch("SHINSHIN_${arch.employeeCode}_${arch.startDate}.pdf")
                                                }.onFailure { err ->
                                                    exportingArchive = null
                                                    Toast.makeText(context, err.localizedMessage ?: "PDF Error", Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = RedCrimson, contentColor = Color.White),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
