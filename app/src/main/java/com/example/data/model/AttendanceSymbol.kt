package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BlueInfo
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.OrangeLate
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import com.example.ui.theme.SlateTextSecondary

/**
 * رموز الحضور الرسمية في التطبيق:
 * 1 = حضور
 * 0 = غياب
 * S = إجازة مرضية
 * V = إجازة عادية
 * L = تأخير
 * O = سهر
 * OT = إضافي
 * OFF = عطلة أسبوعية
 */
enum class AttendanceSymbol(
    val code: String,
    val titleAr: String,
    val descriptionAr: String,
    val badgeColor: Color
) {
    PRESENT("1", "حضور", "حاضر في الدوام", GreenEmerald),
    ABSENT("0", "غياب", "غياب بدون إذن", RedCrimson),
    SICK("S", "إجازة مرضية", "إجازة بعذر مرضي", AmberWarning),
    VACATION("V", "إجازة عادية", "إجازة اعتيادية/سنوية", BlueInfo),
    LATE("L", "تأخير", "تأخر عن موعد الحضور", OrangeLate),
    NIGHT_SHIFT("O", "سهر", "سهر / مناوبة ليلية", PurpleAccent),
    OVERNIGHT("Ns", "بيات", "بيات 25.5 ساعة إضافية بدون وجبة", Color(0xFF7C3AED)),
    OVERTIME("OT", "إضافي", "عمل إضافي", Color(0xFF0D9488)),
    HALF_DAY("HD", "نص يوم", "عمل نصف يوم / ساعات محددة", Color(0xFFEC4899)),
    OFF("OFF", "عطلة", "عطلة أسبوعية / رسمية", SlateTextSecondary);

    companion object {
        fun fromCode(code: String): AttendanceSymbol {
            val trimmed = code.trim()
            if (trimmed.equals("ON", ignoreCase = true)) return OVERNIGHT
            return entries.firstOrNull { it.code.equals(trimmed, ignoreCase = true) } ?: PRESENT
        }
    }
}
