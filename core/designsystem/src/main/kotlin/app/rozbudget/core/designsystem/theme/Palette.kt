package app.rozbudget.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/** Midnight Lime raw palette (PLAN.md Appendix B). Use theme roles in UI code, not these. */
internal object MidnightLime {
    object Light {
        val Brand = Color(0xFFA3E635)
        val OnBrand = Color(0xFF0F172A)
        val BrandPressed = Color(0xFF84CC16)
        val Primary = Color(0xFF4D7C0F)
        val PrimarySoft = Color(0xFFECFCCB)
        val Secondary = Color(0xFF1F2937)
        val SecondarySoft = Color(0xFF374151)
        val Background = Color(0xFFF8FAF7)
        val Surface = Color(0xFFFFFFFF)
        val SurfaceAlt = Color(0xFFF1F5F0)
        val SurfaceHigh = Color(0xFFE9EFE6)
        val SurfaceHighest = Color(0xFFE2EADE)
        val Border = Color(0xFFDCE5D8)
        val TextPrimary = Color(0xFF111827)
        val TextSecondary = Color(0xFF4B5563)
        val TextMuted = Color(0xFF6B7280)
        val Error = Color(0xFFDC2626)
        val InverseSurface = Color(0xFF1F2937)
        val InverseOnSurface = Color(0xFFF3F4F6)
        val Success = Color(0xFF15803D)
        val Warning = Color(0xFFB45309)
        val Info = Color(0xFF1D4ED8)
        val Chart = listOf(0xFFA3E635, 0xFF22C55E, 0xFF0EA5E9, 0xFFF59E0B, 0xFF8B5CF6, 0xFFEF4444).map(::Color)
    }

    object Dark {
        val Brand = Color(0xFFB9F34A)
        val OnBrand = Color(0xFF0B0F0C)
        val BrandPressed = Color(0xFFA3E635)
        val Primary = Color(0xFFB9F34A)
        val PrimarySoft = Color(0xFF2A3A12)
        val Secondary = Color(0xFFD1D5DB)
        val SecondarySoft = Color(0xFF9CA3AF)
        val Background = Color(0xFF0B0F0C)
        val Surface = Color(0xFF111614)
        val SurfaceAlt = Color(0xFF171C19)
        val SurfaceHigh = Color(0xFF1D2420)
        val SurfaceHighest = Color(0xFF232B26)
        val Border = Color(0xFF26302A)
        val TextPrimary = Color(0xFFF3F4F6)
        val TextSecondary = Color(0xFFD1D5DB)
        val TextMuted = Color(0xFF9CA3AF)
        val Error = Color(0xFFF87171)
        val Success = Color(0xFF4ADE80)
        val Warning = Color(0xFFFBBF24)
        val Info = Color(0xFF60A5FA)
        val Chart = listOf(0xFFB9F34A, 0xFF4ADE80, 0xFF38BDF8, 0xFFFBBF24, 0xFFA78BFA, 0xFFFB7185).map(::Color)
    }

    /** Category hues: light uses darker tones (readable on white), dark uses lighter ones. */
    val categoryLight: Map<String, Color> = mapOf(
        "cat_orange" to 0xFFEA580C, "cat_sky" to 0xFF0284C7, "cat_amber" to 0xFFD97706, "cat_indigo" to 0xFF4F46E5,
        "cat_violet" to 0xFF7C3AED, "cat_green" to 0xFF16A34A, "cat_cyan" to 0xFF0891B2, "cat_red" to 0xFFDC2626,
        "cat_lime" to 0xFF65A30D, "cat_pink" to 0xFFDB2777, "cat_slate" to 0xFF475569, "cat_teal" to 0xFF0D9488,
        "cat_rose" to 0xFFE11D48, "cat_brown" to 0xFF92400E, "cat_blue" to 0xFF2563EB, "cat_fuchsia" to 0xFFC026D3,
    ).mapValues { Color(it.value) }

    val categoryDark: Map<String, Color> = mapOf(
        "cat_orange" to 0xFFFB923C, "cat_sky" to 0xFF38BDF8, "cat_amber" to 0xFFFBBF24, "cat_indigo" to 0xFF818CF8,
        "cat_violet" to 0xFFA78BFA, "cat_green" to 0xFF4ADE80, "cat_cyan" to 0xFF22D3EE, "cat_red" to 0xFFF87171,
        "cat_lime" to 0xFFA3E635, "cat_pink" to 0xFFF472B6, "cat_slate" to 0xFF94A3B8, "cat_teal" to 0xFF2DD4BF,
        "cat_rose" to 0xFFFB7185, "cat_brown" to 0xFFD6A26B, "cat_blue" to 0xFF60A5FA, "cat_fuchsia" to 0xFFE879F9,
    ).mapValues { Color(it.value) }
}
