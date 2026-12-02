package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass
import java.util.Locale

@JsonClass(generateAdapter = true)
@Entity(tableName = "holidays")
data class Holiday(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val date: String, // صيغة YYYY-MM-DD (تاريخ البداية)
    val name: String, // اسم الإجازة (عربي)
    val endDate: String = "", // صيغة YYYY-MM-DD (فارغ إذا كانت يوماً واحداً)
    val nameEn: String = "",
    val holidayType: String = TYPE_NATIONAL, // NATIONAL | RELIGIOUS | COMPANY_EXCEPTIONAL | SHIFTED
    val status: String = STATUS_CONFIRMED, // CONFIRMED | EXPECTED
    val sourceName: String = "", // مصدر الإعلان (مجلس الوزراء / وزارة العمل / دار الإفتاء / يدوي...)
    val sourceUrl: String = "",
    val originalDate: String = "", // التاريخ الأصلي قبل الترحيل إن وجد
    val uidKey: String = "", // معرف فريد لمنع التكرار أثناء المزامنة التلقائية
    val isCompanyException: Boolean = false,
    val isManuallyModified: Boolean = false,
    val confirmedByAdminName: String = "",
    val lastUpdatedAt: Long = 0L,
    val notes: String = ""
) {
    fun effectiveEndDate(): String = endDate.trim().takeIf { it.isNotBlank() && it >= date } ?: date

    fun isConfirmed(): Boolean = status.isBlank() || status.equals(STATUS_CONFIRMED, ignoreCase = true)

    fun isExpected(): Boolean = status.equals(STATUS_EXPECTED, ignoreCase = true)

    fun coversDate(dateStr: String): Boolean {
        val clean = dateStr.trim()
        if (clean.isBlank() || date.isBlank()) return false
        return clean >= date && clean <= effectiveEndDate()
    }

    fun isMultiDay(): Boolean = effectiveEndDate() > date

    fun isShifted(): Boolean =
        holidayType.equals(TYPE_SHIFTED, ignoreCase = true) ||
            (originalDate.isNotBlank() && originalDate != date)

    fun normalizedUidKey(): String = uidKey.trim().ifBlank {
        computeUidKey(date = date, name = name, isCompanyException = isCompanyException)
    }

    companion object {
        const val TYPE_NATIONAL = "NATIONAL"
        const val TYPE_RELIGIOUS = "RELIGIOUS"
        const val TYPE_COMPANY_EXCEPTIONAL = "COMPANY_EXCEPTIONAL"
        const val TYPE_SHIFTED = "SHIFTED"

        const val STATUS_CONFIRMED = "CONFIRMED"
        const val STATUS_EXPECTED = "EXPECTED"

        fun normalizeNameForKey(rawName: String): String {
            return rawName.trim()
                .lowercase(Locale.US)
                .replace(Regex("[\\p{Punct}\\s]+"), "_")
                .trim('_')
                .take(48)
        }

        fun computeUidKey(date: String, name: String, isCompanyException: Boolean = false): String {
            val year = date.take(4).ifBlank { "0000" }
            val prefix = if (isCompanyException) "COMP" else "EG"
            val norm = normalizeNameForKey(name)
            return "${prefix}_${year}_${date}_$norm"
        }
    }
}

@JsonClass(generateAdapter = true)
@Entity(tableName = "holiday_audit_logs")
data class HolidayAuditLogEntity(
    @PrimaryKey
    val id: String = "hlog_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}",
    val holidayUidKey: String = "",
    val holidayName: String = "",
    val holidayDate: String = "",
    val action: String = "", // ADD | EDIT | DELETE | CONFIRM | UNCONFIRM | SHIFT | SYNC | RECALCULATE
    val adminName: String = "",
    val details: String = "",
    val previousValue: String = "",
    val newValue: String = "",
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        const val ACTION_ADD = "ADD"
        const val ACTION_EDIT = "EDIT"
        const val ACTION_DELETE = "DELETE"
        const val ACTION_CONFIRM = "CONFIRM"
        const val ACTION_UNCONFIRM = "UNCONFIRM"
        const val ACTION_SHIFTED = "SHIFT"
        const val ACTION_AUTO_SYNC_ADD = "SYNC_ADD"
        const val ACTION_AUTO_SYNC_UPDATE = "SYNC_UPDATE"
        const val ACTION_RECALCULATE = "RECALCULATE"
    }
}
