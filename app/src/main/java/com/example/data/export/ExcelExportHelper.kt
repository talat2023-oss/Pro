package com.example.data.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.leaves.LeaveCalculator
import com.example.data.model.AttendanceRecord
import com.example.data.model.Employee
import com.example.data.model.LeaveReportSummary
import com.example.data.model.MonthlyPayrollBreakdown
import com.example.data.model.MonthlySummary
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.Locale

object ExcelExportHelper {

    /**
     * تصدير تقرير الحضور الشهري بصيغة CSV المتوافقة تماماً مع Microsoft Excel
     */
    fun exportMonthlyReportToCsv(
        context: Context,
        month: String,
        companyName: String,
        summaries: List<MonthlySummary>
    ): File? {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val fileName = "Attendance_Report_${month.replace("-", "_")}.csv"
            val file = File(exportDir, fileName)

            FileOutputStream(file).use { fos ->
                fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                    writer.append("\"تقرير الحضور والانصراف والسهر والسبت والبيات والإضافي\"\n")
                    writer.append("\"المنشأة:\",\"$companyName\"\n")
                    writer.append("\"الشهر:\",\"$month\"\n")
                    writer.append("\"العملة:\",\"جنيه مصري (EGP)\"\n")
                    writer.append("\"تاريخ الاستخراج:\",\"${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(java.util.Date())}\"\n\n")

                    writer.append("\"م\",\"كود الموظف\",\"اسم الموظف\",\"القسم\",\"أيام الحضور\",\"أيام الغياب\",\"أيام نص يوم\",\"دقائق نقص نص يوم\",\"إجازة سنوية\",\"إجازة عارضة\",\"إجازة مرضية\",\"إجازة مصنع\",\"أيام السهر\",\"ساعات السهر\",\"أيام السبت\",\"سبت+سهرة\",\"أيام البيات\",\"إجمالي ساعات الإضافي\",\"بدل الوجبات (ج.م)\",\"مستحقات الإضافي والسهر (ج.م)\"\n")

                    var totalPresent = 0
                    var totalAbsent = 0
                    var totalHalfDays = 0
                    var totalHalfDayMissedMins = 0
                    var totalOvertimeHours = 0.0
                    var totalNightHours = 0.0
                    var totalMeals = 0.0

                    summaries.forEachIndexed { index, s ->
                        totalPresent += s.presentDays
                        totalAbsent += s.absentDays
                        totalHalfDays += s.halfDays
                        totalHalfDayMissedMins += s.halfDayMissedMinutesTotal
                        totalOvertimeHours += s.overtimeHoursTotal
                        totalNightHours += s.nightShiftHoursTotal
                        totalMeals += s.totalMealsAmount

                        val row = listOf(
                            (index + 1).toString(),
                            s.employee.code,
                            s.employee.name,
                            s.employee.department,
                            s.presentDays.toString(),
                            s.absentDays.toString(),
                            s.halfDays.toString(),
                            s.halfDayMissedMinutesTotal.toString(),
                            s.vacationDays.toString(),
                            s.casualLeaveDays.toString(),
                            s.sickDays.toString(),
                            s.factoryHolidayDays.toString(),
                            s.nightShiftDays.toString(),
                            String.format(Locale.US, "%.1f", s.nightShiftHoursTotal),
                            s.saturdayDays.toString(),
                            s.saturdayWithNightDays.toString(),
                            s.overnightDays.toString(),
                            String.format(Locale.US, "%.1f", s.overtimeHoursTotal),
                            String.format(Locale.US, "%.2f", s.totalMealsAmount),
                            String.format(Locale.US, "%.2f", s.estimatedOvertimePay + s.estimatedNightShiftPay)
                        ).joinToString(separator = ",", transform = { "\"$it\"" })

                        writer.append("$row\n")
                    }

                    writer.append("\n\"الإجمالي العام\",\"-\",\"-\",\"-\",\"$totalPresent\",\"$totalAbsent\",\"$totalHalfDays\",\"$totalHalfDayMissedMins\",\"-\",\"-\",\"-\",\"-\",\"-\",\"${String.format(Locale.US, "%.1f", totalNightHours)}\",\"-\",\"-\",\"-\",\"${String.format(Locale.US, "%.1f", totalOvertimeHours)}\",\"${String.format(Locale.US, "%.2f", totalMeals)}\",\"-\"\n")
                }
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * تصدير تقرير المرتبات والحضور والضرائب (شهري أو سنوي) إلى Excel CSV
     */
    fun exportPayrollReportToCsv(
        context: Context,
        title: String,
        companyName: String,
        breakdowns: List<MonthlyPayrollBreakdown>
    ): File? {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = title.replace(" ", "_").replace("-", "_")
            val file = File(exportDir, "Payroll_Report_$safeName.csv")

            FileOutputStream(file).use { fos ->
                fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                    writer.append("\"تقرير المرتبات والحضور والضرائب - Attendance Pro\"\n")
                    writer.append("\"المنشأة:\",\"$companyName\"\n")
                    writer.append("\"الفترة:\",\"$title\"\n")
                    writer.append("\"العملة:\",\"جنيه مصري (EGP)\"\n\n")

                    writer.append("\"الشهر\",\"حضور\",\"غياب\",\"نص يوم\",\"إجازات\",\"سهرات\",\"أيام السبت\",\"سبت+سهرة\",\"البيات\",\"ساعات الإضافي\",\"قيمة الإضافي (بدون وجبة)\",\"بدل الوجبات\",\"الأساسي\",\"إجمالي المرتب\",\"خصم الغياب/التأخير/نص يوم\",\"التأمين الاجتماعي\",\"الوعاء الضريبي الشهري\",\"ضريبة المرتبات\",\"خصومات أخرى\",\"صافي القبض\"\n")

                    var sumGross = 0.0
                    var sumAttDed = 0.0
                    var sumInsurance = 0.0
                    var sumTax = 0.0
                    var sumNet = 0.0
                    var sumOtPay = 0.0
                    var sumMeals = 0.0

                    breakdowns.forEach { b ->
                        val attDed = b.absenceDeduction + b.lateDeduction + b.halfDayDeduction + b.sickDeduction
                        sumGross += b.grossSalary
                        sumAttDed += attDed
                        sumInsurance += b.socialInsurance
                        sumTax += b.monthlyTax
                        sumNet += b.netSalary
                        sumOtPay += b.totalOvertimePayExcludingMeals
                        sumMeals += b.overtimeMealsAmount

                        val leaves = b.annualLeaveDays + b.casualLeaveDays + b.sickDays + b.factoryHolidayDays
                        val row = listOf(
                            b.month,
                            b.presentDays.toString(),
                            b.absentDays.toString(),
                            b.halfDays.toString(),
                            leaves.toString(),
                            b.nightShiftCount.toString(),
                            b.saturdayCount.toString(),
                            b.saturdayWithNightCount.toString(),
                            b.overnightCount.toString(),
                            String.format(Locale.US, "%.1f", b.totalOvertimeHours),
                            String.format(Locale.US, "%.2f", b.totalOvertimePayExcludingMeals),
                            String.format(Locale.US, "%.2f", b.overtimeMealsAmount),
                            String.format(Locale.US, "%.2f", b.basicSalary),
                            String.format(Locale.US, "%.2f", b.grossSalary),
                            String.format(Locale.US, "%.2f", attDed),
                            String.format(Locale.US, "%.2f", b.socialInsurance),
                            String.format(Locale.US, "%.2f", b.taxDetail.monthlyTaxablePool),
                            String.format(Locale.US, "%.2f", b.monthlyTax),
                            String.format(Locale.US, "%.2f", b.otherDeductions + b.customDeductionsTotal),
                            String.format(Locale.US, "%.2f", b.netSalary)
                        ).joinToString(",") { "\"$it\"" }
                        writer.append("$row\n")
                    }

                    writer.append("\n\"الإجمالي\",\"-\",\"-\",\"-\",\"-\",\"-\",\"-\",\"-\",\"-\",\"-\",\"${String.format(Locale.US, "%.2f", sumOtPay)}\",\"${String.format(Locale.US, "%.2f", sumMeals)}\",\"-\",\"${String.format(Locale.US, "%.2f", sumGross)}\",\"${String.format(Locale.US, "%.2f", sumAttDed)}\",\"${String.format(Locale.US, "%.2f", sumInsurance)}\",\"-\",\"${String.format(Locale.US, "%.2f", sumTax)}\",\"-\",\"${String.format(Locale.US, "%.2f", sumNet)}\"\n")
                }
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * تصدير مصفوفة الحضور اليومية لجميع موظفي الشهر (جدول الأيام من 1 إلى 31)
     */
    fun exportDailyMatrixToCsv(
        context: Context,
        month: String,
        daysInMonth: Int,
        employees: List<Employee>,
        records: List<AttendanceRecord>
    ): File? {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val fileName = "Attendance_Matrix_${month.replace("-", "_")}.csv"
            val file = File(exportDir, fileName)

            val recordMap = records.associateBy { "${it.employeeId}_${it.date}" }

            FileOutputStream(file).use { fos ->
                fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                    writer.append("\"جدول الحضور اليومي لشهر $month\"\n")

                    val headers = mutableListOf("كود", "اسم الموظف", "القسم")
                    for (d in 1..daysInMonth) {
                        headers.add("يوم $d")
                    }
                    headers.add("إجمالي الحضور")
                    headers.add("إجمالي الإضافي (ساعة)")
                    headers.add("إجمالي السهر (ساعة)")

                    writer.append(headers.joinToString(",") { "\"$it\"" } + "\n")

                    employees.forEach { emp ->
                        val row = mutableListOf(emp.code, emp.name, emp.department)
                        var presentCount = 0
                        var totalOt = 0.0
                        var totalNight = 0.0

                        for (d in 1..daysInMonth) {
                            val dateStr = String.format(Locale.US, "%s-%02d", month, d)
                            val rec = recordMap["${emp.id}_$dateStr"]
                            if (rec != null) {
                                var cell = rec.status
                                if (rec.hasOvertime || rec.overtimeHours > 0) {
                                    cell += "+OT(${rec.overtimeHours}h)"
                                    totalOt += rec.overtimeHours
                                }
                                if (rec.hasNightShift || rec.nightShiftHours > 0) {
                                    cell += "+O(${rec.nightShiftHours}h)"
                                    totalNight += rec.nightShiftHours
                                }
                                if (rec.status == "1") presentCount++
                                row.add(cell)
                            } else {
                                row.add("-")
                            }
                        }

                        row.add(presentCount.toString())
                        row.add(String.format(Locale.US, "%.1f", totalOt))
                        row.add(String.format(Locale.US, "%.1f", totalNight))

                        writer.append(row.joinToString(",") { "\"$it\"" } + "\n")
                    }
                }
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * تصدير تقرير الإجازات الشهري أو السنوي (Excel CSV)
     */
    fun exportLeaveReportToCsv(
        context: Context,
        companyName: String,
        summary: LeaveReportSummary
    ): File? {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safePeriod = summary.periodLabel.replace("-", "_")
            val file = File(exportDir, "Leaves_Report_$safePeriod.csv")

            FileOutputStream(file).use { fos ->
                fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                    val modeLabel = if (summary.isAnnualMode) "التقرير السنوي للإجازات" else "التقرير الشهري للإجازات"
                    writer.append("\"$modeLabel - Attendance Pro\"\n")
                    writer.append("\"المنشأة:\",\"$companyName\"\n")
                    writer.append("\"الفترة:\",\"${summary.periodLabel}\"\n")
                    writer.append("\"تاريخ الاستخراج:\",\"${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(java.util.Date())}\"\n\n")

                    writer.append("\"كود الموظف\",\"اسم الموظف\",\"القسم\",\"سنوية (إجمالي)\",\"سنوية (مخصوم)\",\"عارضة (إجمالي)\",\"عارضة (مخصوم)\",\"مرضية (إجمالي)\",\"مرضية (خاضع للخصم)\",\"مصنع (إجمالي)\",\"مصنع (مخصوم)\",\"أيام راحة مستبعدة\",\"عطلات رسمية مستبعدة\",\"إجمالي الإجازات\",\"إجمالي المخصوم من الرصيد\",\"المتبقي سنوي (${summary.year})\",\"المتبقي عارض (${summary.year})\",\"أجر اليوم الأساسي\",\"خصم المرضي (ج.م)\"\n")

                    summary.rows.forEach { r ->
                        val row = listOf(
                            r.employeeCode,
                            r.employeeName,
                            r.department,
                            r.annualDays.toString(),
                            r.annualDeductedDays.toString(),
                            r.casualDays.toString(),
                            r.casualDeductedDays.toString(),
                            r.sickDays.toString(),
                            r.sickBillableDays.toString(),
                            r.factoryDays.toString(),
                            r.factoryDeductedDays.toString(),
                            r.excludedWeekendDays.toString(),
                            r.excludedOfficialHolidayDays.toString(),
                            r.totalLeaveDays.toString(),
                            r.totalDeductedDays.toString(),
                            LeaveCalculator.formatDaysText(r.annualRemaining),
                            LeaveCalculator.formatDaysText(r.casualRemaining),
                            String.format(Locale.US, "%.2f", r.dailyBasicRate),
                            String.format(Locale.US, "%.2f", r.sickSalaryDeduction)
                        ).joinToString(",") { "\"$it\"" }
                        writer.append("$row\n")
                    }

                    writer.append("\n\"الإجمالي العام\",\"-\",\"-\",\"${summary.totalAnnualDays}\",\"${summary.totalAnnualDeductedDays}\",\"${summary.totalCasualDays}\",\"${summary.totalCasualDeductedDays}\",\"${summary.totalSickDays}\",\"${summary.totalSickBillableDays}\",\"${summary.totalFactoryDays}\",\"${summary.totalFactoryDeductedDays}\",\"${summary.totalExcludedWeekendDays}\",\"${summary.totalExcludedOfficialHolidayDays}\",\"${summary.totalAllLeaveDays}\",\"${summary.totalAllDeductedDays}\",\"${LeaveCalculator.formatDaysText(summary.totalAnnualRemaining)}\",\"${LeaveCalculator.formatDaysText(summary.totalCasualRemaining)}\",\"-\",\"${String.format(Locale.US, "%.2f", summary.totalSickSalaryDeduction)}\"\n")
                }
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun shareExportedFile(context: Context, file: File, mimeType: String = "text/csv") {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "مشاركة الملف عبر:")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
