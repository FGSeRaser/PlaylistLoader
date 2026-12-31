<div align="center">

# 📥 PlaylistLoader

### Deine YouTube-Playlists als **MP3** oder **Video** – mit automatischer **Buch-Sortierung** und eingebautem **Hörbuch-Player**

Ein Buch in 30 Teilen vorgelesen? PlaylistLoader erkennt *„Folge 1“*, *„Kapitel 2“*, *„Teil 3“* …
packt jedes Buch in **einen Ordner**, sauber nummeriert – und spielt es genau da weiter, wo du aufgehört hast.

[![Download](https://img.shields.io/github/v/release/FGSeRaser/PlaylistLoader?label=APK%20laden&style=for-the-badge&color=ff5a6e&logo=android&logoColor=white)](https://github.com/FGSeRaser/PlaylistLoader/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/FGSeRaser/PlaylistLoader/apk.yml?style=for-the-badge&label=Build&logo=githubactions&logoColor=white)](https://github.com/FGSeRaser/PlaylistLoader/actions)
![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Sprachen](https://img.shields.io/badge/Sprache-DE%20%7C%20EN-ffb04d?style=for-the-badge)

[🇬🇧 English](README.md) · **🇩🇪 Deutsch**

von **[FGSeRaser](https://github.com/FGSeRaser)**

</div>

---

## ✨ Was die App kann

| | Funktion | Was passiert |
|---|---|---|
| 🎧 | **Hörbuch-Player** | Merkt sich in jedem Buch die Stelle, ±30 s, Tempo 0,8×–2×, Stille überspringen, Steuerung auf Sperrbildschirm & Bluetooth |
| 🧩 | **Zu einer Datei zusammenfügen** | Aus 17 Teilen wird EINE MP3 – verlustfrei, ein Kapitel pro Teil, mit Cover, Hör-Stelle bleibt |
| 🌙 | **Schlaf-Timer** | 15 / 30 / 45 / 60 min, wird sanft leiser – oder Stopp am Ende der Folge |
| 📊 | **Bibliothek & Statistik** | Jedes Buch mit Cover und Fortschrittsbalken, gehörte Folgen bekommen ein ✅, gesamte Hörzeit |
| 📌 | **Meine Playlists** | Merkt sich deine Playlists – ein Tipp auf 🔄 lädt nur die **neuen** Videos, schon einsortiert |
| ⚡ | **Parallel laden** | Bis zu 4 Videos gleichzeitig, mit Restzeit-Anzeige |
| 🔊 | **Lautstärke angleichen** | Leise und laute Aufnahmen klingen gleich laut (optional) |
| 🔗 | **Einfügen oder Teilen** | Playlist-Link einfügen – oder in der YouTube-App **Teilen → PlaylistLoader** |
| 🎵 | **MP3 oder Video** | Nur Ton (MP3) oder Video (MP4, 720p / 1080p) |
| 📚 | **Bücher-Erkennung** | Findet Titel mit mehreren Folgen und gruppiert sie: ein Ordner pro Buch |
| ⧉ | **Doppelte erkennen** | Zweimal hochgeladene Folgen/Hörspiele werden markiert und nur einmal geladen |
| 🔢 | **Saubere Nummern** | Dateien heißen `01 - …`, `02 - …` und sind immer richtig sortiert |
| 🎧 | **Hörbuch-Infos** | Album = Buch, Titelnummer = Folge, Cover vom Vorschaubild |
| ✋ | **Du entscheidest** | Auswählen was du willst, Ordner umbenennen, Video in ein anderes Buch schieben – deine Änderungen bleiben |
| ⬇️ | **Lädt im Hintergrund** | Läuft bei ausgeschaltetem Bildschirm weiter, Fertiges wird übersprungen |
| 🔁 | **Fehler nochmal** | Mit einem Tipp alles nochmal laden, was nicht geklappt hat |
| 🎨 | **7 Designs** | Koralle, Eis, Neon, Wald, Sonnenuntergang, Galaxie, Hell |
| ⬆️ | **Automatische Updates** | App und yt-dlp halten sich selbst aktuell |
| 🌍 | **Deutsch & Englisch** | Jederzeit umschaltbar |

## 📚 Welche Titel werden erkannt?

| Titel | Ordner | Datei |
|---|---|---|
| `Momo Folge 3` | 📁 Momo | `03 - Momo Folge 3.mp3` |
| `Der kleine Hobbit Teil 2 von 12` | 📁 Der kleine Hobbit | `02 - Der kleine Hobbit Teil 2 von 12.mp3` |
| `Eragon (Kapitel 4)` | 📁 Eragon | `04 - Eragon (Kapitel 4).mp3` |
| `Gregs Tagebuch #2` · `Die drei ??? 1/3` · `Tintenherz Episode 01` · `Momo - 2` | 📁 ein Ordner pro Buch | nummeriert |
| `Der Herr der Ringe Band 1 Teil 3` | 📁 Der Herr der Ringe Band 1 | jeder Band ein eigener Ordner |
| `Mein Urlaub 2019` | – | bleibt ein einzelnes Video im Hauptordner |

Die Dateien landen in **Musik/PlaylistLoader** (MP3) bzw. **Filme/PlaylistLoader** (Video).

## 🚀 Installieren

1. **`PlaylistLoader.apk`** aus dem [neuesten Release](https://github.com/FGSeRaser/PlaylistLoader/releases/latest) laden und installieren.
2. Playlist auf **öffentlich** oder **nicht gelistet** stellen, Link kopieren (oder an die App teilen).
3. **Playlist lesen** → erkannte Bücher prüfen → **Herunterladen**.
4. Unten auf **🎧 Hören** → Buch antippen → zurücklehnen.

## 🛠 Bauen

Jeder Push baut die APK mit GitHub Actions und legt auf `main` ein Release an (nur die 3 neuesten bleiben).
Technik: Kotlin · Jetpack Compose · [yt-dlp](https://github.com/yt-dlp/yt-dlp) + ffmpeg über [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) · [QuickJS-ng](https://github.com/quickjs-ng/quickjs) als JS-Laufzeit für YouTube · Media3-Player.

## ⚠️ Hinweis

Nur eigene Videos oder Inhalte laden, die du speichern darfst. Nicht verbunden mit YouTube oder Google.

<div align="center">

Mit ❤️ gemacht von **[FGSeRaser](https://github.com/FGSeRaser)**

</div>
