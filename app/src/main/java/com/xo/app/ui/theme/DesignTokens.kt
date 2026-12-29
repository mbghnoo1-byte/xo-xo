package com.xo.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object DesignTokens {
    // Spacing
    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 12.dp
    val SpaceLg = 16.dp
    val SpaceXl = 24.dp

    // Corner Radii
    val RadiusSm = 8.dp
    val RadiusMd = 12.dp
    val RadiusLg = 16.dp
    val RadiusXl = 20.dp
    val RadiusBubble = 18.dp
    val RadiusBubbleTight = 6.dp
    val RadiusPill = 999.dp

    // Shapes
    val CardShape = RoundedCornerShape(RadiusLg)
    val SheetShape = RoundedCornerShape(topStart = RadiusXl, topEnd = RadiusXl)
    val PillShape = RoundedCornerShape(RadiusPill)
    val InputShape = RoundedCornerShape(22.dp)

    // Borders
    val SubtleBorderWidth = 0.8.dp
    val SubtleBorderColor = Color.White.copy(alpha = 0.08f)

    // Surfaces
    val ChatBg = Color(0xFF0E1621)
    val ChatHeaderBg = Color(0xFF17212B)
    val ChatSurface = Color(0xFF17212B)
    val ChatCard = Color(0xFF1E2C3A)
    val ChatAccent = Color(0xFF38BDF8)
    val ChatBubbleMine = Color(0xFF2B5278)
    val ChatBubbleOther = Color(0xFF182533)
}
