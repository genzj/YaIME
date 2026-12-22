package info.genzj.yaime.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeCatalogTest {

    @Test
    fun catalogContainsAllRequiredModernThemes() {
        val ids = ThemeCatalog.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)

        val expected = listOf(
            "default",
            "solarized",
            "selenized",
            "gruvbox",
            "nord",
            "catppuccin",
            "tokyo_night",
            "rose_pine"
        )
        for (id in expected) {
            assertTrue("Expected theme '$id' in ThemeCatalog.ALL", id in ids)
        }
    }

    @Test
    fun unknownOrNullThemeIdsFallbackToDefault() {
        assertEquals(ThemeCatalog.DEFAULT_THEME_ID, ThemeCatalog.normalizeId(null))
        assertEquals(ThemeCatalog.DEFAULT_THEME_ID, ThemeCatalog.normalizeId(""))
        assertEquals(ThemeCatalog.DEFAULT_THEME_ID, ThemeCatalog.normalizeId("non_existent_theme"))
        assertEquals(ThemeCatalog.DEFAULT, ThemeCatalog.findById("unknown"))
        assertEquals(ThemeCatalog.CATPPUCCIN, ThemeCatalog.findById("catppuccin"))
    }

    @Test
    fun appearanceModeResolvesDarkAndLightPalettesCorrectly() {
        assertEquals(
            listOf(ThemeAppearanceMode.FOLLOW_SYSTEM, ThemeAppearanceMode.FORCE_DARK),
            ThemeAppearanceMode.entries
        )
        assertEquals("跟随系统", ThemeAppearanceMode.FOLLOW_SYSTEM.displayName)
        assertEquals("强制深色", ThemeAppearanceMode.FORCE_DARK.displayName)

        assertFalse(ThemeCatalog.isDarkMode(systemIsDark = false, appearanceMode = ThemeAppearanceMode.FOLLOW_SYSTEM))
        assertTrue(ThemeCatalog.isDarkMode(systemIsDark = true, appearanceMode = ThemeAppearanceMode.FOLLOW_SYSTEM))
        assertTrue(ThemeCatalog.isDarkMode(systemIsDark = false, appearanceMode = ThemeAppearanceMode.FORCE_DARK))
        assertTrue(ThemeCatalog.isDarkMode(systemIsDark = true, appearanceMode = ThemeAppearanceMode.FORCE_DARK))

        for (spec in ThemeCatalog.ALL) {
            assertEquals(
                spec.light,
                ThemeCatalog.resolvePalette(spec.id, systemIsDark = false, appearanceMode = ThemeAppearanceMode.FOLLOW_SYSTEM)
            )
            assertEquals(
                spec.dark,
                ThemeCatalog.resolvePalette(spec.id, systemIsDark = true, appearanceMode = ThemeAppearanceMode.FOLLOW_SYSTEM)
            )
            assertEquals(
                spec.dark,
                ThemeCatalog.resolvePalette(spec.id, systemIsDark = false, appearanceMode = ThemeAppearanceMode.FORCE_DARK)
            )
            assertEquals(
                spec.dark,
                ThemeCatalog.resolvePalette(spec.id, systemIsDark = true, appearanceMode = ThemeAppearanceMode.FORCE_DARK)
            )
        }

        assertEquals(
            ThemeCatalog.DEFAULT.dark,
            ThemeCatalog.resolvePalette("non_existent", systemIsDark = false, appearanceMode = ThemeAppearanceMode.FORCE_DARK)
        )
    }

    @Test
    fun everyThemeHasValidMetadataAndLuminancePolarity() {
        for (spec in ThemeCatalog.ALL) {
            assertTrue("id must be lowercase snake_case: ${spec.id}", spec.id.matches(Regex("[a-z0-9_]+")))
            assertTrue("displayName blank for ${spec.id}", spec.displayName.isNotBlank())
            assertTrue("subtitle blank for ${spec.id}", spec.subtitle.isNotBlank())
            assertTrue("lightVariantLabel blank for ${spec.id}", spec.lightVariantLabel.isNotBlank())
            assertTrue("darkVariantLabel blank for ${spec.id}", spec.darkVariantLabel.isNotBlank())

            assertFalse("${spec.id}.light must have isDark=false", spec.light.isDark)
            assertTrue("${spec.id}.dark must have isDark=true", spec.dark.isDark)

            val lightBgLum = ThemeColorUtils.relativeLuminance(spec.light.keyboardBackground)
            val darkBgLum = ThemeColorUtils.relativeLuminance(spec.dark.keyboardBackground)
            assertTrue(
                "${spec.id}: light background luminance ($lightBgLum) should exceed dark ($darkBgLum)",
                lightBgLum > darkBgLum + 0.35
            )
        }
    }

    @Test
    fun everyThemeVariantPassesWcagContrastInvariants() {
        val failures = mutableListOf<String>()

        fun check(themeLabel: String, pairName: String, fg: Int, bg: Int, minRatio: Double) {
            val ratio = ThemeColorUtils.contrastRatio(fg, bg)
            if (ratio < minRatio) {
                failures.add(
                    "$themeLabel [$pairName] contrast %.2f < %.2f (fg=#%08X, bg=#%08X)"
                        .format(ratio, minRatio, fg, bg)
                )
            }
        }

        for (spec in ThemeCatalog.ALL) {
            for (isDark in listOf(false, true)) {
                val p = spec.palette(isDark)
                val label = "${spec.id}/${if (isDark) "dark" else "light"}"

                check(label, "primaryText on normalKeyFill", p.primaryText, p.normalKeyFill, 4.5)
                check(label, "primaryText on functionKeyFill", p.primaryText, p.functionKeyFill, 4.5)
                check(label, "primaryText on toolbarBackground", p.primaryText, p.toolbarBackground, 4.5)
                check(label, "primaryText on cardBackground", p.primaryText, p.cardBackground, 4.5)
                check(label, "primaryText on popupSurface", p.primaryText, p.popupSurface, 4.5)
                check(label, "primaryText on settingsBackground", p.primaryText, p.settingsBackground, 4.5)

                check(label, "secondaryText on normalKeyFill", p.secondaryText, p.normalKeyFill, 3.5)
                check(label, "secondaryText on toolbarBackground", p.secondaryText, p.toolbarBackground, 3.5)
                check(label, "secondaryText on cardBackground", p.secondaryText, p.cardBackground, 3.5)

                check(label, "accentText on accentKeyFill", p.accentText, p.accentKeyFill, 4.5)
                check(label, "accentText on accentKeyPressed", p.accentText, p.accentKeyPressed, 4.5)
                check(label, "popupSelectedText on popupSelectedFill", p.popupSelectedText, p.popupSelectedFill, 4.5)

                check(label, "accentReadable on toolbarBackground", p.accentReadable, p.toolbarBackground, 4.5)
                check(label, "accentReadable on normalKeyFill", p.accentReadable, p.normalKeyFill, 4.5)

                check(label, "dangerText on dangerSurface", p.dangerText, p.dangerSurface, 4.5)
                check(label, "dangerArmedText on dangerArmedFill", p.dangerArmedText, p.dangerArmedFill, 4.5)
                check(label, "toastText on toastSurface", p.toastText, p.toastSurface, 4.5)

                val swatches = p.swatchColors()
                assertEquals("$label should expose 5 swatch colors", 5, swatches.size)
                for (c in swatches) {
                    assertEquals("$label swatch color should be opaque", 0xFF, ThemeColorUtils.alpha(c))
                }
            }
        }

        assertTrue("WCAG contrast violations:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
