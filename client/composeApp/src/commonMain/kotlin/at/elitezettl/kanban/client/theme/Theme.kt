package at.elitezettl.kanban.client.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** `SYSTEM` follows the operating system; the choice in the user menu overrides it per browser. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Colours outside the Material scheme: the overdue marking, and for a card past its due date [hatchBackground], the
 * background between the hatching stripes, which are drawn in [overdueContainer]. It lies further from the text colour
 * than [overdueContainer], so the text keeps at least the contrast it has on [overdueContainer] alone. [highContainer] is the background of
 * a high card that is not overdue in lane `Offen`, a neutral that differs clearly from the lane background; person
 * lanes use their [LaneColor.highContainer]. [checklistProgress] fills the checklist bar of a card while items are
 * open, [checklistDone] once every item is ticked. [codeBackground] lies under inline code and code blocks in card
 * texts; it is translucent, so it stays subtle on every card and dialog background.
 */
@Immutable
data class BoardColors(
    val overdue: Color,
    val onOverdue: Color,
    val overdueContainer: Color,
    val hatchBackground: Color,
    val highContainer: Color,
    val checklistProgress: Color,
    val checklistDone: Color,
    val codeBackground: Color,
)

val LocalBoardColors = staticCompositionLocalOf { lightBoardColors }

internal val lightScheme = lightColorScheme(
    primary = Color(0xFF1F5FA8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E3FF),
    onPrimaryContainer = Color(0xFF001B3C),
    secondaryContainer = Color(0xFFDCE2F0),
    background = Color(0xFFF3F4F8),
    surface = Color(0xFFF3F4F8),
    surfaceContainer = LIGHT_LANE_SURFACE,
    surfaceContainerHigh = LIGHT_CARD_SURFACE,
    error = Color(0xFFBA1A1A),
)

internal val darkScheme = darkColorScheme(
    primary = Color(0xFFA7C8FF),
    onPrimary = Color(0xFF003061),
    primaryContainer = Color(0xFF00468A),
    onPrimaryContainer = Color(0xFFD5E3FF),
    secondaryContainer = Color(0xFF3C4758),
    background = Color(0xFF111318),
    surface = Color(0xFF111318),
    surfaceContainer = DARK_LANE_SURFACE,
    surfaceContainerHigh = DARK_CARD_SURFACE,
    error = Color(0xFFFFB4AB),
)

internal val lightBoardColors = BoardColors(
    overdue = Color(0xFFC25E00),
    onOverdue = Color.White,
    overdueContainer = Color(0xFFFFE6CC),
    hatchBackground = Color(0xFFFFF7EF),
    highContainer = Color(0xFFD3D7E0),
    checklistProgress = Color(0xFF1F5FA8),
    checklistDone = Color(0xFF2E7D32),
    codeBackground = Color(0x17000000),
)

internal val darkBoardColors = BoardColors(
    overdue = Color(0xFFFFB870),
    onOverdue = Color(0xFF3D1D00),
    overdueContainer = Color(0xFF4A2A0A),
    hatchBackground = Color(0xFF241303),
    highContainer = Color(0xFF454A55),
    checklistProgress = Color(0xFFA7C8FF),
    checklistDone = Color(0xFF81C784),
    codeBackground = Color(0x40000000),
)

/** The wall screen is read from across the room: larger type than the Material default. */
private fun typography(wall: Boolean): Typography {
    val base = Typography()
    if (!wall) return base
    return base.copy(
        headlineSmall = base.headlineSmall.copy(fontSize = 34.sp, lineHeight = 42.sp),
        titleLarge = base.titleLarge.copy(fontSize = 30.sp, lineHeight = 38.sp),
        titleMedium = base.titleMedium.copy(fontSize = 24.sp, lineHeight = 30.sp),
        bodyLarge = base.bodyLarge.copy(fontSize = 22.sp, lineHeight = 28.sp),
        bodyMedium = base.bodyMedium.copy(fontSize = 20.sp, lineHeight = 26.sp),
        labelLarge = base.labelLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
        labelMedium = base.labelMedium.copy(fontSize = 18.sp, lineHeight = 24.sp),
    )
}

/** A step below [this] for the kiosk from 6 lanes on, so headings and titles stay readable in narrower lanes. */
fun Typography.dense(): Typography = copy(
    titleLarge = titleLarge.copy(fontSize = titleLarge.fontSize * DENSE, lineHeight = titleLarge.lineHeight * DENSE),
    titleMedium = titleMedium.copy(fontSize = titleMedium.fontSize * DENSE, lineHeight = titleMedium.lineHeight * DENSE),
    bodyMedium = bodyMedium.copy(fontSize = bodyMedium.fontSize * DENSE, lineHeight = bodyMedium.lineHeight * DENSE),
    labelLarge = labelLarge.copy(fontSize = labelLarge.fontSize * DENSE, lineHeight = labelLarge.lineHeight * DENSE),
    labelMedium = labelMedium.copy(fontSize = labelMedium.fontSize * DENSE, lineHeight = labelMedium.lineHeight * DENSE),
)

private const val DENSE = 0.85f

/** Board roles: lane headings one step above [Typography.titleLarge], card title and text one step below. */
private const val STEP_UP = 1.2f
private const val STEP_DOWN = 0.92f

private fun TextStyle.scaled(factor: Float): TextStyle =
    copy(fontSize = fontSize * factor, lineHeight = lineHeight * factor)

/** Lane heading: 26 sp, 36 sp on the wall; follows [dense] like the Material roles it derives from. */
val Typography.laneTitle: TextStyle
    get() = titleLarge.scaled(STEP_UP)

/** Card title: bold, 15 sp, 22 sp on the wall. */
val Typography.cardTitle: TextStyle
    get() = titleMedium.scaled(STEP_DOWN).copy(fontWeight = FontWeight.SemiBold)

/** Card text below the title: 13 sp, 18 sp on the wall. */
val Typography.cardText: TextStyle
    get() = bodyMedium.scaled(STEP_DOWN)

@Composable
fun KanbanTheme(mode: ThemeMode, wall: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme: ColorScheme = if (dark) darkScheme else lightScheme
    androidx.compose.runtime.CompositionLocalProvider(
        LocalBoardColors provides if (dark) darkBoardColors else lightBoardColors,
        LocalLanePalette provides if (dark) darkLanePalette else lightLanePalette,
        LocalHighlightPalette provides if (dark) darkHighlightPalette else lightHighlightPalette,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography(wall), content = content)
    }
}
