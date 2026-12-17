# ClipSnap — Android clip downloader

In YouTube or Facebook: **Share → ClipSnap** → a small panel pops up over the video → type `0:15 to 0:20` → **Download**.
The panel closes, you keep watching, and the clip downloads at the **highest available quality** in the background (notification shows progress; tap it when done to play). Only that section is downloaded, on-device (yt-dlp + ffmpeg via youtubedl-android). No server.

**Download:** get the APK from the [latest release](https://github.com/svimran46/ClipSnap/releases/latest) (most phones: `arm64-v8a`). Android 7.0+.

Accepted formats: `0:15 to 0:20`, `0:15-0:20`, `15-20`, `1:02:03 to 1:02:30`, and several clips at once: `0:15 to 0:20, 1:00 to 1:10`.

## Build
1. Open the project folder in Android Studio (Ladybug or newer), or use the command line: `gradlew.bat assembleRelease`.
2. Per-ABI APKs land in `app/build/outputs/apk/release/` (`arm64-v8a` for most phones, `armeabi-v7a` for older 32-bit ones, `x86_64` for emulators and Chromebooks). Release builds are shrunk with R8; keep rules for the yt-dlp bridge are in `app/proguard-rules.pro`.

## Release signing
Without `keystore.properties` the release build is left **unsigned** (`app-*-release-unsigned.apk`); it is never debug-signed, so a test build cannot be published by mistake. Sign the unsigned APK with your release key before uploading (locally with `apksigner`, or on the build server).

1. Create the key once (keytool ships with the JDK). It asks for a password and your name; choose a strong password:
   ```
   keytool -genkeypair -v -keystore clipcut-release.jks -alias clipcut -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Copy `keystore.properties.example` to `keystore.properties` and fill in the passwords.
3. `gradlew.bat assembleRelease` now signs with that key.

**Back up `clipcut-release.jks` and its password in two safe places.** Android only installs an update signed with the same key, so losing it means every user must uninstall to update. Both files are git-ignored; never commit them.

## Turning on link detection
Android 13+ greys out accessibility switches for apps installed from a file. The app walks users through it (main screen → *Turn on*): App info → ⋮ → **Allow restricted settings**, then Accessibility → **ClipSnap link detection** → On. Android turns it off again after every update.

## How it works
- `ShareActivity` is a transparent `SEND text/plain` share target: a bottom panel over the current app.
- `TimeRange` parses the typed ranges; `DownloadService` (foreground service) queues and runs every download (panel and main screen) with a progress notification that has a **Cancel** button.
- `MainActivity` (launcher icon) is the full-screen picker with a slider and quality choice; it hands jobs to `DownloadService`, so they keep going after you leave the app.
- `Engine.fetchMeta` → `yt-dlp -J` for title, duration and thumbnail.
- `Engine.downloadSection` → `yt-dlp --download-sections "*HH:MM:SS-HH:MM:SS" --force-keyframes-at-cuts`, then copies the file to `Movies/ClipSnap` (or `Music/ClipSnap` for MP3) via MediaStore.
- `EngineUpdate` refreshes yt-dlp only when the user turns on **Auto-update download engine** in Settings (off by default: it downloads an executable binary). Then at most once a day, and right away (at most hourly) if a download fails in a way that usually means the site changed, with one retry.
- `Errors.friendly` turns yt-dlp errors into one plain sentence for the failure notification and the main screen.
- `AppUpdate` checks GitHub Releases once a day and shows a card in the main screen when a newer version exists. Release tags must look like `v0.2.0` and match `versionName`.
- `CrashLog` saves uncaught crashes to a file; on the next launch the user can open a pre-filled GitHub issue. No crash data leaves the phone otherwise.

## Floating bubble
Open ClipSnap, turn on **Floating bubble** and allow *Display over other apps*. A bubble stays on top of YouTube / Facebook.
In the video: **Share - Copy link**, tap the bubble, type `0:15 to 0:20`, **Download**. Drag the bubble to move it; drag it onto the X at the bottom (or use the notification's *Turn off*) to close it.

- `BubbleService` - foreground service (`specialUse`) that draws the draggable bubble with `TYPE_APPLICATION_OVERLAY`.
- Tap opens `ShareActivity` with `from_bubble`; it reads the link from the clipboard once its window has focus (Android 10+ only allows clipboard reads then).

## Distribution and licence
Google Play rejects YouTube downloaders, so publish the APK on GitHub Releases, your site, or F-Droid.

ClipSnap is **GPL-3.0-or-later** (see `LICENSE`), because youtubedl-android is GPL-3.0. Copyright (C) 2026 The ClipSnap authors. Publish the source next to every APK. Bundled components: `THIRD_PARTY_NOTICES.md`. Privacy policy: `PRIVACY.md`.
ClipSnap is not affiliated with YouTube, Google, Facebook or Meta; don't use their logos in the app or release pages.

## Disclaimer
ClipSnap is for personal use. Only download videos you have the right to save, and respect copyright and each site's terms of service. You are responsible for what you download. The app shows the same notice at the bottom of the main screen.

## Contributing

Contributions are welcome! Read [CONTRIBUTING.md](CONTRIBUTING.md) to get set up, then pick an
issue labelled [`good first issue`](https://github.com/svimran46/ClipSnap/labels/good%20first%20issue)
or [`help wanted`](https://github.com/svimran46/ClipSnap/labels/help%20wanted). Questions and ideas go in
[Discussions](https://github.com/svimran46/ClipSnap/discussions). Please follow the
[Code of Conduct](CODE_OF_CONDUCT.md); report security issues privately (see [SECURITY.md](SECURITY.md)).

## Next ideas
- In-app preview player (ExoPlayer) to set marks while watching
- Cookies import for private or age-gated Facebook videos
