package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

/**
 * الإعدادات الرئيسية للمرتب وقواعد الحساب:
 * - employeeId = 0L: القالب الافتراضي وسياسة الإضافي والضرائب العامة
 * - employeeId > 0L: إعدادات المرتب والبدلات الخاصة بكل موظف على حدة
 */
@JsonClass(generateAdapter = true)
@Entity(tableName = "salary_profiles")
data class SalaryProfile(
    @PrimaryKey
    val employeeId: Long = 0L,
    val basicSalary: Double = 0.0, // الراتب الأساسي
    val socialInsurance: Double = 0.0, // التأمين الاجتماعي
    val fixedAllowances: Double = 0.0, // البدلات الثابتة
    val workAllowance: Double = 0.0, // بدل العمل
    val mealAllowance: Double = 0.0, // بدل الوجبة الثابت
    val specialAllowance: Double = 0.0, // البدل الخاص
    val attendanceBonus: Double = 0.0, // حافز الحضور
    val otherFixedEarnings: Double = 0.0, // مستحقات ثابتة أخرى
    val otherDeductions: Double = 0.0, // خصومات أخرى
    val monthlyWorkingHours: Double = 240.0, // ساعات العمل الشهرية (افتراضياً 240)

    // قواعد السهر والسبت والبيات (قابلة للتعديل من الإعدادات)
    val nightShiftHours: Int = 3, // السهرة العادية 3 ساعات
    val nightShiftMultipliers: String = "1.70,1.35,1.35", // معاملات ساعات السهرة
    val overtimeMealAmount: Double = 85.0, // بدل وجبة السهرة / السبت
    val saturdayHours: Double = 16.0, // ساعات يوم السبت العادي
    val saturdayNightHours: Double = 22.0, // ساعات السبت مع السهرة
    val overnightHours: Double = 25.5, // ساعات البيات

    // قواعد عمل الجمعة والإجازات الرسمية (يحددها المستخدم من الإعدادات)
    val fridayCalcMode: String = "HOURS_MULTIPLIER", // HOURS_MULTIPLIER | FIXED_HOURS | DAY_MULTIPLE | NONE
    val fridayHours: Double = 0.0,
    val fridayMultiplier: Double = 0.0,
    val fridayIncludeMeal: Boolean = false,

    val officialHolidayCalcMode: String = "HOURS_MULTIPLIER", // HOURS_MULTIPLIER | FIXED_HOURS | DAY_MULTIPLE | NONE
    val officialHolidayHours: Double = 0.0,
    val officialHolidayMultiplier: Double = 0.0,
    val officialHolidayIncludeMeal: Boolean = false,

    // إعدادات الضرائب المصرية
    val taxYear: Int = 2025, // سنة الضريبة المختارة (2024/2025/2026 = قانون 7 لسنة 2024)
    val personalExemptionAnnual: Double = 20000.0, // الإعفاء الشخصي السنوي
    val customTaxBracketsJson: String = "", // شرائح مخصصة عند اختيار CUSTOM
    val isMealAllowanceTaxExempt: Boolean = false, // هل بدل الوجبة معفى من الضريبة
    val isSpecialAllowanceTaxExempt: Boolean = false, // هل البدل الخاص معفى من الضريبة

    // نسبة خصم الإجازة المرضية من الأجر اليومي الأساسي (افتراضياً 75%)
    val sickLeaveDeductionRate: Double = 0.75,

    // حماية الإعدادات من التعديل غير المقصود
    val settingsLocked: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * بنود المرتب الإضافية / القابلة للإضافة والتعديل والحذف (لكل الموظفين أو لموظف محدد)
 */
@JsonClass(generateAdapter = true)
@Entity(tableName = "salary_items")
data class SalaryItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val employeeId: Long = 0L, // 0L = ينطبق على جميع الموظفين، > 0L = مخصص لموظف بعينه
    val name: String, // اسم البند
    val amount: Double, // القيمة
    val isFixed: Boolean = true, // ثابت أم متغير
    val isTaxable: Boolean = true, // خاضع للضريبة أم معفى وفق القانون
    val isInsurable: Boolean = false, // يدخل في حساب التأمين أم لا
    val isDeduction: Boolean = false, // خصم أم استحقاق
    val category: String = "EARNING", // EARNING | BONUS | PRIOR_DUES | DEDUCTION
    val calculationMethod: String = "FIXED_AMOUNT", // FIXED_AMOUNT | PERCENT_OF_BASIC | PER_ATTENDED_DAY | PER_HOUR
    val monthScope: String = "", // "" لجميع الشهور، أو "YYYY-MM" لشهر محدد
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val cloudId: String = ""
)

/**
 * لقطة تاريخية لإعدادات كل شهر لكل موظف + بيانات مطابقة مفردات المرتب الفعلية
 */
@JsonClass(generateAdapter = true)
@Entity(tableName = "monthly_salary_snapshots")
data class MonthlySalarySnapshot(
    @PrimaryKey
    val snapshotKey: String = "0_", // "${employeeId}_${month}"
    val employeeId: Long = 0L,
    val month: String, // YYYY-MM
    val basicSalary: Double = 0.0,
    val socialInsurance: Double = 0.0,
    val fixedAllowances: Double = 0.0,
    val workAllowance: Double = 0.0,
    val mealAllowance: Double = 0.0,
    val specialAllowance: Double = 0.0,
    val attendanceBonus: Double = 0.0,
    val otherFixedEarnings: Double = 0.0,
    val otherDeductions: Double = 0.0,
    val monthlyWorkingHours: Double = 240.0,
    val nightShiftHours: Int = 3,
    val nightShiftMultipliers: String = "1.70,1.35,1.35",
    val overtimeMealAmount: Double = 85.0,
    val saturdayHours: Double = 16.0,
    val saturdayNightHours: Double = 22.0,
    val overnightHours: Double = 25.5,
    val fridayCalcMode: String = "HOURS_MULTIPLIER",
    val fridayHours: Double = 0.0,
    val fridayMultiplier: Double = 0.0,
    val fridayIncludeMeal: Boolean = false,
    val officialHolidayCalcMode: String = "HOURS_MULTIPLIER",
    val officialHolidayHours: Double = 0.0,
    val officialHolidayMultiplier: Double = 0.0,
    val officialHolidayIncludeMeal: Boolean = false,
    val taxYear: Int = 2025,
    val personalExemptionAnnual: Double = 20000.0,
    val customTaxBracketsJson: String = "",
    val isMealAllowanceTaxExempt: Boolean = false,
    val isSpecialAllowanceTaxExempt: Boolean = false,
    val isFinalized: Boolean = false, // إذا تم تجميد الشهر لا يتأثر بتعديلات الإعدادات الرئيسية
    val sickLeaveDeductionRate: Double = 0.75,

    // بيانات مطابقة مفردات المرتب الفعلية
    val actualGrossSalary: Double? = null,
    val actualSocialInsurance: Double? = null,
    val actualTax: Double? = null,
    val actualNetSalary: Double? = null,
    val actualNote: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toProfile(): SalaryProfile = SalaryProfile(
        employeeId = employeeId,
        basicSalary = basicSalary,
        socialInsurance = socialInsurance,
        fixedAllowances = fixedAllowances,
        workAllowance = workAllowance,
        mealAllowance = mealAllowance,
        specialAllowance = specialAllowance,
        attendanceBonus = attendanceBonus,
        otherFixedEarnings = otherFixedEarnings,
        otherDeductions = otherDeductions,
        monthlyWorkingHours = monthlyWorkingHours,
        nightShiftHours = nightShiftHours,
        nightShiftMultipliers = nightShiftMultipliers,
        overtimeMealAmount = overtimeMealAmount,
        saturdayHours = saturdayHours,
        saturdayNightHours = saturdayNightHours,
        overnightHours = overnightHours,
        fridayCalcMode = fridayCalcMode,
        fridayHours = fridayHours,
        fridayMultiplier = fridayMultiplier,
        fridayIncludeMeal = fridayIncludeMeal,
        officialHolidayCalcMode = officialHolidayCalcMode,
        officialHolidayHours = officialHolidayHours,
        officialHolidayMultiplier = officialHolidayMultiplier,
        officialHolidayIncludeMeal = officialHolidayIncludeMeal,
        taxYear = taxYear,
        personalExemptionAnnual = personalExemptionAnnual,
        customTaxBracketsJson = customTaxBracketsJson,
        isMealAllowanceTaxExempt = isMealAllowanceTaxExempt,
        isSpecialAllowanceTaxExempt = isSpecialAllowanceTaxExempt,
        sickLeaveDeductionRate = sickLeaveDeductionRate
    )

    companion object {
        fun keyFor(employeeId: Long, month: String): String = "${employeeId}_$month"

        fun fromProfile(
            month: String,
            profile: SalaryProfile,
            existing: MonthlySalarySnapshot? = null,
            employeeId: Long = profile.employeeId
        ): MonthlySalarySnapshot {
            return MonthlySalarySnapshot(
                snapshotKey = keyFor(employeeId, month),
                employeeId = employeeId,
                month = month,
                basicSalary = profile.basicSalary,
                socialInsurance = profile.socialInsurance,
                fixedAllowances = profile.fixedAllowances,
                workAllowance = profile.workAllowance,
                mealAllowance = profile.mealAllowance,
                specialAllowance = profile.specialAllowance,
                attendanceBonus = profile.attendanceBonus,
                otherFixedEarnings = profile.otherFixedEarnings,
                otherDeductions = profile.otherDeductions,
                monthlyWorkingHours = profile.monthlyWorkingHours,
                nightShiftHours = profile.nightShiftHours,
                nightShiftMultipliers = profile.nightShiftMultipliers,
                overtimeMealAmount = profile.overtimeMealAmount,
                saturdayHours = profile.saturdayHours,
                saturdayNightHours = profile.saturdayNightHours,
                overnightHours = profile.overnightHours,
                fridayCalcMode = profile.fridayCalcMode,
                fridayHours = profile.fridayHours,
                fridayMultiplier = profile.fridayMultiplier,
                fridayIncludeMeal = profile.fridayIncludeMeal,
                officialHolidayCalcMode = profile.officialHolidayCalcMode,
                officialHolidayHours = profile.officialHolidayHours,
                officialHolidayMultiplier = profile.officialHolidayMultiplier,
                officialHolidayIncludeMeal = profile.officialHolidayIncludeMeal,
                taxYear = profile.taxYear,
                personalExemptionAnnual = profile.personalExemptionAnnual,
                customTaxBracketsJson = profile.customTaxBracketsJson,
                isMealAllowanceTaxExempt = profile.isMealAllowanceTaxExempt,
                isSpecialAllowanceTaxExempt = profile.isSpecialAllowanceTaxExempt,
                isFinalized = existing?.isFinalized ?: false,
                sickLeaveDeductionRate = profile.sickLeaveDeductionRate,
                actualGrossSalary = existing?.actualGrossSalary,
                actualSocialInsurance = existing?.actualSocialInsurance,
                actualTax = existing?.actualTax,
                actualNetSalary = existing?.actualNetSalary,
                actualNote = existing?.actualNote ?: "",
                updatedAt = System.currentTimeMillis()
            )
        }
    }
}
