package it.clubaudiolibro.taskshelf.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import it.clubaudiolibro.taskshelf.R
import it.clubaudiolibro.taskshelf.core.DayPart
import it.clubaudiolibro.taskshelf.core.ThemeMode

// La grafica "Giornata": colori, forme e caratteri di tutta l'app partono da qui.

/** Uno sfondo con i colori di quello che ci sta sopra; [onMark] è la spunta dentro la casella piena. */
data class Paper(val back: Color, val ink: Color, val muted: Color, val onMark: Color)

data class ShelfColors(
    val page: Paper,
    val morning: Paper,
    val afternoon: Paper,
    val evening: Paper,
    val line: Color,
    val accent: Color,
    val soft: Color,
    /** La sera nelle barrette del calendario, dove lo sfondo scuro la nasconderebbe. */
    val eveningBar: Color,
    val undatedBar: Color,
    val late: Color,
    val tints: List<Color>,
) {
    fun of(part: DayPart?): Paper = when (part) {
        DayPart.MORNING -> morning
        DayPart.AFTERNOON -> afternoon
        DayPart.EVENING -> evening
        null -> page
    }
    fun bar(part: DayPart?): Color = when (part) {
        DayPart.EVENING -> eveningBar
        null -> undatedBar
        else -> of(part).back
    }
}

private val ink = Color(0xFF1D1D4A)
private val night = Color(0xFF0F0F2B)

val DayColors = ShelfColors(
    page = Paper(Color.White, ink, Color(0xFF5B5B85), Color.White),
    morning = Paper(Color(0xFFFFE08A), ink, Color(0xFF5C4A12), Color.White),
    afternoon = Paper(Color(0xFFFFB48F), ink, Color(0xFF6B3220), Color.White),
    evening = Paper(Color(0xFF2E2F73), Color.White, Color(0xFFC9C8FF), Color(0xFF2E2F73)),
    line = Color(0xFFE2E2F0), accent = Color(0xFF2E2F73), soft = Color(0xFFEEEEFA),
    eveningBar = Color(0xFF2E2F73), undatedBar = Color(0xFFBDBDDB), late = Color(0xFFB3261E),
    tints = listOf(
        Color(0xFF4A4BB5), Color(0xFFB4532A), Color(0xFF1F7A6B), Color(0xFF8A4A9E),
        Color(0xFF946200), Color(0xFFB23A5B), Color(0xFF4F7A28), Color(0xFF55606A),
    ),
)

val NightColors = ShelfColors(
    page = Paper(night, Color(0xFFF2F1FF), Color(0xFFB0AFD6), night),
    morning = Paper(Color(0xFFD8B95E), ink, Color(0xFF4A3A0C), Color.White),
    afternoon = Paper(Color(0xFFCF8562), ink, Color(0xFF4A1F10), Color.White),
    evening = Paper(Color(0xFF24245F), Color.White, Color(0xFFC9C8FF), Color(0xFF24245F)),
    line = Color(0xFF2C2C5A), accent = Color(0xFFC9C8FF), soft = Color(0xFF1D1D48),
    eveningBar = Color(0xFF6C6CC9), undatedBar = Color(0xFF55558A), late = Color(0xFFFFB4AB),
    tints = listOf(
        Color(0xFFB3B4FF), Color(0xFFF0A07C), Color(0xFF7CC7B1), Color(0xFFD3A3E3),
        Color(0xFFE8BD62), Color(0xFFF09CB2), Color(0xFFABD183), Color(0xFFB4BFC9),
    ),
)

val RedHat = FontFamily(
    Font(R.font.redhat_medium, FontWeight.Medium),
    Font(R.font.redhat_semibold, FontWeight.SemiBold),
    Font(R.font.redhat_bold, FontWeight.Bold),
    Font(R.font.redhat_extrabold, FontWeight.ExtraBold),
    Font(R.font.redhat_black, FontWeight.Black),
)

private val LocalColors = staticCompositionLocalOf { DayColors }

object Shelf {
    val colors: ShelfColors @Composable get() = LocalColors.current
    /** Quante tinte si possono dare a liste ed etichette. */
    val tintCount = DayColors.tints.size
    val margin = 24.dp

    @Composable
    fun tint(index: Int): Color = colors.tints[index.mod(tintCount)]

    private fun style(size: Int, weight: Int, tight: Double = 0.0, line: Double = 1.2) =
        TextStyle(fontFamily = RedHat, fontSize = size.sp, fontWeight = FontWeight(weight), letterSpacing = tight.em, lineHeight = line.em)

    val screen = style(32, 900, -0.03, 1.1)
    val taskTitle = style(30, 900, -0.03, 1.08)
    val band = style(26, 800, -0.02)
    val group = style(19, 800)
    val row = style(17, 600)
    val bandRow = style(18, 700)
    val detail = style(14, 500)
    val time = style(15, 700)
    val body = style(16, 500, line = 1.45)
    val nav = style(13, 600)
}

@Composable
fun ShelfTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = isNight(mode)
    val c = if (dark) NightColors else DayColors
    val base = if (dark) darkColorScheme() else lightColorScheme()
    // finestre e selettori di Android con gli stessi colori
    val scheme = base.copy(
        primary = c.accent, onPrimary = c.page.back, primaryContainer = c.soft, onPrimaryContainer = c.page.ink,
        secondary = c.accent, onSecondary = c.page.back, secondaryContainer = c.accent, onSecondaryContainer = c.page.back,
        tertiary = c.accent, onTertiary = c.page.back, tertiaryContainer = c.morning.back, onTertiaryContainer = c.morning.ink,
        background = c.page.back, onBackground = c.page.ink, surface = c.page.back, onSurface = c.page.ink,
        surfaceVariant = c.soft, onSurfaceVariant = c.page.muted, surfaceTint = c.accent,
        surfaceContainerLowest = c.page.back, surfaceContainerLow = c.page.back, surfaceContainer = c.page.back,
        surfaceContainerHigh = c.page.back, surfaceContainerHighest = c.soft,
        outline = c.page.muted, outlineVariant = c.line, error = c.late,
        inverseSurface = c.page.ink, inverseOnSurface = c.page.back, inversePrimary = if (dark) DayColors.accent else NightColors.accent,
    )
    val t = Typography()
    fun TextStyle.red(weight: FontWeight = FontWeight.Medium) = copy(fontFamily = RedHat, fontWeight = weight)
    val typography = Typography(
        t.displayLarge.red(), t.displayMedium.red(), t.displaySmall.red(),
        t.headlineLarge.red(FontWeight.ExtraBold), t.headlineMedium.red(FontWeight.ExtraBold), t.headlineSmall.red(FontWeight.ExtraBold),
        t.titleLarge.red(FontWeight.ExtraBold), t.titleMedium.red(FontWeight.Bold), t.titleSmall.red(FontWeight.Bold),
        t.bodyLarge.red(), t.bodyMedium.red(), t.bodySmall.red(),
        t.labelLarge.red(FontWeight.Bold), t.labelMedium.red(FontWeight.SemiBold), t.labelSmall.red(FontWeight.SemiBold),
    )
    CompositionLocalProvider(LocalColors provides c) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp)),
            typography = typography,
            content = content,
        )
    }
}

@Composable
fun isNight(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.AUTO -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}
