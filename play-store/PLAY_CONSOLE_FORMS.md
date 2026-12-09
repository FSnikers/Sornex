# Play Console entry sheet — Sornex 2.6

Prepared on 22 October 2026 from the Android source and current Google Play help pages. Copy only the fields that match the **final Play AAB**. The Play build excludes AccessibilityService and blocks cleartext AI/MCP requests; the live privacy page, review access, and other release items in `RELEASE.md` still need completion.

## App and listing

- App, not game; default language Russian; first release free.
- App name: `Sornex — ИИ-агент`; English listing name: `Sornex AI Assistant`.
- Contact email: `vladislaugood@gmail.com`; website: `https://sornex.we4.online`.
- No ads, no in-app purchases, and no developer account/login in the current Android app. Do not mark it as ad-supported or claim a paid feature exists.
- Privacy policy: `https://sornex.we4.online/app-privacy.html`. Replace the public developer-name placeholder in the source policy once the Play developer identity is final.
- Store copy and graphics: `STORE_LISTING.md`, `icon-512.png`, localized `feature-graphic-*.png`, and genuine device captures in `screenshots/`.
- Confirm the permanent package ID before the **first** AAB upload. Current ID is `dev.phoneagent`.

The app can be used for notes and setup without an account, but AI chat requires a user-configured compatible provider/API key. Reviewers need persistent, reusable test access to the main chat feature; provide a dedicated, limited demo credential or endpoint in the private **App access** instructions, never in this repository, screenshots, or public description. [Google's review-access requirements](https://support.google.com/googleplay/android-developer/answer/15748846).

## Data safety — factual input for the form

The app has no ad/analytics SDK and does not send data to the Sornex website/API. It sends data **directly** from the device to services configured by the user. Google defines collection as off-device transmission even when the recipient is a third party. Do not answer “no data collected” solely because Sornex has no backend. [Data safety guide](https://support.google.com/googleplay/android-developer/answer/10787469).

| Play category | When it can leave the device | Purpose |
| --- | --- | --- |
| Messages → Other in-app messages | Chat prompts/history sent to the selected AI provider | App functionality |
| Files and docs | A file explicitly attached to a chat, or file content used by a requested tool | App functionality |
| Photos | An image explicitly attached to a chat | App functionality |
| App activity → Other user-generated content | A saved note inserted into a prompt, or text/commands sent to the configured SSH/MCP endpoint | App functionality |

The first three categories depend on users choosing the feature. Local notes and local files that never leave the device do not count as collection. If the final Play build retains any screen capture/accessibility feature, reassess the data types for visible content and obtain a policy review before submitting. Do not classify third-party processing as ephemeral unless the actual provider's retention practices meet Google's definition.

- **Encrypted in transit for app-managed AI/MCP/SSH flows:** **Yes** in the Play `release` build: AI/MCP requests require HTTPS and SSH uses its encrypted protocol. The direct-install `debug` APK allows local HTTP and is not the Play artifact. Recheck this answer if another off-device collection path is added.
- **Data sharing:** verify each recipient/flow in the final AAB. Google has an exception for a specific user-initiated transfer that the user reasonably expects; do not assume every agent-triggered tool call qualifies. The provider's own use and retention are governed by its policy.
- **Deletion:** users can delete chats, notes, and profiles locally or clear app data. The app cannot delete copies held by user-selected AI/SSH/MCP services. Answer the form's deletion-request question based on the final implemented process, not only the local delete buttons.
- **Account creation:** none in the Sornex app. Configuring a third-party API key is not a Sornex account.

## Foreground service declaration

Manifest type: `specialUse`; permission: `FOREGROUND_SERVICE_SPECIAL_USE`. This is the optional floating chat bubble, started by the user in Settings after the overlay permission. It has an ongoing notification and can be stopped in the app or from that notification.

**Function description (English draft):** “When the user enables the floating assistant, a foreground service keeps a small chat bubble available over other apps. Tapping it opens a compact chat. The service starts only after the user enables it, shows an ongoing notification, and stops when the user turns the feature off or uses the notification's stop action.”

**If deferred/interrupted:** “The floating bubble becomes unavailable or disappears, so the user cannot open the compact chat over other apps until the service starts again. The main in-app chat remains available.”

**Review video:** `review/overlay-fgs-demo.mp4` was recorded from the Play-mode build on 23 October 2026. It shows Settings → enable floating assistant → bubble and notification → open compact chat → stop. A site copy is staged at `server/Sornex.Server/wwwroot/review/overlay-fgs-demo.mp4`; after deployment, verify `https://sornex.we4.online/review/overlay-fgs-demo.mp4` and insert that URL in the form. [Google's foreground-service guidance](https://support.google.com/googleplay/android-developer/answer/13392821).

## Accessibility release gate

Google's [Accessibility automation rule](https://support.google.com/googleplay/android-developer/answer/10964491) forbids a general assistant from autonomously planning and executing actions through this API. The Play `release` manifest no longer declares `ScreenAgentService`, and Play mode hides the screen tool list, prompt claims, Settings row, and overlay shortcuts. `debug` retains the feature for direct installation. Verify the final AAB with `tools/check_play_manifest.py` and inspect the Play-mode UI before upload; no AccessibilityService declaration should be filed for this Play build.

## Remaining console items

- Create/finish the developer account and Play App Signing terms through the account owner; confirm public developer identity and permanent package ID.
- Complete App access with a private, reusable demo provider credential if review needs it.
- Complete content rating and target audience truthfully for an AI/SSH tool; do not select children as target users without a separate Families-compliance review.
- Add the privacy-policy URL, Data safety answers, ads declaration (**No**), store contact, localized listing and graphics.
- Upload the compliant, signed AAB to an internal/closed test, run review checks, and follow any required new-personal-account closed test before production.
- Remember that a free Play app cannot later become a paid-download app under the same package. A future paid tier requires Play-compliant in-app billing, or a separate paid package. [Google pricing rule](https://support.google.com/googleplay/android-developer/answer/6334373).
