package com.example.data.model

import androidx.compose.ui.graphics.Color
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
@Entity(tableName = "attendance_symbols")
data class AttendanceSymbolItem(
    @PrimaryKey
    val code: String,
    val titleAr: String,
    val descriptionAr: String,
    val colorHex: String,
    val isSystem: Boolean = false,
    val sortOrder: Int = 0,
    val titleEn: String = "",
    val category: String = ""
) {
    fun displayTitle(isArabic: Boolean): String {
        return if (isArabic || titleEn.isBlank()) titleAr else titleEn
    }

    fun resolveCategory(): String = category.ifBlank { defaultCategoryForCode(code) }

    fun parseColor(): Color {
        return try {
            val cleanHex = colorHex.removePrefix("#")
            val colorLong = cleanHex.toLong(16)
            if (cleanHex.length == 6) {
                Color(colorLong or 0x00000000FF000000)
            } else {
                Color(colorLong)
            }
        } catch (e: Exception) {
            Color(0xFF6366F1)
        }
    }

    companion object {
        const val CAT_PRESENT = "PRESENT"
        const val CAT_ABSENT = "ABSENT"
        const val CAT_LEAVE_ANNUAL = "LEAVE_ANNUAL"
        const val CAT_LEAVE_CASUAL = "LEAVE_CASUAL"
        const val CAT_LEAVE_SICK = "LEAVE_SICK"
        const val CAT_LEAVE_FACTORY = "LEAVE_FACTORY"
        const val CAT_NIGHT_SHIFT = "NIGHT_SHIFT"
        const val CAT_OVERNIGHT = "OVERNIGHT"
        const val CAT_LATE = "LATE"
        const val CAT_HALF_DAY = "HALF_DAY"
        const val CAT_REST = "REST"
        const val CAT_CUSTOM_WORK = "CUSTOM_WORK"

        val ABSENT_OR_LEAVE_CATEGORIES = setOf(
            CAT_ABSENT,
            CAT_LEAVE_ANNUAL,
            CAT_LEAVE_CASUAL,
            CAT_LEAVE_SICK,
            CAT_LEAVE_FACTORY,
            CAT_REST
        )

        val CATEGORY_OPTIONS: List<Triple<String, String, String>> = listOf(
            Triple(CAT_PRESENT, "حضور / عمل عادي", "Present / Regular Work"),
            Triple(CAT_ABSENT, "غياب", "Absent"),
            Triple(CAT_LEAVE_ANNUAL, "إجازة سنوية", "Annual Leave"),
            Triple(CAT_LEAVE_CASUAL, "إجازة عارضة / طارئة", "Casual Leave"),
            Triple(CAT_LEAVE_SICK, "إجازة مرضية", "Sick Leave"),
            Triple(CAT_LEAVE_FACTORY, "إجازة رسمية / مصنع", "Official / Factory Holiday"),
            Triple(CAT_REST, "راحة أسبوعية / عطلة", "Weekly Rest / Off"),
            Triple(CAT_LATE, "تأخير", "Late"),
            Triple(CAT_HALF_DAY, "نص يوم (خصم ساعات)", "Half Day (Hours Deduction)"),
            Triple(CAT_NIGHT_SHIFT, "سهرة / وردية ليلية", "Night Shift"),
            Triple(CAT_OVERNIGHT, "بيات", "Overnight Work"),
            Triple(CAT_CUSTOM_WORK, "مأمورية / دوام خاص", "Custom Work / Mission")
        )

        fun defaultCategoryForCode(code: String): String = when {
            code == "1" -> CAT_PRESENT
            code == "0" -> CAT_ABSENT
            code == "V" -> CAT_LEAVE_ANNUAL
            code == "C" -> CAT_LEAVE_CASUAL
            code == "S" -> CAT_LEAVE_SICK
            code == "FH" -> CAT_LEAVE_FACTORY
            code == "O" -> CAT_NIGHT_SHIFT
            code.equals("Ns", ignoreCase = true) || code == "ON" -> CAT_OVERNIGHT
            code == "L" -> CAT_LATE
            code.equals("HD", ignoreCase = true) -> CAT_HALF_DAY
            code == "OFF" -> CAT_REST
            else -> CAT_CUSTOM_WORK
        }

        fun resolveCategoryForCode(code: String, symbols: List<AttendanceSymbolItem>?): String {
            val matched = symbols?.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }
            return matched?.resolveCategory() ?: defaultCategoryForCode(code)
        }

        val DEFAULT_SYMBOLS = listOf(
            AttendanceSymbolItem("1", "حضور عادي", "حاضر في الدوام (يُحسب إضافي تلقائياً في السبت والجمعة والإجازات)", "#10B981", isSystem = true, sortOrder = 1, titleEn = "Present", category = CAT_PRESENT),
            AttendanceSymbolItem("0", "غياب", "غائب بدون إذن مسبق", "#EF4444", isSystem = true, sortOrder = 2, titleEn = "Absent", category = CAT_ABSENT),
            AttendanceSymbolItem("V", "إجازة سنوية", "إجازة سنوية مدفوعة", "#3B82F6", isSystem = true, sortOrder = 3, titleEn = "Annual Leave", category = CAT_LEAVE_ANNUAL),
            AttendanceSymbolItem("C", "إجازة عارضة", "إجازة عارضة طارئة", "#0EA5E9", isSystem = true, sortOrder = 4, titleEn = "Casual Leave", category = CAT_LEAVE_CASUAL),
            AttendanceSymbolItem("S", "إجازة مرضية", "إجازة بعذر طبي معتمد", "#F59E0B", isSystem = true, sortOrder = 5, titleEn = "Sick Leave", category = CAT_LEAVE_SICK),
            AttendanceSymbolItem("FH", "إجازة مصنع", "إجازة رسمية خاصة بالمصنع/الشركة", "#64748B", isSystem = true, sortOrder = 6, titleEn = "Factory Holiday", category = CAT_LEAVE_FACTORY),
            AttendanceSymbolItem("O", "سهرة", "سهرة 3 ساعات (1.70 + 1.35 + 1.35) + وجبة", "#6366F1", isSystem = true, sortOrder = 7, titleEn = "Night Shift", category = CAT_NIGHT_SHIFT),
            AttendanceSymbolItem("Ns", "بيات", "بيات 25.5 ساعة إضافية بدون وجبة", "#7C3AED", isSystem = true, sortOrder = 8, titleEn = "Overnight Work", category = CAT_OVERNIGHT),
            AttendanceSymbolItem("L", "تأخير", "تأخر عن موعد الحضور أو انصراف مبكر (يُخصم تلقائياً)", "#EA580C", isSystem = true, sortOrder = 9, titleEn = "Late", category = CAT_LATE),
            AttendanceSymbolItem("HD", "نص يوم", "عمل نصف يوم أو ساعات محددة (يُخصم فرق الساعات تلقائياً)", "#EC4899", isSystem = true, sortOrder = 10, titleEn = "Half Day", category = CAT_HALF_DAY),
            AttendanceSymbolItem("OFF", "راحة أسبوعية", "عطلة أسبوعية غير مدفوعة كإضافي", "#94A3B8", isSystem = true, sortOrder = 11, titleEn = "Rest Day", category = CAT_REST)
        )
    }
}
