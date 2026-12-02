# Contributing to ClipSnap

Thanks for your interest in improving ClipSnap! Bug reports, ideas, docs fixes and
code are all welcome.

## Ways to help

- **Report a bug:** open an [issue](https://github.com/svimran46/ClipSnap/issues/new/choose) using the bug template.
- **Suggest a feature:** use the feature request template, or start a
  [discussion](https://github.com/svimran46/ClipSnap/discussions) if it's still a rough idea.
- **Pick up an issue:** look for [`good first issue`](https://github.com/svimran46/ClipSnap/labels/good%20first%20issue)
  or [`help wanted`](https://github.com/svimran46/ClipSnap/labels/help%20wanted). Comment on it first so
  two people don't work on the same thing.

## Getting set up

1. Install **Android Studio** (Ladybug or newer) with **JDK 17**.
2. Fork this repo and clone your fork.
3. Open the folder in Android Studio and let Gradle sync, or build from the command line:
   ```
   ./gradlew assembleDebug        # gradlew.bat on Windows
   ```
4. Install on a phone: `adb install -r app/build/outputs/apk/debug/app-*-debug.apk`

You don't need a signing key. Debug builds and release builds without
`keystore.properties` use the debug key.

## Where things live

- `app/src/main/java/com/clipsnap/app/`: Kotlin sources (Jetpack Compose UI)
  - `ShareActivity.kt`: the panel that opens from the Share menu
  - `DownloadService.kt`, `Engine.kt`: yt-dlp + FFmpeg download pipeline
  - `TimeRange.kt`: parses `0:15 to 0:20` style ranges
  - `ClipA11yService.kt`, `BubbleService.kt`: link detection and floating bubble
- `app/proguard-rules.pro`: R8 keep rules for the yt-dlp bridge (release builds)

## Testing your change

Please try it on a real phone with both a YouTube and a Facebook link, and note the
Android version in your PR. If you touch `TimeRange.kt`, check the formats listed in
the README still parse.

## Making a pull request

1. Create a branch from `main` (`fix/short-description` or `feature/short-description`).
2. Keep each PR focused on one change. Small PRs get reviewed faster.
3. Match the style of the code around you. Don't reformat files you aren't changing.
4. Fill in the PR template: what changed, why, and how you tested it. Add screenshots for UI changes.
5. For a big change, open an issue first so we can agree on the approach.

## Licence

ClipSnap is licensed under **GPL-3.0-or-later** (see [LICENSE](LICENSE)). By submitting a
pull request you agree that your contribution is released under the same licence.

## Code of Conduct

Please be kind and respectful. This project follows the
[Contributor Covenant](CODE_OF_CONDUCT.md).
