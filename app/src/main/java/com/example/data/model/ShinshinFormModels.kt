package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class ShinshinFieldCoord(
    val key: String,
    val labelAr: String,
    val labelEn: String,
    val x: Float,
    val y: Float,
    val fontSize: Float = 20f,
    val maxWidthFraction: Float = 0.28f
)

@JsonClass(generateAdapter = true)
data class ShinshinFormCalibration(
    val reqDay: ShinshinFieldCoord,
    val reqMonth: ShinshinFieldCoord,
    val reqYear: ShinshinFieldCoord,
    val checkNormal: ShinshinFieldCoord,
    val checkSudden: ShinshinFieldCoord,
    val checkSick: ShinshinFieldCoord,
    val checkOther: ShinshinFieldCoord,
    val empCode: ShinshinFieldCoord,
    val empName: ShinshinFieldCoord,
    val jobTitle: ShinshinFieldCoord,
    val deptSection: ShinshinFieldCoord,
    val startDay: ShinshinFieldCoord,
    val startMonth: ShinshinFieldCoord,
    val startYear: ShinshinFieldCoord,
    val duration: ShinshinFieldCoord,
    val returnDay: ShinshinFieldCoord,
    val returnMonth: ShinshinFieldCoord,
    val returnYear: ShinshinFieldCoord,
    val replacingEmp: ShinshinFieldCoord,
    val directManager: ShinshinFieldCoord,
    val directSupervisor: ShinshinFieldCoord,
    val normalBefore: ShinshinFieldCoord,
    val normalAfter: ShinshinFieldCoord,
    val suddenBefore: ShinshinFieldCoord,
    val suddenAfter: ShinshinFieldCoord
) {
    fun allFields(): List<ShinshinFieldCoord> = listOf(
        reqDay, reqMonth, reqYear,
        checkNormal, checkSudden, checkSick, checkOther,
        empCode, empName, jobTitle, deptSection,
        startDay, startMonth, startYear, duration,
        returnDay, returnMonth, returnYear,
        replacingEmp, directManager, directSupervisor,
        normalBefore, normalAfter, suddenBefore, suddenAfter
    )

    fun activeFields(): List<ShinshinFieldCoord> = listOf(
        reqDay, reqMonth, reqYear,
        checkNormal, checkSudden, checkSick, checkOther,
        empCode, empName, jobTitle, deptSection,
        startDay, startMonth, startYear, duration,
        returnDay, returnMonth, returnYear,
        replacingEmp
    )

    fun withUpdatedField(updated: ShinshinFieldCoord): ShinshinFormCalibration = when (updated.key) {
        KEY_REQ_DAY -> copy(reqDay = updated)
        KEY_REQ_MONTH -> copy(reqMonth = updated)
        KEY_REQ_YEAR -> copy(reqYear = updated)
        KEY_CHECK_NORMAL -> copy(checkNormal = updated)
        KEY_CHECK_SUDDEN -> copy(checkSudden = updated)
        KEY_CHECK_SICK -> copy(checkSick = updated)
        KEY_CHECK_OTHER -> copy(checkOther = updated)
        KEY_EMP_CODE -> copy(empCode = updated)
        KEY_EMP_NAME -> copy(empName = updated)
        KEY_JOB_TITLE -> copy(jobTitle = updated)
        KEY_DEPT_SECTION -> copy(deptSection = updated)
        KEY_START_DAY -> copy(startDay = updated)
        KEY_START_MONTH -> copy(startMonth = updated)
        KEY_START_YEAR -> copy(startYear = updated)
        KEY_DURATION -> copy(duration = updated)
        KEY_RETURN_DAY -> copy(returnDay = updated)
        KEY_RETURN_MONTH -> copy(returnMonth = updated)
        KEY_RETURN_YEAR -> copy(returnYear = updated)
        KEY_REPLACING_EMP -> copy(replacingEmp = updated)
        KEY_DIRECT_MANAGER -> copy(directManager = updated)
        KEY_DIRECT_SUPERVISOR -> copy(directSupervisor = updated)
        KEY_NORMAL_BEFORE -> copy(normalBefore = updated)
        KEY_NORMAL_AFTER -> copy(normalAfter = updated)
        KEY_SUDDEN_BEFORE -> copy(suddenBefore = updated)
        KEY_SUDDEN_AFTER -> copy(suddenAfter = updated)
        else -> this
    }

    fun toJson(): String = jsonAdapter.toJson(this)

    companion object {
        const val KEY_REQ_DAY = "req_day"
        const val KEY_REQ_MONTH = "req_month"
        const val KEY_REQ_YEAR = "req_year"
        const val KEY_CHECK_NORMAL = "check_normal"
        const val KEY_CHECK_SUDDEN = "check_sudden"
        const val KEY_CHECK_SICK = "check_sick"
        const val KEY_CHECK_OTHER = "check_other"
        const val KEY_EMP_CODE = "emp_code"
        const val KEY_EMP_NAME = "emp_name"
        const val KEY_JOB_TITLE = "job_title"
        const val KEY_DEPT_SECTION = "dept_section"
        const val KEY_START_DAY = "start_day"
        const val KEY_START_MONTH = "start_month"
        const val KEY_START_YEAR = "start_year"
        const val KEY_DURATION = "duration"
        const val KEY_RETURN_DAY = "return_day"
        const val KEY_RETURN_MONTH = "return_month"
        const val KEY_RETURN_YEAR = "return_year"
        const val KEY_REPLACING_EMP = "replacing_emp"
        const val KEY_DIRECT_MANAGER = "direct_manager"
        const val KEY_DIRECT_SUPERVISOR = "direct_supervisor"
        const val KEY_NORMAL_BEFORE = "normal_before"
        const val KEY_NORMAL_AFTER = "normal_after"
        const val KEY_SUDDEN_BEFORE = "sudden_before"
        const val KEY_SUDDEN_AFTER = "sudden_after"

        private val moshi: Moshi = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
        private val jsonAdapter = moshi.adapter(ShinshinFormCalibration::class.java)

        fun fromJson(json: String): ShinshinFormCalibration {
            if (json.isBlank()) return default()
            return runCatching { jsonAdapter.fromJson(json) }.getOrNull() ?: default()
        }

        /**
         * Measured pixel coordinates from original 1055 x 1491 A4 Portrait SHINSHIN form PNG.
         * All text/checkbox positions stay strictly within Arabic right-side slots and HR Balance columns.
         */
        fun default(): ShinshinFormCalibration = ShinshinFormCalibration(
            reqDay = ShinshinFieldCoord(KEY_REQ_DAY, "يوم طلب الإجازة", "Request Day", 0.772f, 0.152f, 19f, 0.055f),
            reqMonth = ShinshinFieldCoord(KEY_REQ_MONTH, "شهر طلب الإجازة", "Request Month", 0.717f, 0.152f, 19f, 0.055f),
            reqYear = ShinshinFieldCoord(KEY_REQ_YEAR, "سنة طلب الإجازة", "Request Year", 0.654f, 0.152f, 19f, 0.075f),
            checkNormal = ShinshinFieldCoord(KEY_CHECK_NORMAL, "علامة إعتيادي", "Check Normal", 0.7060f, 0.2091f, 24f, 0.04f),
            checkSudden = ShinshinFieldCoord(KEY_CHECK_SUDDEN, "علامة عارضة", "Check Sudden", 0.5401f, 0.2086f, 24f, 0.04f),
            checkSick = ShinshinFieldCoord(KEY_CHECK_SICK, "علامة مرضى", "Check Sick", 0.3858f, 0.2084f, 24f, 0.04f),
            checkOther = ShinshinFieldCoord(KEY_CHECK_OTHER, "علامة أخرى", "Check Other", 0.2169f, 0.2086f, 24f, 0.04f),
            empCode = ShinshinFieldCoord(KEY_EMP_CODE, "كود الموظف", "Employee Code", 0.698f, 0.253f, 21f, 0.26f),
            empName = ShinshinFieldCoord(KEY_EMP_NAME, "اسم الموظف", "Employee Name", 0.731f, 0.285f, 21f, 0.32f),
            jobTitle = ShinshinFieldCoord(KEY_JOB_TITLE, "الوظيفة", "Job Title", 0.723f, 0.315f, 21f, 0.30f),
            deptSection = ShinshinFieldCoord(KEY_DEPT_SECTION, "الإدارة / القسم", "Department / Section", 0.724f, 0.347f, 20f, 0.31f),
            startDay = ShinshinFieldCoord(KEY_START_DAY, "يوم القيام بالإجازة", "Start Day", 0.776f, 0.402f, 19f, 0.055f),
            startMonth = ShinshinFieldCoord(KEY_START_MONTH, "شهر القيام بالإجازة", "Start Month", 0.722f, 0.402f, 19f, 0.055f),
            startYear = ShinshinFieldCoord(KEY_START_YEAR, "سنة القيام بالإجازة", "Start Year", 0.660f, 0.402f, 19f, 0.075f),
            duration = ShinshinFieldCoord(KEY_DURATION, "مدة الإجازة", "Duration", 0.704f, 0.426f, 21f, 0.26f),
            returnDay = ShinshinFieldCoord(KEY_RETURN_DAY, "يوم العودة للعمل", "Return Day", 0.812f, 0.473f, 19f, 0.055f),
            returnMonth = ShinshinFieldCoord(KEY_RETURN_MONTH, "شهر العودة للعمل", "Return Month", 0.762f, 0.473f, 19f, 0.055f),
            returnYear = ShinshinFieldCoord(KEY_RETURN_YEAR, "سنة العودة للعمل", "Return Year", 0.700f, 0.473f, 19f, 0.075f),
            replacingEmp = ShinshinFieldCoord(KEY_REPLACING_EMP, "القائم بعمله", "Replacing Employee", 0.701f, 0.557f, 20f, 0.27f),
            directManager = ShinshinFieldCoord(KEY_DIRECT_MANAGER, "يعتمد", "Direct Manager", 0.720f, 0.585f, 20f, 0.28f),
            directSupervisor = ShinshinFieldCoord(KEY_DIRECT_SUPERVISOR, "الرئيس المباشر (الاسم فقط)", "Direct Supervisor Name", 0.647f, 0.614f, 19f, 0.16f),
            normalBefore = ShinshinFieldCoord(KEY_NORMAL_BEFORE, "رصيد إعتيادي قبل", "Normal Before", 0.3052f, 0.784f, 21f, 0.14f),
            normalAfter = ShinshinFieldCoord(KEY_NORMAL_AFTER, "رصيد إعتيادي بعد", "Normal After", 0.3052f, 0.820f, 21f, 0.14f),
            suddenBefore = ShinshinFieldCoord(KEY_SUDDEN_BEFORE, "رصيد عارضة قبل", "Sudden Before", 0.4791f, 0.784f, 21f, 0.14f),
            suddenAfter = ShinshinFieldCoord(KEY_SUDDEN_AFTER, "رصيد عارضة بعد", "Sudden After", 0.4791f, 0.820f, 21f, 0.14f)
        )
    }
}

@JsonClass(generateAdapter = true)
data class ShinshinFormSnapshot(
    val requestId: String = "",
    val requestDate: String, // YYYY-MM-DD
    val leaveType: String, // V, C, S, FH, OTHER
    val employeeCode: String,
    val employeeName: String,
    val jobTitle: String,
    val department: String,
    val section: String = "",
    val startDate: String, // YYYY-MM-DD
    val endDate: String, // YYYY-MM-DD
    val daysCount: Int,
    val returnToWorkDate: String, // YYYY-MM-DD (endDate + 1 day)
    val replacingEmployeeName: String = "",
    val directManagerName: String = "",
    val directSupervisorName: String = "",
    val annualBeforeText: String,
    val annualAfterText: String,
    val casualBeforeText: String,
    val casualAfterText: String,
    val createdByAdminName: String = "",
    val archivedAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): String = snapshotAdapter.toJson(this)

    companion object {
        private val moshi: Moshi = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
        private val snapshotAdapter = moshi.adapter(ShinshinFormSnapshot::class.java)

        fun fromJson(json: String): ShinshinFormSnapshot? =
            runCatching { snapshotAdapter.fromJson(json) }.getOrNull()
    }
}

@JsonClass(generateAdapter = true)
@Entity(tableName = "leave_form_archives")
data class LeaveFormArchiveEntity(
    @PrimaryKey
    val id: String,
    val leaveRequestId: String = "",
    val employeeCode: String,
    val employeeName: String,
    val leaveType: String,
    val startDate: String,
    val endDate: String,
    val daysCount: Int,
    val returnToWorkDate: String,
    val snapshotJson: String,
    val pdfFilePath: String = "",
    val createdByName: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)
