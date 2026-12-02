package com.example.data.leaves

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import com.example.data.model.AttendanceSymbolItem
import com.example.data.model.ShinshinFieldCoord
import com.example.data.model.ShinshinFormCalibration
import com.example.data.model.ShinshinFormSnapshot
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Renders the exact official SHINSHIN Vacation Request Form PNG (1055 x 1491 A4 Portrait)
 * with calibrated data overlays on the Arabic right side and HR balance cells ONLY.
 * English left side and all signature spaces remain 100% untouched/blank.
 */
object ShinshinFormRenderer {

    const val ASSET_NAME = "shinshin_leave_form.png"
    const val BASE_WIDTH = 1055
    const val BASE_HEIGHT = 1491

    // A4 Portrait high-resolution PDF dimensions (150 DPI equivalent to crisp A4 ratio 1:sqrt(2))
    const val PDF_PAGE_WIDTH = 1240
    const val PDF_PAGE_HEIGHT = 1754

    fun loadTemplateBitmap(context: Context): Bitmap? {
        runCatching {
            context.assets.open(ASSET_NAME).use { input ->
                BitmapFactory.decodeStream(input)
            }
        }.getOrNull()?.let { return it }

        // Fallback lookup for JVM / Robolectric asset resolution if needed
        val candidatePaths = listOf(
            File("src/main/assets/$ASSET_NAME"),
            File("app/src/main/assets/$ASSET_NAME")
        )
        for (candidate in candidatePaths) {
            if (candidate.exists()) {
                runCatching { BitmapFactory.decodeFile(candidate.absolutePath) }
                    .getOrNull()?.let { return it }
            }
        }
        return null
    }

    fun renderPreviewBitmap(
        context: Context,
        snapshot: ShinshinFormSnapshot,
        calibration: ShinshinFormCalibration,
        highlightFieldKey: String? = null,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): Bitmap {
        val template = loadTemplateBitmap(context)
        val outWidth = template?.width ?: BASE_WIDTH
        val outHeight = template?.height ?: BASE_HEIGHT
        val result = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        drawFormOnCanvas(
            canvas = canvas,
            width = outWidth.toFloat(),
            height = outHeight.toFloat(),
            templateBitmap = template,
            snapshot = snapshot,
            calibration = calibration,
            highlightFieldKey = highlightFieldKey,
            symbols = symbols
        )
        return result
    }

    fun drawFormOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        templateBitmap: Bitmap?,
        snapshot: ShinshinFormSnapshot,
        calibration: ShinshinFormCalibration,
        highlightFieldKey: String? = null,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ) {
        canvas.drawColor(Color.WHITE)
        if (templateBitmap != null) {
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(templateBitmap, null, RectF(0f, 0f, width, height), bitmapPaint)

            // Sample exact background paper tone from clean regions so masks blend seamlessly
            val tableBgColor = runCatching {
                templateBitmap.getPixel(
                    (0.305f * templateBitmap.width).toInt().coerceIn(0, templateBitmap.width - 1),
                    (0.784f * templateBitmap.height).toInt().coerceIn(0, templateBitmap.height - 1)
                )
            }.getOrDefault(Color.WHITE)
            val footerBgColor = runCatching {
                templateBitmap.getPixel(
                    (0.250f * templateBitmap.width).toInt().coerceIn(0, templateBitmap.width - 1),
                    (0.890f * templateBitmap.height).toInt().coerceIn(0, templateBitmap.height - 1)
                )
            }.getOrDefault(Color.WHITE)

            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

            // Remove the 4 white balance boxes' inner dividing grid lines in the HR table
            maskPaint.color = tableBgColor
            canvas.drawRect(
                0.224f * width,
                0.763f * height,
                0.569f * width,
                0.835f * height,
                maskPaint
            )

            // Remove "التاريخ : .........." at the bottom of the page while keeping "التوقيع :"
            maskPaint.color = footerBgColor
            canvas.drawRect(
                0.020f * width,
                0.892f * height,
                0.475f * width,
                0.945f * height,
                maskPaint
            )
        }

        val scale = width / BASE_WIDTH.toFloat()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val (reqD, reqM, reqY) = ShinshinFormHelper.splitYmdParts(snapshot.requestDate)
        val (startD, startM, startY) = ShinshinFormHelper.splitYmdParts(snapshot.startDate)
        val (retD, retM, retY) = ShinshinFormHelper.splitYmdParts(snapshot.returnToWorkDate)

        // 1. Request Date (DD / MM / YYYY)
        drawFittedText(canvas, reqD, calibration.reqDay, width, height, scale, textPaint)
        drawFittedText(canvas, reqM, calibration.reqMonth, width, height, scale, textPaint)
        drawFittedText(canvas, reqY, calibration.reqYear, width, height, scale, textPaint)

        // 2. Single Checkmark ONLY inside matching Leave Type box
        val resolvedBucket = LeaveCalculator.resolveCanonicalLeaveBucket(snapshot.leaveType, symbols)
        val checkCoord = when (resolvedBucket) {
            LeaveCalculator.TYPE_ANNUAL -> calibration.checkNormal
            LeaveCalculator.TYPE_CASUAL -> calibration.checkSudden
            LeaveCalculator.TYPE_SICK -> calibration.checkSick
            LeaveCalculator.TYPE_OTHER, LeaveCalculator.TYPE_FACTORY -> calibration.checkOther
            else -> calibration.checkNormal
        }
        drawCheckmark(canvas, checkCoord, width, height, scale)

        // 3. Employee Info (Arabic Right Side ONLY)
        drawFittedText(canvas, snapshot.employeeCode, calibration.empCode, width, height, scale, textPaint)
        drawFittedText(canvas, snapshot.employeeName, calibration.empName, width, height, scale, textPaint)
        drawFittedText(canvas, snapshot.jobTitle, calibration.jobTitle, width, height, scale, textPaint)
        val deptSectionText = when {
            snapshot.department.isNotBlank() && snapshot.section.isNotBlank() ->
                "${snapshot.department} / ${snapshot.section}"
            snapshot.department.isNotBlank() -> snapshot.department
            else -> snapshot.section
        }
        drawFittedText(canvas, deptSectionText, calibration.deptSection, width, height, scale, textPaint)

        // 4. Leave Dates & Duration (Arabic Right Side ONLY)
        drawFittedText(canvas, startD, calibration.startDay, width, height, scale, textPaint)
        drawFittedText(canvas, startM, calibration.startMonth, width, height, scale, textPaint)
        drawFittedText(canvas, startY, calibration.startYear, width, height, scale, textPaint)
        drawFittedText(
            canvas,
            ShinshinFormHelper.formatDurationArabic(snapshot.daysCount),
            calibration.duration,
            width,
            height,
            scale,
            textPaint
        )
        drawFittedText(canvas, retD, calibration.returnDay, width, height, scale, textPaint)
        drawFittedText(canvas, retM, calibration.returnMonth, width, height, scale, textPaint)
        drawFittedText(canvas, retY, calibration.returnYear, width, height, scale, textPaint)

        // 5. Replacing Employee ("القائم بعمله") ONLY.
        // "مقدمه (توقيع الموظف)", "يعتمد", "الرئيس المباشر (الاسم و التوقيع)",
        // and everything below it (HR Balance table, HR Signature, bottom declaration) stay 100% BLANK.
        if (snapshot.replacingEmployeeName.isNotBlank()) {
            drawFittedText(canvas, snapshot.replacingEmployeeName, calibration.replacingEmp, width, height, scale, textPaint)
        }

        // 6. Calibration Crosshair Highlight (Admin calibration mode only)
        if (!highlightFieldKey.isNullOrBlank()) {
            calibration.activeFields().find { it.key == highlightFieldKey }?.let { target ->
                val cx = target.x * width
                val cy = target.y * height
                val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(220, 38, 38)
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f * scale
                }
                val halfBoxW = (target.maxWidthFraction * width) / 2f
                val halfBoxH = 16f * scale
                canvas.drawRect(cx - halfBoxW, cy - halfBoxH, cx + halfBoxW, cy + halfBoxH, markerPaint)
                canvas.drawCircle(cx, cy, 4f * scale, markerPaint)
            }
        }
    }

    private fun drawFittedText(
        canvas: Canvas,
        rawText: String,
        coord: ShinshinFieldCoord,
        width: Float,
        height: Float,
        scale: Float,
        paint: Paint
    ) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        val cx = coord.x * width
        val cy = coord.y * height
        val maxAllowedWidth = (coord.maxWidthFraction * width).coerceAtLeast(24f * scale)

        var currentSize = coord.fontSize.coerceIn(10f, 36f) * scale
        paint.textSize = currentSize
        paint.textScaleX = 1f

        val minSize = 10f * scale
        var measured = paint.measureText(text)
        while (measured > maxAllowedWidth && currentSize > minSize) {
            currentSize -= 1f * scale
            paint.textSize = currentSize
            measured = paint.measureText(text)
        }
        if (measured > maxAllowedWidth && measured > 0f) {
            paint.textScaleX = (maxAllowedWidth / measured).coerceAtLeast(0.68f)
        }

        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        val fm = paint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baseline, paint)
        paint.textScaleX = 1f
    }

    private fun drawCheckmark(
        canvas: Canvas,
        coord: ShinshinFieldCoord,
        width: Float,
        height: Float,
        scale: Float
    ) {
        val cx = coord.x * width
        val cy = coord.y * height
        val r = (coord.fontSize.coerceIn(14f, 34f) * 0.44f) * scale

        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            style = Paint.Style.STROKE
            strokeWidth = 3.4f * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path().apply {
            moveTo(cx - r * 0.72f, cy + r * 0.05f)
            lineTo(cx - r * 0.18f, cy + r * 0.62f)
            lineTo(cx + r * 0.78f, cy - r * 0.58f)
        }
        canvas.drawPath(path, checkPaint)
    }

    fun generatePdfFile(
        context: Context,
        snapshot: ShinshinFormSnapshot,
        calibration: ShinshinFormCalibration,
        outputFile: File,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): Result<File> = runCatching {
        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { fos ->
            writePdfToStream(context, snapshot, calibration, fos, symbols)
        }
        outputFile
    }

    fun writePdfToUri(
        context: Context,
        uri: Uri,
        snapshot: ShinshinFormSnapshot,
        calibration: ShinshinFormCalibration,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { os ->
            writePdfToStream(context, snapshot, calibration, os, symbols)
        } ?: error("تعذر فتح ملف الوجهة لحفظ PDF")
    }

    private fun writePdfToStream(
        context: Context,
        snapshot: ShinshinFormSnapshot,
        calibration: ShinshinFormCalibration,
        outputStream: java.io.OutputStream,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ) {
        val template = loadTemplateBitmap(context)
        val nativePdfSucceeded = runCatching {
            val doc = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(PDF_PAGE_WIDTH, PDF_PAGE_HEIGHT, 1).create()
                val page = doc.startPage(pageInfo)
                drawFormOnCanvas(
                    canvas = page.canvas,
                    width = PDF_PAGE_WIDTH.toFloat(),
                    height = PDF_PAGE_HEIGHT.toFloat(),
                    templateBitmap = template,
                    snapshot = snapshot,
                    calibration = calibration,
                    symbols = symbols
                )
                doc.finishPage(page)
                doc.writeTo(outputStream)
            } finally {
                runCatching { doc.close() }
            }
        }.isSuccess

        if (!nativePdfSucceeded) {
            writeFallbackBitmapPdfToStream(
                templateBitmap = template,
                snapshot = snapshot,
                calibration = calibration,
                outputStream = outputStream,
                symbols = symbols
            )
        }
    }

    private fun writeFallbackBitmapPdfToStream(
        templateBitmap: Bitmap?,
        snapshot: ShinshinFormSnapshot,
        calibration: ShinshinFormCalibration,
        outputStream: java.io.OutputStream,
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ) {
        val pageBmp = Bitmap.createBitmap(PDF_PAGE_WIDTH, PDF_PAGE_HEIGHT, Bitmap.Config.ARGB_8888)
        val jpegBytes = try {
            val canvas = Canvas(pageBmp)
            drawFormOnCanvas(
                canvas = canvas,
                width = PDF_PAGE_WIDTH.toFloat(),
                height = PDF_PAGE_HEIGHT.toFloat(),
                templateBitmap = templateBitmap,
                snapshot = snapshot,
                calibration = calibration,
                symbols = symbols
            )
            val jpegOut = java.io.ByteArrayOutputStream()
            pageBmp.compress(Bitmap.CompressFormat.JPEG, 92, jpegOut)
            jpegOut.toByteArray()
        } finally {
            pageBmp.recycle()
        }

        val contentStream = "q 595 0 0 842 0 0 cm /Im0 Do Q\n".toByteArray(Charsets.US_ASCII)
        val buffer = java.io.ByteArrayOutputStream()
        val offsets = IntArray(6)

        fun writeAscii(s: String) {
            buffer.write(s.toByteArray(Charsets.US_ASCII))
        }

        writeAscii("%PDF-1.4\n")

        offsets[1] = buffer.size()
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        offsets[2] = buffer.size()
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")

        offsets[3] = buffer.size()
        writeAscii("3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Im0 4 0 R >> >> /Contents 5 0 R >>\nendobj\n")

        offsets[4] = buffer.size()
        writeAscii(
            "4 0 obj\n<< /Type /XObject /Subtype /Image /Width $PDF_PAGE_WIDTH /Height $PDF_PAGE_HEIGHT " +
                "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpegBytes.size} >>\nstream\n"
        )
        buffer.write(jpegBytes)
        writeAscii("\nendstream\nendobj\n")

        offsets[5] = buffer.size()
        writeAscii("5 0 obj\n<< /Length ${contentStream.size} >>\nstream\n")
        buffer.write(contentStream)
        writeAscii("endstream\nendobj\n")

        val xrefOffset = buffer.size()
        writeAscii("xref\n0 6\n")
        writeAscii("0000000000 65535 f \n")
        for (i in 1..5) {
            writeAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        writeAscii("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")

        outputStream.write(buffer.toByteArray())
        outputStream.flush()
    }

    fun copyFileToUri(context: Context, sourceFile: File, destUri: Uri): Result<Unit> = runCatching {
        require(sourceFile.exists()) { "ملف الأرشيف غير موجود على الجهاز" }
        FileInputStream(sourceFile).use { input ->
            context.contentResolver.openOutputStream(destUri)?.use { output ->
                input.copyTo(output)
            } ?: error("تعذر فتح مسار الحفظ")
        }
    }

    fun printForm(
        context: Context,
        snapshot: ShinshinFormSnapshot,
        calibration: ShinshinFormCalibration,
        jobName: String = "SHINSHIN_Leave_${snapshot.employeeCode}_${snapshot.startDate}",
        symbols: List<AttendanceSymbolItem> = AttendanceSymbolItem.DEFAULT_SYMBOLS
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("خدمة الطباعة غير متوفرة على هذا الجهاز")
        val template = loadTemplateBitmap(context)
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        val adapter = object : PrintDocumentAdapter() {
            private var pdfDoc: PrintedPdfDocument? = null

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                pdfDoc = PrintedPdfDocument(context, newAttributes)
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val doc = pdfDoc ?: run {
                    callback.onWriteFailed("Print document not initialized")
                    return
                }
                try {
                    val page = doc.startPage(0)
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        doc.close()
                        pdfDoc = null
                        return
                    }
                    val pageCanvas = page.canvas
                    drawFormOnCanvas(
                        canvas = pageCanvas,
                        width = page.info.pageWidth.toFloat(),
                        height = page.info.pageHeight.toFloat(),
                        templateBitmap = template,
                        snapshot = snapshot,
                        calibration = calibration,
                        symbols = symbols
                    )
                    doc.finishPage(page)
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        doc.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage ?: "Print write error")
                } finally {
                    doc.close()
                    pdfDoc = null
                }
            }
        }
        printManager.print(jobName, adapter, attributes)
    }

    fun printArchivedPdfFile(
        context: Context,
        pdfFile: File,
        jobName: String
    ): Result<Unit> = runCatching {
        require(pdfFile.exists()) { "ملف PDF المؤرشف غير موجود" }
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("خدمة الطباعة غير متوفرة على هذا الجهاز")
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            val buf = ByteArray(8192)
                            while (true) {
                                if (cancellationSignal?.isCanceled == true) {
                                    callback.onWriteCancelled()
                                    return
                                }
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                            }
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage ?: "Print archive error")
                }
            }
        }
        printManager.print(jobName, adapter, attributes)
    }
}
