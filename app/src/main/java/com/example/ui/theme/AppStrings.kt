package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

data class AppLocaleConfig(
    val language: String = "ar" // "ar" or "en"
) {
    val isArabic: Boolean get() = language == "ar"
}

val LocalAppLocale = staticCompositionLocalOf { AppLocaleConfig("ar") }

fun formatEgp(amount: Double, isArabic: Boolean = true, decimals: Int = 2): String {
    val formatted = if (decimals == 0) {
        String.format(Locale.US, "%,.0f", amount)
    } else {
        String.format(Locale.US, "%,.${decimals}f", amount)
    }
    return if (isArabic) "$formatted ج.م" else "$formatted EGP"
}

fun t(ar: String, en: String, isArabic: Boolean): String = if (isArabic) ar else en
