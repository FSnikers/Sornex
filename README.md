<div align="center">

# Sornex — Phone AI Agent

**ИИ-агент для телефона, SSH-серверов, заметок и файлов · AI assistant for your phone, SSH servers, notes, and files**

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compile SDK](https://img.shields.io/badge/compileSdk-36-4D6BFE)](#)
[![Version](https://img.shields.io/badge/version-2.6-4D6BFE)](#)
[![License](https://img.shields.io/badge/license-not%20set-lightgrey)](#license)

[🇷🇺 Русский](#русский) · [🇬🇧 English](#english)

<img src="play-store/feature-graphic-en.png" alt="Sornex feature graphic" width="720">

</div>

---

## Русский

**Sornex** помогает решать задачи на телефоне и подключённых серверах через привычный чат. Вы сами выбираете модель и подключаете свой API-ключ или совместимый сервис. Приложение бесплатное, без рекламы, встроенных покупок и телеметрии.

### Скриншоты

<p align="center">
  <img src="play-store/screenshots/01-chat-ru.png" width="24%" alt="Чат">
  <img src="play-store/screenshots/02-notes-ru.png" width="24%" alt="Заметки">
  <img src="play-store/screenshots/03-note-to-chat-ru.png" width="24%" alt="Заметка в чат">
  <img src="play-store/screenshots/04-settings-ru.png" width="24%" alt="Настройки">
</p>

### Возможности

- **Чат с ИИ-агентом** — Markdown, вложения до 4 файлов, копирование, редактирование и повтор, остановка работы агента.
- **Свой провайдер и модель** — OpenRouter, OpenAI, OpenCode (Console/Go), DeepSeek, Kimi, Claude, Gemini, Groq, Mistral, xAI, ACP-мост и произвольный совместимый сервер. Автозагрузка моделей и фильтр бесплатных.
- **SSH и локальный shell** — профили серверов, выполнение команд, SFTP, проверка состояния Linux, сервисов и контейнеров.
- **Заметки** — создание, поиск, редактирование и вставка заметки прямо в черновик чата.
- **Файлы** — агент создаёт файлы; их можно просмотреть и отправить (FileProvider).
- **MCP-инструменты** — Streamable HTTP JSON-RPC, кэш схем, поддержка сессий и пагинации.
- **Управление экраном** (debug) — чтение UI, тапы, свайпы, ввод и скриншоты через AccessibilityService.
- **Плавающий помощник** — чат поверх других приложений, меню, переключение модели, изменение размера.
- **Навыки и язык** — встроенные и свои инструкции для агента; интерфейс и ответы на русском или английском.

### Технологии

Kotlin · Jetpack Compose · Material 3 · Coroutines · OkHttp · JSch (SSH/SFTP) · EncryptedSharedPreferences

`minSdk 26` · `targetSdk 36` · AGP 8.10.1 · Gradle 8.13 · JDK 17+

### Сборка

```powershell
cd PhoneAiAgent
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
python tools\check_encoding.py
```

APK: `app\build\outputs\apk\debug\app-debug.apk`

Установка на подключённое устройство:

```powershell
adb devices -l
adb -s <serial> install -r app\build\outputs\apk\debug\app-debug.apk
```

Или запустите `build-and-install-phone.bat` — он соберёт, установит (с сохранением данных) и откроет приложение.

Релизный AAB:

```powershell
build-play-bundle.bat   # тесты + lint + проверка манифеста + подпись
```

Подробности — в [`play-store/RELEASE.md`](play-store/RELEASE.md) и [`AGENTS.md`](AGENTS.md).

### Структура проекта

```text
app/src/main/java/dev/phoneagent/
  MainActivity.kt        навигация, вкладки, настройки
  MainViewModel.kt       состояние приложения, сессии, заметки, агент
  data/                  модели, настройки, сессии, заметки, вложения, MCP
  net/                   OpenAI, Anthropic, MCP-клиенты, discovery моделей
  agent/                 цикл инструментов агента и промпт
  tools/                 реестр инструментов (файлы, shell, SSH, экран, MCP)
  ssh/                   SSH/SFTP и локальный shell
  accessibility/         опциональный сервис управления экраном
  overlay/               плавающий помощник
  ui/                    Compose-экраны, тема, локализация
acp-bridge/              мост ACP → OpenAI-совместимый API
server/                  сайт и API (не используется бесплатным APK)
play-store/              листинг, политика конфиденциальности, релиз-чеклист
tools/                   проверки кодировки и манифеста
```

### Безопасность и приватность

- API-ключи, токены, пароли и заголовки MCP хранятся в `EncryptedSharedPreferences`.
- Резервное копирование отключено; чаты, файлы и скриншоты остаются в приватном хранилище приложения.
- Сообщения и вложения отправляются **напрямую** выбранному провайдеру.
- MCP и экранные инструменты выполняют реальные действия — включайте только доверенные серверы и следите за предупреждениями.
- Release-сборка для Google Play не содержит AccessibilityService, экранных инструментов и открытого HTTP-трафика.

Полная политика: [`play-store/privacy-policy.html`](play-store/privacy-policy.html).

### Вклад

Issues и pull requests приветствуются. Перед отправкой PR запустите тесты, lint и `python tools\check_encoding.py`.

### Контакты

- Telegram: [@FSnickers](https://t.me/FSnickers)
- Email: vladislaugood@gmail.com

---

## English

**Sornex** helps you work on your phone and connected servers through a familiar chat. You choose the model and connect your own API key or compatible service. The app is free: no ads, in-app purchases, or telemetry.

### Screenshots

<p align="center">
  <img src="play-store/screenshots/01-chat-en.png" width="24%" alt="Chat">
  <img src="play-store/screenshots/02-notes-en.png" width="24%" alt="Notes">
  <img src="play-store/screenshots/03-note-to-chat-en.png" width="24%" alt="Note to chat">
  <img src="play-store/screenshots/04-settings-en.png" width="24%" alt="Settings">
</p>

### Features

- **AI agent chat** — Markdown, up to 4 attachments, copy/edit/retry, and stopping a running agent.
- **Your provider and model** — OpenRouter, OpenAI, OpenCode (Console/Go), DeepSeek, Kimi, Claude, Gemini, Groq, Mistral, xAI, ACP bridge, and any compatible custom server. Auto model discovery and a free-only filter.
- **SSH and local shell** — server profiles, command execution, SFTP, and host/service/container diagnostics.
- **Notes** — create, search, edit, and insert a note straight into the chat draft.
- **Files** — the agent creates files you can open and share (FileProvider).
- **MCP tools** — Streamable HTTP JSON-RPC, cached schemas, session and pagination support.
- **Screen control** (debug) — read UI, taps, swipes, input, and screenshots via AccessibilityService.
- **Floating assistant** — chat over other apps, menu, model switching, and resizing.
- **Skills and language** — built-in and custom agent instructions; UI and replies in Russian or English.

### Tech stack

Kotlin · Jetpack Compose · Material 3 · Coroutines · OkHttp · JSch (SSH/SFTP) · EncryptedSharedPreferences

`minSdk 26` · `targetSdk 36` · AGP 8.10.1 · Gradle 8.13 · JDK 17+

### Build

```powershell
cd PhoneAiAgent
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
python tools\check_encoding.py
```

APK: `app\build\outputs\apk\debug\app-debug.apk`

Install on a connected device:

```powershell
adb devices -l
adb -s <serial> install -r app\build\outputs\apk\debug\app-debug.apk
```

Or run `build-and-install-phone.bat` to build, install (keeping data), and launch the app.

Signed release AAB:

```powershell
build-play-bundle.bat   # tests + lint + manifest check + signing
```

See [`play-store/RELEASE.md`](play-store/RELEASE.md) and [`AGENTS.md`](AGENTS.md) for details.

### Project layout

```text
app/src/main/java/dev/phoneagent/
  MainActivity.kt        navigation, tabs, settings
  MainViewModel.kt       app state, sessions, notes, agent
  data/                  models, settings, chats, notes, attachments, MCP
  net/                   OpenAI, Anthropic, MCP clients, model discovery
  agent/                 agent tool loop and prompt
  tools/                 tool registry (files, shell, SSH, screen, MCP)
  ssh/                   SSH/SFTP and local shell
  accessibility/         optional screen-control service
  overlay/               floating assistant
  ui/                    Compose screens, theme, localization
acp-bridge/              ACP → OpenAI-compatible bridge
server/                  website and API (not used by the free APK)
play-store/              listing, privacy policy, release checklist
tools/                   encoding and manifest checks
```

### Security and privacy

- API keys, tokens, passwords, and MCP headers live in `EncryptedSharedPreferences`.
- Backups are disabled; chats, files, and screenshots stay in the app's private storage.
- Messages and attachments are sent **directly** to the provider you choose.
- MCP and screen tools perform real actions — enable only trusted servers and heed the warnings.
- The Google Play release build has no AccessibilityService, screen tools, or cleartext HTTP.

Full policy: [`play-store/privacy-policy.html`](play-store/privacy-policy.html).

### Contributing

Issues and pull requests are welcome. Before opening a PR, run the tests, lint, and `python tools\check_encoding.py`.

### Contact

- Telegram: [@FSnickers](https://t.me/FSnickers)
- Email: vladislaugood@gmail.com

---

## License

No license has been set for this repository. Until one is added, all rights are reserved by default. / Лицензия не задана; до её добавления все права сохранены по умолчанию.
