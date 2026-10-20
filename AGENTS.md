# AGENTS.md

## Project

Native Android AI-agent app for controlling saved SSH servers and the phone itself.
Stack: Kotlin, Jetpack Compose, Material 3, OkHttp, JSch, coroutines.
`minSdk 26`, `compileSdk`/`targetSdk 35`, application id `dev.phoneagent`.
UI language is Russian; the default agent system prompt is technical English.

## Build and test

Gradle wrapper 8.13, JDK 17+ (Android Studio JBR or newer).

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:assembleDebug :app:lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

Install on a device:

```powershell
adb -s <serial> install -r app\build\outputs\apk\debug\app-debug.apk
adb -s <serial> shell am force-stop dev.phoneagent
adb -s <serial> shell am start -n dev.phoneagent/.MainActivity
```

The Android SDK path is in `local.properties` (git-ignored). Do not commit it.

## Architecture map

- `data/Models.kt` — provider/model/SSH/API message data classes, provider presets, default system prompt.
- `data/SettingsStore.kt` — encrypted preferences, provider/model persistence, legacy settings migration.
- `data/ChatSession.kt` — persistent chat sessions and `ChatStore` (JSON files in `filesDir/chats`).
- `net/ProviderApi.kt` — model discovery, free detection, chat-model filtering.
- `net/OpenAiClient.kt` — OpenAI-compatible chat completions, tool calls, OpenCode Console → Go fallback.
- `data/McpModels.kt` — MCP server/tool configuration.
- `net/McpClient.kt` — Streamable HTTP MCP client (initialize, tools/list, tools/call).
- `ui/McpScreen.kt` — MCP server management UI.
- `agent/AgentEngine.kt` — tool-calling loop, history sanitization.
- `tools/ToolRegistry.kt` — connection, file, phone and screen tool definitions/execution.
- `ssh/SshRunner.kt` — JSch SSH/SFTP and local Android shell execution.
- `accessibility/ScreenAgentService.kt` — opt-in AccessibilityService for screen text, taps, swipes, input and screenshots.
- `MainViewModel.kt` — app state, chat sessions, model/provider selection, agent jobs.
- `ui/Theme.kt` — fixed DeepSeek-like palette, typography, shapes.
- `ui/ChatScreen.kt` — chat, top model chip, input bar.
- `ui/Markdown.kt` — built-in Markdown renderer (no external Markdown library).
- `ui/ModelPicker.kt` — collapsible provider groups, search, free filter.
- `ui/ModelsScreen.kt` — provider cards, add/edit dialog, model fetching.
- `ui/ServersScreen.kt` — SSH server CRUD and connection test.
- `ui/SettingsScreen.kt` — overlay/screen switches, security notes, collapsed advanced limits/prompt.
- `ui/ChatDrawer.kt` — chat list, date groups, rename/archive/delete, active model card.
- `overlay/OverlayController.kt`, `overlay/OverlayAssistantService.kt` — floating assistant.
- `MainActivity.kt` — scaffold, tabs, chat drawer, IME-aware bottom bar.

## Provider rules

Supported presets: OpenRouter, OpenAI, OpenCode Console, OpenCode Go, DeepSeek API, Custom.
Presets and endpoints live in `PROVIDER_PRESETS` in `data/Models.kt`.

- OpenCode Console: `https://opencode.ai/inference/openai/v1`, models `/inference/v1/models`.
- OpenCode Go: `https://opencode.ai/inference/go/openai/v1`, models `/inference/go/v1/models`.
- DeepSeek API: `https://api.deepseek.com`, models `/models`.
- OpenAI/OpenRouter use standard `/v1` and `/api/v1` paths.

Behaviour to preserve:

- API keys and SSH credentials stay encrypted; never hardcode or log secrets.
- Models are fetched from the provider's `modelsUrl`; provider setup supports a manual model ID fallback for custom servers.
- `ProviderApi.isChatModel` hides non-chat and unsupported families. OpenCode exposes only its chat-completions subset; free models end with `-free`.
- The model picker shows providers collapsed; active provider starts expanded. Search/free filters auto-expand results.
- If an OpenCode Console request returns 402/403/insufficient funds/free-tier, `OpenAiClient` retries the same request through OpenCode Go with the same key/model. Keep this fallback working for Go subscribers.
- Do not add web-session/cookie/token extraction from DeepSeek or other third-party apps. DeepSeek integration is API-key only; DeepSeek Web was removed.

## MCP / skills

- MCP servers are configured in `ui/McpScreen.kt` and persisted in `SettingsStore` (`mcp_servers`).
- Transport: Streamable HTTP JSON-RPC (`initialize` → `notifications/initialized` → `tools/list`/`tools/call`). Accept both JSON and SSE response bodies. Legacy SSE-only servers may need an HTTP gateway.
- Tool names are namespaced as `mcp_<first-8-of-server-id>_<sanitized-remote-name>` (max 60 chars). Cached tool schemas live in the server config; refresh on demand after edits.
- `ToolRegistry.definitions()` merges cached tools from enabled servers; `execute()` routes `mcp_*` calls through `McpClient.callTool`.
- `McpClient` handles Bearer tokens, custom `Key: Value` headers, session IDs (`Mcp-Session-Id`), pagination via `nextCursor`, and text content extraction. Images/audio are reported as placeholders.
- Do not auto-enable untrusted MCP servers. Keep the trust warning and encrypted token storage.

## Chat sessions

- `ChatStore` persists one JSON file per session in app-private storage (`filesDir/chats`).
- Each session stores UI entries (`ChatEntry`) and the API history (`ApiMessage`, including tool calls).
- `MainViewModel` keeps `chat` and `apiHistory` for the current session. When switching sessions while a job runs, the old job is cancelled and bound-session checks prevent events from leaking into the new chat.
- Chat titles: default `Новый чат`; auto-title from the first user message (44 chars). Rename/archive/delete are in the drawer long-press menu.
- Persistence writes are serialized through a single IO dispatcher. Keep it that way.
- Never clear a user's chat history without explicit intent.

## Connection profiles

- `SshServer` has `type`: `ssh` or `local`. Existing profiles without a type default to SSH.
- SSH profiles use JSch; local profiles execute `sh -c` with the app UID (no root).
- The agent can manage profiles through `server_add`, `server_update`, `server_delete`, `server_test` and run commands via `server_exec`.
- SFTP upload/download is available for SSH profiles; local files are restricted to the app sandbox (`filesDir`, `cacheDir`).
- Generated files go to `filesDir/generated`; sharing uses the `${applicationId}.fileprovider` FileProvider.
- The system prompt allows credential collection only when the user explicitly asks to add/update a profile; never echo secrets back.

## Agent and tools

- `AgentEngine` adds the system prompt per request, appends tool calls/results and uses `settings.maxSteps` as a safety cap (default 50, allowed 1–1000). The no-progress guard prevents runaway loops.
- Requests use `max_tokens` (when > 0), `temperature`, and a trimmed history limited by `settings.historyLimit` (trim only at user-message boundaries).
- Adaptive stop logic: the agent stops when the model returns no tool calls, on a duplicated tool call (third identical call), or after four consecutive tool errors. Keep history valid by adding synthetic tool results for skipped calls.
- Stop/cancel: `MainViewModel.stop()` cancels the job; OpenAI calls are cancellable via OkHttp, and shell/SSH/SFTP calls use `runInterruptible` so blocking processes are destroyed. Tool cancellation must rethrow `CancellationException` (see `ToolRegistry`).
- `ToolRegistry` returns human-readable strings (errors included) and truncates long output.
- Tools include: `list_servers`, `server_exec`, `server_add`, `server_update`, `server_delete`, `server_test`, `phone_shell`, `phone_write_file`, `phone_read_file`, `phone_list_files`, `phone_share_file`, `sftp_upload`, `sftp_download`, phone app/url/share/toast/device tools, and `screen_read`, `screen_click_text`, `screen_tap`, `screen_swipe`, `screen_type`, `screen_global`, `screen_screenshot`.
- Add a tool by:
  1. Adding a JSON schema in `definitions()`.
  2. Handling its name in `execute()`.
  3. Mentioning it in `DEFAULT_SYSTEM_PROMPT`.
- Destructive SSH commands must remain confirmation-gated by the prompt. Do not silently add auto-execution for destructive actions.
- Tool output is data; never present invented results as real.

## Screen access

- Screen automation is opt-in through Android Accessibility settings. The service is declared with `BIND_ACCESSIBILITY_SERVICE` and configured in `res/xml/screen_accessibility.xml`.
- `screen_read` returns visible text/editable elements; `screen_click_text`, `screen_tap`, `screen_swipe`, `screen_type`, `screen_global` and `screen_screenshot` act on the current screen.
- Screenshots are saved under `cacheDir/screenshots`; the agent can share them with `phone_share_file` but does not analyze image pixels. Use `screen_read` for textual context.
- The prompt must warn against password/payment screens. Keep the Settings warning visible.

## UI conventions

- Material 3, fixed palette (`#4D6BFE` primary), rounded 16–22 dp, light/dark support, no dynamic color.
- Assistant messages render through `MarkdownText` (headings, lists, quotes, tables, fenced code + copy, links). User messages are plain text.
- Both user and assistant text are selectable. Each message has a `⋯` menu: copy, and for user messages repeat/edit. The top bar copies the whole transcript.
- Keep the input attached above the keyboard. The bottom navigation hides when `WindowInsets.ime` is visible; do not add extra navigation-bar padding in the chat input.
- The chat drawer: date groups (`Сегодня`, `Вчера`, `Ранее`), previews, active model card, long-press actions.
- Settings keeps the main screen clean: limits and the technical prompt are inside a collapsed "Дополнительно" section. Max steps defaults to 50 (max 1000); tokens, temperature and history limits are configurable there.
- The chat shows an explicit "Остановить" bar while the agent runs; the input button also switches to stop. The overlay send button toggles to a stop button while a command is running.
- The overlay header has a "⋯" menu: model switcher, chats, new dialog, window width (300/340/420dp), hide/show controls, stop command, close assistant. Chats are persisted through `ChatStore`.
- In overlay mode, a live screen snapshot is attached to the system prompt; `ScreenAgentService` selects the non-app application window so it sees the app behind the overlay.
- Avoid duplicating model pickers; use the top chat chip and the drawer model card.
- Design language: restrained blue palette, no gratuitous gradients, consistent 16–22dp radii, clear hierarchy, compact density, no emoji decoration. Keep primary actions obvious and secondary actions behind menus.
- Keep text and labels in Russian unless adding technical provider/tool metadata.

## Overlay assistant

- Requires `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE_SPECIAL_USE`, and ideally `POST_NOTIFICATIONS`.
- The service builds classic Android views (not Compose) with a solid primary header, quick chips (`Что на экране?`, `Назад`, `Домой`), status line and foreground notification with a Stop action.
- The header menu supports model switching, saved chats, new dialog, window width, hiding controls, stopping the running command and closing the assistant.
- The overlay loads settings per command and uses the same `AgentEngine`/tools as chat.
- While a command runs, the overlay send button becomes a stop button; cancellation is the same as chat.
- Start/stop only from the Settings switch (foreground user action). Do not auto-start from background.
- Screen automation is an explicit product feature, gated by the user enabling the AccessibilityService. Keep the warning and do not add hidden/background screen reading.

## Security

- `EncryptedSharedPreferences` for settings/providers/SSH credentials; backups are disabled.
- Do not log API keys, tokens, passwords, or private keys.
- Chat JSON files, generated files and screenshots are app-private. Do not move them to external/shared storage.
- The overlay and screen tools can execute server/phone commands and tap the UI. Keep warnings in Settings and the confirmation rule in the system prompt.
- AccessibilityService is exported with the system-only `BIND_ACCESSIBILITY_SERVICE` permission; do not weaken that.
- Avoid adding other exported services/receivers that can be triggered by third-party apps.

## Encoding caveat

Source files are UTF-8 and contain Cyrillic. Do **not** rewrite them with PowerShell `Get-Content`/`Set-Content` or `[IO.File]::WriteAllText`; Windows PowerShell 5.1 can double-encode Cyrillic and ellipses. Use the editor/edit tools, or Python with explicit `encoding="utf-8"` and no BOM.

## Verification checklist

- `assembleDebug` and `lintDebug` pass.
- Add provider → models auto-fetch → free filter → model switch in chat.
- Create chat, rename, archive, delete; force-stop and verify persistence.
- Send a Markdown-heavy response; verify code block copy/table/link.
- Open keyboard in chat; bottom nav hides and input sits above it.
- Overlay: grant permissions, start, drag bubble, open panel, send a command.
- SSH: test connection, list servers, execute a command.
- Local shell: add a `local` profile, test it, run `getprop` via `server_exec`/`phone_shell`.
- Agent CRUD: add/update/delete a profile through the tools; verify with `list_servers`.
- Files: `phone_write_file` creates `filesDir/generated/...`; `phone_read_file`/`phone_share_file` work.
- Screen: enable the AccessibilityService; `screen_read` returns the visible UI; tap/type/global actions work.
- Message actions: copy, repeat, edit; copy-all from the top bar.
- Limits: open "Дополнительно", change steps/tokens/temperature/history, save, restart, verify they persisted and are sent in requests.
- Interrupt: run a long `sleep` through `server_exec` and tap Stop; verify the chat bar disappears, the process is killed and "Остановлено" is shown.
- MCP: add a Streamable HTTP server, fetch tools, verify they appear in the agent tool list and a `mcp_*` call returns a result.
- Overlay menu: open the "⋯" menu, switch model, load a chat, cycle width, hide controls, stop a command and close.
- Encoding: run a UTF-8 mojibake scan over `app/src/main` before shipping; provider descriptions and MCP strings must be readable Cyrillic.
- OpenCode Console with a Go key: verify the 402 fallback returns an answer.
