# AGENTS.md

Practical guide for developing, testing and shipping the Android AI-agent app.
Keep this file updated when architecture, commands or UX conventions change.

## Project

- Root: `C:\Users\uvev1\RiderProjects\ConsoleApp1\PhoneAiAgent`
- Package/application id: `dev.phoneagent`
- Entry activity: `dev.phoneagent/.MainActivity`
- Kotlin + Jetpack Compose + Material 3, `minSdk 26`, `compileSdk`/`targetSdk 36`
- Current version label: `2.6` (`versionCode` 26); launcher name: Sornex.
- App language: system, Russian, or English. The selection changes the interface and agent reply language. Default agent system prompt: technical English.
- First Google Play release is free: no ads, in-app purchases, Pro screen, billing SDK, analytics SDK, or calls to the developer-hosted server. User-configured AI, SSH, MCP, and ACP bridge connections still make network requests when used.
- The signed `release` AAB for Google Play has no AccessibilityService, screen tools, or cleartext AI/MCP traffic. `debug` APKs retain screen control and local HTTP for direct installation and development. `playPreview` is a debug-signed, non-debuggable Play-mode APK used only for visual QA; it shares the debug package/signature and can be reinstalled over the debug APK.

## Quick build loop

Use PowerShell from the project root. The Gradle daemon is faster for iterative work; do not add
`--no-daemon` unless diagnosing a stale daemon.

```powershell
cd C:\Users\uvev1\RiderProjects\ConsoleApp1\PhoneAiAgent
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
python tools\check_encoding.py
.\gradlew.bat :app:bundleRelease
```

APK: `app\build\outputs\apk\debug\app-debug.apk`

- First build downloads dependencies; subsequent builds are incremental.
- Use `.\gradlew.bat :app:clean :app:assembleDebug` only when cache/build state is broken.
- A local upload keystore and git-ignored `keystore.properties` sign the release AAB.
- Run `build-play-bundle.bat` for the signed release bundle; it runs unit tests, lint, and `tools/check_play_manifest.py`. See `play-store/RELEASE.md`.
- Release output is `app/build/outputs/bundle/release/app-release.aab`; verify it with
  `jarsigner -verify app/build/outputs/bundle/release/app-release.aab`. A self-signed upload
  certificate need not have a public CA chain; strict PKIX validation can warn about that.
- Do not publish or upload to a Play track until the listing, public policy URL, declarations, and release checks in `play-store/RELEASE.md` are complete.
- Android SDK path is in `local.properties` (git-ignored; do not commit it).
- The build expects the SDK platform for API 36, AGP 8.10.1, and JDK 17+.

## Devices and install

Always discover serials first; the phone serial can change and the cable may disconnect.
For a one-click build and phone update, run `build-and-install-phone.bat` from the project root
or double-click it. It selects the single authorized non-emulator device, runs `assembleDebug`,
installs with `adb install -r` (preserving app data), and opens the app. When multiple phones are
connected, pass the desired serial as the first argument. Set `PHONE_AGENT_NO_PAUSE=1` for scripts.

```powershell
adb devices -l
adb -s emulator-5554 install -r app\build\outputs\apk\debug\app-debug.apk
adb -s RFCX2184XWT install -r app\build\outputs\apk\debug\app-debug.apk
```

Launch and inspect:

```powershell
adb -s emulator-5554 shell am force-stop dev.phoneagent
adb -s emulator-5554 shell am start -n dev.phoneagent/.MainActivity
adb -s emulator-5554 shell pidof dev.phoneagent
adb -s emulator-5554 logcat -d -t 500 | Select-String "FATAL EXCEPTION"
```

- Emulator serial in this environment: `emulator-5554`.
- Phone in this environment: `SM-S9210`, serial `RFCX2184XWT` (may disappear).
- Cold start can take 8–15 seconds. Wait before UI automation; taps during the splash are lost.
- `am start -W` may time out on a slow emulator; prefer `am start` + `Start-Sleep`.
- After APK install/update, Accessibility may need re-enabling. If the overlay was enabled and its
  permission remains granted, launching the app restarts its foreground service.

## UI automation shortcuts

Dump the UI and pull it:

```powershell
adb -s emulator-5554 shell uiautomator dump /sdcard/ui.xml
adb -s emulator-5554 pull /sdcard/ui.xml $env:TEMP\ui.xml
```

Interact:

```powershell
adb -s emulator-5554 shell input tap 540 1200
adb -s emulator-5554 shell input text 'hello%sworld'   # %s = space; ASCII is reliable
adb -s emulator-5554 shell input keyevent 4             # BACK (can exit the app; prefer force-stop)
adb -s emulator-5554 shell input swipe 540 1800 540 600 500
adb -s emulator-5554 shell screencap -p /sdcard/pa.png
adb -s emulator-5554 pull /sdcard/pa.png $env:TEMP\pa.png
```

- `input text` with Cyrillic is unreliable. Use ASCII names for automated tests.
- Screen sizes: emulator `1080x2400`, phone `1080x2340`.
- Bottom navigation has 4 tabs: Chat, Notes, Models, Settings. In Chat, swipe right to open the chat drawer and swipe left to open Notes. Close the drawer by swiping left, tapping outside it, or pressing Back. Horizontal swipes switch the other main tabs; the selected bottom item follows the pager's target page during a swipe. Servers and MCP open from Settings.
- The chat header lives inside pager page 0 so it slides with the chat instead of appearing after tab settlement. Settings subpages alone use the Scaffold top bar; Notes and Models own their in-page headers.
- When the keyboard/IME is visible, the bottom navigation is hidden by design. If automation gets
  stuck, force-stop and relaunch the app to reset IME/nav state.
- Use uiautomator bounds rather than hard-coded coordinates for dialogs; content shifts with keyboard.

## Architecture map

```text
app/src/main/java/dev/phoneagent/
  MainActivity.kt                 scaffold, 4 tabs, settings pages, drawer, IME handling, session reload
  MainViewModel.kt                app state, sessions, notes, providers/models, MCP servers, agent jobs
  data/
    Models.kt                     provider/model/SSH/message models, presets, default prompt
    SettingsStore.kt              encrypted prefs, provider/model/SSH/MCP persistence, migrations
    ChatSession.kt                ChatEntry persistence + ChatStore (filesDir/chats)
    NoteStore.kt                   notes persistence (filesDir/notes.json)
    ChatAttachment.kt             imported text/image attachments (filesDir/attachments)
    AppLocale.kt                  app language preference and Activity locale wrapper
    McpModels.kt                  MCP server/tool configuration
    ChatEntry.kt                  UI message entries
  net/
    ProviderApi.kt                models discovery + free/chat filters
    OpenAiClient.kt               chat completions, tools, Console→Go fallback, output limits
    AnthropicClient.kt            native Claude Messages API + tool calls
    McpClient.kt                  Streamable HTTP MCP JSON-RPC client
  agent/
    AgentEngine.kt                tool loop, history trimming, adaptive stop/no-progress guard
  tools/
    ToolRegistry.kt               all agent tools: profiles, files, shell, phone, screen, MCP routing
  ssh/
    SshRunner.kt                  JSch SSH/SFTP + local Android sh execution
  accessibility/
    ScreenAgentService.kt         opt-in screen text/taps/swipes/input/screenshot
  overlay/
    OverlayController.kt          overlay permission/state/start/stop
    OverlayAssistantService.kt    floating bubble + panel, menu, chats, models, resize
  ui/
    Theme.kt                      fixed blue palette, typography, shapes
    ChatScreen.kt                 chat, top bar, message menus, stop bar, input
    Markdown.kt                   built-in Markdown renderer (no external library)
    ModelPicker.kt                collapsible providers, search, free filter
    ModelsScreen.kt               provider cards/editor, model fetch
    ServersScreen.kt              SSH/local profile cards/editor/test
    McpScreen.kt                  MCP server cards/editor/tool refresh
    SettingsScreen.kt             overlay/screen cards, collapsed advanced limits/prompt
    UiText.kt                     Russian/English interface translations
    ChatDrawer.kt                 chat list, date groups, rename/archive/delete, active model card
    Common.kt                     provider avatars/colors/short model names
app/src/debug/res/xml/
  screen_accessibility.xml        direct-install debug AccessibilityService config
app/src/debug/AndroidManifest.xml direct-install screen service + local HTTP
  file_paths.xml                  FileProvider (generated/cache)
app/src/main/AndroidManifest.xml  permissions, services, FileProvider, queries
tools/check_encoding.py           UTF-8/mojibake guard
tools/check_play_manifest.py      release/debug permission and cleartext guard
acp-bridge/                      optional local ACP-to-OpenAI-compatible bridge for trusted hosts
server/                          live website and dormant entitlement API; not used by the free APK
play-store/                      listing, privacy policy, graphics, release checklist
```

The website/API runs in Proxmox CT 215 at `http://10.10.10.215:5080`; Nginx Proxy Manager
publishes `https://sornex.we4.online`. The free app policy is `/app-privacy.html`; the Android
app does not call this backend. Port and deployment instructions are in `server/deploy/README.md`.

## Where to change what

- **Add a provider preset**: `ProviderType` + `PROVIDER_PRESETS` in `data/Models.kt`; update
  `ProviderApi.isChatModel`/free detection if needed; `ModelsScreen` consumes the preset list.
- **Change provider endpoints**: `PROVIDER_PRESETS`; OpenCode Console/Go fallback is in `OpenAiClient`.
- **Add/change the default system prompt**: `DEFAULT_SYSTEM_PROMPT` in `data/Models.kt`.
  If replacing the default, update the legacy-default detection in `SettingsStore.loadSettings()`.
- **Add a normal agent tool**: schema in `ToolRegistry.definitions()`, handler in `execute()`, mention
  it in the prompt. Return a readable string; truncate long output.
- **Add a screen tool**: `ScreenAgentService` method + `ToolRegistry` schema/handler + prompt.
- **Add an MCP feature**: `McpModels.kt`, `SettingsStore` (`mcp_servers`), `McpClient`, `McpScreen`,
  and MCP routing in `ToolRegistry`.
- **Add a chat action**: `ChatScreen.kt` + `ChatEntry`/`ChatStore` if persistence is needed.
- **Add a setting**: `AppSettings` + `SettingsStore` load/save + `MainViewModel` + `SettingsScreen`
  (put secondary knobs in the collapsed "Дополнительно" section).
- **Add a tab**: `MainActivity.kt` (titles, bottom nav, content switch) and the new screen.
- **Change visual language**: `ui/Theme.kt`, `values/themes.xml`, `values-night/themes.xml`, app icon. The launcher icon is vector-backed by `drawable/ic_launcher_foreground.xml` and `drawable/ic_launcher_monochrome.xml`; its master is `design/sornex-nexus-icon.svg`.
- **Change SSH/local execution**: `SshRunner.execute`/`executeLocal`; SFTP is in the same file.
- **Change overlay UI/menu**: `OverlayAssistantService` (classic Android views, not Compose).
- **Change file sharing**: `FileProvider` authority `${applicationId}.fileprovider`, paths in
  `res/xml/file_paths.xml`, helpers in `ToolRegistry`.

## Defaults and data

- Agent steps: default **50**, allowed **1–1000** (`AppSettings.maxSteps`).
- Response tokens: default **2048**; `0` means omit `max_tokens`.
- Temperature: default **0.7** (0.0–1.5).
- Context: default **60** API messages, allowed 10–200; trimmed at user-message boundaries.
- Providers: OpenRouter, OpenAI, OpenCode Console, OpenCode Go, DeepSeek API, Kimi, Claude,
  Gemini, Groq, Mistral, xAI, ACP bridge, Custom.
- OpenCode Console: `https://opencode.ai/inference/openai/v1`, models `/inference/v1/models`.
- OpenCode Go: `https://opencode.ai/inference/go/openai/v1`, models `/inference/go/v1/models`.
- If Console returns 402/403/insufficient funds/free-tier, `OpenAiClient` retries via Go with the same
  key/model. Free OpenCode models may still only work inside the OpenCode client.
- Chat sessions: `filesDir/chats/<uuid>.json`; generated files: `filesDir/generated/`;
  screenshots: `cacheDir/screenshots/`. Credentials use encrypted preferences when available,
  with a private-preferences fallback if Android's secure store cannot initialize.
- MCP tool names: `mcp_<first-8-of-server-id>_<sanitized-remote-name>` (max 60 chars).
- MCP transport: Streamable HTTP JSON-RPC. SSE-only servers need an HTTP gateway.
- Tabs: 0 Chat, 1 Notes, 2 Models, 3 Settings. Settings contains Servers and MCP pages.
- Default system prompt is technical English; UI language follows the selected app language.
- The free Play build has no monetization code path. Keep `server/` and any future payment work out
  of the Android artifact until the user explicitly decides to ship a paid version.

## Providers and models

- Models are fetched from each provider's `modelsUrl`; custom providers use `modelsUrlForBase`.
- Only enabled/chat-compatible models are listed. OpenCode is limited to its chat-completions subset.
- Free detection: `-free`/`:free` IDs; OpenRouter also checks `pricing.prompt == 0`.
- Provider setup auto-loads models; manual model fallback exists for custom servers without `/models`.
- Claude uses `AnthropicClient`; the other API presets use compatible endpoints in `OpenAiClient`.
- ACP CLI agents run on the user's trusted computer through `acp-bridge/`, never in the app or the
  shared website CT. The bridge requires a bearer token and must not be exposed publicly.
- The model picker starts with the active provider expanded; search/free filter auto-expands matches.
- Chat and the overlay both read the selected provider/model from `SettingsStore`.

Test keys must never be committed. Use the running app or environment variables for manual API tests.

## MCP / skills

- Add servers in **Settings → MCP**: name, Streamable HTTP endpoint, optional Bearer token, custom headers.
- Saving auto-refreshes tools; use "Обновить инструменты" after changing URL/token or server contents.
- Cached tools/schemas live in the encrypted MCP server config and are merged into the agent tool list.
- `ToolRegistry` routes `mcp_*` calls through `McpClient.callTool`.
- `McpClient` supports session id (`Mcp-Session-Id`), JSON and SSE response bodies, `nextCursor`
  pagination, text content extraction, and reports images/audio as placeholders.
- MCP servers are executable extensions: only enable trusted endpoints. Tokens/headers are encrypted.
- A local mock for emulator testing can be served from the host and reached at `http://10.0.2.2:<port>/mcp`.
- Prompt skills are separate from MCP tools. Built-in skills in `data/AgentSkill.kt` cover server diagnostics,
  code/files, and phone navigation; users can toggle/edit them or add custom methods under Settings → Skills.
  Enabled skills are persisted in encrypted settings and appended to the agent prompt, but grant no new tools.

## Agent and tools

- `AgentEngine` builds the effective system prompt with enabled skills, live screen context, and the selected
  response language via `agent/AgentPrompt.kt`, then trims history, runs the tool loop, and appends tool results.
- The stored previous default system prompt is migrated to the new technical default by fingerprint; a custom
  prompt remains untouched. The visible language setting is app-wide (`AppLocale`); agent output follows it.
- Safety cap from `settings.maxSteps`; no-progress guard stops on the third identical tool call and
  after four consecutive tool errors.
- Tools include profile CRUD (`server_add/update/delete/test/exec`), SSH/SFTP, local `phone_shell`,
  generated files (`phone_write_file/read_file/list_files/share_file`), phone intents, screen tools,
  and MCP tools.
- Cancellation: `MainViewModel.stop()` cancels the job, immediately clears running state and closes pending tool cards. OpenAI/OkHttp calls cancel via callbacks;
  shell/SSH/SFTP use `runInterruptible`. `ToolRegistry` must rethrow `CancellationException` instead
  of turning it into a tool error.
- Add tools with concise descriptions; the model relies on them for routing.

## Chat sessions

- `ChatStore` persists UI entries + API history per session under `filesDir/chats`.
- `MainViewModel` keeps the current `chat` and `apiHistory`; switching chats cancels running work and
  bound-session checks prevent old events from leaking into the new chat.
- Titles auto-generate from the first user message; the drawer supports rename/archive/delete through a compact row menu (tap ⋮ or long-press).
- Chat can import up to four files. Text is included in the prompt; JPG/PNG/WebP images use
  OpenAI-compatible `image_url` content parts. Other files are kept in app storage and their paths
  are passed to the agent for inspection with phone tools. Generated files appear as open/share cards.
- Writes are serialized on a single IO dispatcher. Keep that invariant.
- Sessions reload on `ON_RESUME` so chats created by the overlay appear after returning to the app.
  Preserve an active chat that has not reached disk yet, especially when returning from the file picker.
- Do not clear user history without explicit intent.

## Screen access

- Opt-in AccessibilityService: `ScreenAgentService`, config `res/xml/screen_accessibility.xml`.
- Tools: `screen_read`, `screen_click_text`, `screen_tap`, `screen_swipe`, `screen_type`,
  `screen_global`, `screen_screenshot`.
- `screen_read` returns visible text/editable/clickable nodes with bounds; password fields are masked.
- `foregroundRoot()` prefers the non-app application window, so the overlay can see the app behind it.
- Screenshots are saved under `cacheDir/screenshots`; they are not analyzed as images by the model.
- The overlay attaches a live screen snapshot to the system prompt (transient, not stored in history).
- Keep the warning: never interact with password, payment or sensitive screens.

Enable Accessibility for automated testing on the emulator:

```powershell
adb -s emulator-5554 shell settings put secure enabled_accessibility_services dev.phoneagent/dev.phoneagent.accessibility.ScreenAgentService
adb -s emulator-5554 shell settings put secure accessibility_enabled 1
```

Reinstalling the APK may reset this; use the Settings card to verify/enable again.

## Overlay

- Requires `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE_SPECIAL_USE`, ideally `POST_NOTIFICATIONS`.
- Start/stop from the Settings switch; the service is not exported and should not be started by other apps.
- Panel header popup menu: model switcher, saved chats, new dialog, hide/show controls, stop running command,
  close assistant. Long-press the bubble for a small open/turn-off menu. Drag the left or bottom edge to resize width or height; the lower-left corner resizes
  both. The size is saved for the next service start.
- The send button turns into a stop button while a command runs; cancellation uses the same engine.
- Overlay chats are persisted via `ChatStore`; the app reloads session metadata on resume.
- The service uses classic Android views; keep it independent from Compose.
- Test on emulator: grant draw-over-apps, toggle the switch, tap the bubble, open `⋯`.

## Security

- `EncryptedSharedPreferences` normally stores API keys, tokens, SSH passwords/keys and MCP headers;
  current fallback uses private SharedPreferences when device encryption cannot initialize.
- Backups are disabled. Chat JSON, generated files and screenshots stay app-private.
- Do not log or echo secrets. Do not put real keys in source, AGENTS.md, tests or screenshots.
- MCP tools and screen tools can perform real actions; keep warnings and prompt confirmation rules.
- AccessibilityService uses the system-only `BIND_ACCESSIBILITY_SERVICE` permission; do not weaken it.
- File sharing uses FileProvider with read-only URI grants.

## Encoding rules (important)

Source files are UTF-8 and contain Cyrillic. Windows PowerShell 5.1 can silently write CP1251 bytes,
which render as `?` or mojibake in the APK and break Cyrillic matching.

- Prefer the editor/edit tools or Python with explicit `encoding="utf-8"` (no BOM).
- Do NOT rewrite source files with PowerShell `Get-Content`/`Set-Content` or
  `[IO.File]::WriteAllText` when they contain Cyrillic.
- Run the guard before shipping:

```powershell
python tools\check_encoding.py
```

It fails on invalid UTF-8, U+FFFD, or CP1251-mojibake candidates. Models/provider descriptions and
MCP strings are frequent victims; verify them in the UI after a build.

## Smoke-test checklist

1. `assembleDebug`, `lintDebug`, `python tools\check_encoding.py` pass.
2. Fresh install → provider add → models auto-fetch → free filter → model switch.
3. Chat: Markdown, copy/whole-chat copy, repeat/edit, stop bar.
4. Chat list: new, rename, archive, delete; force-stop and verify persistence.
5. Notes: create/edit/search/delete, insert into editable main-chat and overlay drafts, restart and verify persistence.
6. Settings: advanced collapsed by default; steps default 50; save/restart limits.
7. Interrupt: `server_exec` with `sleep 30`, tap Stop; no orphan process.
8. Profiles: add local shell, test `getprop`, add/update/delete via agent tools.
9. Files: agent writes `agent_test.md`; read/share works.
10. MCP: add Streamable HTTP endpoint → tools load → agent calls an `mcp_*` tool.
11. Screen: review disclosure, enable Accessibility → `screen_read` returns UI → tap/type works.
12. Overlay: toggle, bubble, menu model/chat/notes/width/hide/stop/close.
13. OpenCode Console with a Go key: 402 falls back to Go and returns a response.
14. Provider dialog and MCP header Cyrillic render correctly.
15. Free release: Settings has no Pro/purchase entry; merged manifest and dependency tree contain
    no Billing or mobile ad SDK; app makes no request to the Sornex backend on startup.
16. Signed AAB builds, and an install from a Play testing track is checked on a real device.

## Common pitfalls

- Splash/cold start: wait before tapping; use `dumpsys activity` or `pidof` to confirm.
- IME hides bottom navigation; force-stop/relaunch instead of pressing Back blindly.
- APK update may disable Accessibility/overlay; re-enable permissions.
- MCP needs Streamable HTTP; an SSE-only URL will fail. Use `10.0.2.2` from the emulator.
- Provider model fetch can take a few seconds; don't tap Save repeatedly.
- `runInterruptible` is required around blocking shell/SSH/SFTP; never swallow `CancellationException`.
- ChatStore writes are serialized; avoid adding concurrent writers.
- Don't add web-session/cookie/token extraction for third-party services.
- PowerShell encoding corruption is silent in the build; always run the encoding guard.

## Design rules (anti-slop)

- Fixed blue palette (`#4D6BFE`), light/dark, no dynamic color.
- Consistent 16–22 dp card radii; compact but breathable spacing; one clear primary action per screen.
- Progressive disclosure: secondary/destructive settings behind "Дополнительно" or menus.
- Avoid gratuitous gradients, neon colors, emoji decoration, oversized headings and empty hero space.
- Use one component language: same cards, chips, avatars and section headers across Chat/Models/Servers/MCP.
- Keep top bar titles distinct from in-content section labels (no duplicated "MCP / MCP-серверы").
- Chat keeps the assistant content primary; tool cards stay compact and collapsible.
- The chat header is one row with a direct new-chat button. The empty state has welcome text and three
  task shortcuts. The composer holds attachments, a model chip below the text field, and send/stop.
  While running, the inline activity bubble stays; there is no separate "Агент работает" banner.
- Keep screen headers compact. Put secondary edit, refresh, delete and chat actions in overflow menus;
  leave the main screen action visible.
- Provider and MCP cards show status and counts first. Open the model picker or expand tool details
  only when the user asks for them.
- Keep safety warnings visible in brief form; let users expand the explanation without hiding the warning.
- The overlay uses a solid primary header, not decorative gradients.

## Known limitations

- MCP: Streamable HTTP only; stdio servers require a bridge; SSE-only servers may need a gateway.
- Screen vision is accessibility text; screenshots are saved but not sent as image tokens.
- Local shell runs as the app UID, not root.
- OpenCode free models may be restricted to the OpenCode client; Go entitlement/fallback is required.
- DeepSeek Web was removed; DeepSeek API only (official key).
- SSH/local shell/SFTP only; no RDP/VNC clients.
- Play Console account setup, public privacy-policy URL, declarations, screenshots, and review are not automated.
- Publishing requires the public developer identity, stable HTTPS privacy URL, Data safety answers,
  verification that the Play build has no AccessibilityService, and a `specialUse` foreground-service
  declaration. See `play-store/RELEASE.md`.

## Useful ADB data commands

```powershell
adb -s emulator-5554 shell run-as dev.phoneagent ls files/chats
adb -s emulator-5554 shell run-as dev.phoneagent cat files/chats/<id>.json
adb -s emulator-5554 shell run-as dev.phoneagent ls files/generated
adb -s emulator-5554 shell run-as dev.phoneagent ls cache/screenshots
adb -s emulator-5554 shell pm clear dev.phoneagent   # destructive: wipes settings, chats, files
```

Encrypted preferences cannot be read with `cat`; inspect via the app UI instead. Never print secrets.
