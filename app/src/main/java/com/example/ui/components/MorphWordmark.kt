package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.domain.models.ThemeConfig

@Composable
fun MorphWordmark(
    theme: ThemeConfig,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val primaryColor = theme.colors.primaryTextColor.copy(alpha = 0.94f)
    val cutoutColor = theme.colors.deepBackgroundColor

    val interactiveModifier = if (onClick != null) {
        modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                contentDescription = "MORPH. Tap to open Echo listening story."
            }
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .testTag("morph_wordmark")
    } else {
        modifier.testTag("morph_wordmark")
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = interactiveModifier
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MorphBrandEmblem(
                discColor = primaryColor,
                waveColor = cutoutColor,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "MORPH",
                fontFamily = MorphFonts.SpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 16.5.sp,
                letterSpacing = 2.0.sp,
                color = primaryColor,
                maxLines = 1
            )
        }
        if (theme.visibility.showCreatorCredit) {
            Spacer(modifier = Modifier.height(2.5.dp))
            Text(
                text = "by akhil",
                fontFamily = MorphFonts.PlusJakartaSans,
                fontWeight = FontWeight.Normal,
                fontSize = 9.5.sp,
                letterSpacing = 1.2.sp,
                color = theme.colors.secondaryTextColor.copy(alpha = 0.60f),
                maxLines = 1,
                modifier = Modifier.testTag("morph_creator_credit")
            )
        }
    }
}

@Composable
private fun MorphBrandEmblem(
    discColor: Color,
    waveColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cy = h * 0.5f

        drawCircle(
            color = discColor,
            radius = minOf(w, h) * 0.48f,
            center = Offset(w * 0.5f, cy)
        )

        val bars = listOf(
            0.28f to 0.30f,
            0.43f to 0.58f,
            0.57f to 0.72f,
            0.72f to 0.42f
        )
        val strokeW = (w * 0.105f).coerceAtLeast(1.8f)
        bars.forEach { (xFrac, hFrac) ->
            val x = w * xFrac
            val halfH = (h * hFrac) * 0.34f
            drawLine(
                color = waveColor,
                start = Offset(x, cy - halfH),
                end = Offset(x, cy + halfH),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}
