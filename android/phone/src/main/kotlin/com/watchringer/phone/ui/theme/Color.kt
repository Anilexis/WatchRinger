package com.watchringer.phone.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Semantic Status Colors (SubFilterAndroid One UI 9 palette)
val StatusSuccessLight = Color(0xFF2E7D32)
val StatusSuccessDark = Color(0xFF81C784)
val StatusWarningLight = Color(0xFFED6C02)
val StatusWarningDark = Color(0xFFFFB74D)
val StatusErrorLight = Color(0xFFD32F2F)
val StatusErrorDark = Color(0xFFE57373)
val StatusNeutralLight = Color(0xFF75777F)
val StatusNeutralDark = Color(0xFF8E9099)

// Surface & Container Hierarchy (OneUI 9 / Android 17)
val SurfaceLight = Color(0xFFFDFBFF)
val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFF7F5FC)
val SurfaceContainerLight = Color(0xFFF0EFF5)
val SurfaceContainerHighLight = Color(0xFFEAE8EF)
val SurfaceContainerHighestLight = Color(0xFFE4E2E9)

val SurfaceDark = Color(0xFF10131B)
val SurfaceContainerLowestDark = Color(0xFF0B0E15)
val SurfaceContainerLowDark = Color(0xFF151821)
val SurfaceContainerDark = Color(0xFF1C2029)
val SurfaceContainerHighDark = Color(0xFF272B35)
val SurfaceContainerHighestDark = Color(0xFF323640)

// Primary & Secondary Brand Colors (Cyan / Cobalt Accent)
val PrimaryLight = Color(0xFF00668B)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFC3E8FF)
val OnPrimaryContainerLight = Color(0xFF001E2D)

val PrimaryDark = Color(0xFF7BD0FF)
val OnPrimaryDark = Color(0xFF003549)
val PrimaryContainerDark = Color(0xFF004C6A)
val OnPrimaryContainerDark = Color(0xFFC3E8FF)

val SecondaryLight = Color(0xFF4D616C)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFD0E6F3)
val OnSecondaryContainerLight = Color(0xFF091E28)

val SecondaryDark = Color(0xFFB4C9D6)
val OnSecondaryDark = Color(0xFF1F333D)
val SecondaryContainerDark = Color(0xFF364954)
val OnSecondaryContainerDark = Color(0xFFD0E6F3)

val TertiaryLight = Color(0xFF5E5B7D)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFE4DFFF)
val OnTertiaryContainerLight = Color(0xFF1A1836)

val TertiaryDark = Color(0xFFC7C2EA)
val OnTertiaryDark = Color(0xFF2F2D4D)
val TertiaryContainerDark = Color(0xFF464364)
val OnTertiaryContainerDark = Color(0xFFE4DFFF)

val OutlineLight = Color(0xFF71787E)
val OutlineVariantLight = Color(0xFFC1C7CE)
val OutlineDark = Color(0xFF8B9297)
val OutlineVariantDark = Color(0xFF41484D)

@Immutable
data class StatusColors(
    val success: Color,
    val onSuccess: Color,
    val warning: Color,
    val onWarning: Color,
    val error: Color,
    val onError: Color,
    val neutral: Color,
    val onNeutral: Color
)

val LightStatusColors = StatusColors(
    success = StatusSuccessLight,
    onSuccess = Color.White,
    warning = StatusWarningLight,
    onWarning = Color.White,
    error = StatusErrorLight,
    onError = Color.White,
    neutral = StatusNeutralLight,
    onNeutral = Color.White
)

val DarkStatusColors = StatusColors(
    success = StatusSuccessDark,
    onSuccess = Color(0xFF003912),
    warning = StatusWarningDark,
    onWarning = Color(0xFF4A2800),
    error = StatusErrorDark,
    onError = Color(0xFF680005),
    neutral = StatusNeutralDark,
    onNeutral = Color(0xFF1B1B1F)
)
