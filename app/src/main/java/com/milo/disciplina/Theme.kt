package com.milo.disciplina

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object C {
    val bg = Color(0xFF0F0F0D)
    val surface = Color(0xFF181816)
    val surface2 = Color(0xFF22221F)
    val line = Color(0xFF2C2B27)
    val text = Color(0xFFEDEAE3)
    val muted = Color(0xFF8E8B83)
    val dim = Color(0xFF55534D)
    val accent = Color(0xFFFF5A1F)
    val accentDeep = Color(0xFF5C2714)
}

val Display = FontFamily(
    Font(R.font.display_bold, FontWeight.Bold),
    Font(R.font.display_semibold, FontWeight.SemiBold),
)

val Body = FontFamily(
    Font(R.font.body_regular, FontWeight.Normal),
    Font(R.font.body_medium, FontWeight.Medium),
    Font(R.font.body_semibold, FontWeight.SemiBold),
)

object S {
    val label = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 1.8.sp)
    val hero = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 42.sp, letterSpacing = (-1.2).sp)
    val title = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp)
    val stat = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp, fontFeatureSettings = "tnum")
    val name = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 21.sp)
    val body = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
    val num = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 13.sp, fontFeatureSettings = "tnum")
    val button = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}

private val base = Typography()
private val AppTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = Display),
    displayMedium = base.displayMedium.copy(fontFamily = Display),
    displaySmall = base.displaySmall.copy(fontFamily = Display),
    headlineLarge = base.headlineLarge.copy(fontFamily = Display),
    headlineMedium = base.headlineMedium.copy(fontFamily = Display),
    headlineSmall = base.headlineSmall.copy(fontFamily = Display),
    titleLarge = base.titleLarge.copy(fontFamily = Body),
    titleMedium = base.titleMedium.copy(fontFamily = Body),
    titleSmall = base.titleSmall.copy(fontFamily = Body),
    bodyLarge = base.bodyLarge.copy(fontFamily = Body),
    bodyMedium = base.bodyMedium.copy(fontFamily = Body),
    bodySmall = base.bodySmall.copy(fontFamily = Body),
    labelLarge = base.labelLarge.copy(fontFamily = Body),
    labelMedium = base.labelMedium.copy(fontFamily = Body),
    labelSmall = base.labelSmall.copy(fontFamily = Body),
)

@Composable
fun DisciplinaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.accent,
            onPrimary = C.bg,
            secondary = C.accent,
            background = C.bg,
            onBackground = C.text,
            surface = C.surface,
            onSurface = C.text,
            surfaceVariant = C.surface2,
            onSurfaceVariant = C.muted,
            surfaceContainer = C.surface,
            surfaceContainerHigh = C.surface,
            surfaceContainerHighest = C.surface2,
            surfaceContainerLow = C.surface,
            outline = C.line,
            outlineVariant = C.line,
        ),
        typography = AppTypography,
    ) {
        Surface(color = C.bg, contentColor = C.text) { content() }
    }
}

/** Clic sin el ripple genérico de Material. */
fun Modifier.tap(onClick: () -> Unit): Modifier = this.clickable(
    interactionSource = MutableInteractionSource(),
    indication = null,
    onClick = onClick,
)

@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (enabled) C.accent else C.accent.copy(alpha = 0.3f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp)
            .then(Modifier.padding(vertical = 0.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.padding(vertical = (height - 20.dp) / 2)) {
            Text(text, style = S.button, color = C.bg)
        }
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(C.surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = S.button, color = C.text)
    }
}

@Composable
fun rememberTap(): MutableInteractionSource = remember { MutableInteractionSource() }
