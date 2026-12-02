package com.example.ui.theme

import androidx.annotation.FontRes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppFontFamily

private fun safeLocalFontFamily(@FontRes resId: Int): FontFamily = runCatching {
    FontFamily(
        Font(resId, FontWeight.Light),
        Font(resId, FontWeight.Normal),
        Font(resId, FontWeight.Medium),
        Font(resId, FontWeight.SemiBold),
        Font(resId, FontWeight.Bold),
        Font(resId, FontWeight.ExtraBold),
    )
}.getOrDefault(FontFamily.Default)

// Dedicated AOD Clock & Brand Display Font Families
val MontserratAlternatesFontFamily = safeLocalFontFamily(R.font.montserrat_alternates)
val RobotoCondensedFontFamily = safeLocalFontFamily(R.font.roboto_condensed)
val BodoniModaFontFamily = safeLocalFontFamily(R.font.bodoni_moda)
val StardosStencilFontFamily = safeLocalFontFamily(R.font.stardos_stencil)
val JostFontFamily = safeLocalFontFamily(R.font.jost)
val CinzelDecorativeFontFamily = safeLocalFontFamily(R.font.cinzel_decorative)
val FredokaFontFamily = safeLocalFontFamily(R.font.fredoka)
val OrbitronFontFamily = safeLocalFontFamily(R.font.orbitron)
val AbrilFatfaceFontFamily = safeLocalFontFamily(R.font.abril_fatface)
val CleanDateSansFontFamily = safeLocalFontFamily(R.font.plus_jakarta_sans)

// 10 Premium Bundled Offline App Font Families (100% offline in res/font/, zero Play Services)
val InterFontFamily = safeLocalFontFamily(R.font.inter)
val OutfitFontFamily = safeLocalFontFamily(R.font.outfit)
val SpaceGroteskFontFamily = safeLocalFontFamily(R.font.space_grotesk)
val PoppinsFontFamily = safeLocalFontFamily(R.font.poppins)
val PlusJakartaSansFontFamily = safeLocalFontFamily(R.font.plus_jakarta_sans)
val JetBrainsMonoFontFamily = safeLocalFontFamily(R.font.jetbrains_mono)
val MontserratFontFamily = safeLocalFontFamily(R.font.montserrat)
val SoraFontFamily = safeLocalFontFamily(R.font.sora)
val ManropeFontFamily = safeLocalFontFamily(R.font.manrope)
val SyneFontFamily = safeLocalFontFamily(R.font.syne)

fun resolveAppFontFamily(appFont: AppFontFamily): FontFamily = when (appFont) {
    AppFontFamily.SYSTEM_DEFAULT -> FontFamily.Default
    AppFontFamily.INTER -> InterFontFamily
    AppFontFamily.OUTFIT -> OutfitFontFamily
    AppFontFamily.SPACE_GROTESK -> SpaceGroteskFontFamily
    AppFontFamily.POPPINS -> PoppinsFontFamily
    AppFontFamily.PLUS_JAKARTA_SANS -> PlusJakartaSansFontFamily
    AppFontFamily.JETBRAINS_MONO -> JetBrainsMonoFontFamily
    AppFontFamily.MONTSERRAT -> MontserratFontFamily
    AppFontFamily.SORA -> SoraFontFamily
    AppFontFamily.MANROPE -> ManropeFontFamily
    AppFontFamily.SYNE -> SyneFontFamily
}

val MonoMetricStyle = TextStyle(
    fontFamily = MontserratAlternatesFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 22.sp,
    lineHeight = 28.sp,
    letterSpacing = (-0.5).sp,
)

val MonoLabelStyle = TextStyle(
    fontFamily = RobotoCondensedFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 11.5.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.8.sp,
)

fun buildAKitTypography(appFont: AppFontFamily = AppFontFamily.SYSTEM_DEFAULT): Typography {
    val displayFamily = when (appFont) {
        AppFontFamily.SYSTEM_DEFAULT -> MontserratAlternatesFontFamily
        else -> resolveAppFontFamily(appFont)
    }
    val bodyFamily = when (appFont) {
        AppFontFamily.SYSTEM_DEFAULT -> RobotoCondensedFontFamily
        else -> resolveAppFontFamily(appFont)
    }
    val displaySpacingTight = if (appFont == AppFontFamily.SYNE || appFont == AppFontFamily.JETBRAINS_MONO) (-0.2).sp else (-0.5).sp

    return Typography(
        displayLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 44.sp,
            lineHeight = 50.sp,
            letterSpacing = displaySpacingTight,
        ),
        displayMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = displaySpacingTight,
        ),
        displaySmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.2).sp,
        ),
        headlineLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 25.sp,
            lineHeight = 31.sp,
            letterSpacing = (-0.2).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            lineHeight = 27.sp,
            letterSpacing = (-0.1).sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.5.sp,
            lineHeight = 24.sp,
            letterSpacing = 0.sp,
        ),
        titleLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.5.sp,
            lineHeight = 23.sp,
            letterSpacing = 0.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            letterSpacing = 0.sp,
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            letterSpacing = 0.15.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.1.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            letterSpacing = 0.15.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.2.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.3.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.45.sp,
        ),
    )
}

val AKitTypography = buildAKitTypography(AppFontFamily.SYSTEM_DEFAULT)
