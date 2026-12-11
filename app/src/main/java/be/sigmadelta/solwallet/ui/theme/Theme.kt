package be.sigmadelta.solwallet.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import be.sigmadelta.solwallet.R

object Film {
    val Black = Color(0xFF000000)
    val Paper = Color(0xFFECEEE3)
    val Dim = Color(0xFFAFB5A6)
    val Acid = Color(0xFFE4FF55)
    val Go = Color(0xFF4CFF6A)
    val Cold = Color(0xFF2B2CFF)
    val Flare = Color(0xFFFF2D55)
}

object Sheet {
    val Bone = Color(0xFFF4EFE4)
    val Ink = Color(0xFF081022)
    val Muted = Color(0xFF56688A)
    val Line = Color(0x1F081022)
    val LineStrong = Color(0x2E081022)
    val Card = Color(0xFFFFFFFF)
}

object Mrg {
    val Brass = Color(0xFFE8B75A)
    val Danger = Color(0xFFFF6B6B)
}

object MorganaFonts {

    val Bar = FontFamily(Font(R.font.saira_condensed_semibold, FontWeight.SemiBold))

    val Readout = FontFamily(Font(R.font.doto_extrabold, FontWeight.ExtraBold))

    val Display = FontFamily(Font(R.font.inter_tight_semibold, FontWeight.SemiBold))

    val Body = FontFamily(Font(R.font.inter_regular, FontWeight.Normal))

    val Mono = FontFamily(Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold))
}

private val MorganaScheme = darkColorScheme(
    primary = Mrg.Brass,
    onPrimary = Sheet.Ink,
    background = Film.Black,
    onBackground = Film.Paper,
    surface = Sheet.Bone,
    onSurface = Sheet.Ink,
    onSurfaceVariant = Sheet.Muted,
    inverseSurface = Sheet.Ink,
    inverseOnSurface = Sheet.Bone,
    error = Mrg.Danger,
    onError = Sheet.Ink,
    outlineVariant = Sheet.Line,
)

private val Body = TextStyle(fontFamily = MorganaFonts.Body, fontWeight = FontWeight.Normal)
private val Display = TextStyle(fontFamily = MorganaFonts.Display, fontWeight = FontWeight.SemiBold)

private val MorganaTypography = Typography(
    bodyLarge = Body.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = Body.copy(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = Display.copy(fontSize = 13.sp, lineHeight = 18.sp),
    titleMedium = Display.copy(fontSize = 16.sp, lineHeight = 22.sp),
)

@Composable
fun SolWalletTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MorganaScheme, typography = MorganaTypography, content = content)
}
