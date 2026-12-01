# ClipSnap privacy policy

_Last updated: 26 November 2026_

**Short version: ClipSnap collects nothing. It has no account, no analytics, no ads and no server.**

## What stays on your phone
- Clips and videos you download are saved to `Movies/ClipSnap` (or `Music/ClipSnap` for MP3) on your phone.
- Your chosen video quality is saved in the app's own settings.
- Temporary files used while cutting are deleted when each download finishes.

## What goes over the internet
- To download a video, ClipSnap connects **directly** from your phone to the site the video is on (for example YouTube or Facebook), the same way a browser would. Those sites see a normal request from your phone and their own privacy policies apply.
- On each launch ClipSnap updates its download engine (yt-dlp) from its official GitHub releases.
- Nothing is sent to the ClipSnap developers.

## Permissions and why
| Permission | Why |
|---|---|
| Internet | Download the video you chose |
| Notifications | Show download progress, a Cancel button, and "saved" |
| Display over other apps | The optional floating bubble |
| Accessibility service ("ClipSnap link detection", optional) | See below |

## The accessibility service
"ClipSnap link detection" is **off unless you turn it on**. When it is on and you tap the bubble, it:
1. looks at the screen of the app in front (only YouTube, YouTube ReVanced, Facebook and Facebook Lite),
2. presses that app's own **Share → Copy link** button for the video you are watching, and
3. that's all: the link lands on your clipboard, and the ClipSnap panel reads it from there.

It does nothing until you tap the bubble, does not act in any other app, never presses buttons that post or send anything, and does not store or send what is on your screen. You can turn it off any time in Settings → Accessibility.

## Contact
Questions: open an issue on the project's GitHub page.
