package com.mathgenius.app.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.mathgenius.math.model.MathCategory

// Light Theme Educational Indigo / Violet / Chalk Neutrals
val IndigoPrimaryLight = Color(0xFF3B4CCA)
val OnIndigoPrimaryLight = Color(0xFFFFFFFF)
val IndigoPrimaryContainerLight = Color(0xFFE2E7FF)
val OnIndigoPrimaryContainerLight = Color(0xFF101B6B)

val VioletSecondaryLight = Color(0xFF6B4CE6)
val OnVioletSecondaryLight = Color(0xFFFFFFFF)
val VioletSecondaryContainerLight = Color(0xFFEDE7FF)
val OnVioletSecondaryContainerLight = Color(0xFF250F6E)

val TealTertiaryLight = Color(0xFF0E8A78)
val OnTealTertiaryLight = Color(0xFFFFFFFF)
val TealTertiaryContainerLight = Color(0xFFD2F4EE)
val OnTealTertiaryContainerLight = Color(0xFF00332C)

val BackgroundLight = Color(0xFFF6F7FB)
val SurfaceLight = Color(0xFFF6F7FB)
val SurfaceCardLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFF0F2FA)
val SurfaceContainerLight = Color(0xFFE9ECF7)
val SurfaceContainerHighLight = Color(0xFFE0E4F2)
val OnSurfaceLight = Color(0xFF14182B)
val OnSurfaceVariantLight = Color(0xFF4F5670)
val OutlineLight = Color(0xFFC2C9DF)
val OutlineVariantLight = Color(0xFFDFE4F2)
val ErrorLight = Color(0xFFC62828)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFDE8E8)
val OnErrorContainerLight = Color(0xFF5F0E0E)

// Dark Theme Educational Periwinkle / Lavender / Midnight Slate
val IndigoPrimaryDark = Color(0xFF9FB1FF)
val OnIndigoPrimaryDark = Color(0xFF0D1B6E)
val IndigoPrimaryContainerDark = Color(0xFF26358F)
val OnIndigoPrimaryContainerDark = Color(0xFFE2E7FF)

val VioletSecondaryDark = Color(0xFFC7B8FF)
val OnVioletSecondaryDark = Color(0xFF2C137C)
val VioletSecondaryContainerDark = Color(0xFF472BA8)
val OnVioletSecondaryContainerDark = Color(0xFFEDE7FF)

val TealTertiaryDark = Color(0xFF6AE0CC)
val OnTealTertiaryDark = Color(0xFF003830)
val TealTertiaryContainerDark = Color(0xFF08574C)
val OnTealTertiaryContainerDark = Color(0xFFD2F4EE)

val BackgroundDark = Color(0xFF0E1220)
val SurfaceDark = Color(0xFF0E1220)
val SurfaceCardDark = Color(0xFF171C30)
val SurfaceContainerLowDark = Color(0xFF1B2138)
val SurfaceContainerDark = Color(0xFF212844)
val SurfaceContainerHighDark = Color(0xFF2A3253)
val OnSurfaceDark = Color(0xFFEEF1FA)
val OnSurfaceVariantDark = Color(0xFFB3BAD3)
val OutlineDark = Color(0xFF4C5578)
val OutlineVariantDark = Color(0xFF2B3352)
val ErrorDark = Color(0xFFF79494)
val OnErrorDark = Color(0xFF600B0B)
val ErrorContainerDark = Color(0xFF7D1C20)
val OnErrorContainerDark = Color(0xFFFDE8E8)

@Immutable
data class CategoryAccentColors(
    val container: Color,
    val content: Color
)

@Immutable
data class MathGeniusExtendedColors(
    val cardSurface: Color,
    val cardBorder: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val offlineBadgeContainer: Color,
    val offlineBadgeContent: Color,
    val infoBadgeContainer: Color,
    val infoBadgeContent: Color,
    val warningBadgeContainer: Color,
    val warningBadgeContent: Color,
    val keypadSurface: Color,
    val keypadOperatorContainer: Color,
    val keypadOperatorContent: Color,
    val keypadFunctionContainer: Color,
    val keypadFunctionContent: Color,
    val isDark: Boolean
) {
    fun categoryAccent(category: MathCategory): CategoryAccentColors {
        return if (!isDark) {
            when (category) {
                MathCategory.ARITHMETIC -> CategoryAccentColors(Color(0xFFE3E8FF), Color(0xFF2C3FB8))
                MathCategory.ALGEBRA -> CategoryAccentColors(Color(0xFFEDE6FF), Color(0xFF5D3FD3))
                MathCategory.GEOMETRY -> CategoryAccentColors(Color(0xFFDDF5F0), Color(0xFF0E7A6A))
                MathCategory.TRIGONOMETRY -> CategoryAccentColors(Color(0xFFE0EEFF), Color(0xFF1F5DA8))
                MathCategory.FRACTIONS -> CategoryAccentColors(Color(0xFFF3E8FF), Color(0xFF7638B8))
                MathCategory.CALCULUS -> CategoryAccentColors(Color(0xFFE4E5FF), Color(0xFF3E3AA8))
                MathCategory.STATISTICS -> CategoryAccentColors(Color(0xFFE1F3FA), Color(0xFF186A87))
                MathCategory.PROBABILITY -> CategoryAccentColors(Color(0xFFF8E8F4), Color(0xFF94337B))
            }
        } else {
            when (category) {
                MathCategory.ARITHMETIC -> CategoryAccentColors(Color(0xFF23306E), Color(0xFFB5C4FF))
                MathCategory.ALGEBRA -> CategoryAccentColors(Color(0xFF35266E), Color(0xFFCCBFFF))
                MathCategory.GEOMETRY -> CategoryAccentColors(Color(0xFF144740), Color(0xFF83E8D6))
                MathCategory.TRIGONOMETRY -> CategoryAccentColors(Color(0xFF1A3A63), Color(0xFFA2CCFF))
                MathCategory.FRACTIONS -> CategoryAccentColors(Color(0xFF422266), Color(0xFFDAB6FF))
                MathCategory.CALCULUS -> CategoryAccentColors(Color(0xFF28276B), Color(0xFFB8B6FF))
                MathCategory.STATISTICS -> CategoryAccentColors(Color(0xFF184254), Color(0xFF93DDF5))
                MathCategory.PROBABILITY -> CategoryAccentColors(Color(0xFF522347), Color(0xFFF3B3E3))
            }
        }
    }
}

val LightExtendedColors = MathGeniusExtendedColors(
    cardSurface = SurfaceCardLight,
    cardBorder = OutlineVariantLight,
    heroGradientStart = Color(0xFF3747C4),
    heroGradientEnd = Color(0xFF6B4CE6),
    offlineBadgeContainer = Color(0xFFD9F5EF),
    offlineBadgeContent = Color(0xFF0A6659),
    infoBadgeContainer = Color(0xFFE6EAFF),
    infoBadgeContent = Color(0xFF2C3DB0),
    warningBadgeContainer = Color(0xFFFFF2DB),
    warningBadgeContent = Color(0xFF8C5300),
    keypadSurface = SurfaceCardLight,
    keypadOperatorContainer = Color(0xFFE5EAFF),
    keypadOperatorContent = Color(0xFF2B3DB8),
    keypadFunctionContainer = Color(0xFFEEE8FF),
    keypadFunctionContent = Color(0xFF5838C7),
    isDark = false
)

val DarkExtendedColors = MathGeniusExtendedColors(
    cardSurface = SurfaceCardDark,
    cardBorder = OutlineVariantDark,
    heroGradientStart = Color(0xFF2B3B9E),
    heroGradientEnd = Color(0xFF5337BA),
    offlineBadgeContainer = Color(0xFF11473F),
    offlineBadgeContent = Color(0xFF7BE8D5),
    infoBadgeContainer = Color(0xFF23306E),
    infoBadgeContent = Color(0xFFB7C5FF),
    warningBadgeContainer = Color(0xFF4D3510),
    warningBadgeContent = Color(0xFFFFCF86),
    keypadSurface = SurfaceContainerLowDark,
    keypadOperatorContainer = Color(0xFF25326B),
    keypadOperatorContent = Color(0xFFBAC7FF),
    keypadFunctionContainer = Color(0xFF34276B),
    keypadFunctionContent = Color(0xFFD0C2FF),
    isDark = true
)
