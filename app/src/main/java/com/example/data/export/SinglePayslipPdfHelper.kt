package com.example.data.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.data.model.Employee
import com.example.data.model.MonthlyPayrollBreakdown
import com.example.data.model.MonthlySummary
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * مصدر PDF رسمي لمفردات المرتب الشهرية الفردية (A4 Portrait 595 x 842)
 */
object SinglePayslipPdfHelper {

    fun exportSinglePayslipPdf(
        context: Context,
        companyName: String,
        employee: Employee?,
        employeeLabel: String,
        breakdown: MonthlyPayrollBreakdown,
        attendanceSummary: MonthlySummary? = null
    ): File? {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        try {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            val margin = 28f
            val rightX = (pageWidth - margin)
            val contentWidth = pageWidth - (margin * 2f)

            // 1. Navy Official Header
            fillPaint.color = Color.rgb(15, 30, 54)
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 76f, fillPaint)

            textPaint.color = Color.WHITE
            textPaint.textSize = 18f
            textPaint.isFakeBoldText = true
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("كشف مفردات المرتب الشهرية | Payslip", rightX, 34f, textPaint)

            textPaint.textSize = 11f
            textPaint.isFakeBoldText = false
            val resolvedCompany = companyName.ifBlank { "Attendance Pro" }
            canvas.drawText("المنشأة: $resolvedCompany  •  شهر الاستحقاق: ${breakdown.month}", rightX, 56f, textPaint)

            textPaint.textAlign = Paint.Align.LEFT
            val issueDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            canvas.drawText("تاريخ الإصدار: $issueDate", margin, 56f, textPaint)

            // 2. Employee Info Box
            var cursorY = 92f
            fillPaint.color = Color.rgb(248, 250, 252)
            canvas.drawRoundRect(RectF(margin, cursorY, rightX, cursorY + 62f), 8f, 8f, fillPaint)
            strokePaint.color = Color.rgb(203, 213, 225)
            canvas.drawRoundRect(RectF(margin, cursorY, rightX, cursorY + 62f), 8f, 8f, strokePaint)

            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.color = Color.rgb(15, 23, 42)
            textPaint.textSize = 13f
            textPaint.isFakeBoldText = true
            val empDisplay = employee?.let { "${it.name}  (كود: ${it.code})" } ?: employeeLabel
            canvas.drawText("الموظف: $empDisplay", rightX - 12f, cursorY + 23f, textPaint)

            textPaint.textSize = 10.5f
            textPaint.isFakeBoldText = false
            textPaint.color = Color.rgb(71, 85, 105)
            val deptParts = listOfNotNull(
                employee?.department?.takeIf { it.isNotBlank() }?.let { "الإدارة/القسم: $it" },
                employee?.section?.takeIf { it.isNotBlank() }?.let { "الشعبة: $it" },
                employee?.jobTitle?.takeIf { it.isNotBlank() }?.let { "الوظيفة: $it" }
            ).joinToString("  •  ").ifBlank { "القالب/السياسة المطبقة" }
            canvas.drawText(deptParts, rightX - 12f, cursorY + 45f, textPaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = Color.rgb(13, 148, 136)
            textPaint.isFakeBoldText = true
            canvas.drawText(
                String.format(Locale.US, "أجر الساعة: %.2f ج.م", breakdown.hourlyRate),
                margin + 12f,
                cursorY + 23f,
                textPaint
            )

            // 3. Monthly Attendance & Leave Summary Strip
            cursorY += 74f
            fillPaint.color = Color.rgb(239, 246, 255)
            canvas.drawRoundRect(RectF(margin, cursorY, rightX, cursorY + 52f), 8f, 8f, fillPaint)
            strokePaint.color = Color.rgb(147, 197, 253)
            canvas.drawRoundRect(RectF(margin, cursorY, rightX, cursorY + 52f), 8f, 8f, strokePaint)

            val leavesTotal = breakdown.annualLeaveDays + breakdown.casualLeaveDays +
                breakdown.sickDays + breakdown.factoryHolidayDays
            val actualWorked = attendanceSummary?.actualWorkingDays ?: breakdown.actualWorkingDays

            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.color = Color.rgb(30, 58, 95)
            textPaint.textSize = 10.5f
            textPaint.isFakeBoldText = true
            canvas.drawText(
                "ملخص الدوام:  حضور ${breakdown.presentDays} ي  |  عمل فعلي $actualWorked ي  |  غياب ${breakdown.absentDays} ي  |  تأخير ${breakdown.lateDays} ي (${breakdown.lateMinutesTotal} د)",
                rightX - 12f,
                cursorY + 20f,
                textPaint
            )
            textPaint.isFakeBoldText = false
            canvas.drawText(
                "نص يوم: ${breakdown.halfDays} ي (${breakdown.halfDayMissedMinutesTotal} د)  |  إجازات: $leavesTotal ي  |  ساعات إضافي: ${String.format(Locale.US, "%.1f", breakdown.totalOvertimeHours)} س  |  وجبات: ${breakdown.overtimeMealsCount}",
                rightX - 12f,
                cursorY + 39f,
                textPaint
            )

            // 4. Two-column Ledger: Earnings vs Deductions
            cursorY += 66f
            val colGap = 14f
            val colWidth = (contentWidth - colGap) / 2f
            val earnLeft = margin + colWidth + colGap
            val earnRight = rightX
            val dedLeft = margin
            val dedRight = margin + colWidth

            // Section Headers
            fillPaint.color = Color.rgb(16, 185, 129)
            canvas.drawRoundRect(RectF(earnLeft, cursorY, earnRight, cursorY + 26f), 6f, 6f, fillPaint)
            fillPaint.color = Color.rgb(220, 38, 38)
            canvas.drawRoundRect(RectF(dedLeft, cursorY, dedRight, cursorY + 26f), 6f, 6f, fillPaint)

            textPaint.color = Color.WHITE
            textPaint.textSize = 11.5f
            textPaint.isFakeBoldText = true
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("الاستحقاقات (Earnings)", (earnLeft + earnRight) / 2f, cursorY + 17f, textPaint)
            canvas.drawText("الاستقطاعات والخصومات (Deductions)", (dedLeft + dedRight) / 2f, cursorY + 17f, textPaint)

            val earningsLines = buildList {
                add("المرتب الأساسي" to breakdown.basicSalary)
                if (breakdown.fixedAllowances > 0.0) add("البدلات الثابتة" to breakdown.fixedAllowances)
                if (breakdown.workAllowance > 0.0) add("بدل عمل / طبيعة عمل" to breakdown.workAllowance)
                if (breakdown.fixedMealAllowance > 0.0) add("بدل الوجبات الثابت" to breakdown.fixedMealAllowance)
                if (breakdown.specialAllowance > 0.0) add("علاوة / بدل خاص" to breakdown.specialAllowance)
                if (breakdown.attendanceBonus > 0.0) add("حافز انتظام" to breakdown.attendanceBonus)
                if (breakdown.otherFixedEarnings > 0.0) add("استحقاقات ثابتة أخرى" to breakdown.otherFixedEarnings)
                if (breakdown.totalOvertimePayExcludingMeals > 0.0) {
                    add("أجر الإضافي والسهرات والسبت" to breakdown.totalOvertimePayExcludingMeals)
                }
                if (breakdown.overtimeMealsAmount > 0.0) {
                    add("بدل وجبات السهر (${breakdown.overtimeMealsCount})" to breakdown.overtimeMealsAmount)
                }
                if (breakdown.bonusesTotal > 0.0) add("مكافآت وحوافز إضافية" to breakdown.bonusesTotal)
                if (breakdown.priorDuesTotal > 0.0) add("مستحقات متأخرة / سابقة" to breakdown.priorDuesTotal)
                val remainingCustom = (breakdown.customTaxableEarnings + breakdown.customExemptEarnings) -
                    (breakdown.bonusesTotal + breakdown.priorDuesTotal)
                if (remainingCustom > 0.01) add("بنود إضافية مخصصة" to remainingCustom)
            }

            val deductionsLines = buildList {
                if (breakdown.absenceDeduction > 0.0) add("خصم الغياب (${breakdown.absentDays} يوم)" to breakdown.absenceDeduction)
                if (breakdown.lateDeduction > 0.0) add("خصم التأخيرات (${breakdown.lateMinutesTotal} د)" to breakdown.lateDeduction)
                if (breakdown.halfDayDeduction > 0.0) add("خصم انصراف نص يوم (${breakdown.halfDayMissedMinutesTotal} د)" to breakdown.halfDayDeduction)
                if (breakdown.sickDeduction > 0.0) add("خصم المرضي (${breakdown.sickBillableDays} ي × ${breakdown.sickDeductionRatePercent.toInt()}%)" to breakdown.sickDeduction)
                if (breakdown.socialInsurance > 0.0) add("التأمينات الاجتماعية" to breakdown.socialInsurance)
                if (breakdown.monthlyTax > 0.0) add("ضريبة المرتبات الشهرية" to breakdown.monthlyTax)
                if (breakdown.customDeductionsTotal > 0.0) add("استقطاعات مخصصة" to breakdown.customDeductionsTotal)
                if (breakdown.otherDeductions > 0.0) add("خصومات ثابتة أخرى" to breakdown.otherDeductions)
                if (isEmpty()) add("لا توجد خصومات مسجلة" to 0.0)
            }

            cursorY += 32f
            val maxRows = maxOf(earningsLines.size, deductionsLines.size)
            val ledgerRowH = 23f
            val boxHeight = (maxRows * ledgerRowH) + 34f

            strokePaint.color = Color.rgb(203, 213, 225)
            canvas.drawRoundRect(RectF(earnLeft, cursorY, earnRight, cursorY + boxHeight), 6f, 6f, strokePaint)
            canvas.drawRoundRect(RectF(dedLeft, cursorY, dedRight, cursorY + boxHeight), 6f, 6f, strokePaint)

            var yEarn = cursorY + 18f
            for ((label, amt) in earningsLines) {
                textPaint.textSize = 10f
                textPaint.isFakeBoldText = false
                textPaint.color = Color.rgb(30, 41, 59)
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(label, earnRight - 10f, yEarn, textPaint)

                textPaint.textAlign = Paint.Align.LEFT
                textPaint.isFakeBoldText = true
                textPaint.color = Color.rgb(5, 150, 105)
                canvas.drawText(String.format(Locale.US, "%.2f", amt), earnLeft + 10f, yEarn, textPaint)
                yEarn += ledgerRowH
            }

            var yDed = cursorY + 18f
            for ((label, amt) in deductionsLines) {
                textPaint.textSize = 10f
                textPaint.isFakeBoldText = false
                textPaint.color = Color.rgb(30, 41, 59)
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(label, dedRight - 10f, yDed, textPaint)

                textPaint.textAlign = Paint.Align.LEFT
                textPaint.isFakeBoldText = true
                textPaint.color = if (amt > 0.0) Color.rgb(220, 38, 38) else Color.rgb(100, 116, 139)
                canvas.drawText(String.format(Locale.US, "%.2f", amt), dedLeft + 10f, yDed, textPaint)
                yDed += ledgerRowH
            }

            val totalsY = cursorY + boxHeight - 10f
            fillPaint.color = Color.rgb(226, 232, 240)
            canvas.drawLine(earnLeft + 8f, totalsY - 16f, earnRight - 8f, totalsY - 16f, fillPaint)
            canvas.drawLine(dedLeft + 8f, totalsY - 16f, dedRight - 8f, totalsY - 16f, fillPaint)

            textPaint.textSize = 11f
            textPaint.isFakeBoldText = true
            textPaint.color = Color.rgb(6, 95, 70)
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("إجمالي المستحقات:", earnRight - 10f, totalsY, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(String.format(Locale.US, "%.2f ج.م", breakdown.grossSalary), earnLeft + 10f, totalsY, textPaint)

            textPaint.color = Color.rgb(185, 28, 28)
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("إجمالي الخصومات:", dedRight - 10f, totalsY, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(String.format(Locale.US, "%.2f ج.م", breakdown.totalDeductions), dedLeft + 10f, totalsY, textPaint)

            // 5. Net Salary Highlight Banner
            cursorY += boxHeight + 16f
            fillPaint.color = Color.rgb(236, 253, 245)
            canvas.drawRoundRect(RectF(margin, cursorY, rightX, cursorY + 62f), 10f, 10f, fillPaint)
            strokePaint.color = Color.rgb(16, 185, 129)
            strokePaint.strokeWidth = 1.5f
            canvas.drawRoundRect(RectF(margin, cursorY, rightX, cursorY + 62f), 10f, 10f, strokePaint)
            strokePaint.strokeWidth = 1f

            textPaint.color = Color.rgb(6, 95, 70)
            textPaint.textSize = 14f
            textPaint.isFakeBoldText = true
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("صافي المرتب المستحق للدفع (Net Pay):", rightX - 16f, cursorY + 26f, textPaint)

            textPaint.textSize = 17f
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(String.format(Locale.US, "%.2f ج.م", breakdown.netSalary), margin + 16f, cursorY + 28f, textPaint)

            textPaint.textSize = 10f
            textPaint.isFakeBoldText = false
            textPaint.color = Color.rgb(55, 65, 81)
            textPaint.textAlign = Paint.Align.RIGHT
            val taxInfo = breakdown.taxDetail
            canvas.drawText(
                "الوعاء الضريبي السنوي: ${String.format(Locale.US, "%.0f", taxInfo.annualTaxablePool)} ج.م  •  الإعفاء الشخصي: ${String.format(Locale.US, "%.0f", taxInfo.annualPersonalExemption)} ج.م  •  ${taxInfo.lawNameAr}",
                rightX - 16f,
                cursorY + 48f,
                textPaint
            )

            // 6. Optional Actual Finalized Snapshot Bar
            if (breakdown.isSnapshotFinalized && breakdown.actualNetSalary != null) {
                cursorY += 74f
                fillPaint.color = Color.rgb(254, 249, 195)
                canvas.drawRoundRect(RectF(margin, cursorY, rightX, cursorY + 42f), 8f, 8f, fillPaint)
                strokePaint.color = Color.rgb(245, 158, 11)
                canvas.drawRoundRect(RectF(margin, cursorY, rightX, cursorY + 42f), 8f, 8f, strokePaint)

                textPaint.color = Color.rgb(146, 64, 14)
                textPaint.textSize = 10.5f
                textPaint.isFakeBoldText = true
                textPaint.textAlign = Paint.Align.RIGHT
                val actNet = breakdown.actualNetSalary
                val diff = actNet - breakdown.netSalary
                canvas.drawText(
                    "مفردات الصرف الفعلي المسجلة: الصافي الفعلي ${String.format(Locale.US, "%.2f", actNet)} ج.م  (الفرق عن المحسوب: ${String.format(Locale.US, "%+.2f", diff)} ج.م)",
                    rightX - 14f,
                    cursorY + 25f,
                    textPaint
                )
            }

            // Footer
            textPaint.color = Color.rgb(100, 116, 139)
            textPaint.textSize = 9f
            textPaint.isFakeBoldText = false
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(
                "تم إصدار كشف مفردات المرتب آلياً عبر Attendance Pro | حضور برو",
                pageWidth / 2f,
                (pageHeight - 24).toFloat(),
                textPaint
            )

            pdfDocument.finishPage(page)

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeEmp = (employee?.code ?: "admin").replace(Regex("[^A-Za-z0-9_-]"), "_")
            val file = File(exportDir, "Payslip_${safeEmp}_${breakdown.month.replace("-", "_")}.pdf")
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
