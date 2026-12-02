package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
@Entity(tableName = "employees")
data class Employee(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val code: String, // كود الموظف
    val name: String, // اسم الموظف
    val department: String, // القسم / الإدارة
    val jobTitle: String, // المسمى الوظيفي
    val phone: String = "", // رقم الهاتف
    val nationalId: String = "", // رقم الهوية أو الإقامة
    val hireDate: String = "", // تاريخ التعيين (YYYY-MM-DD)
    val baseSalary: Double = 0.0, // الراتب الأساسي
    val hourlyOvertimeRate: Double = 0.0, // أجر ساعة الإضافي
    val hourlyNightShiftRate: Double = 0.0, // أجر ساعة السهر
    val isActive: Boolean = true, // حالة الموظف
    val notes: String = "", // ملاحظات
    val photoBase64: String = "", // صورة الموظف الشخصية مضغوطة ومرتبطة بكود/معرف الموظف
    val section: String = "", // القسم الفرعي / الوردية (اختياري)
    val createdAt: Long = System.currentTimeMillis()
)
