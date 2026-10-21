# Sornex: подготовка публикации в Google Play

The project targets Android 16 (API 36) and builds a signed Android App Bundle with `build-play-bundle.bat`. The generated bundle is `app/build/outputs/bundle/release/app-release.aab`. Language splits are disabled so the in-app Russian/English switch works after Play installation. Debug phone updates still use `build-and-install-phone.bat` and preserve the existing debug installation.

The local upload key is `C:/Users/uvev1/.android/sornex-upload.jks`. Its password is only in the git-ignored `keystore.properties`. Make a secure backup of **both** before publishing; neither belongs in Git. `keystore.properties.example` documents the four required fields. The upload key signs the bundle; Google Play App Signing signs delivered APKs.

Before the first Play Console upload:

1. Decide whether `dev.phoneagent` is the final package name. It preserves the current sideloaded app identity. Google Play package names are unique and permanent after upload. Changing this ID later creates a separate app and does not migrate the current installation's data.
2. Fill the public developer name in `PRIVACY_POLICY.md` and the bilingual `privacy-policy.html`, host the final HTML policy at a public HTTPS URL, and add that URL to Play Console. The privacy contact email is already set to `vladislaugood@gmail.com`. The in-app policy is under Settings → Privacy policy. Complete Data safety for the real endpoints and data handling; do not claim that user-configured HTTP traffic is encrypted.
3. Upload the 512×512 icon, 1024×500 localized feature graphic, and the four genuine screenshots in `screenshots/`. Listing copy is in `STORE_LISTING.md`.
4. Complete the AccessibilityService declaration. Sornex uses it for user-requested screen reading and actions, not as an accessibility tool for disability support. Record the disclosure, both consent and decline flows, permission enablement, and a screen-control example for the review video.
5. Declare the `specialUse` foreground service used by the optional floating assistant. Record how the user enables it, its visible notification, and how the user stops it.
6. If the Play developer account is a personal account created after 13 November 2023, run the required closed test with at least 12 testers opted in continuously for 14 days before requesting production access.
7. Upload the signed AAB, complete content rating/target audience and the remaining App content forms, test through an internal or closed track, then submit for review.

The existing phone APK is debug-signed. A Play-distributed build is signed with a different app signing key, so Android cannot install it as an update over that debug build. Save any data needed from the debug installation before switching to the Play version.

Official guidance: [target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878), [App Bundles and signing](https://developer.android.com/studio/publish/app-signing), [store graphics](https://support.google.com/googleplay/android-developer/answer/9866151), [privacy and Data safety](https://support.google.com/googleplay/android-developer/answer/18258653), [Accessibility declaration](https://support.google.com/googleplay/android-developer/answer/10964491), [foreground service declaration](https://support.google.com/googleplay/android-developer/answer/13392821), [new personal account testing](https://support.google.com/googleplay/android-developer/answer/14151465).
