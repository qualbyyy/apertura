package dev.qualbyy.drdlauncher

import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.ui.Ds
import dev.qualbyy.drdlauncher.ui.ResolvedPalette
import dev.qualbyy.drdlauncher.ui.WallpaperThemeEngine
import dev.qualbyy.drdlauncher.widget.WidgetDesignBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignBridgeTest {

    private val darkPalette = ResolvedPalette(
        isLightBackdrop = false,
        inkPrimary = 0xFFF6F6F3.toInt(),
        inkSecondary = 0xB8F6F6F3.toInt(),
        inkMuted = 0x72F6F6F3,
        hairline = 0x26FFFFFF,
        hairlineStrong = 0x4DFFFFFF,
        surfaceBg = 0x24FFFFFF,
        surfaceBorder = 0x2EFFFFFF,
        paperBg = 0xD9141418.toInt(),
        sheetBg = 0xF50E0E12.toInt(),
        sheetSurface = 0x14FFFFFF,
        sheetInk = 0xFFF6F6F3.toInt(),
        sheetInkSecondary = 0xB8F6F6F3.toInt(),
        sheetInkMuted = 0x72F6F6F3,
        sheetHairline = 0x22FFFFFF,
        accent = 0xFFE6E6E0.toInt()
    )

    @Test
    fun luminanceComputesBlackAndWhiteCorrectly() {
        assertEquals(0f, WallpaperThemeEngine.computeLuminance(0, 0, 0), 0.001f)
        assertEquals(1f, WallpaperThemeEngine.computeLuminance(255, 255, 255), 0.001f)
        assertTrue(WallpaperThemeEngine.computeLuminance(240, 240, 240) > 0.8f)
        assertTrue(WallpaperThemeEngine.computeLuminance(20, 20, 24) < 0.15f)
    }

    @Test
    fun injectDesignTokensInsertsIntoHeadAndFragment() {
        val fullHtml = "<!DOCTYPE html><html><head><title>x</title></head><body>hi</body></html>"
        val injected = WidgetDesignBridge.injectDesignTokens(
            fullHtml, darkPalette, AppearanceConfig(), safeTopPx = 48, safeBottomPx = 24
        )
        assertTrue(injected.contains("<style id=\"drd-tokens\">"))
        assertTrue(injected.contains("--drd-ink:"))
        assertTrue(injected.contains("--drd-safe-top: 48px;"))
        assertTrue(injected.indexOf("<style id=\"drd-tokens\">") > injected.indexOf("<head>"))

        val fragment = "<div>hello</div>"
        val injectedFrag = WidgetDesignBridge.injectDesignTokens(
            fragment, darkPalette, AppearanceConfig(), safeTopPx = 0, safeBottomPx = 0
        )
        assertTrue(injectedFrag.startsWith("<style id=\"drd-tokens\">"))
    }

    @Test
    fun contrastInkPicksReadableForeground() {
        // Bright ochre/white -> dark ink
        assertEquals(0xFF121215.toInt(), Ds.contrastInkFor(0xFFE59500.toInt()))
        assertEquals(0xFF121215.toInt(), Ds.contrastInkFor(0xFFF6F6F3.toInt()))
        // Dark crimson/black -> light ink
        assertEquals(0xFFF6F6F3.toInt(), Ds.contrastInkFor(0xFFD92B2B.toInt()))
        assertEquals(0xFFF6F6F3.toInt(), Ds.contrastInkFor(0xFF121215.toInt()))
    }
}
