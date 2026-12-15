package com.zenvyra.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenvyra.app.data.model.ProxyProtocol
import com.zenvyra.app.ui.theme.ConnectedGreen
import com.zenvyra.app.ui.theme.DangerRed
import com.zenvyra.app.ui.theme.ElectricCyan
import com.zenvyra.app.ui.theme.ElectricIndigo
import com.zenvyra.app.ui.theme.WarningAmber
import com.zenvyra.app.ui.theme.LocalZenvyraThemeMode
import com.zenvyra.app.data.model.ThemeMode


/** Theme-aware action control: distinct silhouettes, borders, fills and surface treatments per theme. */
@Composable
fun ZenvyraButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val mode = LocalZenvyraThemeMode.current
    val colors = MaterialTheme.colorScheme
    val (container, contentColor, borderColor, elevation, borderWidth) = when (mode) {
        ThemeMode.MEDIEVAL -> Quintuple(
            colors.primaryContainer, colors.onPrimaryContainer,
            colors.primary.copy(alpha = 0.9f), 3.dp, 1.5.dp
        )
        ThemeMode.STEAMPUNK -> Quintuple(
            colors.surfaceVariant, colors.onSurface,
            colors.primary.copy(alpha = 0.85f), 4.dp, 2.dp
        )
        ThemeMode.SCI_FI -> Quintuple(
            colors.surfaceVariant.copy(alpha = 0.92f), colors.primary,
            colors.primary.copy(alpha = 0.95f), 0.dp, 1.5.dp
        )
        ThemeMode.CYBERPUNK -> Quintuple(
            colors.surface, colors.secondary,
            colors.primary.copy(alpha = 1f), 0.dp, 1.8.dp
        )
        ThemeMode.AMOLED -> Quintuple(
            colors.primaryContainer, colors.onPrimaryContainer,
            colors.primary.copy(alpha = 0.7f), 0.dp, 1.dp
        )
        ThemeMode.DARK, ThemeMode.LIGHT -> Quintuple(
            colors.primary, colors.onPrimary,
            colors.primary.copy(alpha = 0.15f), 2.dp, 0.dp
        )
    }
    val shape = MaterialTheme.shapes.medium
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = shape,
        color = if (enabled) container else colors.surfaceVariant.copy(alpha = 0.4f),
        contentColor = if (enabled) contentColor else colors.onSurfaceVariant,
        border = if (borderWidth > 0.dp) BorderStroke(borderWidth, borderColor.copy(alpha = if (enabled) 1f else 0.3f)) else null,
        shadowElevation = if (enabled) elevation else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

private data class Quintuple<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

@Composable
fun ScreenBackground(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val mode = LocalZenvyraThemeMode.current
    val glow = when (mode) {
        ThemeMode.CYBERPUNK -> 0.19f
        ThemeMode.SCI_FI -> 0.16f
        ThemeMode.STEAMPUNK -> 0.13f
        ThemeMode.MEDIEVAL -> 0.12f
        ThemeMode.AMOLED -> 0.14f
        ThemeMode.DARK -> 0.13f
        ThemeMode.LIGHT -> 0.075f
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors.background,
                        colors.background,
                        colors.surfaceVariant.copy(alpha = 0.28f)
                    )
                )
            )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.width * 0.66f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.primary.copy(alpha = glow), Color.Transparent),
                    center = Offset(size.width * 0.84f, size.height * 0.13f),
                    radius = radius
                ),
                radius = radius,
                center = Offset(size.width * 0.84f, size.height * 0.13f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.secondary.copy(alpha = glow * 0.62f), Color.Transparent),
                    center = Offset(size.width * 0.05f, size.height * 0.72f),
                    radius = radius * 0.82f
                ),
                radius = radius * 0.82f,
                center = Offset(size.width * 0.05f, size.height * 0.72f)
            )
        }
        content()
    }
}

/** Lightweight vector motifs make each theme recognizable without adding image assets or APK weight. */
@Composable
fun ThemeArtwork(modifier: Modifier = Modifier) {
    val mode = LocalZenvyraThemeMode.current
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val unit = w.coerceAtMost(h)
        val faint = accent.copy(alpha = if (mode == ThemeMode.LIGHT) 0.16f else 0.27f)
        val faint2 = secondary.copy(alpha = if (mode == ThemeMode.LIGHT) 0.12f else 0.22f)
        val faint3 = tertiary.copy(alpha = 0.16f)

        fun gear(center: Offset, radius: Float, teeth: Int, color: Color = faint) {
            drawCircle(color, radius, center, style = Stroke(2.4.dp.toPx()))
            drawCircle(faint2, radius * .72f, center, style = Stroke(1.2.dp.toPx()))
            drawCircle(color, radius * .22f, center, style = Stroke(2.dp.toPx()))
            repeat(teeth) { i ->
                val a = Math.toRadians((360.0 / teeth * i).toDouble())
                val inner = Offset(center.x + kotlin.math.cos(a).toFloat() * radius * .88f, center.y + kotlin.math.sin(a).toFloat() * radius * .88f)
                val outer = Offset(center.x + kotlin.math.cos(a).toFloat() * radius * 1.18f, center.y + kotlin.math.sin(a).toFloat() * radius * 1.18f)
                drawLine(color, inner, outer, 3.dp.toPx())
            }
        }
        fun star(cx: Float, cy: Float, radius: Float, color: Color) {
            val path = Path()
            for (i in 0 until 10) {
                val angle = Math.toRadians((-90.0 + i * 36.0).toDouble())
                val r = if (i % 2 == 0) radius else radius * .38f
                val point = Offset(cx + kotlin.math.cos(angle).toFloat() * r, cy + kotlin.math.sin(angle).toFloat() * r)
                if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            path.close()
            drawPath(path, color)
        }

        when (mode) {
            ThemeMode.MEDIEVAL -> {
                // A gilded heraldic crest, distant battlements, and manuscript-like corner flourishes.
                val cx = w * .79f; val cy = h * .19f; val r = unit * .145f
                drawCircle(faint, r, Offset(cx, cy), style = Stroke(2.dp.toPx()))
                drawCircle(faint2, r * .82f, Offset(cx, cy), style = Stroke(1.dp.toPx()))
                val shield = Path().apply {
                    moveTo(cx, cy - r * .62f); lineTo(cx + r * .48f, cy - r * .42f)
                    lineTo(cx + r * .42f, cy + r * .22f); lineTo(cx, cy + r * .68f)
                    lineTo(cx - r * .42f, cy + r * .22f); lineTo(cx - r * .48f, cy - r * .42f); close()
                }
                drawPath(shield, faint3, style = Stroke(2.2.dp.toPx()))
                star(cx, cy - r * .02f, r * .22f, faint)
                val base = h * .355f
                for (i in 0..8) {
                    val x = w * (.55f + i * .047f)
                    val ht = h * (.045f + (i % 3) * .025f)
                    drawRect(faint, Offset(x, base - ht), Size(w * .035f, ht), style = Stroke(1.4.dp.toPx()))
                    if (i % 2 == 0) drawRect(faint2, Offset(x + w * .012f, base - ht + h * .012f), Size(w * .009f, h * .012f))
                }
                for (i in 0..3) {
                    val inset = unit * (.018f + i * .012f)
                    drawArc(faint2, 205f, 130f, false, Offset(w * .59f - inset, h * .055f - inset), Size(unit * .34f + inset * 2, unit * .34f + inset * 2), style = Stroke(1.dp.toPx()))
                }
            }
            ThemeMode.SCI_FI -> {
                // Starship tactical HUD: radar rings, crosshair, scan lines, telemetry and targeting brackets.
                val c = Offset(w * .79f, h * .19f)
                listOf(.075f, .12f, .17f, .225f).forEachIndexed { i, rr ->
                    drawCircle(if (i % 2 == 0) faint else faint2, unit * rr, c, style = Stroke((1.1f + i * .35f).dp.toPx()))
                }
                drawLine(faint, Offset(c.x - unit * .24f, c.y), Offset(c.x + unit * .24f, c.y), 1.dp.toPx())
                drawLine(faint, Offset(c.x, c.y - unit * .24f), Offset(c.x, c.y + unit * .24f), 1.dp.toPx())
                drawCircle(faint3, unit * .018f, c)
                for (i in 0..17) {
                    val x = w * (.54f + i * .025f)
                    val top = h * (.405f + (i % 4) * .008f)
                    drawLine(if (i % 3 == 0) faint else faint2, Offset(x, top), Offset(x, top + h * (.018f + (i % 5) * .009f)), 1.dp.toPx())
                }
                val bracket = Path().apply {
                    moveTo(w * .57f, h * .10f); lineTo(w * .57f, h * .065f); lineTo(w * .62f, h * .065f)
                    moveTo(w * .96f, h * .10f); lineTo(w * .96f, h * .065f); lineTo(w * .91f, h * .065f)
                }
                drawPath(bracket, faint, style = Stroke(2.dp.toPx()))
                for (i in 0..5) drawLine(faint3, Offset(w * .62f, h * (.43f + i * .012f)), Offset(w * (.67f + (i % 2) * .04f), h * (.43f + i * .012f)), 1.dp.toPx())
            }
            ThemeMode.STEAMPUNK -> {
                // Layered brass mechanisms, riveted plates, pressure pipes and gauge arcs.
                gear(Offset(w * .78f, h * .18f), unit * .115f, 14)
                gear(Offset(w * .91f, h * .32f), unit * .072f, 11, faint3)
                gear(Offset(w * .63f, h * .34f), unit * .052f, 9, faint2)
                drawArc(faint, 205f, 130f, false, Offset(w * .60f, h * .025f), Size(unit * .37f, unit * .37f), style = Stroke(3.dp.toPx()))
                val pipe = Path().apply {
                    moveTo(w * .56f, h * .40f); lineTo(w * .56f, h * .34f); lineTo(w * .61f, h * .34f)
                    lineTo(w * .61f, h * .29f); lineTo(w * .66f, h * .29f)
                }
                drawPath(pipe, faint3, style = Stroke(4.dp.toPx()))
                listOf(Offset(w * .56f, h * .40f), Offset(w * .61f, h * .34f), Offset(w * .66f, h * .29f)).forEach {
                    drawCircle(faint, 3.dp.toPx(), it); drawCircle(faint2, 6.dp.toPx(), it, style = Stroke(1.dp.toPx()))
                }
            }
            ThemeMode.CYBERPUNK -> {
                // Dense neon megacity, diagonal light rails, holographic rings and glitch bars.
                val base = h * .37f
                for (i in 0..12) {
                    val x = w * (.49f + i * .038f)
                    val top = base - h * (.035f + ((i * 7) % 5) * .025f)
                    drawRect(if (i % 3 == 0) faint3 else faint, Offset(x, top), Size(w * .027f, base - top), style = Stroke(1.3.dp.toPx()))
                    for (j in 0..3) drawLine(faint2, Offset(x + w * .006f, top + h * (.009f + j * .012f)), Offset(x + w * .019f, top + h * (.009f + j * .012f)), 1.dp.toPx())
                }
                drawLine(faint, Offset(w * .48f, h * .39f), Offset(w * .99f, h * .075f), 2.dp.toPx())
                drawLine(faint2, Offset(w * .55f, h * .41f), Offset(w * .99f, h * .22f), 1.5.dp.toPx())
                drawCircle(faint3, unit * .14f, Offset(w * .82f, h * .18f), style = Stroke(2.dp.toPx()))
                drawCircle(faint2, unit * .105f, Offset(w * .82f, h * .18f), style = Stroke(1.dp.toPx()))
                for (i in 0..6) drawRect(if (i % 2 == 0) faint else faint2, Offset(w * (.57f + i * .052f), h * (.43f + (i % 3) * .012f)), Size(w * (.018f + (i % 2) * .018f), h * .004f))
            }
            ThemeMode.AMOLED -> {
                // Nearly-black precision circuit board with bright nodes and a luminous orbital core.
                val nodes = listOf(Offset(w * .61f, h * .13f), Offset(w * .78f, h * .13f), Offset(w * .78f, h * .27f), Offset(w * .94f, h * .27f), Offset(w * .94f, h * .39f))
                val path = Path().apply { moveTo(nodes.first().x, nodes.first().y); nodes.drop(1).forEach { lineTo(it.x, it.y) } }
                drawPath(path, faint, style = Stroke(2.dp.toPx()))
                nodes.forEach { drawCircle(faint2, 4.dp.toPx(), it); drawCircle(faint, 9.dp.toPx(), it, style = Stroke(1.2.dp.toPx())) }
                drawCircle(faint3, unit * .115f, Offset(w * .83f, h * .18f), style = Stroke(1.4.dp.toPx()))
                drawCircle(faint, unit * .16f, Offset(w * .83f, h * .18f), style = Stroke(1.dp.toPx()))
                for (i in 0..8) drawLine(faint2, Offset(w * (.57f + i * .045f), h * .43f), Offset(w * (.59f + i * .045f), h * .43f), 1.4.dp.toPx())
            }
            ThemeMode.DARK -> {
                // Atmospheric aurora ribbons and fine constellation links.
                for (i in 0..4) {
                    val path = Path().apply {
                        moveTo(w * .52f, h * (.13f + i * .035f))
                        cubicTo(w * .66f, h * (.02f + i * .035f), w * .79f, h * (.34f + i * .02f), w * 1.02f, h * (.12f + i * .04f))
                    }
                    drawPath(path, if (i % 2 == 0) faint else faint2, style = Stroke((2.4f - i * .25f).dp.toPx()))
                }
                val stars = listOf(Offset(w * .62f, h * .12f), Offset(w * .75f, h * .08f), Offset(w * .9f, h * .17f), Offset(w * .96f, h * .34f), Offset(w * .69f, h * .32f))
                stars.forEachIndexed { i, pt -> drawCircle(if (i % 2 == 0) faint3 else faint2, (2 + i % 2).dp.toPx(), pt) }
                for (i in 0 until stars.lastIndex) drawLine(faint.copy(alpha = .55f), stars[i], stars[i + 1], 1.dp.toPx())
            }
            ThemeMode.LIGHT -> {
                // Pearl-and-sapphire geometry: sun disc, concentric arcs, fine blueprint grid.
                val c = Offset(w * .82f, h * .17f)
                drawCircle(faint2, unit * .105f, c)
                drawCircle(faint, unit * .15f, c, style = Stroke(1.6.dp.toPx()))
                drawCircle(faint3, unit * .195f, c, style = Stroke(1.dp.toPx()))
                for (i in 0..9) {
                    val x = w * (.56f + i * .045f)
                    drawLine(faint2, Offset(x, h * .39f), Offset(x, h * .46f), 1.dp.toPx())
                }
                for (i in 0..4) drawLine(faint, Offset(w * .56f, h * (.40f + i * .014f)), Offset(w * .98f, h * (.40f + i * .014f)), 0.8.dp.toPx())
                val diamond = Path().apply { moveTo(w * .64f, h * .09f); lineTo(w * .69f, h * .15f); lineTo(w * .64f, h * .21f); lineTo(w * .59f, h * .15f); close() }
                drawPath(diamond, faint3, style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        actions()
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable () -> Unit
) {
    val mode = LocalZenvyraThemeMode.current
    val colors = MaterialTheme.colorScheme
    val elevation = when (mode) {
        ThemeMode.MEDIEVAL -> 2.dp
        ThemeMode.STEAMPUNK -> 4.dp
        ThemeMode.SCI_FI, ThemeMode.CYBERPUNK, ThemeMode.AMOLED -> 0.dp
        else -> 3.dp
    }
    val borderAlpha = when (mode) {
        ThemeMode.MEDIEVAL -> 0.75f
        ThemeMode.STEAMPUNK -> 0.85f
        ThemeMode.SCI_FI -> 0.9f
        ThemeMode.CYBERPUNK -> 1f
        ThemeMode.AMOLED -> 0.45f
        else -> 0.55f
    }
    val borderWidth = when (mode) {
        ThemeMode.MEDIEVAL -> 1.5.dp
        ThemeMode.STEAMPUNK -> 2.dp
        ThemeMode.SCI_FI -> 1.25.dp
        ThemeMode.CYBERPUNK -> 1.5.dp
        else -> 1.dp
    }
    val gradientAlpha = when (mode) {
        ThemeMode.MEDIEVAL -> 0.22f
        ThemeMode.STEAMPUNK -> 0.28f
        ThemeMode.SCI_FI -> 0.12f
        ThemeMode.CYBERPUNK -> 0.18f
        ThemeMode.AMOLED -> 0.08f
        else -> 0.16f
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surface,
        tonalElevation = elevation,
        border = BorderStroke(borderWidth, colors.outlineVariant.copy(alpha = borderAlpha))
    ) {
        Column(
            Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.surface,
                            colors.surfaceVariant.copy(alpha = gradientAlpha)
                        )
                    )
                )
                .padding(contentPadding)
        ) { content() }
    }
}

@Composable
fun SectionHeading(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}

@Composable
fun ProtocolBadge(protocol: ProxyProtocol, small: Boolean = false) {
    val mode = LocalZenvyraThemeMode.current
    val color = protocolColor(protocol)
    val shape = when (mode) {
        ThemeMode.SCI_FI -> CutCornerShape(if (small) 4.dp else 6.dp)
        ThemeMode.CYBERPUNK -> CutCornerShape(topStart = 2.dp, bottomEnd = if (small) 7.dp else 10.dp)
        ThemeMode.MEDIEVAL -> CutCornerShape(if (small) 5.dp else 8.dp)
        else -> RoundedCornerShape(if (small) 6.dp else 9.dp)
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        contentColor = color,
        shape = shape,
        border = if (mode == ThemeMode.CYBERPUNK || mode == ThemeMode.SCI_FI)
            BorderStroke(1.dp, color.copy(alpha = 0.35f)) else null
    ) {
        Text(
            text = if (small) protocol.shortName else protocol.displayName,
            style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(
                horizontal = if (small) 6.dp else 9.dp,
                vertical = if (small) 2.dp else 5.dp
            )
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val mode = LocalZenvyraThemeMode.current
    val animatedColor by animateColorAsState(color, label = "statusColor")
    val shape = when (mode) {
        ThemeMode.SCI_FI -> CutCornerShape(6.dp)
        ThemeMode.CYBERPUNK -> CutCornerShape(topStart = 3.dp, bottomEnd = 9.dp)
        ThemeMode.MEDIEVAL -> CutCornerShape(8.dp)
        ThemeMode.STEAMPUNK -> RoundedCornerShape(8.dp)
        else -> CircleShape
    }
    val readable = if (mode == ThemeMode.LIGHT) {
        Color(
            red = (animatedColor.red * 0.42f).coerceIn(0f, 1f),
            green = (animatedColor.green * 0.42f).coerceIn(0f, 1f),
            blue = (animatedColor.blue * 0.42f).coerceIn(0f, 1f)
        )
    } else animatedColor
    Surface(
        modifier = modifier,
        color = animatedColor.copy(alpha = if (mode == ThemeMode.LIGHT) 0.18f else 0.14f),
        contentColor = readable,
        shape = shape,
        border = if (mode in listOf(ThemeMode.SCI_FI, ThemeMode.CYBERPUNK))
            BorderStroke(1.dp, animatedColor.copy(alpha = 0.4f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(animatedColor)
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun LatencyChip(
    label: String,
    latencyMs: Long?,
    testing: Boolean = false,
    timedOut: Boolean = false
) {
    val mode = LocalZenvyraThemeMode.current
    val (text, color) = when {
        testing && latencyMs == null -> "$label …" to MaterialTheme.colorScheme.onSurfaceVariant
        latencyMs == null && timedOut -> "$label timeout" to DangerRed
        latencyMs == null -> "$label —" to MaterialTheme.colorScheme.onSurfaceVariant
        latencyMs < 200 -> "$label ${latencyMs}ms" to ConnectedGreen
        latencyMs <= 800 -> "$label ${latencyMs}ms" to WarningAmber
        else -> "$label ${latencyMs}ms" to DangerRed
    }
    val shape = when (mode) {
        ThemeMode.SCI_FI -> CutCornerShape(5.dp)
        ThemeMode.CYBERPUNK -> CutCornerShape(topStart = 2.dp, bottomEnd = 8.dp)
        else -> RoundedCornerShape(7.dp)
    }
    Surface(
        color = color.copy(alpha = 0.12f),
        contentColor = color,
        shape = shape,
        border = if (mode == ThemeMode.SCI_FI || mode == ThemeMode.CYBERPUNK)
            BorderStroke(1.dp, color.copy(alpha = 0.3f)) else null
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun StatTile(
    icon: ImageVector,
    label: String,
    value: String,
    detail: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val mode = LocalZenvyraThemeMode.current
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val elev = when (mode) {
        ThemeMode.STEAMPUNK -> 3.dp
        ThemeMode.SCI_FI, ThemeMode.CYBERPUNK, ThemeMode.AMOLED -> 0.dp
        else -> 2.dp
    }
    val borderW = when (mode) {
        ThemeMode.STEAMPUNK -> 1.5.dp
        ThemeMode.CYBERPUNK, ThemeMode.SCI_FI -> 1.25.dp
        else -> 1.dp
    }
    Surface(
        modifier = modifier,
        color = colors.surface,
        shape = shape,
        tonalElevation = elev,
        border = BorderStroke(borderW, colors.outlineVariant.copy(alpha = if (mode == ThemeMode.CYBERPUNK) 0.8f else 0.55f))
    ) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val iconShape = when (mode) {
                    ThemeMode.SCI_FI -> CutCornerShape(6.dp)
                    ThemeMode.CYBERPUNK -> CutCornerShape(topStart = 2.dp, bottomEnd = 8.dp)
                    ThemeMode.MEDIEVAL -> CutCornerShape(8.dp)
                    else -> CircleShape
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(iconShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    val mode = LocalZenvyraThemeMode.current
    val colors = MaterialTheme.colorScheme
    val iconShape = when (mode) {
        ThemeMode.SCI_FI -> CutCornerShape(12.dp)
        ThemeMode.CYBERPUNK -> CutCornerShape(topStart = 4.dp, bottomEnd = 16.dp)
        ThemeMode.MEDIEVAL -> CutCornerShape(18.dp)
        ThemeMode.STEAMPUNK -> RoundedCornerShape(14.dp)
        else -> CircleShape
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = iconShape,
            color = colors.primaryContainer.copy(alpha = 0.65f),
            border = BorderStroke(
                if (mode == ThemeMode.STEAMPUNK) 2.dp else 1.dp,
                colors.primary.copy(alpha = 0.45f)
            )
        ) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        if (actionLabel != null) {
            Spacer(Modifier.height(18.dp))
            ZenvyraButton(onClick = onAction) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

fun protocolColor(protocol: ProxyProtocol): Color = when (protocol) {
    ProxyProtocol.VLESS -> ElectricIndigo
    ProxyProtocol.VMESS -> Color(0xFF7E57C2)
    ProxyProtocol.TROJAN -> Color(0xFFFF8A65)
    ProxyProtocol.SHADOWSOCKS -> ConnectedGreen
    ProxyProtocol.HYSTERIA2 -> ElectricCyan
    ProxyProtocol.SOCKS -> Color(0xFF26A69A)
    ProxyProtocol.HTTP -> Color(0xFF5C6BC0)
    ProxyProtocol.WIREGUARD -> Color(0xFF42A5F5)
}
