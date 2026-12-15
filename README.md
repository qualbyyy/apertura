# Apertura

Минималистичный полноэкранный Android-лаунчер на нативном Kotlin + XML Views с фокусом на кастомные виджеты и BYOK AI.

## Возможности
- **Фуллскрин по умолчанию**: статус-бар и навигация скрыты (`WindowInsetsControllerCompat`).
- **Главный экран**: сверху до 4 мини-виджетов (сетка 2×2), снизу — список закреплённых приложений. Свайп вверх открывает выдвижной список всех приложений с мгновенным поиском.
- **Карусель полноэкранных виджетов**: горизонтальные экраны с плавной пружинной и глубинной анимацией.
- **Контекстные режимы**: `Авто` (по времени суток), `Утро`, `Фокус`, `Ночь` — каждый виджет можно привязать к нужным режимам.
- **BYOK AI-экран + генератор виджетов**: подключаешь свой API-ключ (OpenRouter, OpenAI, Gemini OpenAI-compat, Ollama; ключ шифруется через Android Keystore AES-256-GCM) и либо общаешься, либо генерируешь новые HTML/CSS/JS виджеты по описанию.

## JS API для программистов (`window.DRD`)
Любой кастомный HTML/CSS/JS виджет (мини или полноэкранный) имеет доступ к нативному мосту:

```js
const bat = JSON.parse(DRD.getBattery()); // { level: 84, charging: false }
const mode = DRD.getMode();               // "MORNING" | "FOCUS" | "NIGHT"
const apps = JSON.parse(DRD.getApps());   // [{ label, packageName }]
DRD.launchApp("com.android.chrome");
DRD.setStorage("counter", "42");
const val = DRD.getStorage("counter");

window.onAi = (text, err) => console.log(text || err);
DRD.askAI("Дай короткую мысль на день", "onAi"); // API-ключ остаётся в Kotlin
```

## Сборка
```zsh
gradle assembleDebug --no-daemon
```
Или через GitHub Actions (`.github/workflows/build.yml`) — артефакт `drdlauncher-debug-apk`.
