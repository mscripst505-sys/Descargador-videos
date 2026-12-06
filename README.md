<p align="center">
  <img src="docs/logo.png" width="140" alt="NeonFox">
</p>

<h1 align="center">NeonFox</h1>

<p align="center"><b>English</b> · <a href="README.es.md">Español</a></p>

<p align="center">
  Download videos and music with no ads, no subscriptions and no watermarks, just by pasting a link.
  <br><sub>(Formerly called Kitsu)</sub>
</p>

<p align="center">
  <img src="https://img.shields.io/github/v/release/mscripst505-sys/Descargador-videos?label=version" alt="Version">
  <img src="https://img.shields.io/github/license/mscripst505-sys/Descargador-videos?label=license" alt="License">
  <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84" alt="Android 7.0 or newer">
</p>

---

## Screenshots

<p align="center">
  <img src="docs/capturas/inicio.jpg" width="260" alt="Home screen with the download queue">
  <img src="docs/capturas/lista.jpg" width="260" alt="Downloading a whole playlist">
</p>
<p align="center">
  <img src="docs/capturas/descargas.jpg" width="260" alt="My downloads with filters and free space">
  <img src="docs/capturas/opciones.jpg" width="260" alt="Settings with the 20-color palette open">
</p>
<p align="center">
  <img src="docs/capturas/recientes.jpg" width="260" alt="Home with recent downloads and another color theme">
</p>
<p align="center">
  <img src="docs/capturas/notificacion.jpg" width="420" alt="Background download in the notification">
</p>

<sub>Screenshots show the app in Spanish; it switches to English automatically when your phone is in English.</sub>

## Features

- **Download from 1000+ sites:** TikTok, YouTube, Instagram, Facebook, X and many more.
- **Pick the quality** and see how big each option will be before downloading.
- **Music as MP3** with cover art, title and artist included.
- **Quick download when sharing:** from any app, Share → NeonFox and choose Video or Audio only in a half-screen sheet.
- **Shortcuts** to TikTok, Instagram, Facebook, X and **your own sites**, with their icons.
- **Whole playlists**, a download queue and **several links at once**.
- **Skip sponsors** on YouTube (optional), with chapters embedded in the video.
- **Large file warning** before downloading.
- **Background downloads:** leave the app and follow the progress in the notification.
- **Wi-Fi only** (optional), to save your mobile data.
- **Subtitles in your language** embedded in the video when available.
- **Built-in player:** full-screen videos and music that keeps playing with the screen off.
- **Library** with thumbnails, search, date and type filters, sorting and multi-select.
- **Detects copied links** and links shared from other apps.
- **Make it yours:** light or dark mode and 20 colors.
- **Always up-to-date engine:** it updates itself to keep working when sites change.
- **In-app updates:** NeonFox tells you when a new version is out and installs it over the old one once you confirm.
- **English and Spanish**, following your phone's language or the one you choose.

## Install

**Download page:** https://mscripst505-sys.github.io/Descargador-videos/

1. Go to [**Releases**](https://github.com/mscripst505-sys/Descargador-videos/releases/latest) and download **NeonFox-arm64.apk** (works on almost every modern phone; if it won't install, use **NeonFox-armv7.apk**).
2. Open it. Since NeonFox doesn't come from the Play Store, Android will ask you to **allow installing apps from this source**: allow it only for your browser or file manager.
3. If Play Protect shows a warning, read it before continuing: it can appear because NeonFox doesn't come from Google Play. Only install it if you downloaded it from this repository or the official page. Each release lists the **SHA-256** of every APK and the signing certificate fingerprint so you can verify it.

Updates install over the previous version without losing anything.

## Privacy

NeonFox **collects no data at all**: no accounts, ads, trackers or analytics. Everything stays on your phone. Read the [privacy policy](PRIVACIDAD.md) (in Spanish).

## Something not working?

[Report a problem](https://github.com/mscripst505-sys/Descargador-videos/issues/new) with the site, the link (if it can be shared) and a screenshot of the error. First, try **Settings → Download engine → Update**: most failures happen because a site changed.

## How it's made

- **Language:** Kotlin, with XML views and Material Design 3.
- **Download engine:** [yt-dlp](https://github.com/yt-dlp/yt-dlp) through [youtubedl-android](https://github.com/yausername/youtubedl-android), with FFmpeg to merge video and audio.
- **Player:** AndroidX Media3 (ExoPlayer).
- **Made with AI:** the code was written by Claude (Anthropic) from Felipe's ideas, testing and decisions, working entirely from an Android phone.
- **Builds:** GitHub Actions builds, tests and signs every version automatically (see `.github/workflows`).

To build it yourself you need JDK 17 and Gradle 8.7:

```bash
gradle :app:assembleRelease
```

Published versions are signed with a private key that is not part of the repository.

## Changelog

See [CAMBIOS.md](CAMBIOS.md) (in Spanish).

## Usage notice

NeonFox is a tool for downloading content you have the right to access. Users are solely responsible for how they use it and for respecting copyright and each platform's terms. The creators of NeonFox are not responsible for misuse of the app.

## License

NeonFox is free software under the [GPL-3.0](LICENSE) license.
