package com.clipsnap.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

/** Sports-stream look: near-black surfaces, bright neon green pills with black text and a soft green glow. */
object Palette {
    val Bg = Color(0xFF121212)
    val Elevated = Color(0xFF181818)
    val Card = Color(0xFF202020)
    val Highlight = Color(0xFF2A2A2A)
    val Pressed = Color(0xFF333333)
    val Green = Color(0xFF1ED760)
    val GreenHover = Color(0xFF4ADE80) // lighter green while pressed
    val GreenText = Color(0xFF1ED760)
    val GreenDeep = Color(0xFF1B3A27) // green-tinted card (update notice)
    /** Bright green for round badges (logo, step numbers, check mark). */
    val orb get() = Brush.verticalGradient(listOf(Color(0xFF3BE477), Green))
    val Text = Color.White
    val Subdued = Color(0xFFB3B3B3)
    val Muted = Color(0xFF8A8A8A)
    val Error = Color(0xFFEF4444)
}

private val scheme = darkColorScheme(
    primary = Palette.Green, onPrimary = Color.Black,
    primaryContainer = Palette.GreenDeep, onPrimaryContainer = Color.White,
    secondary = Palette.Subdued, onSecondary = Color.Black,
    background = Palette.Bg, onBackground = Palette.Text,
    surface = Palette.Elevated, onSurface = Palette.Text,
    surfaceVariant = Palette.Highlight, onSurfaceVariant = Palette.Subdued,
    surfaceContainer = Palette.Card, surfaceContainerHigh = Palette.Highlight,
    surfaceContainerHighest = Palette.Pressed, surfaceContainerLow = Palette.Elevated,
    outline = Palette.Muted, outlineVariant = Palette.Highlight,
    error = Palette.Error, onError = Color.Black,
)

/** DM Sans, the same typeface the reference site uses (OFL, see licenses/DM-Sans-OFL.txt). */
val DmSans = FontFamily(
    Font(R.font.dm_sans_regular, FontWeight.Normal),
    Font(R.font.dm_sans_medium, FontWeight.Medium),
    Font(R.font.dm_sans_semibold, FontWeight.SemiBold),
    Font(R.font.dm_sans_bold, FontWeight.Bold),
    Font(R.font.dm_sans_extrabold, FontWeight.ExtraBold),
    Font(R.font.dm_sans_black, FontWeight.Black),
)

private val type = Typography().let { t ->
    fun TextStyle.dm() = copy(fontFamily = DmSans)
    fun TextStyle.tight(w: FontWeight) = copy(fontFamily = DmSans, fontWeight = w, letterSpacing = (-0.3).sp)
    t.copy(
        displayLarge = t.displayLarge.dm(), displayMedium = t.displayMedium.dm(), displaySmall = t.displaySmall.dm(),
        headlineLarge = t.headlineLarge.tight(FontWeight.Black),
        headlineMedium = t.headlineMedium.tight(FontWeight.Black),
        headlineSmall = t.headlineSmall.tight(FontWeight.ExtraBold),
        titleLarge = t.titleLarge.tight(FontWeight.Bold),
        titleMedium = t.titleMedium.tight(FontWeight.Bold),
        titleSmall = t.titleSmall.tight(FontWeight.Bold),
        bodyLarge = t.bodyLarge.dm(), bodyMedium = t.bodyMedium.dm(), bodySmall = t.bodySmall.dm(),
        labelLarge = t.labelLarge.copy(fontFamily = DmSans, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp),
        labelMedium = t.labelMedium.dm(), labelSmall = t.labelSmall.dm(),
    )
}

@Composable
fun ClipSnapTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = scheme, typography = type, shapes = Shapes(
        small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(8.dp), large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(16.dp)
    ), content = content)

/** Press effect: a quick, flat shrink to 98% (like the site's active:scale-[0.98]), no ripple. */
@Composable
fun Modifier.pressable(
    interaction: MutableInteractionSource,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.98f else 1f, tween(150), label = "press"
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interaction, indication = null, enabled = enabled, onClick = onClick)
}

/**
 * Flat pill: solid fill with a hairline light ring; pressing shrinks it a little and lightens it.
 * [glow] adds the soft green halo the primary buttons have.
 */
@Composable
private fun Pill(
    fill: Color, pressedFill: Color, glow: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier,
    minHeight: Dp = 48.dp, ring: Color = Color.White.copy(alpha = 0.06f), content: @Composable BoxScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val down = pressed && enabled
    val color by animateColorAsState(if (down) pressedFill else fill, tween(150), label = "fill")
    val halo by animateFloatAsState(if (glow && enabled) (if (down) 0.35f else 0.55f) else 0f, tween(200), label = "glow")
    Box(
        modifier
            .pressable(src, enabled, onClick)
            .dropGlow(Palette.Green.copy(alpha = halo))
            .heightIn(min = minHeight)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, ring, CircleShape),
        contentAlignment = Alignment.Center, propagateMinConstraints = false, content = content,
    )
}

/**
 * Coloured shadow that falls below the pill: CSS `0 10px 30px -8px` (offset down 10, blur 30, shrunk by 8).
 * Coloured blurred shadows need Android 9+; older phones simply get no glow.
 */
private fun Modifier.dropGlow(color: Color): Modifier = drawBehind {
    if (color.alpha <= 0f || android.os.Build.VERSION.SDK_INT < 28) return@drawBehind
    val spread = 8.dp.toPx()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.TRANSPARENT
        setShadowLayer(15.dp.toPx(), 0f, 10.dp.toPx(), color.toArgb())
    }
    val r = (size.height - 2 * spread) / 2
    drawContext.canvas.nativeCanvas.drawRoundRect(spread, spread, size.width - spread, size.height - spread, r, r, paint)
}

/** Big bright-green pill with black text: the one main action on a screen. */
@Composable
fun PrimaryPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    Pill(if (enabled) Palette.Green else Palette.Highlight, Palette.GreenHover, true, enabled, onClick, modifier,
        minHeight = 54.dp, ring = Color.Transparent) {
        Text(text, color = if (enabled) Color.Black else Palette.Muted,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp))
    }

/** Dark grey pill: secondary action. */
@Composable
fun SecondaryPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    Pill(Palette.Card, Palette.Highlight, false, enabled, onClick, modifier) {
        Text(text, color = if (enabled) Color.White else Palette.Muted, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
    }

/** Small text-only action in the accent colour. */
@Composable
fun LinkAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    Text(text, color = Palette.GreenText, style = MaterialTheme.typography.labelLarge,
        modifier = modifier.pressable(src, onClick = onClick).clip(CircleShape)
            .padding(horizontal = 12.dp, vertical = 10.dp))
}

/** Filter pill: dark grey, turns bright green (black text) when selected. */
@Composable
fun PillChip(label: String, selected: Boolean, onClick: () -> Unit) =
    Pill(if (selected) Palette.Green else Palette.Card, if (selected) Palette.GreenHover else Palette.Highlight,
        selected, true, onClick, Modifier, minHeight = 36.dp,
        ring = if (selected) Color.Transparent else Color.White.copy(alpha = 0.08f)) {
        Text(label, color = if (selected) Color.Black else Color.White, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }

/** Flat dark card. */
@Composable
fun SnapCard(modifier: Modifier = Modifier, color: Color = Palette.Card, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(color)
        .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(16.dp)), content = content)

/** Text field on a dark grey fill, white outline when focused. */
@Composable
fun snapFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Palette.Elevated, unfocusedContainerColor = Palette.Elevated,
    focusedBorderColor = Palette.Green, unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
    cursorColor = Palette.Green, focusedLabelColor = Palette.Green, unfocusedLabelColor = Palette.Subdued,
    focusedPlaceholderColor = Palette.Muted, unfocusedPlaceholderColor = Palette.Muted,
    errorContainerColor = Palette.Highlight, errorBorderColor = Palette.Error,
    focusedSupportingTextColor = Palette.Subdued, unfocusedSupportingTextColor = Palette.Subdued,
)

@Composable
fun snapSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.Black, checkedTrackColor = Palette.Green, checkedBorderColor = Palette.Green,
    uncheckedThumbColor = Palette.Subdued, uncheckedTrackColor = Palette.Highlight, uncheckedBorderColor = Palette.Muted,
)

@Composable
fun snapSliderColors() = SliderDefaults.colors(
    thumbColor = Color.White, activeTrackColor = Palette.Green, inactiveTrackColor = Palette.Pressed,
)
