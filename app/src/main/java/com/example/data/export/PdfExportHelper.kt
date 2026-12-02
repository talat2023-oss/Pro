package com.example.data.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.leaves.LeaveCalculator
import com.example.data.model.LeaveReportSummary
import com.example.data.model.MonthlyPayrollBreakdown
import com.example.data.model.MonthlySummary
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object PdfExportHelper {

    /**
     * إنشاء وتصدير تقرير الحضور الشهري بصيغة PDF (A4 Landscape 842 x 595)
     */
    fun exportMonthlyReportPdf(
        context: Context,
        month: String,
        companyName: String,
        summaries: List<MonthlySummary>
    ): File? {
        val pdfDocument = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        val rowsPerPage = 12
        val totalPages = maxOf(1, (summaries.size + rowsPerPage - 1) / rowsPerPage)

        try {
            for (pageIndex in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas: Canvas = page.canvas

                paint.color = Color.rgb(15, 30, 54)
                paint.style = Paint.Style.FILL
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 65f, paint)

                textPaint.color = Color.WHITE
                textPaint.textSize = 18f
                textPaint.isFakeBoldText = true
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("Attendance Pro - تقرير الحضور والسهر والسبت والبيات (ج.م)", (pageWidth - 30).toFloat(), 32f, textPaint)

                textPaint.textSize = 12f
                textPaint.isFakeBoldText = false
                canvas.drawText("المنشأة: $companyName  |  الشهر: $month  |  صفحة ${pageIndex + 1} من $totalPages", (pageWidth - 30).toFloat(), 52f, textPaint)

                textPaint.textAlign = Paint.Align.LEFT
                val dateStr = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
                canvas.drawText("تاريخ الإصدار: $dateStr", 30f, 40f, textPaint)

                val tableTop = 85f
                val colWidths = floatArrayOf(
                    28f, 52f, 108f, 68f,
                    42f, 42f, 44f, 46f, 42f,
                    42f, 42f, 58f, 68f, 74f
                )
                val colTitles = arrayOf(
                    "م", "الكود", "اسم الموظف", "القسم",
                    "حضور", "غياب", "نص يوم", "إجازات", "سهر",
                    "سبت", "بيات", "س. إضافي", "بدل وجبات", "ق. الإضافي"
                )

                val rowHeight = 28f
                paint.color = Color.rgb(30, 58, 95)
                canvas.drawRoundRect(RectF(25f, tableTop, (pageWidth - 25).toFloat(), tableTop + rowHeight), 4f, 4f, paint)

                textPaint.color = Color.WHITE
                textPaint.textSize = 9.5f
                textPaint.isFakeBoldText = true
                textPaint.textAlign = Paint.Align.CENTER

                var currentX = (pageWidth - 25).toFloat()
                for (i in colWidths.indices) {
                    val w = colWidths[i]
                    canvas.drawText(colTitles[i], currentX - (w / 2f), tableTop + 18f, textPaint)
                    currentX -= w
                }

                val startIndex = pageIndex * rowsPerPage
                val endIndex = minOf(startIndex + rowsPerPage, summaries.size)
                var currentY = tableTop + rowHeight

                for (idx in startIndex until endIndex) {
                    val s = summaries[idx]
                    paint.color = if (idx % 2 == 0) Color.rgb(248, 250, 252) else Color.WHITE
                    canvas.drawRect(25f, currentY, (pageWidth - 25).toFloat(), currentY + rowHeight, paint)

                    paint.color = Color.rgb(226, 232, 240)
                    canvas.drawLine(25f, currentY + rowHeight, (pageWidth - 25).toFloat(), currentY + rowHeight, paint)

                    textPaint.isFakeBoldText = false
                    textPaint.textSize = 9.5f

                    val leavesCount = s.sickDays + s.vacationDays + s.casualLeaveDays + s.factoryHolidayDays
                    val rowData = arrayOf(
                        (idx + 1).toString(),
                        s.employee.code,
                        s.employee.name,
                        s.employee.department,
                        s.presentDays.toString(),
                        s.absentDays.toString(),
                        s.halfDays.toString(),
                        leavesCount.toString(),
                        s.nightShiftDays.toString(),
                        (s.saturdayDays + s.saturdayWithNightDays).toString(),
                        s.overnightDays.toString(),
                        String.format(Locale.US, "%.1f", s.overtimeHoursTotal),
                        String.format(Locale.US, "%.0f ج.م", s.totalMealsAmount),
                        String.format(Locale.US, "%.0f ج.م", s.estimatedOvertimePay + s.estimatedNightShiftPay)
                    )

                    var cellX = (pageWidth - 25).toFloat()
                    for (c in colWidths.indices) {
                        val w = colWidths[c]
                        textPaint.color = when (c) {
                            4 -> Color.rgb(16, 185, 129)
                            5 -> if (s.absentDays > 0) Color.rgb(239, 68, 68) else Color.rgb(15, 23, 42)
                            6 -> if (s.halfDays > 0) Color.rgb(236, 72, 153) else Color.rgb(15, 23, 42)
                            13 -> Color.rgb(13, 148, 136)
                            else -> Color.rgb(15, 23, 42)
                        }
                        canvas.drawText(rowData[c], cellX - (w / 2f), currentY + 18f, textPaint)
                        cellX -= w
                    }
                    currentY += rowHeight
                }

                if (pageIndex == totalPages - 1) {
                    val summaryBoxY = currentY + 15f
                    paint.color = Color.rgb(238, 242, 255)
                    canvas.drawRoundRect(RectF(25f, summaryBoxY, (pageWidth - 25).toFloat(), summaryBoxY + 50f), 6f, 6f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = Color.rgb(99, 102, 241)
                    paint.strokeWidth = 1f
                    canvas.drawRoundRect(RectF(25f, summaryBoxY, (pageWidth - 25).toFloat(), summaryBoxY + 50f), 6f, 6f, paint)
                    paint.style = Paint.Style.FILL

                    textPaint.color = Color.rgb(15, 30, 54)
                    textPaint.textSize = 11f
                    textPaint.isFakeBoldText = true
                    textPaint.textAlign = Paint.Align.RIGHT

                    val totalPresent = summaries.sumOf { it.presentDays }
                    val totalAbsent = summaries.sumOf { it.absentDays }
                    val totalHalfDays = summaries.sumOf { it.halfDays }
                    val totalOtHours = summaries.sumOf { it.overtimeHoursTotal }
                    val totalMeals = summaries.sumOf { it.totalMealsAmount }

                    canvas.drawText("ملخص الشهر:  حضور: $totalPresent  |  غياب: $totalAbsent  |  نص يوم: $totalHalfDays  |  بدل الوجبات: ${String.format(Locale.US, "%.0f", totalMeals)} ج.م", (pageWidth - 40).toFloat(), summaryBoxY + 22f, textPaint)
                    canvas.drawText("إجمالي ساعات الإضافي والسهرات والسبت والبيات: ${String.format(Locale.US, "%.1f", totalOtHours)} ساعة", (pageWidth - 40).toFloat(), summaryBoxY + 40f, textPaint)
                }

                textPaint.color = Color.rgb(100, 116, 139)
                textPaint.textSize = 9f
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText("دليل الرموز: 1=حضور | 0=غياب | HD=نص يوم | V=سنوية | C=عارضة | S=مرضية | FH=مصنع | O=سهر | Ns=بيات | L=تأخير | OFF=راحة", (pageWidth / 2f), (pageHeight - 15).toFloat(), textPaint)

                pdfDocument.finishPage(page)
            }

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "Attendance_Report_${month.replace("-", "_")}.pdf")
            FileOutputStream(file).use { pdfDocument.writeTo(it) }
            pdfDocument.close()
            return file
        } catch (e: Exception) {
            e.printStackTrace()
            pdfDocument.close()
            return null
        }
    }

    /**
     * تصدير تقرير المرتبات والضرائب الشهري/السنوي بصيغة PDF (جنيه مصري)
     */
    fun exportPayrollReportPdf(
        context: Context,
        title: String,
        companyName: String,
        breakdowns: List<MonthlyPayrollBreakdown>
    ): File? {
        val pdfDocument = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        val rowsPerPage = 12
        val totalPages = maxOf(1, (breakdowns.size + rowsPerPage - 1) / rowsPerPage)

        try {
            for (pageIndex in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas

                paint.color = Color.rgb(15, 30, 54)
                paint.style = Paint.Style.FILL
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 65f, paint)

                textPaint.color = Color.WHITE
                textPaint.textSize = 18f
                textPaint.isFakeBoldText = true
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("Attendance Pro - تقرير المرتبات والضرائب والاستقطاعات (ج.م)", (pageWidth - 30).toFloat(), 32f, textPaint)

                textPaint.textSize = 12f
                textPaint.isFakeBoldText = false
                canvas.drawText("المنشأة: $companyName  |  الفترة: $title  |  صفحة ${pageIndex + 1} من $totalPages", (pageWidth - 30).toFloat(), 52f, textPaint)

                val tableTop = 85f
                val colWidths = floatArrayOf(56f, 34f, 34f, 34f, 38f, 34f, 38f, 34f, 48f, 56f, 50f, 62f, 62f, 52f, 52f, 66f)
                val colTitles = arrayOf(
                    "الشهر", "حضور", "غياب", "ن.يوم", "إجازات", "سهر", "سبت", "بيات",
                    "س.إضافي", "ق.الإضافي", "الوجبات", "الإجمالي", "غ/ن.يوم", "التأمين", "الضريبة", "الصافي"
                )

                val rowHeight = 28f
                paint.color = Color.rgb(30, 58, 95)
                canvas.drawRoundRect(RectF(20f, tableTop, (pageWidth - 20).toFloat(), tableTop + rowHeight), 4f, 4f, paint)

                textPaint.color = Color.WHITE
                textPaint.textSize = 8.5f
                textPaint.isFakeBoldText = true
                textPaint.textAlign = Paint.Align.CENTER

                var currentX = (pageWidth - 20).toFloat()
                for (i in colWidths.indices) {
                    val w = colWidths[i]
                    canvas.drawText(colTitles[i], currentX - (w / 2f), tableTop + 18f, textPaint)
                    currentX -= w
                }

                val startIndex = pageIndex * rowsPerPage
                val endIndex = minOf(startIndex + rowsPerPage, breakdowns.size)
                var currentY = tableTop + rowHeight

                for (idx in startIndex until endIndex) {
                    val b = breakdowns[idx]
                    paint.color = if (idx % 2 == 0) Color.rgb(248, 250, 252) else Color.WHITE
                    canvas.drawRect(20f, currentY, (pageWidth - 20).toFloat(), currentY + rowHeight, paint)

                    paint.color = Color.rgb(226, 232, 240)
                    canvas.drawLine(20f, currentY + rowHeight, (pageWidth - 20).toFloat(), currentY + rowHeight, paint)

                    val leaves = b.annualLeaveDays + b.casualLeaveDays + b.sickDays + b.factoryHolidayDays
                    val attDed = b.absenceDeduction + b.lateDeduction + b.halfDayDeduction + b.sickDeduction
                    val rowData = arrayOf(
                        b.month,
                        b.presentDays.toString(),
                        b.absentDays.toString(),
                        b.halfDays.toString(),
                        leaves.toString(),
                        b.nightShiftCount.toString(),
                        (b.saturdayCount + b.saturdayWithNightCount).toString(),
                        b.overnightCount.toString(),
                        String.format(Locale.US, "%.1f", b.totalOvertimeHours),
                        String.format(Locale.US, "%.0f", b.totalOvertimePayExcludingMeals),
                        String.format(Locale.US, "%.0f", b.overtimeMealsAmount),
                        String.format(Locale.US, "%.0f", b.grossSalary),
                        String.format(Locale.US, "%.0f", attDed),
                        String.format(Locale.US, "%.0f", b.socialInsurance),
                        String.format(Locale.US, "%.0f", b.monthlyTax),
                        String.format(Locale.US, "%.0f ج.م", b.netSalary)
                    )

                    textPaint.isFakeBoldText = false
                    textPaint.textSize = 8.5f
                    var cellX = (pageWidth - 20).toFloat()
                    for (c in colWidths.indices) {
                        val w = colWidths[c]
                        textPaint.color = when (c) {
                            3 -> if (b.halfDays > 0) Color.rgb(236, 72, 153) else Color.rgb(15, 23, 42)
                            11 -> Color.rgb(15, 30, 54)
                            12, 14 -> Color.rgb(239, 68, 68)
                            15 -> Color.rgb(16, 185, 129)
                            else -> Color.rgb(15, 23, 42)
                        }
                        if (c == 15) textPaint.isFakeBoldText = true
                        canvas.drawText(rowData[c], cellX - (w / 2f), currentY + 18f, textPaint)
                        textPaint.isFakeBoldText = false
                        cellX -= w
                    }
                    currentY += rowHeight
                }

                if (pageIndex == totalPages - 1 && breakdowns.isNotEmpty()) {
                    val sumBoxY = currentY + 15f
                    paint.color = Color.rgb(236, 253, 245)
                    canvas.drawRoundRect(RectF(20f, sumBoxY, (pageWidth - 20).toFloat(), sumBoxY + 48f), 6f, 6f, paint)
                    textPaint.color = Color.rgb(6, 95, 70)
                    textPaint.textSize = 11f
                    textPaint.isFakeBoldText = true
                    textPaint.textAlign = Paint.Align.RIGHT

                    val sumGross = breakdowns.sumOf { it.grossSalary }
                    val sumAttDed = breakdowns.sumOf { it.absenceDeduction + it.lateDeduction + it.halfDayDeduction + it.sickDeduction }
                    val sumIns = breakdowns.sumOf { it.socialInsurance }
                    val sumTax = breakdowns.sumOf { it.monthlyTax }
                    val sumNet = breakdowns.sumOf { it.netSalary }

                    canvas.drawText("المستحقات: ${String.format(Locale.US, "%.2f", sumGross)}  |  الخصومات الحضورية والمرضية: ${String.format(Locale.US, "%.2f", sumAttDed)}  |  التأمين: ${String.format(Locale.US, "%.2f", sumIns)}  |  الضريبة: ${String.format(Locale.US, "%.2f", sumTax)} ج.م", (pageWidth - 35).toFloat(), sumBoxY + 20f, textPaint)
                    canvas.drawText("صافي القبض الإجمالي: ${String.format(Locale.US, "%.2f", sumNet)} ج.م", (pageWidth - 35).toFloat(), sumBoxY + 38f, textPaint)
                }

                pdfDocument.finishPage(page)
            }

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = title.replace(" ", "_").replace("-", "_")
            val file = File(exportDir, "Payroll_Report_$safeName.pdf")
            FileOutputStream(file).use { pdfDocument.writeTo(it) }
            pdfDocument.close()
            return file
        } catch (e: Exception) {
            e.printStackTrace()
            pdfDocument.close()
            return null
        }
    }

    /**
     * تصدير تقرير الإجازات الشهري أو السنوي بصيغة PDF (A4 Landscape 842 x 595)
     */
    fun exportLeaveReportPdf(
        context: Context,
        companyName: String,
        summary: LeaveReportSummary
    ): File? {
        val pdfDocument = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        val rowsPerPage = 12
        val totalPages = maxOf(1, (summary.rows.size + rowsPerPage - 1) / rowsPerPage)
        val modeTitle = if (summary.isAnnualMode) "التقرير السنوي للإجازات والأرصدة" else "التقرير الشهري للإجازات والأرصدة"

        try {
            for (pageIndex in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas

                paint.color = Color.rgb(15, 30, 54)
                paint.style = Paint.Style.FILL
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 65f, paint)

                textPaint.color = Color.WHITE
                textPaint.textSize = 18f
                textPaint.isFakeBoldText = true
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("Attendance Pro - $modeTitle", (pageWidth - 30).toFloat(), 32f, textPaint)

                textPaint.textSize = 12f
                textPaint.isFakeBoldText = false
                canvas.drawText("المنشأة: $companyName  |  الفترة: ${summary.periodLabel}  |  صفحة ${pageIndex + 1} من $totalPages", (pageWidth - 30).toFloat(), 52f, textPaint)

                val tableTop = 85f
                val colWidths = floatArrayOf(54f, 124f, 76f, 54f, 54f, 54f, 54f, 64f, 68f, 68f, 132f)
                val colTitles = arrayOf(
                    "الكود", "اسم الموظف", "القسم",
                    "سنوية (خصم)", "عارضة (خصم)", "مرضية (عمل)", "مصنع (خصم)",
                    "المخصوم/إجمالي", "متبقي سنوي", "متبقي عارض", "الخصم المرضي"
                )

                val rowHeight = 28f
                paint.color = Color.rgb(30, 58, 95)
                canvas.drawRoundRect(RectF(20f, tableTop, (pageWidth - 20).toFloat(), tableTop + rowHeight), 4f, 4f, paint)

                textPaint.color = Color.WHITE
                textPaint.textSize = 8.5f
                textPaint.isFakeBoldText = true
                textPaint.textAlign = Paint.Align.CENTER

                var currentX = (pageWidth - 20).toFloat()
                for (i in colWidths.indices) {
                    val w = colWidths[i]
                    canvas.drawText(colTitles[i], currentX - (w / 2f), tableTop + 18f, textPaint)
                    currentX -= w
                }

                val startIndex = pageIndex * rowsPerPage
                val endIndex = minOf(startIndex + rowsPerPage, summary.rows.size)
                var currentY = tableTop + rowHeight

                for (idx in startIndex until endIndex) {
                    val r = summary.rows[idx]
                    paint.color = if (idx % 2 == 0) Color.rgb(248, 250, 252) else Color.WHITE
                    canvas.drawRect(20f, currentY, (pageWidth - 20).toFloat(), currentY + rowHeight, paint)
                    paint.color = Color.rgb(226, 232, 240)
                    canvas.drawLine(20f, currentY + rowHeight, (pageWidth - 20).toFloat(), currentY + rowHeight, paint)

                    val rowData = arrayOf(
                        r.employeeCode,
                        r.employeeName,
                        r.department,
                        "${r.annualDeductedDays}/${r.annualDays}",
                        "${r.casualDeductedDays}/${r.casualDays}",
                        "${r.sickBillableDays}/${r.sickDays}",
                        "${r.factoryDeductedDays}/${r.factoryDays}",
                        "${r.totalDeductedDays}/${r.totalLeaveDays}",
                        LeaveCalculator.formatDaysText(r.annualRemaining),
                        LeaveCalculator.formatDaysText(r.casualRemaining),
                        String.format(Locale.US, "%.2f ج.م", r.sickSalaryDeduction)
                    )

                    textPaint.isFakeBoldText = false
                    textPaint.textSize = 9f
                    var cellX = (pageWidth - 20).toFloat()
                    for (c in colWidths.indices) {
                        val w = colWidths[c]
                        textPaint.color = when (c) {
                            10 -> if (r.sickSalaryDeduction > 0) Color.rgb(220, 38, 38) else Color.rgb(15, 23, 42)
                            8, 9 -> Color.rgb(13, 148, 136)
                            else -> Color.rgb(15, 23, 42)
                        }
                        canvas.drawText(rowData[c], cellX - (w / 2f), currentY + 18f, textPaint)
                        cellX -= w
                    }
                    currentY += rowHeight
                }

                if (pageIndex == totalPages - 1) {
                    val sumBoxY = currentY + 14f
                    paint.color = Color.rgb(239, 246, 255)
                    canvas.drawRoundRect(RectF(20f, sumBoxY, (pageWidth - 20).toFloat(), sumBoxY + 48f), 6f, 6f, paint)
                    textPaint.color = Color.rgb(30, 58, 95)
                    textPaint.textSize = 10f
                    textPaint.isFakeBoldText = true
                    textPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(
                        "المخصوم/الإجمالي: سنوية ${summary.totalAnnualDeductedDays}/${summary.totalAnnualDays} | عارضة ${summary.totalCasualDeductedDays}/${summary.totalCasualDays} | مرضية ${summary.totalSickBillableDays}/${summary.totalSickDays} | مستبعد: ${summary.totalExcludedWeekendDays} راحة + ${summary.totalExcludedOfficialHolidayDays} رسمي",
                        (pageWidth - 35).toFloat(),
                        sumBoxY + 20f,
                        textPaint
                    )
                    canvas.drawText(
                        "المتبقي (سنوي: ${LeaveCalculator.formatDaysText(summary.totalAnnualRemaining)} | عارض: ${LeaveCalculator.formatDaysText(summary.totalCasualRemaining)}) | إجمالي خصومات المرضي: ${String.format(Locale.US, "%.2f", summary.totalSickSalaryDeduction)} ج.م",
                        (pageWidth - 35).toFloat(),
                        sumBoxY + 38f,
                        textPaint
                    )
                }

                pdfDocument.finishPage(page)
            }

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "Leaves_Report_${summary.periodLabel.replace("-", "_")}.pdf")
            FileOutputStream(file).use { pdfDocument.writeTo(it) }
            pdfDocument.close()
            return file
        } catch (e: Exception) {
            e.printStackTrace()
            pdfDocument.close()
            return null
        }
    }
}
