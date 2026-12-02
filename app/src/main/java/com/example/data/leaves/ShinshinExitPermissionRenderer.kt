package com.example.data.leaves

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import com.example.data.model.ShinshinExitPermissionCalibration
import com.example.data.model.ShinshinExitPermissionData
import com.example.data.model.ShinshinFieldCoord
import com.example.data.repository.AttendanceRepository
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Renders the official SHINSHIN "إذن خروج / تأخير — Exit / Late Permission" PNG template
 * (1654 x 2480 print-enhanced) onto high-resolution A4 Portrait previews, PDFs, and print jobs.
 *
 * Strictly preserves 100% of the official sheet's logo, frame, printed Arabic/English labels,
 * fonts, colors, and spacing. Only populates the Arabic-side dotted slots; English left side
 * and all 3 signature blanks stay untouched.
 */
object ShinshinExitPermissionRenderer {

    const val ASSET_NAME = "shinshin_exit_permission_form.png"
    const val BASE_WIDTH = 1024
    const val BASE_HEIGHT = 1536

    // 200 DPI A4 Portrait (1 : sqrt(2))
    const val PDF_PAGE_WIDTH = 1654
    const val PDF_PAGE_HEIGHT = 2339

    fun formatArabicTime12h(rawTime: String): String {
        val clean = rawTime.trim()
        if (clean.isBlank()) return ""
        val mins = AttendanceRepository.parseTimeMinutes(clean) ?: return clean
        val hour24 = (mins / 60).coerceIn(0, 23)
        val minute = (mins % 60).coerceIn(0, 59)
        val suffix = if (hour24 >= 12) "م" else "ص"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%02d:%02d %s", hour12, minute, suffix)
    }

    fun loadTemplateBitmap(context: Context): Bitmap? {
        runCatching {
            context.assets.open(ASSET_NAME).use { input ->
                BitmapFactory.decodeStream(input)
            }
        }.getOrNull()?.let { return it }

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

    /**
     * Fits the template aspect ratio inside the target page (e.g., A4) without any cropping
     * or stretching so the logo and typography keep exact original proportions.
     */
    fun computeFormRect(
        pageWidth: Float,
        pageHeight: Float,
        templateWidth: Float,
        templateHeight: Float
    ): RectF {
        if (pageWidth <= 0f || pageHeight <= 0f || templateWidth <= 0f || templateHeight <= 0f) {
            return RectF(0f, 0f, pageWidth, pageHeight)
        }
        val pageAspect = pageWidth / pageHeight
        val formAspect = templateWidth / templateHeight
        return if (pageAspect > formAspect) {
            val drawW = pageHeight * formAspect
            val left = (pageWidth - drawW) / 2f
            RectF(left, 0f, left + drawW, pageHeight)
        } else {
            val drawH = pageWidth / formAspect
            val top = (pageHeight - drawH) / 2f
            RectF(0f, top, pageWidth, top + drawH)
        }
    }

    fun renderPreviewBitmap(
        context: Context,
        data: ShinshinExitPermissionData,
        calibration: ShinshinExitPermissionCalibration = ShinshinExitPermissionCalibration.default(),
        highlightFieldKey: String? = null
    ): Bitmap {
        val template = loadTemplateBitmap(context)
        val outWidth = template?.width ?: BASE_WIDTH
        val outHeight = template?.height ?: BASE_HEIGHT
        val result = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        drawFormOnCanvas(
            canvas = canvas,
            pageWidth = outWidth.toFloat(),
            pageHeight = outHeight.toFloat(),
            templateBitmap = template,
            data = data,
            calibration = calibration,
            highlightFieldKey = highlightFieldKey
        )
        return result
    }

    fun drawFormOnCanvas(
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        templateBitmap: Bitmap?,
        data: ShinshinExitPermissionData,
        calibration: ShinshinExitPermissionCalibration = ShinshinExitPermissionCalibration.default(),
        highlightFieldKey: String? = null
    ) {
        canvas.drawColor(Color.WHITE)
        val tmplW = templateBitmap?.width?.toFloat() ?: BASE_WIDTH.toFloat()
        val tmplH = templateBitmap?.height?.toFloat() ?: BASE_HEIGHT.toFloat()
        val formRect = computeFormRect(pageWidth, pageHeight, tmplW, tmplH)

        if (templateBitmap != null) {
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(templateBitmap, null, formRect, bitmapPaint)
        }

        val formW = formRect.width()
        val formH = formRect.height()
        val scale = formW / BASE_WIDTH.toFloat()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        // 1. Employee Code in existing Arabic "الكود :" slot
        drawFittedText(canvas, data.employeeCode, calibration.empCode, formRect, scale, textPaint)

        // 2. Date (DD / MM / YYYY) in existing Arabic "التاريخ :" slot
        val (dayPart, monthPart, yearPart) = ShinshinFormHelper.splitYmdParts(data.date)
        drawFittedText(canvas, dayPart, calibration.dateDay, formRect, scale, textPaint)
        drawFittedText(canvas, monthPart, calibration.dateMonth, formRect, scale, textPaint)
        drawFittedText(canvas, yearPart, calibration.dateYear, formRect, scale, textPaint)

        // 3. Employee Name, Job Title, Department on Arabic right side ONLY
        drawFittedText(canvas, data.employeeName, calibration.empName, formRect, scale, textPaint)
        drawFittedText(canvas, data.jobTitle, calibration.jobTitle, formRect, scale, textPaint)
        val deptDisplay = when {
            data.department.isNotBlank() && data.section.isNotBlank() ->
                "${data.department} / ${data.section}"
            data.department.isNotBlank() -> data.department
            else -> data.section
        }
        drawFittedText(canvas, deptDisplay, calibration.department, formRect, scale, textPaint)

        // 4. Exit Time ("الوقت من :") & Shift End Time ("إلي :") on Arabic slots ONLY
        val fromText = formatArabicTime12h(data.timeFrom)
        val toText = formatArabicTime12h(data.timeTo)
        drawFittedText(canvas, fromText, calibration.timeFrom, formRect, scale, textPaint)
        drawFittedText(canvas, toText, calibration.timeTo, formRect, scale, textPaint)

        // 5. Permission Reason ("سبب الإذن :") on Arabic right side ONLY
        val reasonText = data.reason.trim().ifBlank { "إذن خروج نصف يوم" }
        drawFittedText(canvas, reasonText, calibration.reason, formRect, scale, textPaint)

        // Optional highlight box in calibration mode
        if (!highlightFieldKey.isNullOrBlank()) {
            calibration.allFields().find { it.key == highlightFieldKey }?.let { target ->
                val cx = formRect.left + target.x * formW
                val cy = formRect.top + target.y * formH
                val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(220, 38, 38)
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f * scale
                }
                val halfBoxW = (target.maxWidthFraction * formW) / 2f
                val halfBoxH = 15f * scale
                canvas.drawRect(cx - halfBoxW, cy - halfBoxH, cx + halfBoxW, cy + halfBoxH, markerPaint)
                canvas.drawCircle(cx, cy, 4f * scale, markerPaint)
            }
        }
    }

    private fun drawFittedText(
        canvas: Canvas,
        rawText: String,
        coord: ShinshinFieldCoord,
        formRect: RectF,
        scale: Float,
        paint: Paint
    ) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        val formW = formRect.width()
        val formH = formRect.height()
        val cx = formRect.left + coord.x * formW
        val cy = formRect.top + coord.y * formH
        val maxAllowedWidth = (coord.maxWidthFraction * formW).coerceAtLeast(24f * scale)

        var currentSize = coord.fontSize.coerceIn(10f, 36f) * scale
        paint.textSize = currentSize
        paint.textScaleX = 1f

        val minSize = 9.5f * scale
        var measured = paint.measureText(text)
        while (measured > maxAllowedWidth && currentSize > minSize) {
            currentSize -= 0.8f * scale
            paint.textSize = currentSize
            measured = paint.measureText(text)
        }
        if (measured > maxAllowedWidth && measured > 0f) {
            paint.textScaleX = (maxAllowedWidth / measured).coerceAtLeast(0.65f)
        }

        val fm = paint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baseline, paint)
        paint.textScaleX = 1f
    }

    fun generatePdfFile(
        context: Context,
        data: ShinshinExitPermissionData,
        calibration: ShinshinExitPermissionCalibration = ShinshinExitPermissionCalibration.default(),
        outputFile: File
    ): Result<File> = runCatching {
        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { fos ->
            writePdfToStream(context, data, calibration, fos)
        }
        outputFile
    }

    fun writePdfToUri(
        context: Context,
        uri: Uri,
        data: ShinshinExitPermissionData,
        calibration: ShinshinExitPermissionCalibration = ShinshinExitPermissionCalibration.default()
    ): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { os ->
            writePdfToStream(context, data, calibration, os)
        } ?: error("تعذر فتح ملف الوجهة لحفظ PDF")
    }

    private fun writePdfToStream(
        context: Context,
        data: ShinshinExitPermissionData,
        calibration: ShinshinExitPermissionCalibration,
        outputStream: java.io.OutputStream
    ) {
        val template = loadTemplateBitmap(context)
        val nativePdfSucceeded = runCatching {
            val doc = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(PDF_PAGE_WIDTH, PDF_PAGE_HEIGHT, 1).create()
                val page = doc.startPage(pageInfo)
                drawFormOnCanvas(
                    canvas = page.canvas,
                    pageWidth = PDF_PAGE_WIDTH.toFloat(),
                    pageHeight = PDF_PAGE_HEIGHT.toFloat(),
                    templateBitmap = template,
                    data = data,
                    calibration = calibration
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
                data = data,
                calibration = calibration,
                outputStream = outputStream
            )
        }
    }

    private fun writeFallbackBitmapPdfToStream(
        templateBitmap: Bitmap?,
        data: ShinshinExitPermissionData,
        calibration: ShinshinExitPermissionCalibration,
        outputStream: java.io.OutputStream
    ) {
        val pageBmp = Bitmap.createBitmap(PDF_PAGE_WIDTH, PDF_PAGE_HEIGHT, Bitmap.Config.ARGB_8888)
        val jpegBytes = try {
            val canvas = Canvas(pageBmp)
            drawFormOnCanvas(
                canvas = canvas,
                pageWidth = PDF_PAGE_WIDTH.toFloat(),
                pageHeight = PDF_PAGE_HEIGHT.toFloat(),
                templateBitmap = templateBitmap,
                data = data,
                calibration = calibration
            )
            val jpegOut = java.io.ByteArrayOutputStream()
            pageBmp.compress(Bitmap.CompressFormat.JPEG, 94, jpegOut)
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
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        writeAscii("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")

        outputStream.write(buffer.toByteArray())
        outputStream.flush()
    }

    fun printForm(
        context: Context,
        data: ShinshinExitPermissionData,
        calibration: ShinshinExitPermissionCalibration = ShinshinExitPermissionCalibration.default(),
        jobName: String = "SHINSHIN_Exit_${data.employeeCode}_${data.date}"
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
                    drawFormOnCanvas(
                        canvas = page.canvas,
                        pageWidth = page.info.pageWidth.toFloat(),
                        pageHeight = page.info.pageHeight.toFloat(),
                        templateBitmap = template,
                        data = data,
                        calibration = calibration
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
}
