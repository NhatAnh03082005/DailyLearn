package com.example.dailylearn.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun studyType(
    size: Int,
    lineHeight: Int,
    weight: FontWeight = FontWeight.Normal,
    tracking: Double = 0.0,
) = TextStyle(
    fontFamily = FontFamily.Default,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = tracking.sp,
)

internal val StudyTypography = Typography(
    headlineLarge = studyType(34, 40, FontWeight.Bold, -0.8),
    headlineMedium = studyType(29, 35, FontWeight.Bold, -0.5),
    headlineSmall = studyType(24, 30, FontWeight.Bold, -0.3),
    titleLarge = studyType(21, 27, FontWeight.Bold, -0.2),
    titleMedium = studyType(17, 23, FontWeight.SemiBold),
    titleSmall = studyType(15, 21, FontWeight.SemiBold),
    bodyLarge = studyType(16, 24),
    bodyMedium = studyType(14, 21),
    bodySmall = studyType(13, 19),
    labelLarge = studyType(14, 20, FontWeight.SemiBold, 0.1),
    labelMedium = studyType(12, 17, FontWeight.SemiBold, 0.1),
    labelSmall = studyType(11, 15, FontWeight.Medium, 0.2),
)
