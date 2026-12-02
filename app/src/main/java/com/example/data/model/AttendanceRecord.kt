package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "attendance_records",
    foreignKeys = [
        ForeignKey(
            entity = Employee::class,
            parentColumns = ["id"],
            childColumns = ["employeeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["employeeId", "date"], unique = true),
        Index(value = ["date"]),
        Index(value = ["employeeId"])
    ]
)
data class AttendanceRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val employeeId: Long,
    val date: String, // صيغة YYYY-MM-DD
    val status: String = "1", // 1, 0, V, C, S, FH, O, ON, SAT, FRI, OH, L, OT, OFF أو رمز مخصص
    val checkInTime: String = "", // وقت الحضور الفعلي (HH:mm)
    val checkOutTime: String = "", // وقت الانصراف الفعلي (HH:mm)
    val isHoliday: Boolean = false, // هل اليوم عطلة أسبوعية أو إجازة رسمية
    val hasOvertime: Boolean = false, // تسجيل إضافي (تلقائي أو يدوي)
    val overtimeHours: Double = 0.0, // عدد ساعات الإضافي
    val overtimeDaysCount: Int = 0, // عدد أيام الإضافي
    val hasNightShift: Boolean = false, // تسجيل سهرة (3 ساعات)
    val nightShiftHours: Double = 0.0, // ساعات السهر
    val nightShiftDaysCount: Int = 0, // عدد أيام السهر
    val isOvernightWork: Boolean = false, // بيات (25.5 ساعة بدون وجبة)
    val isSaturdayWork: Boolean = false, // عمل يوم السبت (16 ساعة عادي، أو 22 ساعة مع سهرة)
    val isFridayWork: Boolean = false, // عمل يوم الجمعة
    val isOfficialHolidayWork: Boolean = false, // عمل في إجازة رسمية / مصنع
    val delayMinutes: Int = 0, // عدد دقائق التأخير في حال التأخير
    val note: String = "", // ملاحظات
    val updatedAt: Long = System.currentTimeMillis()
)
