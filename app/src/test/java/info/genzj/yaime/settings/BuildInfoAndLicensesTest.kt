package info.genzj.yaime.settings

import info.genzj.yaime.theme.ThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class BuildInfoAndLicensesTest {

    @Test
    fun officialReleaseBuildFormatsCleanBadgeAndSummary() {
        val info = AppBuildInfo(
            versionName = "0.2.0",
            versionCode = 2,
            isOfficialRelease = true,
            isDebugBuild = false,
            yaimeGitSha = "cabbd9d12345",
            librimePrebuiltSha = "3f987c60ae14",
            rimeIceSha = "abcdef123456",
            rimeAssetsSha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            nativeLibAbi = "arm64-v8a",
            nativeLibSha256 = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"
        )

        assertEquals("Release", info.buildBadgeLabel())
        assertEquals("YaIME 0.2.0 (2)", info.headlineVersion())
        val details = info.formatSettingsDetails()
        assertTrue(details.contains("cabbd9d12345"))
        assertTrue(details.contains("3f987c60ae14"))
        assertTrue(details.contains("arm64-v8a"))
        assertTrue(details.contains("fedcba9876543210…"))

        val report = info.formatClipboardReport()
        assertTrue(report.contains("Build Type: Release"))
        assertTrue(report.contains("libyaime_rime.so SHA-256: fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"))
    }

    @Test
    fun localBuildFormatsDistinctBadge() {
        val localDebug = AppBuildInfo(
            versionName = "0.1.0-local+cabbd9d.dirty",
            versionCode = 1,
            isOfficialRelease = false,
            isDebugBuild = true,
            yaimeGitSha = "cabbd9d12345-dirty",
            librimePrebuiltSha = "3f987c60ae14",
            rimeIceSha = "abcdef123456",
            rimeAssetsSha256 = "0123456789abcdef",
            nativeLibAbi = "x86_64",
            nativeLibSha256 = null
        )
        assertEquals("Debug · 本地构建", localDebug.buildBadgeLabel())
        assertTrue(localDebug.formatSettingsDetails().contains("计算中…"))

        val localRelease = localDebug.copy(isDebugBuild = false)
        assertEquals("本地构建", localRelease.buildBadgeLabel())
    }

    @Test
    fun computeSha256HexMatchesKnownVector() {
        val sha = BuildInfoProvider.computeSha256Hex(ByteArrayInputStream("abc".toByteArray(Charsets.UTF_8)))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha)
    }

    @Test
    fun everyNonDefaultPaletteThemeIsCreditedInLicensesCatalog() {
        val nonDefaultThemeIds = ThemeCatalog.ALL
            .map { it.id }
            .filter { it != ThemeCatalog.DEFAULT_THEME_ID }
            .toSet()

        val creditedThemeIds = LicensesCatalog.PALETTE_THEMES
            .mapNotNull { it.themeId }
            .toSet()

        assertEquals(
            "Every third-party palette in ThemeCatalog.ALL must have a matching attribution in LicensesCatalog.PALETTE_THEMES",
            nonDefaultThemeIds,
            creditedThemeIds
        )
        assertEquals("GPL-3.0", LicensesCatalog.APP_LICENSE.license)
        assertTrue(LicensesCatalog.LIBRARIES_AND_DATA.any { it.id == "rime_ice" && it.license == "GPL-3.0" })
        assertTrue(LicensesCatalog.LIBRARIES_AND_DATA.any { it.id == "librime" && it.license == "BSD-3-Clause" })
    }
}
