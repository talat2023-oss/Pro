package com.example.data.model

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class ShinshinExitPermissionData(
    val employeeCode: String,
    val employeeName: String,
    val jobTitle: String,
    val department: String,
    val section: String = "",
    val date: String, // YYYY-MM-DD
    val timeFrom: String, // e.g. "12:30"
    val timeTo: String, // e.g. "17:00"
    val reason: String = "إذن خروج نصف يوم"
)

@JsonClass(generateAdapter = true)
data class ShinshinExitPermissionCalibration(
    val empCode: ShinshinFieldCoord,
    val dateDay: ShinshinFieldCoord,
    val dateMonth: ShinshinFieldCoord,
    val dateYear: ShinshinFieldCoord,
    val empName: ShinshinFieldCoord,
    val jobTitle: ShinshinFieldCoord,
    val department: ShinshinFieldCoord,
    val timeFrom: ShinshinFieldCoord,
    val timeTo: ShinshinFieldCoord,
    val reason: ShinshinFieldCoord
) {
    fun allFields(): List<ShinshinFieldCoord> = listOf(
        empCode,
        dateDay,
        dateMonth,
        dateYear,
        empName,
        jobTitle,
        department,
        timeFrom,
        timeTo,
        reason
    )

    fun withUpdatedField(updated: ShinshinFieldCoord): ShinshinExitPermissionCalibration = when (updated.key) {
        KEY_EMP_CODE -> copy(empCode = updated)
        KEY_DATE_DAY -> copy(dateDay = updated)
        KEY_DATE_MONTH -> copy(dateMonth = updated)
        KEY_DATE_YEAR -> copy(dateYear = updated)
        KEY_EMP_NAME -> copy(empName = updated)
        KEY_JOB_TITLE -> copy(jobTitle = updated)
        KEY_DEPARTMENT -> copy(department = updated)
        KEY_TIME_FROM -> copy(timeFrom = updated)
        KEY_TIME_TO -> copy(timeTo = updated)
        KEY_REASON -> copy(reason = updated)
        else -> this
    }

    fun toJson(): String = jsonAdapter.toJson(this)

    companion object {
        const val KEY_EMP_CODE = "exit_emp_code"
        const val KEY_DATE_DAY = "exit_date_day"
        const val KEY_DATE_MONTH = "exit_date_month"
        const val KEY_DATE_YEAR = "exit_date_year"
        const val KEY_EMP_NAME = "exit_emp_name"
        const val KEY_JOB_TITLE = "exit_job_title"
        const val KEY_DEPARTMENT = "exit_department"
        const val KEY_TIME_FROM = "exit_time_from"
        const val KEY_TIME_TO = "exit_time_to"
        const val KEY_REASON = "exit_reason"

        private val moshi: Moshi = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
        private val jsonAdapter = moshi.adapter(ShinshinExitPermissionCalibration::class.java)

        fun fromJson(json: String): ShinshinExitPermissionCalibration {
            if (json.isBlank()) return default()
            return runCatching { jsonAdapter.fromJson(json) }.getOrNull() ?: default()
        }

        /**
         * Measured pixel coordinates from official SHINSHIN Exit / Late Permission form PNG.
         * Strictly targets the Arabic right-side dotted slots ONLY, keeping the English left side
         * and all 3 signature slots 100% untouched.
         */
        fun default(): ShinshinExitPermissionCalibration = ShinshinExitPermissionCalibration(
            empCode = ShinshinFieldCoord(KEY_EMP_CODE, "الكود", "Code", 0.758f, 0.2155f, 22f, 0.23f),
            dateDay = ShinshinFieldCoord(KEY_DATE_DAY, "اليوم (التاريخ)", "Date Day", 0.814f, 0.2575f, 20f, 0.056f),
            dateMonth = ShinshinFieldCoord(KEY_DATE_MONTH, "الشهر (التاريخ)", "Date Month", 0.737f, 0.2575f, 20f, 0.056f),
            dateYear = ShinshinFieldCoord(KEY_DATE_YEAR, "السنة (التاريخ)", "Date Year", 0.655f, 0.2575f, 20f, 0.072f),
            empName = ShinshinFieldCoord(KEY_EMP_NAME, "اسم الموظف", "Employee Name", 0.660f, 0.3065f, 21f, 0.28f),
            jobTitle = ShinshinFieldCoord(KEY_JOB_TITLE, "الوظيفة", "Position", 0.700f, 0.3555f, 20f, 0.27f),
            department = ShinshinFieldCoord(KEY_DEPARTMENT, "الإدارة", "Department", 0.705f, 0.4030f, 20f, 0.27f),
            timeFrom = ShinshinFieldCoord(KEY_TIME_FROM, "الوقت من", "Time From", 0.720f, 0.4518f, 19.5f, 0.19f),
            timeTo = ShinshinFieldCoord(KEY_TIME_TO, "إلى", "Time To", 0.305f, 0.4518f, 19.5f, 0.11f),
            reason = ShinshinFieldCoord(KEY_REASON, "سبب الإذن", "Permission Reason", 0.675f, 0.5038f, 20f, 0.28f)
        )
    }
}
