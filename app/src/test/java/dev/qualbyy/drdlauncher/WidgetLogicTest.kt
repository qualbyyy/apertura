package dev.qualbyy.drdlauncher

import dev.qualbyy.drdlauncher.data.AccentPreset
import dev.qualbyy.drdlauncher.data.AiClient
import dev.qualbyy.drdlauncher.data.AiConfig
import dev.qualbyy.drdlauncher.data.AiIconPreset
import dev.qualbyy.drdlauncher.data.AppEntry
import dev.qualbyy.drdlauncher.data.AppFolder
import dev.qualbyy.drdlauncher.data.AppIconMode
import dev.qualbyy.drdlauncher.data.AppIconPosition
import dev.qualbyy.drdlauncher.data.AppLanguage
import dev.qualbyy.drdlauncher.data.AppTextScale
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.BatteryFillSide
import dev.qualbyy.drdlauncher.data.ContextMode
import dev.qualbyy.drdlauncher.data.DoubleTapAction
import dev.qualbyy.drdlauncher.data.FolderPreviewMode
import dev.qualbyy.drdlauncher.data.FontProfile
import dev.qualbyy.drdlauncher.data.HapticStrength
import dev.qualbyy.drdlauncher.data.HomeAlignment
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.NotificationBadgeStyle
import dev.qualbyy.drdlauncher.data.OnlineIconPack
import dev.qualbyy.drdlauncher.data.SchedulePreset
import dev.qualbyy.drdlauncher.data.ScrollDirection
import dev.qualbyy.drdlauncher.data.SmartSearch
import dev.qualbyy.drdlauncher.data.SurfaceStyle
import dev.qualbyy.drdlauncher.data.SwipeDownAction
import dev.qualbyy.drdlauncher.data.WeatherRepository
import dev.qualbyy.drdlauncher.data.WidgetAlign
import dev.qualbyy.drdlauncher.data.WidgetItem
import dev.qualbyy.drdlauncher.data.WidgetKind
import dev.qualbyy.drdlauncher.data.WidgetPlacement
import dev.qualbyy.drdlauncher.data.WidgetSize
import dev.qualbyy.drdlauncher.data.WidgetSpan
import dev.qualbyy.drdlauncher.ui.AppIconManager
import dev.qualbyy.drdlauncher.ui.L10n
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLogicTest {

    @Test
    fun widgetJsonRoundTripPreservesFields() {
        val original = WidgetItem(
            id = "w1",
            title = "Ночной фокус",
            placement = WidgetPlacement.FULLSCREEN,
            kind = WidgetKind.HTML_CUSTOM,
            modes = setOf(ContextMode.NIGHT),
            body = "test",
            accentHex = "#F6F6F3",
            htmlCode = "<!DOCTYPE html><html><body>hi</body></html>"
        )
        val restored = WidgetItem.fromJson(original.toJson())
        assertEquals(original, restored)
    }

    @Test
    fun photoWidgetRoundTripAndLegacyCompatibility() {
        val photo = WidgetItem(
            id = "p1",
            title = "Плёнка",
            placement = WidgetPlacement.MINI,
            kind = WidgetKind.PHOTO,
            body = "Москва, декабрь",
            imagePath = "/data/user/0/dev.qualbyy.drdlauncher/files/images/widget_1.jpg"
        )
        val restored = WidgetItem.fromJson(photo.toJson())
        assertEquals(photo, restored)

        val legacyJson = JSONObject().apply {
            put("id", "legacy")
            put("title", "Старый")
            put("placement", "MINI")
            put("kind", "NOTE")
        }
        val legacyRestored = WidgetItem.fromJson(legacyJson)
        assertEquals("", legacyRestored.imagePath)
    }

    @Test
    fun contextModeFilteringWorks() {
        val morningOnly = WidgetItem(
            title = "Утро",
            placement = WidgetPlacement.MINI,
            kind = WidgetKind.CLOCK,
            modes = setOf(ContextMode.MORNING)
        )
        assertTrue(morningOnly.matches(ContextMode.MORNING))
        assertFalse(morningOnly.matches(ContextMode.NIGHT))
    }

    @Test
    fun appearanceDefaultsAreValid() {
        val cfg = AppearanceConfig()
        assertEquals(FontProfile.UNBOUNDED, cfg.fontProfile)
        assertEquals(SurfaceStyle.BORDERLESS, cfg.surfaceStyle)
        assertEquals(ScrollDirection.HORIZONTAL, cfg.scrollDirection)
        assertEquals(AccentPreset.MONO, cfg.accentPreset)
        assertEquals(AppTextScale.NORMAL, cfg.appTextScale)
        assertTrue(cfg.blurEnabled)
    }

    @Test
    fun moveItemAndMoveWidgetRespectPlacementGroups() {
        val moved = LauncherStore.moveItem(listOf("a", "b", "c"), 2, -1)
        assertEquals(listOf("a", "c", "b"), moved)
        assertEquals(listOf("a", "b", "c"), LauncherStore.moveItem(listOf("a", "b", "c"), 0, -1))

        val widgets = listOf(
            WidgetItem(id = "m1", title = "M1", placement = WidgetPlacement.MINI, kind = WidgetKind.CLOCK),
            WidgetItem(id = "f1", title = "F1", placement = WidgetPlacement.FULLSCREEN, kind = WidgetKind.AI_CHAT),
            WidgetItem(id = "m2", title = "M2", placement = WidgetPlacement.MINI, kind = WidgetKind.BATTERY)
        )
        val reordered = LauncherStore.moveWidgetInList(widgets, "m2", -1)
        assertEquals(listOf("m2", "f1", "m1"), reordered.map { it.id })
    }

    @Test
    fun backupRoundTripExcludesApiKeyAndValidatesSchema() {
        val json = LauncherStore.serializeBackup(
            appearance = AppearanceConfig(fontProfile = FontProfile.EDITORIAL, accentPreset = AccentPreset.COBALT),
            mode = ContextMode.FOCUS,
            pinned = listOf("org.telegram.messenger"),
            aliases = mapOf("org.telegram.messenger" to "TG"),
            hidden = setOf("com.bloat"),
            scrimAlpha = 0.45f,
            widgets = listOf(
                WidgetItem(id = "w1", title = "Часы", placement = WidgetPlacement.MINI, kind = WidgetKind.CLOCK)
            )
        )
        assertFalse(json.contains("apiKey", ignoreCase = true))
        val parsed = LauncherStore.parseBackup(json).getOrThrow()
        assertEquals(FontProfile.EDITORIAL, parsed.appearance.fontProfile)
        assertEquals(AccentPreset.COBALT, parsed.appearance.accentPreset)
        assertEquals(ContextMode.FOCUS, parsed.mode)
        assertEquals(listOf("org.telegram.messenger"), parsed.pinned)
        assertEquals("TG", parsed.aliases["org.telegram.messenger"])
        assertTrue("com.bloat" in parsed.hidden)
        assertEquals(1, parsed.widgets.size)

        assertTrue(LauncherStore.parseBackup("{not valid").isFailure)
        assertTrue(LauncherStore.parseBackup("{\"schemaVersion\":99}").isFailure)
    }

    @Test
    fun smartSearchHandlesLayoutFlipTranslitAndCalculator() {
        assertTrue(SmartSearch.matchesApp("Telegram", "tele"))
        assertTrue(SmartSearch.matchesApp("Telegram", "телеграм"))
        assertTrue(SmartSearch.matchesApp("Телеграм", "ntktuhfv"))
        assertTrue(SmartSearch.matchesApp("СберБанк", "sber"))
        assertFalse(SmartSearch.matchesApp("Камера", "telegram"))

        assertEquals("17500", SmartSearch.evaluateCalculator("1250*14"))
        assertEquals("5", SmartSearch.evaluateCalculator("(10 + 5) / 3"))
        assertEquals("2.5", SmartSearch.evaluateCalculator("10/4"))
        assertEquals("-4", SmartSearch.evaluateCalculator("-10 + 6"))
        assertNull(SmartSearch.evaluateCalculator("42"))
        assertNull(SmartSearch.evaluateCalculator("10/0"))
        assertNull(SmartSearch.evaluateCalculator("telegram"))
    }

    @Test
    fun schedulePresetsResolveMidnightWrapAround() {
        assertEquals(ContextMode.MORNING, SchedulePreset.OWL.resolveMode(10))
        assertEquals(ContextMode.FOCUS, SchedulePreset.OWL.resolveMode(23))
        assertEquals(ContextMode.FOCUS, SchedulePreset.OWL.resolveMode(0))
        assertEquals(ContextMode.NIGHT, SchedulePreset.OWL.resolveMode(1))
        assertEquals(ContextMode.NIGHT, SchedulePreset.OWL.resolveMode(8))

        assertEquals(ContextMode.NIGHT, SchedulePreset.EARLY.resolveMode(21))
        assertEquals(ContextMode.MORNING, SchedulePreset.EARLY.resolveMode(5))
    }

    @Test
    fun backupRoundTripPreservesExtendedSettings() {
        val cfg = AppearanceConfig(
            showStatusBar = false,
            hapticsEnabled = false,
            hapticStrength = HapticStrength.STRONG,
            searchCalculator = false,
            doubleTapAction = DoubleTapAction.SEARCH,
            swipeDownAction = SwipeDownAction.NOTIFICATIONS,
            notificationBadgeStyle = NotificationBadgeStyle.COUNT,
            schedulePreset = SchedulePreset.OWL
        )
        val json = LauncherStore.serializeBackup(
            appearance = cfg,
            mode = ContextMode.AUTO,
            pinned = emptyList(),
            aliases = emptyMap(),
            hidden = emptySet(),
            scrimAlpha = 0.28f,
            widgets = listOf(
                WidgetItem(
                    id = "m1",
                    title = "Плеер",
                    placement = WidgetPlacement.MINI,
                    kind = WidgetKind.MEDIA,
                    align = WidgetAlign.BOTTOM_RIGHT,
                    size = WidgetSize.LARGE,
                    showCover = false
                )
            )
        )
        val payload = LauncherStore.parseBackup(json).getOrThrow()
        val parsed = payload.appearance
        assertEquals(cfg.showStatusBar, parsed.showStatusBar)
        assertEquals(HapticStrength.STRONG, parsed.hapticStrength)
        assertEquals(cfg.searchCalculator, parsed.searchCalculator)
        assertEquals(cfg.doubleTapAction, parsed.doubleTapAction)
        assertEquals(cfg.swipeDownAction, parsed.swipeDownAction)
        assertEquals(cfg.notificationBadgeStyle, parsed.notificationBadgeStyle)
        assertEquals(cfg.schedulePreset, parsed.schedulePreset)
        val restoredWidget = payload.widgets.first()
        assertEquals(WidgetAlign.BOTTOM_RIGHT, restoredWidget.align)
        assertEquals(WidgetSize.LARGE, restoredWidget.size)
        assertFalse(restoredWidget.showCover)
    }

    @Test
    fun widgetScaleTapAppBoardAndLegacySizeCompatibility() {
        val boardItem = WidgetItem(
            id = "b1",
            title = "Часы",
            placement = WidgetPlacement.BOARD,
            kind = WidgetKind.CLOCK,
            scale = 1.65f,
            tapAppPackage = "com.google.android.deskclock"
        )
        val restored = WidgetItem.fromJson(boardItem.toJson())
        assertEquals(WidgetPlacement.BOARD, restored.placement)
        assertEquals(1.65f, restored.scale, 0.001f)
        assertEquals("com.google.android.deskclock", restored.tapAppPackage)

        // Legacy JSON with only "size" and no "scale"
        val legacyJson = JSONObject().apply {
            put("id", "leg1")
            put("title", "Legacy")
            put("placement", "MINI")
            put("kind", "CLOCK")
            put("size", "SMALL")
        }
        val legacy = WidgetItem.fromJson(legacyJson)
        assertEquals(WidgetSize.SMALL.scale, legacy.scale, 0.001f)
        assertEquals("", legacy.tapAppPackage)
    }

    @Test
    fun reorderPlacementGroupPreservesOtherGroups() {
        val list = listOf(
            WidgetItem(id = "m1", title = "M1", placement = WidgetPlacement.MINI, kind = WidgetKind.CLOCK),
            WidgetItem(id = "b1", title = "B1", placement = WidgetPlacement.BOARD, kind = WidgetKind.NOTE),
            WidgetItem(id = "m2", title = "M2", placement = WidgetPlacement.MINI, kind = WidgetKind.BATTERY),
            WidgetItem(id = "m3", title = "M3", placement = WidgetPlacement.MINI, kind = WidgetKind.TIMER)
        )
        val reordered = LauncherStore.reorderPlacementGroupInList(list, WidgetPlacement.MINI, listOf("m3", "m1", "m2"))
        assertEquals(listOf("m3", "b1", "m1", "m2"), reordered.map { it.id })
    }

    @Test
    fun aiIconAutoResolutionAndBackupFields() {
        assertEquals(AiIconPreset.OPENAI, AiConfig(baseUrl = "https://api.openai.com/v1", model = "gpt-4o").resolvedIconPreset())
        assertEquals(AiIconPreset.GEMINI, AiConfig(baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai", model = "gemini-2.5-flash").resolvedIconPreset())
        assertEquals(AiIconPreset.CLAUDE, AiConfig(baseUrl = "https://api.anthropic.com/v1", model = "claude-3-7-sonnet").resolvedIconPreset())
        assertEquals(AiIconPreset.OPENROUTER, AiConfig(baseUrl = "https://openrouter.ai/api/v1", model = "openai/gpt-4o-mini").resolvedIconPreset())
        assertEquals(AiIconPreset.OLLAMA, AiConfig(baseUrl = "http://192.168.1.2:11434/v1", model = "llama3.2").resolvedIconPreset())
        assertEquals(AiIconPreset.CLAUDE, AiConfig(baseUrl = "https://custom.local/v1", iconPreset = AiIconPreset.CLAUDE).resolvedIconPreset())

        val json = LauncherStore.serializeBackup(
            appearance = AppearanceConfig(homeAlignment = HomeAlignment.RIGHT, miniWidgetLimit = 4),
            mode = ContextMode.AUTO,
            pinned = emptyList(),
            aliases = emptyMap(),
            hidden = emptySet(),
            scrimAlpha = 0.33f,
            widgets = emptyList(),
            aiIconPreset = AiIconPreset.GEMINI
        )
        val parsed = LauncherStore.parseBackup(json).getOrThrow()
        assertEquals(HomeAlignment.RIGHT, parsed.appearance.homeAlignment)
        assertEquals(4, parsed.appearance.miniWidgetLimit)
        assertEquals(AiIconPreset.GEMINI, parsed.aiIconPreset)
    }

    @Test
    fun parseModelIdsHandlesOpenAiAndOllamaSchemas() {
        val openAiJson = """{"data":[{"id":"gpt-4o-mini"},{"id":"models/gemini-2.5-flash"},{"id":"gpt-4o"}]}"""
        assertEquals(listOf("gemini-2.5-flash", "gpt-4o", "gpt-4o-mini"), AiClient.parseModelIdsFromJson(openAiJson))

        val ollamaJson = """{"models":[{"name":"llama3.2"},{"name":"qwen2.5:7b"}]}"""
        assertEquals(listOf("llama3.2", "qwen2.5:7b"), AiClient.parseModelIdsFromJson(ollamaJson))
    }

    @Test
    fun gridSlotPackingAndSystemWidgetRoundTrip() {
        val slots = MainActivity.packGridSlots(
            listOf(WidgetSpan.HALF_BY_HALF, WidgetSpan.HALF_BY_HALF, WidgetSpan.ONE_BY_ONE, WidgetSpan.TWO_BY_ONE),
            columns = 4
        )
        assertEquals(MainActivity.GridSlot(0, 0, 1, 1), slots[0])
        assertEquals(MainActivity.GridSlot(0, 1, 1, 1), slots[1])
        assertEquals(MainActivity.GridSlot(0, 2, 2, 2), slots[2])
        assertEquals(MainActivity.GridSlot(2, 0, 4, 2), slots[3])

        val sysWidget = WidgetItem(
            id = "sys1",
            title = "Погода",
            placement = WidgetPlacement.BOARD,
            kind = WidgetKind.SYSTEM_WIDGET,
            span = WidgetSpan.TWO_BY_TWO,
            appWidgetId = 42
        )
        val restored = WidgetItem.fromJson(sysWidget.toJson())
        assertEquals(WidgetKind.SYSTEM_WIDGET, restored.kind)
        assertEquals(WidgetSpan.TWO_BY_TWO, restored.span)
        assertEquals(42, restored.appWidgetId)

        val backup = LauncherStore.serializeBackup(
            appearance = AppearanceConfig(
                boardColumns = 3,
                boardCardHeightDp = 150,
                boardGapDp = 10,
                showBoardAddButton = false,
                pinnedColumns = 2
            ),
            mode = ContextMode.AUTO,
            pinned = emptyList(),
            aliases = emptyMap(),
            hidden = emptySet(),
            scrimAlpha = 0.25f,
            widgets = listOf(sysWidget)
        )
        val parsed = LauncherStore.parseBackup(backup).getOrThrow()
        assertEquals(3, parsed.appearance.boardColumns)
        assertEquals(150, parsed.appearance.boardCardHeightDp)
        assertEquals(10, parsed.appearance.boardGapDp)
        assertFalse(parsed.appearance.showBoardAddButton)
        assertEquals(2, parsed.appearance.pinnedColumns)
    }

    @Test
    fun foldersAppGridAndLanguageRoundTrip() {
        val folder = AppFolder(id = "f1", name = "Работа", packages = listOf("com.slack", "com.notion"))
        assertEquals(folder, AppFolder.fromJson(folder.toJson()))

        val appWidget = WidgetItem(
            id = "ag1",
            title = "Приложения",
            placement = WidgetPlacement.FULLSCREEN,
            kind = WidgetKind.APP_GRID,
            body = "com.slack,com.notion"
        )
        assertEquals(appWidget, WidgetItem.fromJson(appWidget.toJson()))

        val json = LauncherStore.serializeBackup(
            appearance = AppearanceConfig(language = AppLanguage.EN),
            mode = ContextMode.AUTO,
            pinned = emptyList(),
            aliases = emptyMap(),
            hidden = emptySet(),
            scrimAlpha = 0.28f,
            widgets = listOf(appWidget),
            folders = listOf(folder)
        )
        val parsed = LauncherStore.parseBackup(json).getOrThrow()
        assertEquals(AppLanguage.EN, parsed.appearance.language)
        assertEquals(1, parsed.folders.size)
        assertEquals("Работа", parsed.folders.first().name)
        assertEquals(WidgetKind.APP_GRID, parsed.widgets.first().kind)
    }

    @Test
    fun gridUpTo4x4NewWidgetsAndParsersWork() {
        val slots = MainActivity.packGridDimensions(
            listOf(1 to 1, 3 to 1, 4 to 2, 4 to 4),
            columns = 4
        )
        assertEquals(MainActivity.GridSlot(0, 0, 1, 1), slots[0])
        assertEquals(MainActivity.GridSlot(0, 1, 3, 1), slots[1])
        assertEquals(MainActivity.GridSlot(1, 0, 4, 2), slots[2])
        assertEquals(MainActivity.GridSlot(3, 0, 4, 4), slots[3])

        val weather = WidgetItem(
            id = "w_weather",
            title = "Погода",
            placement = WidgetPlacement.BOARD,
            kind = WidgetKind.WEATHER,
            spanCols = 3,
            spanRows = 2,
            batteryFillSide = BatteryFillSide.BOTTOM,
            folderColumns = 3,
            folderExpandable = true,
            folderPreviewMode = FolderPreviewMode.COMPACT_HEADER,
            weatherCity = "Москва",
            weatherLat = 55.7558,
            weatherLon = 37.6173,
            weatherUseLocation = true
        )
        val restored = WidgetItem.fromJson(weather.toJson())
        assertEquals(WidgetKind.WEATHER, restored.kind)
        assertEquals(3, restored.effectiveCols)
        assertEquals(2, restored.effectiveRows)
        assertEquals(BatteryFillSide.BOTTOM, restored.batteryFillSide)
        assertEquals(3, restored.folderColumns)
        assertEquals(FolderPreviewMode.COMPACT_HEADER, restored.folderPreviewMode)
        assertEquals("Москва", restored.weatherCity)
        assertTrue(restored.weatherUseLocation)

        val backupJson = LauncherStore.serializeBackup(
            appearance = AppearanceConfig(
                homeSpacerEnabled = true,
                homeSpacerHeightPct = 35,
                appIconPosition = AppIconPosition.LEFT,
                appIconMode = AppIconMode.ONLINE_PACK,
                appIconNativeFallbackForced = true,
                appIconOnlinePack = OnlineIconPack.ARCTICONS,
                appIconUseAccent = true
            ),
            mode = ContextMode.AUTO,
            pinned = emptyList(),
            aliases = emptyMap(),
            hidden = emptySet(),
            scrimAlpha = 0.25f,
            widgets = listOf(WidgetItem(id = "g1", title = "Google", placement = WidgetPlacement.MINI, kind = WidgetKind.GOOGLE_SEARCH))
        )
        val parsed = LauncherStore.parseBackup(backupJson).getOrThrow()
        assertTrue(parsed.appearance.homeSpacerEnabled)
        assertEquals(35, parsed.appearance.homeSpacerHeightPct)
        assertEquals(AppIconPosition.LEFT, parsed.appearance.appIconPosition)
        assertEquals(AppIconMode.ONLINE_PACK, parsed.appearance.appIconMode)
        assertEquals(OnlineIconPack.ARCTICONS, parsed.appearance.appIconOnlinePack)
        assertTrue(parsed.appearance.appIconUseAccent)
        assertEquals(WidgetKind.GOOGLE_SEARCH, parsed.widgets.first().kind)

        // AppKey round-trip for primary vs multi-profile (Knox / Dual Messenger)
        val primary = AppEntry("TG", "org.telegram.messenger", "", userSerial = 0L)
        val work = AppEntry("TG", "org.telegram.messenger", "", userSerial = 10L, isWorkProfile = true)
        assertEquals("org.telegram.messenger", primary.key)
        assertEquals("org.telegram.messenger|10", work.key)
        assertEquals("org.telegram.messenger" to 10L, AppEntry.parseKey(work.key))

        // Online appfilter.xml parser
        val sampleXml = """
            <resources>
                <item component="ComponentInfo{org.telegram.messenger/org.telegram.ui.LaunchActivity}" drawable="telegram" />
                <item drawable="spotify" component="ComponentInfo{com.spotify.music/com.spotify.music.MainActivity}" />
            </resources>
        """.trimIndent()
        val parsedMap = AppIconManager.parseAppFilterXml(sampleXml)
        assertEquals("telegram", parsedMap["org.telegram.messenger"])
        assertEquals("spotify", parsedMap["com.spotify.music"])

        // Open-Meteo parser
        val sampleWeather = """
            {
              "current": {"temperature_2m": 14.6, "apparent_temperature": 12.2, "weather_code": 61, "wind_speed_10m": 18.4},
              "daily": {"time": ["2026-12-16","2026-12-17"], "temperature_2m_min": [9.1, 7.2], "temperature_2m_max": [16.3, 13.8], "weather_code": [61, 0]}
            }
        """.trimIndent()
        val snap = WeatherRepository.parseForecastJson(sampleWeather, "Москва", nowMs = 1000L)
        assertEquals(15, snap.tempC)
        assertEquals(12, snap.feelsLikeC)
        assertEquals(2, snap.daily.size)
        assertEquals("дождь", WeatherRepository.describeWmo(snap.weatherCode))

        // Human-readable AI error parser (503)
        L10n.apply(AppLanguage.RU)
        val err503 = AiClient.parseApiError(503, """{"error":{"message":"Service Unavailable"}}""")
        assertTrue(err503.contains("перегружена"))

        // Custom widget is always last and named "Кастомный"; legacy icon modes map cleanly
        assertEquals(WidgetKind.HTML_CUSTOM, WidgetKind.entries.last())
        assertEquals("Кастомный", WidgetKind.HTML_CUSTOM.label)
        assertEquals(AppIconMode.MONOCHROME, AppIconMode.parseLegacy("MONOCHROME_NATIVE"))
        assertEquals(AppIconMode.MONOCHROME, AppIconMode.parseLegacy("MONOCHROME_FORCED"))
    }

    @Test
    fun v4RegressionGuardsForCalculatorAiAndWeatherL10n() {
        // Near-zero values must format as "0", never "" or "-"
        assertEquals("0", SmartSearch.evaluateCalculator("1/10000000"))
        assertEquals("0", SmartSearch.evaluateCalculator("-1/10000000"))
        assertEquals("0", SmartSearch.evaluateCalculator("0.0000001 - 0.0000001"))

        // Deeply nested parentheses and oversized expressions are safely rejected
        val deep = "(".repeat(20) + "1+1" + ")".repeat(20)
        assertNull(SmartSearch.evaluateCalculator(deep))
        assertNull(SmartSearch.evaluateCalculator("1+".repeat(70) + "1"))

        // AiClient.extractChatContent handles null and multipart array content without returning "null"
        val nullContent = JSONObject("""{"choices":[{"message":{"content":null}}]}""")
        assertEquals("", AiClient.extractChatContent(nullContent))

        val arrayContent = JSONObject("""{"choices":[{"message":{"content":[{"type":"text","text":"Привет "},{"type":"text","text":"мир"}]}}]}""")
        assertEquals("Привет мир", AiClient.extractChatContent(arrayContent))

        val stringContent = JSONObject("""{"choices":[{"message":{"content":"  ok  "}}]}""")
        assertEquals("ok", AiClient.extractChatContent(stringContent))

        // Weather WMO description follows active L10n language
        L10n.apply(AppLanguage.EN)
        assertEquals("rain", WeatherRepository.describeWmo(61))
        assertEquals("clear", WeatherRepository.describeWmo(0))
        L10n.apply(AppLanguage.RU)
        assertEquals("дождь", WeatherRepository.describeWmo(61))
    }

    @Test
    fun v5NewWidgetKindsAndModulesRoundTripInJsonAndBackup() {
        val v5Kinds = listOf(
            WidgetKind.CALENDAR_GRID,
            WidgetKind.SCREEN_TIME,
            WidgetKind.CHECKLIST,
            WidgetKind.MUSIC_HUB,
            WidgetKind.GALLERY,
            WidgetKind.CALENDAR,
            WidgetKind.NOTES_HUB
        )
        val widgets = v5Kinds.mapIndexed { idx, kind ->
            WidgetItem(
                id = "v5_$idx",
                title = kind.label,
                placement = if (idx < 3) WidgetPlacement.MINI else WidgetPlacement.FULLSCREEN,
                kind = kind,
                body = if (kind == WidgetKind.CHECKLIST) "[x] done\n[ ] todo" else ""
            )
        }
        widgets.forEach { w ->
            assertEquals(w, WidgetItem.fromJson(w.toJson()))
        }
        val json = LauncherStore.serializeBackup(
            appearance = AppearanceConfig(),
            mode = ContextMode.AUTO,
            pinned = emptyList(),
            aliases = emptyMap(),
            hidden = emptySet(),
            scrimAlpha = 0.28f,
            widgets = widgets
        )
        val parsed = LauncherStore.parseBackup(json).getOrThrow()
        assertEquals(widgets, parsed.widgets)
        assertEquals(WidgetKind.HTML_CUSTOM, WidgetKind.entries.last())
    }
}
