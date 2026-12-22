package id.o11.companion.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.o11.companion.R

/** Design tokens from the FigCraft "00 Sistem Desain" page (v0.1). */
object O11 {
    val Bg = Color(0xFFF2F7F5)
    val Surface = Color(0xFFFFFFFF)
    val Ink = Color(0xFF0F2622)
    val Muted = Color(0xFF647873)
    val Faint = Color(0xFF8FA39E)

    val Accent = Color(0xFF0B7A68)
    val AccentHi = Color(0xFF12907B)
    val AccentDeep = Color(0xFF0C8672)
    val Mint = Color(0xFFE3F4EF)
    val MintCard = Color(0xFFDDEFE9)
    val Border = Color(0xFFE4EEEA)

    val CoralBg = Color(0xFFFDEEE8)
    val Coral = Color(0xFFDD6340)
    val BlueBg = Color(0xFFEAF1FE)
    val Blue = Color(0xFF3B6FE0)
    val LavBg = Color(0xFFF0EDFE)
    val Lav = Color(0xFF7B61D9)
    val AmberBg = Color(0xFFFBF1DD)
    val Amber = Color(0xFFD99A2B)
    val AmberText = Color(0xFFA67412)
    val AmberFill = Color(0xFFF0C36A)

    val TrackOff = Color(0xFFDDE8E5)
    val TrackBar = Color(0xFFE8F1EE)
    val SleepLight = Color(0xFF57C5B2)
    val SleepRem = Color(0xFFA99AF0)
    val TealDark = Color(0xFF145A4D)
    val Bezel = Color(0xFF0E3B33)
    val Screen = Color(0xFF0A2A24)

    val Console = Color(0xFF0E211D)
    val ConsoleMuted = Color(0xFF6E948A)
    val ConsoleGreen = Color(0xFF8FE3D0)
    val ConsoleBright = Color(0xFFFFFFFF)
    val ConsoleOk = Color(0xFFA6F08A)
    val ConsoleWarn = Color(0xFFF0C36A)
}

@OptIn(ExperimentalTextApi::class)
private fun inter(weight: FontWeight, wght: Int): Font = Font(
    R.font.inter,
    weight = weight,
    style = FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(wght)),
)

val InterFamily = FontFamily(
    inter(FontWeight.Normal, 400),
    inter(FontWeight.Medium, 500),
    inter(FontWeight.SemiBold, 600),
    inter(FontWeight.Bold, 700),
)

/** Text styles matching the typography specimen in the design system. */
object O11Type {
    val Display = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 46.sp)
    val Title = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 31.sp)
    val Section = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp)
    val CardTitle = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 18.sp)
    val Body = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
    val Sub = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
    val Label = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 15.sp)
    val Tiny = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 10.5.sp, lineHeight = 14.sp)
    val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, fontSize = 10.5.sp, lineHeight = 18.sp)
}

private val O11Typography = Typography(
    headlineLarge = O11Type.Display,
    headlineMedium = O11Type.Title,
    headlineSmall = O11Type.Section,
    titleMedium = O11Type.CardTitle,
    bodyMedium = O11Type.Body,
    bodySmall = O11Type.Label,
    labelSmall = O11Type.Tiny,
)

private val O11ColorScheme = lightColorScheme(
    primary = O11.Accent,
    onPrimary = O11.Surface,
    secondary = O11.AccentHi,
    onSecondary = O11.Surface,
    background = O11.Bg,
    onBackground = O11.Ink,
    surface = O11.Surface,
    onSurface = O11.Ink,
    surfaceVariant = O11.Mint,
    onSurfaceVariant = O11.Muted,
    outline = O11.Border,
)

@Composable
fun O11Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = O11ColorScheme,
        typography = O11Typography,
        content = content,
    )
}
