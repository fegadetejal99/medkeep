package com.medkeep.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Typography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.7.sp
    )
)

val CompactTypography = Typography(
    headlineSmall = Typography.headlineSmall.copy(fontSize = 21.sp, lineHeight = 25.sp),
    titleLarge = Typography.titleLarge.copy(fontSize = 17.sp, lineHeight = 21.sp),
    titleMedium = Typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 19.sp),
    titleSmall = Typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
    bodyMedium = Typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
    bodySmall = Typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
    labelMedium = Typography.labelMedium.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
    labelSmall = Typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 12.sp)
)
