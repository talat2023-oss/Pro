package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemePreset(
    val key: String,
    val titleAr: String,
    val titleEn: String,
    val swatchPrimary: Color,
    val swatchAccent: Color,
    val heroGradient: List<Color>
) {
    ROYAL_NAVY(
        key = "ROYAL_NAVY",
        titleAr = "كحلي ملكي",
        titleEn = "Royal Navy",
        swatchPrimary = Color(0xFF0F2C59),
        swatchAccent = Color(0xFF0D9488),
        heroGradient = listOf(Color(0xFF091B3A), Color(0xFF0F2C59), Color(0xFF1D4ED8))
    ),
    EMERALD_EXECUTIVE(
        key = "EMERALD_EXECUTIVE",
        titleAr = "زمردي تنفيذي",
        titleEn = "Emerald Pro",
        swatchPrimary = Color(0xFF065F46),
        swatchAccent = Color(0xFF10B981),
        heroGradient = listOf(Color(0xFF022C22), Color(0xFF065F46), Color(0xFF0D9488))
    ),
    GOLDEN_OBSIDIAN(
        key = "GOLDEN_OBSIDIAN",
        titleAr = "ذهبي كلاسيكي",
        titleEn = "Royal Gold",
        swatchPrimary = Color(0xFF1E293B),
        swatchAccent = Color(0xFFD97706),
        heroGradient = listOf(Color(0xFF111827), Color(0xFF292524), Color(0xFFB45309))
    ),
    CRIMSON_RUBY(
        key = "CRIMSON_RUBY",
        titleAr = "ياقوتي عميق",
        titleEn = "Crimson Ruby",
        swatchPrimary = Color(0xFF881337),
        swatchAccent = Color(0xFFE11D48),
        heroGradient = listOf(Color(0xFF4C0519), Color(0xFF881337), Color(0xFFBE123C))
    ),
    OCEAN_CYAN(
        key = "OCEAN_CYAN",
        titleAr = "فيروزي حديث",
        titleEn = "Ocean Teal",
        swatchPrimary = Color(0xFF0E7490),
        swatchAccent = Color(0xFF0284C7),
        heroGradient = listOf(Color(0xFF083344), Color(0xFF0E7490), Color(0xFF0284C7))
    ),
    VIOLET_PULSE(
        key = "VIOLET_PULSE",
        titleAr = "بنفسجي تقني",
        titleEn = "Modern Violet",
        swatchPrimary = Color(0xFF4C1D95),
        swatchAccent = Color(0xFF8B5CF6),
        heroGradient = listOf(Color(0xFF2E1065), Color(0xFF4C1D95), Color(0xFF7C3AED))
    );

    fun lightScheme(): ColorScheme = when (this) {
        ROYAL_NAVY -> lightColorScheme(
            primary = NavyPrimary,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDBEAFE),
            onPrimaryContainer = Color(0xFF0F2C59),
            secondary = PurpleAccent,
            onSecondary = Color.White,
            secondaryContainer = PurpleLight,
            onSecondaryContainer = PurpleDark,
            tertiary = TealAccent,
            onTertiary = Color.White,
            tertiaryContainer = TealLight,
            onTertiaryContainer = Color(0xFF115E59),
            background = SlateBackground,
            onBackground = SlateTextPrimary,
            surface = SlateSurface,
            onSurface = SlateTextPrimary,
            surfaceVariant = SlateSurfaceVariant,
            onSurfaceVariant = SlateTextSecondary,
            outline = SlateBorder,
            error = RedCrimson
        )
        EMERALD_EXECUTIVE -> lightColorScheme(
            primary = Color(0xFF065F46),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD1FAE5),
            onPrimaryContainer = Color(0xFF022C22),
            secondary = Color(0xFF0D9488),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFCCFBF1),
            onSecondaryContainer = Color(0xFF115E59),
            tertiary = Color(0xFF047857),
            onTertiary = Color.White,
            background = Color(0xFFF3FAF7),
            onBackground = Color(0xFF0B251C),
            surface = Color.White,
            onSurface = Color(0xFF0B251C),
            surfaceVariant = Color(0xFFE2F2EB),
            onSurfaceVariant = Color(0xFF3F5E53),
            outline = Color(0xFFC5DDD3),
            error = RedCrimson
        )
        GOLDEN_OBSIDIAN -> lightColorScheme(
            primary = Color(0xFF292524),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFEF3C7),
            onPrimaryContainer = Color(0xFF451A03),
            secondary = Color(0xFFD97706),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFFDE68A),
            onSecondaryContainer = Color(0xFF78350F),
            tertiary = Color(0xFF0F766E),
            onTertiary = Color.White,
            background = Color(0xFFFAF8F5),
            onBackground = Color(0xFF1C1917),
            surface = Color.White,
            onSurface = Color(0xFF1C1917),
            surfaceVariant = Color(0xFFF3EFE8),
            onSurfaceVariant = Color(0xFF57534E),
            outline = Color(0xFFE2DCD1),
            error = RedCrimson
        )
        CRIMSON_RUBY -> lightColorScheme(
            primary = Color(0xFF881337),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFE4E6),
            onPrimaryContainer = Color(0xFF4C0519),
            secondary = Color(0xFFE11D48),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFFECDD3),
            onSecondaryContainer = Color(0xFF881337),
            tertiary = Color(0xFF0F766E),
            onTertiary = Color.White,
            background = Color(0xFFFFF8F9),
            onBackground = Color(0xFF2B0B14),
            surface = Color.White,
            onSurface = Color(0xFF2B0B14),
            surfaceVariant = Color(0xFFF9EBEF),
            onSurfaceVariant = Color(0xFF6B3F4B),
            outline = Color(0xFFE9CED6),
            error = RedCrimson
        )
        OCEAN_CYAN -> lightColorScheme(
            primary = Color(0xFF0E7490),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFCFFAFE),
            onPrimaryContainer = Color(0xFF083344),
            secondary = Color(0xFF0284C7),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE0F2FE),
            onSecondaryContainer = Color(0xFF0C4A6E),
            tertiary = Color(0xFF0D9488),
            onTertiary = Color.White,
            background = Color(0xFFF2FAFC),
            onBackground = Color(0xFF0B2530),
            surface = Color.White,
            onSurface = Color(0xFF0B2530),
            surfaceVariant = Color(0xFFE1F1F6),
            onSurfaceVariant = Color(0xFF3E606D),
            outline = Color(0xFFC4DDE6),
            error = RedCrimson
        )
        VIOLET_PULSE -> lightColorScheme(
            primary = Color(0xFF5B21B6),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEDE9FE),
            onPrimaryContainer = Color(0xFF2E1065),
            secondary = Color(0xFF7C3AED),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFDDD6FE),
            onSecondaryContainer = Color(0xFF4C1D95),
            tertiary = Color(0xFF0D9488),
            onTertiary = Color.White,
            background = Color(0xFFF8F6FD),
            onBackground = Color(0xFF1E1338),
            surface = Color.White,
            onSurface = Color(0xFF1E1338),
            surfaceVariant = Color(0xFFEDE8F8),
            onSurfaceVariant = Color(0xFF594B75),
            outline = Color(0xFFD9D0EB),
            error = RedCrimson
        )
    }

    fun darkScheme(): ColorScheme = when (this) {
        ROYAL_NAVY -> darkColorScheme(
            primary = DarkPrimary,
            onPrimary = Color(0xFF0A1424),
            primaryContainer = NavyLight,
            onPrimaryContainer = Color.White,
            secondary = Color(0xFF2DD4BF),
            onSecondary = Color(0xFF042F2E),
            secondaryContainer = Color(0xFF134E4A),
            onSecondaryContainer = TealLight,
            tertiary = Color(0xFF34D399),
            onTertiary = Color(0xFF022C22),
            tertiaryContainer = Color(0xFF064E3B),
            onTertiaryContainer = GreenLight,
            background = DarkBg,
            onBackground = Color(0xFFF8FAFC),
            surface = DarkSurface,
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = Color(0xFFB8C7DC),
            outline = DarkBorder,
            error = Color(0xFFFB7185),
            onError = Color(0xFF3F0615)
        )
        EMERALD_EXECUTIVE -> darkColorScheme(
            primary = Color(0xFF34D399),
            onPrimary = Color(0xFF022C22),
            primaryContainer = Color(0xFF065F46),
            onPrimaryContainer = Color(0xFFD1FAE5),
            secondary = Color(0xFF2DD4BF),
            onSecondary = Color(0xFF042F2E),
            secondaryContainer = Color(0xFF115E59),
            onSecondaryContainer = Color(0xFFCCFBF1),
            tertiary = Color(0xFF6EE7B7),
            onTertiary = Color(0xFF022C22),
            background = Color(0xFF081410),
            onBackground = Color(0xFFECFDF5),
            surface = Color(0xFF0F201A),
            onSurface = Color(0xFFECFDF5),
            surfaceVariant = Color(0xFF183128),
            onSurfaceVariant = Color(0xFFB7D8CA),
            outline = Color(0xFF26493C),
            error = Color(0xFFFB7185),
            onError = Color(0xFF3F0615)
        )
        GOLDEN_OBSIDIAN -> darkColorScheme(
            primary = Color(0xFFFBBF24),
            onPrimary = Color(0xFF271702),
            primaryContainer = Color(0xFF78350F),
            onPrimaryContainer = Color(0xFFFEF3C7),
            secondary = Color(0xFFF59E0B),
            onSecondary = Color(0xFF1C1003),
            secondaryContainer = Color(0xFF451A03),
            onSecondaryContainer = Color(0xFFFDE68A),
            tertiary = Color(0xFF2DD4BF),
            onTertiary = Color(0xFF042F2E),
            background = Color(0xFF121110),
            onBackground = Color(0xFFFAF8F5),
            surface = Color(0xFF1C1A17),
            onSurface = Color(0xFFFAF8F5),
            surfaceVariant = Color(0xFF2B2722),
            onSurfaceVariant = Color(0xFFD6CFC2),
            outline = Color(0xFF3E3830),
            error = Color(0xFFFB7185),
            onError = Color(0xFF3F0615)
        )
        CRIMSON_RUBY -> darkColorScheme(
            primary = Color(0xFFFB7185),
            onPrimary = Color(0xFF3F0615),
            primaryContainer = Color(0xFF881337),
            onPrimaryContainer = Color(0xFFFFE4E6),
            secondary = Color(0xFFFDA4AF),
            onSecondary = Color(0xFF4C0519),
            secondaryContainer = Color(0xFF4C0519),
            onSecondaryContainer = Color(0xFFFECDD3),
            tertiary = Color(0xFF2DD4BF),
            onTertiary = Color(0xFF042F2E),
            background = Color(0xFF160B0E),
            onBackground = Color(0xFFFFF1F2),
            surface = Color(0xFF221116),
            onSurface = Color(0xFFFFF1F2),
            surfaceVariant = Color(0xFF341A22),
            onSurfaceVariant = Color(0xFFE6C2CC),
            outline = Color(0xFF4D2732),
            error = Color(0xFFFB7185),
            onError = Color(0xFF3F0615)
        )
        OCEAN_CYAN -> darkColorScheme(
            primary = Color(0xFF38BDF8),
            onPrimary = Color(0xFF082F49),
            primaryContainer = Color(0xFF0E7490),
            onPrimaryContainer = Color(0xFFCFFAFE),
            secondary = Color(0xFF22D3EE),
            onSecondary = Color(0xFF083344),
            secondaryContainer = Color(0xFF155E75),
            onSecondaryContainer = Color(0xFFCFFAFE),
            tertiary = Color(0xFF34D399),
            onTertiary = Color(0xFF022C22),
            background = Color(0xFF07131A),
            onBackground = Color(0xFFF0F9FF),
            surface = Color(0xFF0D1E28),
            onSurface = Color(0xFFF0F9FF),
            surfaceVariant = Color(0xFF16303F),
            onSurfaceVariant = Color(0xFFB4D6E6),
            outline = Color(0xFF23475C),
            error = Color(0xFFFB7185),
            onError = Color(0xFF3F0615)
        )
        VIOLET_PULSE -> darkColorScheme(
            primary = Color(0xFFA78BFA),
            onPrimary = Color(0xFF220A4D),
            primaryContainer = Color(0xFF5B21B6),
            onPrimaryContainer = Color(0xFFEDE9FE),
            secondary = Color(0xFFC4B5FD),
            onSecondary = Color(0xFF2E1065),
            secondaryContainer = Color(0xFF4C1D95),
            onSecondaryContainer = Color(0xFFDDD6FE),
            tertiary = Color(0xFF2DD4BF),
            onTertiary = Color(0xFF042F2E),
            background = Color(0xFF100C1C),
            onBackground = Color(0xFFF5F3FF),
            surface = Color(0xFF1A142B),
            onSurface = Color(0xFFF5F3FF),
            surfaceVariant = Color(0xFF292042),
            onSurfaceVariant = Color(0xFFCFC4EA),
            outline = Color(0xFF3D3161),
            error = Color(0xFFFB7185),
            onError = Color(0xFF3F0615)
        )
    }

    companion object {
        fun fromKey(key: String): AppThemePreset =
            entries.firstOrNull { it.key == key } ?: ROYAL_NAVY
    }
}

val LocalThemeHeroGradient = staticCompositionLocalOf {
    AppThemePreset.ROYAL_NAVY.heroGradient
}
