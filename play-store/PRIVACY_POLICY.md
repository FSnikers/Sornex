# Sornex privacy policy — publication draft

Add the final public developer name and publish this text at a stable public HTTPS URL before submitting the app. Keep the in-app Privacy policy and Play Console Data safety answers consistent with the final text.

**Developer:** [your public developer name]

**Privacy contact:** vladislaugood@gmail.com

**Last updated:** 21 October 2026

Sornex is an Android assistant that connects to AI providers, SSH servers, and MCP endpoints selected by the user. It has no advertising or analytics SDK and does not operate a developer-hosted backend.

## Data on the device

The app stores chat history, notes, attachments, generated files, screenshots, server profiles, model settings, and MCP configuration in the app's private storage. Android backup is disabled. API keys, SSH credentials, and MCP tokens are stored in Android secure preferences when encryption is available. If secure preferences cannot be initialized, the current app version uses private app preferences as a fallback; users should not store sensitive credentials on a device whose storage is compromised.

You can delete individual chats, notes, and connection profiles in the app. Clearing app data or uninstalling deletes the remaining local data. Generated files and screenshots remain in app-private storage until deleted or until the app data is cleared.

## Data sent when features are used

When you send a message, its text and selected attachments are sent directly to the AI provider or compatible endpoint you configure. Replies and tool calls return through that connection. When you ask the agent to work with the screen, or send a request from the floating assistant while screen access is enabled, visible screen text can be included in the request to your selected AI provider.

SSH commands and transfers go to the server profile you choose. MCP requests and their arguments go to the MCP endpoint you configure. The app can share a generated file or text through Android's share sheet when you request it. External services may retain data according to their own policies.

## Permissions and security

Accessibility is optional. If enabled, Sornex can inspect active app screen text and controls and perform taps, swipes, and typing for user-requested tasks. The app presents an in-app disclosure before opening Android's Accessibility settings. You may disable the service at any time in Android settings. The optional floating assistant uses display-over-other-apps permission and a foreground-service notification; you can stop it in the app.

The app uses HTTPS for preset AI providers. User-supplied HTTP endpoints and SSH server configurations are controlled by the user. Connections to HTTP endpoints are not encrypted in transit. Do not configure an untrusted endpoint for private data.

For privacy questions, contact vladislaugood@gmail.com.
