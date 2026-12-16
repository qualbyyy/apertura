# Apertura (`drdlauncher`) — Project & Design Reference

## 1. Overview
- **App Name**: **Apertura** (`app_name` in `app/src/main/res/values/strings.xml`)
- **Package / App ID**: `dev.qualbyy.drdlauncher`
- **Stack**: Native Kotlin (`2.0.21`) + Android XML Views (`minSdk = 28`, `compileSdk = 35`, `targetSdk = 35`), AndroidX Core/AppCompat/RecyclerView/ViewPager2/DynamicAnimation, Coroutines. Zero heavy UI frameworks or third-party HTTP/JSON libraries.
- **Icon**: Flat monochrome adaptive icon (`#444448` matte grey background, `#F5F5F3` 4-blade architectural aperture mark + `<monochrome>` layer for Android 13+ themed icons).
- **Theme**: Fullscreen immersive by default (`windowFullscreen=true`, `windowShowWallpaper=true`, `windowBackground=@android:color/transparent`, `shortEdges` cutout mode).

---

## 2. File Map

### Data & Networking (`app/src/main/java/dev/qualbyy/drdlauncher/data/`)
- `Models.kt` — Enums (`ContextMode`, `FontProfile`, `SurfaceStyle`, `ContrastMode`, `ScrollDirection`, `HomeAlignment`, `AccentPreset`, `AppTextScale`, `WidgetPlacement`, `WidgetKind`) and data classes (`AppearanceConfig`, `WidgetItem`, `WallpaperConfig`, `AppEntry`, `AiConfig`).
- `LauncherStore.kt` — `SharedPreferences` (`drd_prefs`, `drd_widget_kv`) & `widgets.json` persistence, onboarding flag, app aliases/hidden packages, `movePinned`/`moveWidget` reordering, `exportBackupJson`/`importBackupJson` (without API key), `readTextFromUri`/`writeTextToUri`, `ImageDecoder` photo importer (EXIF-safe, max `1440px`), custom `.ttf/.otf` importer, and orphaned file cleanup on replace/delete.
- `KeystoreCrypto.kt` — Android Keystore AES-256-GCM encryption/decryption for the user's AI API key (`drd_launcher_api_key_v1`).
- `AppAndAiRepository.kt` — Installed app loader/launcher (`AppRepository`) and zero-dependency OpenAI-compatible client (`AiClient`: `chat`, `generateWidgetHtml`, `refineWidgetHtml`).

### UI & Design System (`app/src/main/java/dev/qualbyy/drdlauncher/ui/`)
- `DesignSystem.kt` — `ResolvedPalette`, `FontManager` (variable weight axes + custom `.ttf` support), `Haptics` (`tick`, `confirm`, `longPress`), `Ds` HIG typography scale (`tnum`, `maxLines=1` auto-sizing on metrics/display), `SurfaceStyle` renderer, `toCssRgba()` / `toCssHex()`.
- `WallpaperThemeEngine.kt` — Computes WCAG luminance (`computeLuminance`) from `WallpaperManager.getWallpaperColors` or downsampled custom photo + scrim alpha to build dark/light `ResolvedPalette` with muted accent.
- `SheetSurface.kt` — Unified Typographic Metro presenter (`0dp` sharp geometry, `presentFull`, `presentPivotHub` swipeable `ViewPager2` Pivot, `presentPanel`, `metroRow`, `metroToggleRow`, `metroOptionStrip`, `metroAccentPicker`, `metroInput`, `metroButton`, `ime()`/`displayCutout()` inset handling).
- `OverlaySheets.kt` — 5-category Metro Pivot Settings Hub (`главная`, `стиль`, `обои`, `виджеты`, `ai и система`), App Action panel (pin, rename alias, hide, app info), Widget Studio (live `isPreview` render, 5 templates, AI generate + refine), and `showJsPromptSheet`.
- `OnboardingFlow.kt` — 4-step first-run setup (Font & Surface with live wallpaper-backed preview → Wallpaper & Contrast → Favorite Apps picker → Gestures & AI key) with `handleBack()`.
- `AlphabetScrubberView.kt` — Niagara-style vertical alphabetical index rail for App Drawer with haptic ticks.
- `SpringAnim.kt` — `attachSpringPress`, `attachTextPress(nudge)`, and `MinimalDepthTransformer`.

### Widget Engine (`app/src/main/java/dev/qualbyy/drdlauncher/widget/`)
- `WidgetRenderer.kt` — Renders `CLOCK` (minute-aligned, opens Alarms on tap), `BATTERY` (live `BroadcastReceiver`), `NOTE`, `TIMER` (with pause/reset), `PHOTO`, `AI_CHAT` (`ime()`-aware, concurrent request guard, clear button), and `HTML_CUSTOM` (`destroyWebViews` cleanup + custom `WebChromeClient` blocking native popups).
- `WidgetDesignBridge.kt` — Injects `<style id="drd-tokens">` (`@font-face` + `--drd-*` CSS vars) into every HTML/AI widget and intercepts `https://drd.local/fonts/*.ttf` locally via `shouldInterceptRequest`.
- `DrdJsBridge.kt` — Sandboxed `window.DRD` JS bridge (`getBattery`, `getMode`, `getTheme`, `getApps`, `launchApp`, `getStorage`, `setStorage`, `askAI`). Raw API key is never exposed to JS.
- `WidgetTemplates.kt` — 5 curated `var(--drd-*)` templates (`SWISS_CLOCK`, `BRAUN_ANALOG`, `DAY_MATRIX`, `EXIF_FRAME` with inline `contenteditable`, `AI_BRIEF`).

### Activity, Resources, Assets, Tests & CI
- `MainActivity.kt` — Activity-level `dispatchTouchEvent` gesture router, `onNewIntent` Home reset, async app & wallpaper loading (`Dispatchers.IO`), live `PackageReceiver` & `WallpaperManager.OnColorsChangedListener`, `syncBackdropBlur()`, `getInsetsIgnoringVisibility` safe area handling, `ViewPager2` horizontal/vertical paging, App Drawer + search + scrubber, photo/font/text/backup pickers.
- `app/src/main/assets/fonts/` — Bundled Cyrillic OFL variable `.ttf` fonts: `unbounded.ttf`, `onest.ttf`, `cormorant.ttf`, `jetbrains_mono.ttf`.
- `app/src/main/res/` — `activity_main.xml`, `themes.xml`, `colors.xml`, `strings.xml`, `bg_scrim_gradient.xml`, adaptive icon (`ic_launcher*`).
- `app/src/test/java/dev/qualbyy/drdlauncher/` — `WidgetLogicTest.kt`, `DesignBridgeTest.kt`.
- `.github/workflows/build.yml` — GitHub Actions CI running `testDebugUnitTest` and `assembleDebug`.

---

## 3. Non-Negotiable Design & UX Invariants
1. **No Native System Dialogs / Chrome**: Never use `AlertDialog`, `Spinner`, `CheckBox`, or stock `window.alert`/`confirm`/`prompt`. All modals use `SheetSurface`; custom JS `prompt()` routes through `OverlaySheetHost.showJsPromptSheet`.
2. **Unified Typographic Metro (No Tiles)**: Sharp `0dp` geometry across all surfaces (`RADIUS_*_DP = 0`), massive lowercase Pivot headers (`главная`, `стиль`, `обои`, `виджеты`, `ai и система`), two-line Metro setting rows, rectangular switches, `≥48dp` HIG touch targets, `Haptics`, `maxLines=1` auto-sizing on wide metrics, and translucent `palette.sheetBg` (`0xEB08080B` dark / `0xF0F5F4F0` light) over `RenderEffect` blur (API 31+).
3. **No Footer Clutter**: No bottom navigation bar, no `footerNote` text in sheets, no watermark footers in widget templates or AI-generated HTML.
4. **Clean Borderless Widgets**: `SurfaceStyle.BORDERLESS` must render pure typography directly over wallpaper — zero top lines, zero boxes.
5. **Style-Locked AI**: Every `HTML_CUSTOM` widget receives `WidgetDesignBridge.injectDesignTokens(...)` and `AiClient` enforces `var(--drd-*)` variables (no neon gradients, no emoji icons, transparent `body`).

---

## 4. Gesture Model
Handled in `MainActivity.dispatchTouchEvent` (works even over clickable mini-widgets & pinned apps, with `20dp` side and `24dp` bottom dead-zones for system gestures):
- **Horizontal Paging (default)**: `↑` App Drawer, `↓` Command Menu, `←→` Fullscreen widgets, Long-press empty space → Command Menu, `2×` Double-tap → AI screen.
- **Vertical Paging**: `→` App Drawer, `←` Command Menu, `↑↓` Fullscreen widgets, Long-press → Command Menu, `2×` Double-tap → AI screen.
- **App Drawer**: `AlphabetScrubberView` on right edge (hidden while searching), `✕` clear button, swipe-down when scrolled to top (`!canScrollVertically(-1)`) closes drawer, long-press app opens `AppActionSheet`.

---

## 5. Build, Hardware Limits & Key Pitfalls
- **Low-RAM Gradle Config** (`gradle.properties`): `-Xmx512m -XX:MaxMetaspaceSize=256m`, `org.gradle.workers.max=1`, `org.gradle.parallel=false`, `org.gradle.daemon=false`.
- **Build & Test Command (`zsh`)**:
  ```zsh
  cd /home/qualbyy/Проекты/drdlauncher && gradle testDebugUnitTest assembleDebug --no-daemon
  ```
- **Key Pitfalls Already Solved (preserve these)**:
  - Use `insets.getInsetsIgnoringVisibility(displayCutout() / navigationBars())` — never `systemBars()` — so transient status bar toggles don't trigger `rebuildPages()`.
  - Keep `Ds.toCssRgba()` on pure ARGB bit-shifts (`ushr`) so JVM unit tests don't crash on unmocked `android.graphics.Color`.
  - Always call `renderer.destroyWebViews(...)` before rebinding/removing `WebView` containers.
  - Keep `onBlurChange` centralized in `MainActivity.syncBackdropBlur()` so nested sheets don't clear App Drawer blur.
  - **No nested weighted `GridLayout`**: inside Home/Board tiles use `LinearLayout` rows with `weight = 1f` (nested `GridLayout` shifts content right on Android).
  - **`ViewPager2` edit-mode & flicker guard**: keep internal `RecyclerView.itemAnimator = null`; use `refreshHomePageOnly()` / `refreshBoardPageOnly()` instead of `rebuildPages()`; clear `editingWidgetId` in `onPageSelected` only when `!isRebuildingPages && position != lastSelectedPage`, and guard tap-to-dismiss with a `350ms` grace window after long-press.
  - **Protect active `EditText` from background rebuilds**: never call `rebuildPages()` while `currentFocus is EditText`; keep `keyboard|keyboardHidden|navigation` in `configChanges`; use `scroll.scrollTo(...)` instead of `fullScroll(FOCUS_DOWN)`; disable `defaultFocusHighlightEnabled` on `ScrollView`/`ViewPager2` and preserve input drafts in memory.
  - **Module UI invariants**: wrap all module Pivot headers in single-line `ModulePivotScrollView` (`maxLines=1`), keep `BORDERLESS` controls free of grey boxes, indicate active toggle modes via distinct vector icon glyphs (e.g. Repeat `1`, active timer minutes) rather than opacity alone, attach `attachSpringPress`/`attachTextPress`, and route new `MINI` widgets through `placeWidgetSmart` so overflow never silently disappears.
