# Masih Music — Android / Google Play

Exactly the same web design as the Masih Music web version, packaged as a native Android app (WebView wrapper around the same `index.html`).

- App name: Masih Music
- Package: com.masihbakhshpoor.masihmusic
- Min SDK: 24 — Target/Compile SDK: 35 (Google Play requirement for new apps)
- Version: 1.0 (code 1)

## Build the release AAB (what Google Play accepts — Play does NOT accept a plain APK for new apps)
1. Open this folder in Android Studio, let it sync (it downloads Gradle + Android SDK 35).
2. Build > Generate Signed App Bundle / APK > Android App Bundle.
3. Create an upload keystore, keep it and its passwords safe — you need the same key for every future update.
4. Build the signed `.aab`, then in Play Console: Create app > Release > Production > Create release > upload the `.aab`.

## Build a test APK (for installing directly on your Samsung)
Build > Build APK(s) — or with Gradle: `./gradlew assembleDebug`

## Google Play notes
- You need a Google Play developer account ($25 one-time).
- New personal accounts must run a closed test with at least 12 testers for 14 days before production release.
- Fill in the store listing, privacy policy URL, data-safety form and content rating in Play Console.
- Online previews come from a third-party catalogue (30-second previews); local files on the phone play in full.
