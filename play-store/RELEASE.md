# Sornex: подготовка публикации в Google Play

Первый выпуск — полностью бесплатный: в Android-приложении нет рекламы, покупок, страницы Pro, аналитики и обращения к серверу Sornex. В Play Console для этой версии укажите, что приложение не содержит рекламу и встроенные покупки. Провайдеры ИИ, SSH, MCP и локальный ACP-мост по выбору пользователя остаются внешними подключениями и должны быть отражены в Data safety и политике конфиденциальности.

The project targets Android 16 (API 36) and builds a signed Android App Bundle with `build-play-bundle.bat`. The generated bundle is `app/build/outputs/bundle/release/app-release.aab`. Language splits are disabled so the in-app Russian/English switch works after Play installation. Debug phone updates still use `build-and-install-phone.bat` and preserve the existing debug installation.

**Release gate (22 October 2026): do not upload until the remaining console and public-policy items below are complete.** Google Play's [automation guidance](https://support.google.com/googleplay/android-developer/answer/10964491) prohibits an ordinary app from autonomously planning and executing actions through Accessibility. The Play `release` manifest now excludes `ScreenAgentService`, the Play UI/tool list does not expose screen control, and `tools/check_play_manifest.py` checks each build. The direct-install `debug` APK retains screen control. Draft form answers are in `PLAY_CONSOLE_FORMS.md`.

Google's [User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311) calls for modern cryptography when transmitting personal or sensitive data. The Play `release` manifest disables cleartext and all AI/MCP OkHttp clients reject plain HTTP, including redirects. The direct-install `debug` build still supports local-development HTTP endpoints.

Russian and English `screenshots/04-settings-*.png` were recaptured from the Play-mode `playPreview` build on 23 October 2026 at 1080×2160 with the floating assistant off. The screen-control row is absent. The remaining screenshots were captured from version 2.6 on 22 October 2026.

The Play-mode foreground-service demonstration is `review/overlay-fgs-demo.mp4`: it shows Settings, enabling the floating assistant, opening its chat panel, the persistent notification, and the notification's Stop action. A copy is staged at `server/Sornex.Server/wwwroot/review/overlay-fgs-demo.mp4`. After deployment, verify `https://sornex.we4.online/review/overlay-fgs-demo.mp4` and use that URL in the `specialUse` declaration.

As checked on 23 October 2026, the live `https://sornex.we4.online/app-privacy.html` still describes debug-only screen access and HTTP traffic. Deploy the updated `server/Sornex.Server/wwwroot/app-privacy.html` before submitting the Play build; the local file matches `play-store/privacy-policy.html`.

The first release is free. Under [Google Play pricing rules](https://support.google.com/googleplay/android-developer/answer/6334373), an app once offered for free cannot later become a paid-download app under the same package. A future paid tier can be implemented with compliant in-app products/subscriptions, or a separate paid app can use a new package name.

The local upload key is `C:/Users/uvev1/.android/sornex-upload.jks`. Its password is only in the git-ignored `keystore.properties`. Make a secure backup of **both** before publishing; neither belongs in Git. `keystore.properties.example` documents the four required fields. The upload key signs the bundle; Google Play App Signing signs delivered APKs.

Before the first Play Console upload:

1. Decide whether `dev.phoneagent` is the final package name. It preserves the current sideloaded app identity. Google Play package names are unique and permanent after upload. Changing this ID later creates a separate app and does not migrate the current installation's data.
2. Confirm the public developer name in `PRIVACY_POLICY.md` and the bilingual `privacy-policy.html`, deploy the final HTML to `https://sornex.we4.online/app-privacy.html`, and add that URL to Play Console. The local site copy is updated; the live URL must be checked after deployment. The in-app policy is under Settings → Privacy policy. Complete Data safety for the final Play artifact. The website's future Pro/payment policy is not the policy for this free release.
3. Upload the 512×512 icon, 1024×500 localized feature graphic, and genuine Russian/English screenshots in `screenshots/`. Listing copy is in `STORE_LISTING.md`. Recheck the Settings screenshot after `playPreview` capture.
4. Confirm the final Play manifest still has no AccessibilityService and the model sees no screen tools. Do not submit an AccessibilityService declaration for the Play build. If this feature is reintroduced later, review the policy first.
5. Declare the `specialUse` foreground service used by the optional floating assistant. Record how the user enables it, its visible notification, and how the user stops it.
6. If the Play developer account is a personal account created after 13 November 2023, run the required closed test with at least 12 testers opted in continuously for 14 days before requesting production access.
7. Upload the signed AAB, complete content rating/target audience and the remaining App content forms, test through an internal or closed track, then submit for review.

The existing phone APK is debug-signed. A Play-distributed build is signed with a different app signing key, so Android cannot install it as an update over that debug build. Save any data needed from the debug installation before switching to the Play version.

Official guidance: [target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878), [App Bundles and signing](https://developer.android.com/studio/publish/app-signing), [store graphics](https://support.google.com/googleplay/android-developer/answer/9866151), [privacy and Data safety](https://support.google.com/googleplay/android-developer/answer/18258653), [Accessibility declaration](https://support.google.com/googleplay/android-developer/answer/10964491), [foreground service declaration](https://support.google.com/googleplay/android-developer/answer/13392821), [new personal account testing](https://support.google.com/googleplay/android-developer/answer/14151465).
