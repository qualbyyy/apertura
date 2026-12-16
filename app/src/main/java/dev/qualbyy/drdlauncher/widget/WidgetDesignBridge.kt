package dev.qualbyy.drdlauncher.widget

import android.content.Context
import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.ui.Ds.toCssHex
import dev.qualbyy.drdlauncher.ui.Ds.toCssRgba
import dev.qualbyy.drdlauncher.ui.FontManager
import dev.qualbyy.drdlauncher.ui.ResolvedPalette
import java.io.File
import java.io.FileInputStream

/**
 * Injects drdlauncher's active typography (@font-face) and adaptive CSS variables
 * into every HTML/AI widget so custom widgets never clash with the launcher's design.
 */
object WidgetDesignBridge {

    private const val VIRTUAL_HOST = "drd.local"

    fun buildTokenCss(
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        safeTopPx: Int,
        safeBottomPx: Int
    ): String {
        val accentHex = palette.accent.toCssHex()
        return """
<style id="drd-tokens">
@font-face { font-family: 'DrdDisplay'; src: url('https://$VIRTUAL_HOST/fonts/display.ttf'); font-weight: 100 900; font-display: swap; }
@font-face { font-family: 'DrdUI'; src: url('https://$VIRTUAL_HOST/fonts/ui.ttf'); font-weight: 100 900; font-display: swap; }
@font-face { font-family: 'DrdMono'; src: url('https://$VIRTUAL_HOST/fonts/mono.ttf'); font-weight: 100 900; font-display: swap; }
:root {
  --drd-font-display: 'DrdDisplay', sans-serif;
  --drd-font-ui: 'DrdUI', sans-serif;
  --drd-font-mono: 'DrdMono', monospace;
  --drd-ink: ${palette.inkPrimary.toCssRgba()};
  --drd-ink-2: ${palette.inkSecondary.toCssRgba()};
  --drd-ink-3: ${palette.inkMuted.toCssRgba()};
  --drd-surface: ${palette.surfaceBg.toCssRgba()};
  --drd-paper: ${palette.paperBg.toCssRgba()};
  --drd-border: ${palette.hairline.toCssRgba()};
  --drd-accent: $accentHex;
  --drd-radius: 0px;
  --drd-safe-top: ${safeTopPx}px;
  --drd-safe-bottom: ${safeBottomPx}px;
}
* { box-sizing: border-box; margin: 0; padding: 0; -webkit-tap-highlight-color: transparent; }
html, body {
  background: transparent !important;
  color: var(--drd-ink);
  font-family: var(--drd-font-ui);
  font-variant-numeric: tabular-nums;
  user-select: none;
  -webkit-user-select: none;
}
</style>
        """.trimIndent()
    }

    fun injectDesignTokens(
        rawHtml: String,
        palette: ResolvedPalette,
        appearance: AppearanceConfig,
        safeTopPx: Int,
        safeBottomPx: Int
    ): String {
        val styleBlock = buildTokenCss(palette, appearance, safeTopPx, safeBottomPx)
        val headRegex = Regex("<head(\\s[^>]*)?>", RegexOption.IGNORE_CASE)
        val match = headRegex.find(rawHtml)
        return if (match != null) {
            val insertAt = match.range.last + 1
            rawHtml.substring(0, insertAt) + "\n" + styleBlock + "\n" + rawHtml.substring(insertAt)
        } else {
            styleBlock + "\n" + rawHtml
        }
    }

    fun createAssetInterceptor(context: Context, appearance: AppearanceConfig): WebViewClient {
        val appCtx = context.applicationContext
        return object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return true
                if (uri.host == VIRTUAL_HOST) return false
                val scheme = uri.scheme?.lowercase() ?: return true
                if (scheme in setOf("http", "https", "mailto", "tel")) {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        appCtx.startActivity(intent)
                    }
                }
                return true
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url ?: return null
                if (url.host != VIRTUAL_HOST) return null
                val path = url.path ?: return null
                val source = when (path) {
                    "/fonts/display.ttf" -> FontManager.activeDisplaySource(appearance)
                    "/fonts/ui.ttf" -> FontManager.activeUiSource(appearance)
                    "/fonts/mono.ttf" -> false to "fonts/jetbrains_mono.ttf"
                    else -> return null
                }
                return runCatching {
                    val stream = if (source.first) {
                        FileInputStream(File(source.second))
                    } else {
                        appCtx.assets.open(source.second)
                    }
                    WebResourceResponse(
                        "font/ttf",
                        null,
                        200,
                        "OK",
                        mapOf("Access-Control-Allow-Origin" to "*"),
                        stream
                    )
                }.getOrNull()
            }
        }
    }
}
