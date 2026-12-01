# Third-party software in ClipSnap

ClipSnap's APK bundles the components below. Their licences apply to those parts.

| Component | Used for | Licence |
|---|---|---|
| [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) (library + ffmpeg module) | Runs yt-dlp and ffmpeg on the phone | GPL-3.0 — this is why ClipSnap itself is GPL-3.0 |
| [yt-dlp](https://github.com/yt-dlp/yt-dlp) | Finding and downloading the video | Unlicense (public domain) |
| [FFmpeg](https://ffmpeg.org) 7.1 (Termux build, bundled by youtubedl-android) | Cutting and merging clips | **GPL-3.0-or-later**: built with `--enable-gpl --enable-version3`, no `--enable-nonfree` (checked in the shipped libavutil: "GPL version 3 or later") |
| [x264](https://www.videolan.org/developers/x264.html) / [x265](https://www.videolan.org/developers/x265.html) (inside the FFmpeg bundle) | Re-encoding the exact cut points | GPL-2.0-or-later |
| [LAME](https://lame.sourceforge.io) (inside the FFmpeg bundle) | MP3 export | LGPL-2.0-or-later |
| Python (bundled by youtubedl-android) | Runs yt-dlp | PSF License |
| Jetpack Compose, AndroidX | User interface | Apache-2.0 |
| [Coil](https://github.com/coil-kt/coil) | Video thumbnails | Apache-2.0 |
| kotlinx.coroutines | Background work | Apache-2.0 |
| Material Symbols "content cut" glyph (app icon) | Icon artwork | Apache-2.0 |

ClipSnap is not affiliated with, endorsed by, or sponsored by YouTube, Google, Facebook or Meta.
