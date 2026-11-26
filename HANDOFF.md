# ClipCut handoff (2026-11-19)

Android app at C:\Users\User\Downloads\ClipCut (Kotlin/Compose, youtubedl-android + ffmpeg).
Floating bubble over YouTube/Facebook → tap → ClipA11yService presses Share → Copy link → panel asks only for "0:15 to 0:20" → clip downloads to Movies/ClipCut.

## Working (verified on phone, Nothing A059)
- YouTube and Facebook Reels: bubble detect + download.
- Facebook FEED videos: link detection works (new code in ClipA11yService.kt: matches "Share button. Double-tap to share the post.", picks the Share under the largest visible video that has its Share on screen; skips feed if no video). Clips downloaded correctly (GTA video, 1080p, exact length).

## FIXED 2026-11-19 20:19: Facebook share sheet staying open
Facebook's sheet (feed AND Reels; it has "Share now" — never press it) stays open after Copy link and shows
NO detectable "Copied" node, so the old "Copied" check never fired (it pressed Copy link 4x and gave up).
Now in grabLink: if facebook && "Share now" visible → wait until Copy link seen 3 polls in a row (sheet settled),
press ONCE, closeLeftoverSheet() after 400 ms, open panel after 1500 ms (so Back never hits our panel).
ShareActivity reads/validates the clipboard itself.
Verified on phone: FB feed (fresh link, sheet closed, 5.0 s 1080x1080 clip saved), YouTube (old path), FB Reels (new path).

## Testing gotchas
- `uiautomator dump` SUSPENDS other accessibility services (ClipA11yService) for ~1-2 s → empty windows, "detection off". Never dump during the flow; use screencap + `adb logcat -d | Select-String "ClipCut"`.
- After `adb install -r`, wait ~15 s; the a11y service rebinds. Bubble service dies on install: re-enable via MainActivity switch.
- Check `mCurrentFocus` before any tap. Bubble usually at (988,1000).
- Build: `.\gradlew.bat assembleRelease` ; APK: app\build\outputs\apk\release\app-arm64-v8a-release.apk
- Quality is now user-selectable (Quality.kt: 360/480/720/1080/Best, saved in prefs "clipcut", default 1080).

## Added 2026-11-19: full video + quality choice
- Panel (ShareActivity) + MainActivity picker: quality chips, "Download clip", "Download full video".
- Engine.downloadSection: endSec < 0 = whole video (no --download-sections, no re-encode); maxHeight 0 = no cap.
- DownloadService.enqueue(ctx, url, start, end, height); full shows "Downloading N%".
- Verified: FB Reel full @720p (15.5 s, 720x1280), YouTube clip @480p (854x480, 3.0 s).
- Note: if the source has nothing at/below the chosen quality (e.g. FB Reels start at 720p), the nearest available is used.
