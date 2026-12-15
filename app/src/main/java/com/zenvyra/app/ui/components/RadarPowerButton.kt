package com.zenvyra.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenvyra.app.ui.theme.ConnectedGreen
import com.zenvyra.app.ui.theme.ElectricCyan
import com.zenvyra.app.ui.theme.ElectricIndigo
import com.zenvyra.app.ui.theme.LocalZenvyraThemeMode
import com.zenvyra.app.data.model.ThemeMode
import kotlin.math.cos
import kotlin.math.sin

/**
 * Theme-aware primary power control. Each theme receives a distinct silhouette,
 * ring language, glow treatment and label style while preserving the same
 * connection semantics and accessibility.
 */
@Composable
fun RadarPowerButton(
    isConnected: Boolean,
    isConnecting: Boolean,
    enabled: Boolean = true,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: androidx.compose.ui.unit.Dp = 220.dp
) {
    val themeMode = LocalZenvyraThemeMode.current
    val colors = MaterialTheme.colorScheme

    val orbShape = when (themeMode) {
        ThemeMode.MEDIEVAL -> CutCornerShape(28.dp)          // shield-like
        ThemeMode.STEAMPUNK -> RoundedCornerShape(16.dp)    // heavy panel
        ThemeMode.SCI_FI -> CutCornerShape(8.dp)             // angular HUD
        ThemeMode.CYBERPUNK -> CutCornerShape(topStart = 6.dp, bottomEnd = 22.dp)
        ThemeMode.AMOLED -> CircleShape
        ThemeMode.DARK, ThemeMode.LIGHT -> CircleShape
    }

    val accent = when {
        isConnected -> ConnectedGreen
        isConnecting -> colors.secondary
        // Idle Start: bright royal blue (or theme primary) so the control reads as the main action.
        else -> colors.primary
    }
    val glow = when {
        isConnected -> ConnectedGreen
        isConnecting -> colors.secondary
        else -> when (themeMode) {
            ThemeMode.AMOLED, ThemeMode.DARK -> colors.primary
            ThemeMode.CYBERPUNK -> colors.secondary
            ThemeMode.SCI_FI -> colors.primary
            else -> colors.primary
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "radar_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val dotRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dot_rotation"
    )

    val description = when {
        isConnecting -> "Cancel connection"
        isConnected -> "Disconnect VPN"
        else -> "Connect VPN"
    }

    Box(
        modifier = modifier
            .size(diameter)
            .clipToBounds()
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center
    ) {
        // Outer decorative rings / frames – highly theme specific
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f * 0.86f
            val stroke = Stroke(width = 1.6.dp.toPx())

            when (themeMode) {
                ThemeMode.MEDIEVAL -> {
                    // Concentric arcs + corner ticks (heraldic)
                    for (i in 1..3) {
                        val r = maxRadius * (0.48f + i * 0.14f)
                        drawCircle(accent.copy(alpha = 0.22f - i * 0.04f), r, center, style = stroke)
                    }
                    // Four directional ticks
                    for (a in listOf(0f, 90f, 180f, 270f)) {
                        val rad = Math.toRadians(a.toDouble())
                        val inner = maxRadius * 0.78f
                        val outer = maxRadius * 0.92f
                        drawLine(
                            accent.copy(alpha = 0.45f),
                            Offset(center.x + cos(rad).toFloat() * inner, center.y + sin(rad).toFloat() * inner),
                            Offset(center.x + cos(rad).toFloat() * outer, center.y + sin(rad).toFloat() * outer),
                            2.2.dp.toPx()
                        )
                    }
                }
                ThemeMode.STEAMPUNK -> {
                    // Heavy outer ring + gear-like teeth
                    drawCircle(accent.copy(alpha = 0.35f), maxRadius * 0.92f, center, style = Stroke(3.dp.toPx()))
                    drawCircle(accent.copy(alpha = 0.18f), maxRadius * 0.78f, center, style = Stroke(2.dp.toPx()))
                    val teeth = 16
                    for (i in 0 until teeth) {
                        val a = Math.toRadians((360.0 / teeth * i) + if (isConnected || isConnecting) dotRotation * 0.3 else 0.0)
                        val inner = maxRadius * 0.88f
                        val outer = maxRadius * 0.98f
                        drawLine(
                            accent.copy(alpha = 0.4f),
                            Offset(center.x + cos(a).toFloat() * inner, center.y + sin(a).toFloat() * inner),
                            Offset(center.x + cos(a).toFloat() * outer, center.y + sin(a).toFloat() * outer),
                            3.dp.toPx()
                        )
                    }
                }
                ThemeMode.SCI_FI -> {
                    // Hexagonal outer frame + targeting reticle
                    val hexR = maxRadius * 0.94f
                    val hex = Path().apply {
                        for (i in 0..5) {
                            val a = Math.toRadians((60.0 * i) - 30.0)
                            val x = center.x + cos(a).toFloat() * hexR
                            val y = center.y + sin(a).toFloat() * hexR
                            if (i == 0) moveTo(x, y) else lineTo(x, y)
                        }
                        close()
                    }
                    drawPath(hex, accent.copy(alpha = 0.45f), style = Stroke(1.8.dp.toPx()))
                    // Crosshair
                    drawLine(accent.copy(alpha = 0.3f), Offset(center.x - maxRadius * 0.55f, center.y), Offset(center.x + maxRadius * 0.55f, center.y), 1.2.dp.toPx())
                    drawLine(accent.copy(alpha = 0.3f), Offset(center.x, center.y - maxRadius * 0.55f), Offset(center.x, center.y + maxRadius * 0.55f), 1.2.dp.toPx())
                    for (i in 1..3) {
                        val r = maxRadius * (0.4f + i * 0.15f)
                        drawCircle(accent.copy(alpha = 0.18f - i * 0.03f), r, center, style = stroke)
                    }
                }
                ThemeMode.CYBERPUNK -> {
                    // Broken neon rings + diagonal accents
                    for (i in 1..4) {
                        val base = maxRadius * (0.4f + i * 0.13f)
                        val r = if (isConnected || isConnecting) base * (0.97f + 0.03f * pulseScale) else base
                        drawCircle(accent.copy(alpha = 0.28f - i * 0.05f), r, center, style = Stroke(1.4.dp.toPx()))
                    }
                    // Diagonal light trails
                    drawLine(glow.copy(alpha = 0.35f), Offset(center.x - maxRadius * 0.7f, center.y + maxRadius * 0.5f), Offset(center.x + maxRadius * 0.75f, center.y - maxRadius * 0.55f), 1.5.dp.toPx())
                    drawLine(colors.secondary.copy(alpha = 0.25f), Offset(center.x - maxRadius * 0.6f, center.y + maxRadius * 0.65f), Offset(center.x + maxRadius * 0.65f, center.y - maxRadius * 0.4f), 1.dp.toPx())
                }
                else -> {
                    // Classic radar rings (AMOLED / Dark / Light)
                    for (i in 1..4) {
                        val baseRadius = maxRadius * (0.42f + i * 0.14f)
                        val animatedRadius = if (isConnected || isConnecting) baseRadius * (0.96f + 0.04f * pulseScale) else baseRadius
                        val alpha = (0.35f - i * 0.06f).coerceAtLeast(0.06f)
                        drawCircle(accent.copy(alpha = alpha), animatedRadius, center, style = stroke)
                    }
                    if (isConnected || isConnecting) {
                        val rayCount = 24
                        for (r in 0 until rayCount) {
                            val angleRad = Math.toRadians((r * (360.0 / rayCount)) + dotRotation)
                            for (step in 1..4) {
                                val dist = maxRadius * (0.52f + step * 0.11f)
                                val dotPos = Offset(
                                    x = center.x + (dist * cos(angleRad)).toFloat(),
                                    y = center.y + (dist * sin(angleRad)).toFloat()
                                )
                                drawCircle(
                                    color = glow.copy(alpha = (0.65f - step * 0.12f).coerceAtLeast(0.08f)),
                                    radius = (2.6f - step * 0.35f).dp.toPx(),
                                    center = dotPos
                                )
                            }
                        }
                    }
                }
            }

            // Shared rotating dots only for non-character themes already handled above;
            // for character themes we add a lighter rotating accent when active
            if ((themeMode == ThemeMode.SCI_FI || themeMode == ThemeMode.CYBERPUNK || themeMode == ThemeMode.STEAMPUNK) &&
                (isConnected || isConnecting)
            ) {
                val rayCount = if (themeMode == ThemeMode.STEAMPUNK) 12 else 18
                for (r in 0 until rayCount) {
                    val angleRad = Math.toRadians((r * (360.0 / rayCount)) + dotRotation)
                    val dist = maxRadius * 0.72f
                    val dotPos = Offset(
                        x = center.x + (dist * cos(angleRad)).toFloat(),
                        y = center.y + (dist * sin(angleRad)).toFloat()
                    )
                    drawCircle(glow.copy(alpha = 0.55f), 2.2.dp.toPx(), dotPos)
                }
            }
        }

        val orbGradient = when {
            isConnected -> Brush.verticalGradient(listOf(glow, accent))
            isConnecting -> Brush.verticalGradient(listOf(ElectricCyan, ElectricIndigo))
            themeMode == ThemeMode.STEAMPUNK -> Brush.verticalGradient(
                listOf(colors.surfaceVariant, colors.surface)
            )
            themeMode == ThemeMode.MEDIEVAL -> Brush.verticalGradient(
                listOf(colors.primaryContainer, colors.surface)
            )
            else -> Brush.verticalGradient(
                listOf(colors.surfaceVariant, colors.surface)
            )
        }

        val borderWidth = when (themeMode) {
            ThemeMode.STEAMPUNK -> 2.5.dp
            ThemeMode.SCI_FI, ThemeMode.CYBERPUNK -> 2.dp
            ThemeMode.MEDIEVAL -> 2.dp
            ThemeMode.AMOLED, ThemeMode.DARK -> 2.5.dp
            else -> 1.5.dp
        }

        Box(
            modifier = Modifier
                .size(diameter * 0.50f)
                .shadow(
                    elevation = when {
                        isConnected -> 4.dp
                        isConnecting -> 3.dp
                        // Idle Start: stronger glow so the control is obvious on black AMOLED.
                        else -> 6.dp
                    },
                    shape = orbShape,
                    ambientColor = accent,
                    spotColor = glow
                )
                .clip(orbShape)
                .background(orbGradient)
                .border(
                    borderWidth,
                    if (isConnected || isConnecting) glow else accent.copy(alpha = 0.95f),
                    orbShape
                )
                .clickable(enabled = enabled, onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = when {
                        isConnected -> colors.onPrimary
                        isConnecting -> colors.onSurface
                        else -> accent
                    },
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        isConnecting -> "WAIT"
                        isConnected -> "STOP"
                        else -> "START"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = if (themeMode == ThemeMode.SCI_FI || themeMode == ThemeMode.CYBERPUNK) 1.4.sp else 1.sp,
                        fontSize = 13.sp
                    ),
                    color = if (isConnected) colors.onPrimary else colors.onSurface
                )
            }
        }
    }
}
