<div align="center">

# 📥 PlaylistLoader

### Your YouTube playlists as **MP3** or **video** – with automatic **book sorting** and a built-in **audiobook player**

Read aloud a book in 30 parts? PlaylistLoader recognizes *"Part 1"*, *"Chapter 2"*, *"Episode 3"* …
puts every book into **one folder**, perfectly numbered – and plays it back right where you left off.

[![Download](https://img.shields.io/github/v/release/FGSeRaser/PlaylistLoader?label=Download%20APK&style=for-the-badge&color=ff5a6e&logo=android&logoColor=white)](https://github.com/FGSeRaser/PlaylistLoader/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/FGSeRaser/PlaylistLoader/apk.yml?style=for-the-badge&label=Build&logo=githubactions&logoColor=white)](https://github.com/FGSeRaser/PlaylistLoader/actions)
![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Languages](https://img.shields.io/badge/Language-EN%20%7C%20DE-ffb04d?style=for-the-badge)

**🇬🇧 English** · [🇩🇪 Deutsch](README.de.md)

by **[FGSeRaser](https://github.com/FGSeRaser)**

</div>

---

## ✨ Features

| | Feature | What it does |
|---|---|---|
| 🎧 | **Audiobook player** | Remembers your spot in every book, ±30 s, speed 0.8×–2×, skip silence, lock screen & Bluetooth controls |
| 🧩 | **Merge into one file** | 17 parts become ONE MP3 – lossless, one chapter per part, with cover, position kept |
| 🌙 | **Sleep timer** | 15 / 30 / 45 / 60 min with a gentle fade-out – or stop at the end of the episode |
| 📊 | **Library & stats** | Every book with cover and progress bar, episodes you've heard get a ✅, total listening time |
| 📌 | **My playlists** | Remembers your playlists – one tap 🔄 downloads only the **new** videos, already sorted |
| ⚡ | **Parallel downloads** | Up to 4 videos at once, with time remaining |
| 🔊 | **Normalize volume** | Quiet and loud recordings end up equally loud (optional) |
| 🔗 | **Paste or share** | Paste a playlist link – or tap **Share → PlaylistLoader** in the YouTube app |
| 🎵 | **MP3 or video** | Audio only (MP3) or video (MP4, 720p / 1080p) |
| 📚 | **Book detection** | Finds multi-part titles and groups them: one folder per book |
| ⧉ | **Duplicate detection** | Episodes/audio plays uploaded twice are marked and downloaded only once |
| 🔢 | **Clean numbering** | Files are named `01 - …`, `02 - …` so they always sort right |
| 🎧 | **Audiobook tags** | Album = book, track number = episode, cover from the thumbnail |
| ✋ | **Your control** | Tick what you want, rename folders, move a video to another book – your changes are kept |
| ⬇️ | **Background downloads** | Keeps going with the screen off; already downloaded files are skipped |
| 🔁 | **Retry failed** | One tap to retry everything that didn't work |
| 🎨 | **7 designs** | Coral, Ice, Neon, Forest, Sunset, Galaxy, Light |
| ⬆️ | **Auto updates** | The app and yt-dlp keep themselves up to date |
| 🌍 | **English & German** | Switch any time |

## 📚 Which titles are recognized?

| Title | Folder | File |
|---|---|---|
| `Momo Folge 3` | 📁 Momo | `03 - Momo Folge 3.mp3` |
| `The Hobbit Part 2 of 12` | 📁 The Hobbit | `02 - The Hobbit Part 2 of 12.mp3` |
| `Eragon (Chapter 4)` | 📁 Eragon | `04 - Eragon (Chapter 4).mp3` |
| `Diary #2` · `Book 1/3` · `Inkheart Episode 01` · `Momo - 2` | 📁 one folder per book | numbered |
| `Lord of the Rings Band 1 Teil 3` | 📁 Lord of the Rings Band 1 | each volume its own folder |
| `Holiday 2019` | – | stays a single video in the main folder |

Files land in **Music/PlaylistLoader** (MP3) or **Movies/PlaylistLoader** (video).

## 🚀 Install

1. Download **`PlaylistLoader.apk`** from the [latest release](https://github.com/FGSeRaser/PlaylistLoader/releases/latest) and install it.
2. Make the playlist **public** or **unlisted**, copy the link (or share it to the app).
3. **Read playlist** → check the detected books → **Download**.
4. Tap **🎧 Listen** at the bottom → pick a book → lean back.

## 🛠 Build

Every push builds the APK with GitHub Actions and creates a release on `main` (only the 3 newest stay).
Tech: Kotlin · Jetpack Compose · [yt-dlp](https://github.com/yt-dlp/yt-dlp) + ffmpeg via [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) · [QuickJS-ng](https://github.com/quickjs-ng/quickjs) as JS runtime for YouTube · Media3 player.

## ⚠️ Note

Only download your own videos or content you're allowed to save. Not affiliated with YouTube or Google.

<div align="center">

Made with ❤️ by **[FGSeRaser](https://github.com/FGSeRaser)**

</div>
