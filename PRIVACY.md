# ClipSnap privacy policy

_Last updated: 1 December 2026_

**Short version: ClipSnap collects nothing. It has no account, no analytics, no ads and no server.**

## What stays on your phone
- Clips and videos you download are saved to `Movies/ClipSnap` (or `Music/ClipSnap` for MP3) on your phone.
- Your chosen video quality is saved in the app's own settings.
- Temporary files used while cutting are deleted when each download finishes.
- If ClipSnap crashes, a crash report (app version, Android version, phone model and the technical error) is saved on your phone. Next time you open ClipSnap it asks whether you want to report it: **Report** opens a pre-filled GitHub issue in your browser that you can read, edit or discard before posting. Nothing is sent automatically, and the saved report is deleted either way.

## What goes over the internet
- To download a video, ClipSnap connects **directly** from your phone to the site the video is on (for example YouTube or Facebook), the same way a browser would. Those sites see a normal request from your phone and their own privacy policies apply.
- About once a day ClipSnap updates its download engine (yt-dlp) from its official GitHub releases.
- About once a day ClipSnap asks GitHub whether a newer ClipSnap version exists (the public "latest release" page of the project). Nothing about you or your phone is sent; GitHub sees an ordinary request from your phone's internet address.
- Nothing is sent to the ClipSnap developers.

## Permissions and why
| Permission | Why |
|---|---|
| Internet | Download the video you chose |
| Notifications | Show download progress, a Cancel button, and "saved" |
| Display over other apps | The optional floating bubble |
| Storage (Android 7–9 only) | Save clips to `Movies/ClipSnap`; Android 10 and newer don't need it |
| Accessibility service ("ClipSnap link detection", optional) | See below |

## The accessibility service
"ClipSnap link detection" is **off unless you turn it on**. When it is on and you tap the bubble, it:
1. looks at the screen of the app in front (only YouTube, YouTube ReVanced, Facebook and Facebook Lite),
2. presses that app's own **Share → Copy link** button for the video you are watching, and
3. that's all: the link lands on your clipboard, and the ClipSnap panel reads it from there.

It does nothing until you tap the bubble, does not act in any other app, never presses buttons that post or send anything, and does not store or send what is on your screen. You can turn it off any time in Settings → Accessibility.

## Contact
Questions: open an issue on the project's GitHub page.
