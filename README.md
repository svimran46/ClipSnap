# ClipCut — Android clip downloader

In YouTube or Facebook: **Share → ClipCut** → a small panel pops up over the video → type `0:15 to 0:20` → **Download**.
The panel closes, you keep watching, and the clip downloads at the **highest available quality** in the background (notification shows progress; tap it when done to play). Only that section is downloaded, on-device (yt-dlp + ffmpeg via youtubedl-android). No server.

Accepted formats: `0:15 to 0:20`, `0:15-0:20`, `15-20`, `1:02:03 to 1:02:30`, and several clips at once: `0:15 to 0:20, 1:00 to 1:10`.

## Build
1. Open the `ClipCut` folder in Android Studio (Ladybug or newer). Let it create the Gradle wrapper and sync.
2. Run on a device, or **Build → Generate Signed APK**.
3. Per-ABI APKs land in `app/build/outputs/apk/release/` (`arm64-v8a` is the one for most phones; `universal` works everywhere but is bigger).

## How it works
- `ShareActivity` is a transparent `SEND text/plain` share target: a bottom panel over the current app.
- `TimeRange` parses the typed ranges; `DownloadService` (foreground service) queues and runs them with a progress notification.
- `MainActivity` (launcher icon) is the full-screen picker with a slider and quality choice.
- `Engine.fetchMeta` → `yt-dlp -J` for title, duration and thumbnail.
- `Engine.downloadClip` → `yt-dlp --download-sections "*HH:MM:SS-HH:MM:SS" --force-keyframes-at-cuts`, then copies the file to `Movies/ClipCut` (or `Music/ClipCut` for MP3) via MediaStore.
- yt-dlp self-updates on each launch (`updateYoutubeDL`), because YouTube breaks extractors often.

## Floating bubble
Open ClipCut, turn on **Floating bubble** and allow *Display over other apps*. A bubble stays on top of YouTube / Facebook.
In the video: **Share - Copy link**, tap the bubble, type `0:15 to 0:20`, **Download**. Drag the bubble to move it; drag it onto the X at the bottom (or use the notification's *Turn off*) to close it.

- `BubbleService` - foreground service (`specialUse`) that draws the draggable bubble with `TYPE_APPLICATION_OVERLAY`.
- Tap opens `ShareActivity` with `from_bubble`; it reads the link from the clipboard once its window has focus (Android 10+ only allows clipboard reads then).

## Distribution
Google Play rejects YouTube downloaders, so publish the APK on GitHub Releases, your site, or F-Droid.

## Next ideas
- In-app preview player (ExoPlayer) to set marks while watching
- Cookies import for private or age-gated Facebook videos
