package com.example.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R

enum class AppIconPreset(
    val key: String,
    val titleAr: String,
    val titleEn: String,
    val aliasClassName: String,
    @DrawableRes val previewRes: Int,
    val bgStart: Color,
    val bgEnd: Color,
    val accent: Color
) {
    DEFAULT(
        key = "DEFAULT",
        titleAr = "الأصلي (الأزرق)",
        titleEn = "Classic Navy",
        aliasClassName = "com.example.MainActivityDefault",
        previewRes = R.mipmap.ic_launcher,
        bgStart = Color(0xFF0F1E36),
        bgEnd = Color(0xFF1D4ED8),
        accent = Color(0xFF93C5FD)
    ),
    EMERALD(
        key = "EMERALD",
        titleAr = "تقويم زمردي",
        titleEn = "Emerald Calendar",
        aliasClassName = "com.example.MainActivityEmerald",
        previewRes = R.mipmap.ic_launcher_emerald,
        bgStart = Color(0xFF022C22),
        bgEnd = Color(0xFF0D9488),
        accent = Color(0xFFA7F3D0)
    ),
    GOLD(
        key = "GOLD",
        titleAr = "تاج ملكي ذهبي",
        titleEn = "Royal Crown Gold",
        aliasClassName = "com.example.MainActivityGold",
        previewRes = R.mipmap.ic_launcher_gold,
        bgStart = Color(0xFF111827),
        bgEnd = Color(0xFF92400E),
        accent = Color(0xFFFBBF24)
    ),
    CRIMSON(
        key = "CRIMSON",
        titleAr = "درع الحضور القرمزي",
        titleEn = "Crimson Shield",
        aliasClassName = "com.example.MainActivityCrimson",
        previewRes = R.mipmap.ic_launcher_crimson,
        bgStart = Color(0xFF4C0519),
        bgEnd = Color(0xFFE11D48),
        accent = Color(0xFFFECDD3)
    ),
    CYAN(
        key = "CYAN",
        titleAr = "ساعة الدوام السماوية",
        titleEn = "Cyan Shift Clock",
        aliasClassName = "com.example.MainActivityCyan",
        previewRes = R.mipmap.ic_launcher_cyan,
        bgStart = Color(0xFF083344),
        bgEnd = Color(0xFF0284C7),
        accent = Color(0xFFE0F2FE)
    ),
    VIOLET(
        key = "VIOLET",
        titleAr = "سداسي بنفسجي حديث",
        titleEn = "Violet Hexagon",
        aliasClassName = "com.example.MainActivityViolet",
        previewRes = R.mipmap.ic_launcher_violet,
        bgStart = Color(0xFF2E1065),
        bgEnd = Color(0xFF7C3AED),
        accent = Color(0xFFF3E8FF)
    );

    companion object {
        fun fromKey(key: String?): AppIconPreset =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

object AppIconManager {

    /**
     * Switches the active launcher activity-alias.
     * Enables the target alias first, then disables all other aliases with DONT_KILL_APP
     * so the launcher icon updates safely without losing the active launcher entry.
     */
    fun applyAppIcon(context: Context, key: String): Boolean {
        val target = AppIconPreset.fromKey(key)
        val pm = context.packageManager
        val pkgName = context.packageName
        return runCatching {
            // 1) Enable chosen alias first so there is always at least one LAUNCHER component enabled
            pm.setComponentEnabledSetting(
                ComponentName(pkgName, target.aliasClassName),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            // 2) Disable all other aliases
            AppIconPreset.entries
                .filter { it != target }
                .forEach { other ->
                    pm.setComponentEnabledSetting(
                        ComponentName(pkgName, other.aliasClassName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            true
        }.getOrDefault(false)
    }

    fun currentActiveIconKey(context: Context): String {
        val pm = context.packageManager
        val pkgName = context.packageName
        for (preset in AppIconPreset.entries) {
            val state = runCatching {
                pm.getComponentEnabledSetting(ComponentName(pkgName, preset.aliasClassName))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return preset.key
            }
        }
        return AppIconPreset.DEFAULT.key
    }
}
