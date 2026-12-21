package info.genzj.yaime.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/**
 * Clean, modern Material 3-inspired Light & Dark color palette for the keyboard surface.
 * Automatically adapts to system DayNight mode with zero theme-engine overhead.
 */
data class KeyboardThemePalette(
    val keyboardBackground: Int,
    val toolbarBackground: Int,
    val normalKeyFill: Int,
    val normalKeyPressed: Int,
    val functionKeyFill: Int,
    val functionKeyPressed: Int,
    val punctStripFill: Int,
    val punctStripPressed: Int,
    val accentKeyFill: Int,
    val accentKeyPressed: Int,
    val keyShadow: Int,
    val keyStroke: Int,
    val primaryText: Int,
    val secondaryText: Int,
    val hintText: Int,
    val accentText: Int,
    val popupSurface: Int,
    val popupStroke: Int,
    val popupSelectedFill: Int,
    val popupSelectedText: Int,
    val divider: Int,
    val dangerSurface: Int,
    val dangerStroke: Int,
    val dangerText: Int,
    val dangerArmedFill: Int,
    val dangerArmedText: Int,
    val toastSurface: Int,
    val toastText: Int
) {
    companion object {
        fun forContext(context: Context): KeyboardThemePalette {
            val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return if (nightMode == Configuration.UI_MODE_NIGHT_YES) DARK else LIGHT
        }

        val LIGHT = KeyboardThemePalette(
            keyboardBackground = Color.parseColor("#ECEFF4"),
            toolbarBackground = Color.parseColor("#F4F6FA"),
            normalKeyFill = Color.parseColor("#FFFFFF"),
            normalKeyPressed = Color.parseColor("#DCE6F5"),
            functionKeyFill = Color.parseColor("#D8DFE9"),
            functionKeyPressed = Color.parseColor("#C5D0E0"),
            punctStripFill = Color.parseColor("#E1E7F0"),
            punctStripPressed = Color.parseColor("#CBD6E6"),
            accentKeyFill = Color.parseColor("#1A73E8"),
            accentKeyPressed = Color.parseColor("#1558B0"),
            keyShadow = Color.parseColor("#24000000"),
            keyStroke = Color.parseColor("#12000000"),
            primaryText = Color.parseColor("#1A1C1E"),
            secondaryText = Color.parseColor("#4B5563"),
            hintText = Color.parseColor("#6B7280"),
            accentText = Color.parseColor("#FFFFFF"),
            popupSurface = Color.parseColor("#FFFFFF"),
            popupStroke = Color.parseColor("#22000000"),
            popupSelectedFill = Color.parseColor("#1A73E8"),
            popupSelectedText = Color.parseColor("#FFFFFF"),
            divider = Color.parseColor("#18000000"),
            dangerSurface = Color.parseColor("#FFF7F7"),
            dangerStroke = Color.parseColor("#44DC2626"),
            dangerText = Color.parseColor("#B91C1C"),
            dangerArmedFill = Color.parseColor("#DC2626"),
            dangerArmedText = Color.parseColor("#FFFFFF"),
            toastSurface = Color.parseColor("#1F2937"),
            toastText = Color.parseColor("#FFFFFF")
        )

        val DARK = KeyboardThemePalette(
            keyboardBackground = Color.parseColor("#15171A"),
            toolbarBackground = Color.parseColor("#1B1E23"),
            normalKeyFill = Color.parseColor("#2A2E35"),
            normalKeyPressed = Color.parseColor("#3E4756"),
            functionKeyFill = Color.parseColor("#20242A"),
            functionKeyPressed = Color.parseColor("#323842"),
            punctStripFill = Color.parseColor("#232830"),
            punctStripPressed = Color.parseColor("#353D4A"),
            accentKeyFill = Color.parseColor("#4C8DF6"),
            accentKeyPressed = Color.parseColor("#3574DC"),
            keyShadow = Color.parseColor("#55000000"),
            keyStroke = Color.parseColor("#18FFFFFF"),
            primaryText = Color.parseColor("#F1F3F5"),
            secondaryText = Color.parseColor("#A8B1BE"),
            hintText = Color.parseColor("#8892A0"),
            accentText = Color.parseColor("#0B1629"),
            popupSurface = Color.parseColor("#2F3540"),
            popupStroke = Color.parseColor("#30FFFFFF"),
            popupSelectedFill = Color.parseColor("#4C8DF6"),
            popupSelectedText = Color.parseColor("#0B1629"),
            divider = Color.parseColor("#1FFFFFFF"),
            dangerSurface = Color.parseColor("#2E2326"),
            dangerStroke = Color.parseColor("#66F87171"),
            dangerText = Color.parseColor("#FCA5A5"),
            dangerArmedFill = Color.parseColor("#C62828"),
            dangerArmedText = Color.parseColor("#FFFFFF"),
            toastSurface = Color.parseColor("#2F3540"),
            toastText = Color.parseColor("#F1F3F5")
        )
    }
}
