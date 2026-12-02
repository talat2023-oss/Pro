package com.example.data.model

data class MonthlySummary(
    val employee: Employee,
    val month: String, // صيغة YYYY-MM
    val presentDays: Int, // أيام الحضور (1)
    val absentDays: Int, // أيام الغياب (0)
    val sickDays: Int, // إجازات مرضية (S)
    val vacationDays: Int, // إجازات سنوية/عادية (V)
    val lateDays: Int, // أيام التأخير (L)
    val lateMinutesTotal: Int, // مجموع دقائق التأخير
    val nightShiftDays: Int, // إجمالي أيام السهر (O)
    val nightShiftHoursTotal: Double, // إجمالي ساعات السهر
    val overtimeDays: Int, // إجمالي أيام الإضافي
    val overtimeHoursTotal: Double, // إجمالي ساعات الإضافي
    val actualWorkingDays: Int, // إجمالي أيام العمل الفعلية
    val totalRecordedDays: Int, // إجمالي الأيام المسجلة
    val estimatedOvertimePay: Double = 0.0,
    val estimatedNightShiftPay: Double = 0.0,
    // Extended counts for all 11 attendance statuses
    val casualLeaveDays: Int = 0, // إجازة عارضة (C)
    val factoryHolidayDays: Int = 0, // إجازة مصنع (FH)
    val overnightDays: Int = 0, // أيام البيات (ON)
    val saturdayDays: Int = 0, // أيام السبت العادية (SAT)
    val saturdayWithNightDays: Int = 0, // أيام السبت مع السهرة
    val fridayWorkDays: Int = 0, // عمل الجمعة (FRI)
    val officialHolidayWorkDays: Int = 0, // عمل الإجازات الرسمية (OH)
    val totalMealsAmount: Double = 0.0, // بدل وجبات الإضافي
    val halfDays: Int = 0, // أيام نص يوم (HD)
    val halfDayMissedMinutesTotal: Int = 0 // دقائق النقص في أيام نص يوم
)
