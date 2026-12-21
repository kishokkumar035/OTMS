package com.otms.employee.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otms.employee.R

/**
 * OtmsLogoIcon — renders the official OTMS PNG logo asset.
 *
 * The PNG (otms_logo.png) is the real brand image placed in res/drawable*.
 * No Canvas drawing — the actual logo is used at every size.
 *
 * @param size    Display size (width = height). Defaults to 72dp.
 * @param clip    Whether to apply a rounded-square clip. Defaults to true.
 */
@Composable
fun OtmsLogoIcon(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    clip: Boolean = true
) {
    val baseModifier = modifier
        .size(size)
        .shadow(
            elevation    = 10.dp,
            shape        = RoundedCornerShape(size * 0.22f),
            ambientColor = Color(0xFF10B981).copy(alpha = 0.35f),
            spotColor    = Color(0xFF10B981).copy(alpha = 0.35f)
        )
        .then(
            if (clip) Modifier.clip(RoundedCornerShape(size * 0.22f))
            else Modifier
        )

    androidx.compose.foundation.Image(
        painter            = painterResource(id = R.drawable.otms_logo),
        contentDescription = "OTMS Logo",
        modifier           = baseModifier
    )
}
