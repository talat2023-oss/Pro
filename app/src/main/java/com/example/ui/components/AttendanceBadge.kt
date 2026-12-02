package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AttendanceSymbol
import com.example.data.model.AttendanceSymbolItem
import com.example.ui.theme.BlueInfo
import com.example.ui.theme.PurpleAccent

@Composable
fun AttendanceBadge(
    symbolCode: String,
    modifier: Modifier = Modifier,
    symbolsList: List<AttendanceSymbolItem>? = null,
    size: Dp = 32.dp,
    showTitle: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val trimmedCode = symbolCode.trim()
    val matchedCustom = symbolsList?.firstOrNull { it.code.equals(trimmedCode, ignoreCase = true) }
    val isOtherLeave = matchedCustom == null && (trimmedCode == "أخرى" || trimmedCode.equals("OTHER", ignoreCase = true) || trimmedCode.equals("Other", ignoreCase = true))
    val badgeColor = when {
        matchedCustom != null -> matchedCustom.parseColor()
        isOtherLeave -> BlueInfo
        else -> AttendanceSymbol.fromCode(trimmedCode).badgeColor
    }
    val titleAr = when {
        matchedCustom != null -> matchedCustom.titleAr
        isOtherLeave -> "إجازة أخرى"
        else -> AttendanceSymbol.fromCode(trimmedCode).titleAr
    }

    val shape = if (showTitle) RoundedCornerShape(8.dp) else CircleShape

    Box(
        modifier = modifier
            .clip(shape)
            .background(badgeColor.copy(alpha = 0.15f))
            .border(1.dp, badgeColor.copy(alpha = 0.5f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = if (showTitle) 8.dp else 4.dp, vertical = if (showTitle) 4.dp else 2.dp),
        contentAlignment = Alignment.Center
    ) {
        if (showTitle) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$titleAr ($symbolCode)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor
                )
            }
        } else {
            val dynamicFontSize = when {
                symbolCode.length >= 3 -> if (size > 28.dp) 10.sp else 8.sp
                symbolCode.length == 2 -> if (size > 28.dp) 11.sp else 9.sp
                else -> if (size > 28.dp) 13.sp else 10.sp
            }
            Text(
                text = symbolCode,
                fontSize = dynamicFontSize,
                fontWeight = FontWeight.Black,
                color = badgeColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun OvertimeTag(
    hours: Double,
    isAutoDay: Boolean = false,
    modifier: Modifier = Modifier
) {
    val text = if (isAutoDay) "+إضافي (يوم عطلة)" else if (hours > 0) "+إضافي ${String.format(java.util.Locale.US, "%.1f", hours)}س" else "+إضافي"
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF0D9488).copy(alpha = 0.15f))
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0D9488)
        )
    }
}

@Composable
fun NightShiftTag(
    hours: Double,
    isAutoDay: Boolean = false,
    modifier: Modifier = Modifier
) {
    val text = if (isAutoDay) "+سهر (يوم)" else if (hours > 0) "+سهر ${String.format(java.util.Locale.US, "%.1f", hours)}س" else "+سهر"
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(PurpleAccent.copy(alpha = 0.15f))
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = PurpleAccent
        )
    }
}
