# Melodl

An Android app that downloads YouTube audio as MP3 files, right on your phone.

Search YouTube or paste a link, and Melodl saves the song to `Music/Melodl`, where any music app can find it. Everything runs on the phone itself: there is no server and no third-party download site, so nothing sits between you and YouTube. It is free and has no ads or accounts.

## Features

- **Search YouTube** by song or artist and download any result with one tap.
- **Paste & download:** copy a YouTube link anywhere and tap one button to download it.
- **Paste** fills the search box with what you copied, and **Search** downloads a link or searches for text.
- **Share from the YouTube app:** tap Share, pick Melodl, and the download starts.
- **Two formats:** MP3 at 320 kbps (plays everywhere), or YouTube's original audio file (smaller, same sound).
- **Song details:** files are tagged with the title and artist.
- **Keeps working:** the built-in yt-dlp updates itself once a day, so YouTube changes don't break the app. You can also update it from the menu.
- **Background downloads** with a notification. Several songs queue one after another.
- **Clear progress:** each song shows one percentage from start to finish, and long videos show how much time the MP3 conversion has left.

## About quality

YouTube's best audio stream is Opus at roughly 130 to 160 kbps. Converting it to a 320 kbps MP3 keeps all of that quality, but it can't add detail that wasn't there. MP3 320 is the default because every player and car stereo can play it. Pick **Original** in the format menu if you'd rather keep YouTube's own file, which is about half the size.

## Install

1. Open the [latest successful run](https://github.com/YonatanAriel/YouTube-MP3-downloader/actions/workflows/android.yml?query=is%3Asuccess) of the Android workflow while signed in to GitHub.
2. Under **Artifacts**, download `melodl-arm64-v8a`. It suits almost every phone from the last several years. `melodl-all-apks` has builds for older 32-bit phones and x86 emulators.
3. Unzip it on the phone, tap the `.apk` file, and allow your file manager to install apps when Android asks.
4. On first launch, give Melodl about 30 seconds to set up its downloader.

Melodl needs Android 7.0 or newer.

**Updating:** builds signed with a debug key can't install over each other. Uninstall the old version before installing a new one.

## How it works

Melodl bundles [yt-dlp](https://github.com/yt-dlp/yt-dlp), Python and FFmpeg through [youtubedl-android](https://github.com/JunkFood02/youtubedl-android).

1. Search runs a yt-dlp YouTube search on the phone and shows the results.
2. A download fetches the best audio stream straight from YouTube.
3. FFmpeg converts it to a 320 kbps MP3 and writes the tags, or keeps the original file.
4. The file is saved through Android's MediaStore to `Music/Melodl`.

The only network traffic is to YouTube and, once a day, to GitHub for yt-dlp updates.

## Project layout

```
android/
  core/   Plain Kotlin logic: link parsing, yt-dlp arguments, search parsing, file names. Unit-tested on any JVM.
  app/    The Android app: Jetpack Compose UI, download service, MediaStore saving.
.github/workflows/android.yml   Builds, tests and publishes the APKs.
```

## Build it yourself

You need JDK 17 and the Android SDK (API 35).

```bash
cd android
./gradlew :app:assembleRelease
```

The APKs land in `android/app/build/outputs/apk/release/`.

To run only the core unit tests, without the Android SDK:

```bash
cd android
./gradlew -PcoreOnly :core:test
```

### Signing

CI signs release builds with a fixed release key when one is configured for the repository, so new versions install over old ones. Otherwise it falls back to a debug key.

## Tests and CI

Every push that touches `android/` runs these jobs on GitHub Actions:

- **Unit tests + APKs:** core unit tests, then the release APKs as downloadable artifacts.
- **Emulator tests (API 30 and 34):** UI tests drive the real app: search and download, paste a link, Paste & download, and sharing from another app. Engine tests check that the result is a real 320 kbps MP3 with tags. A screenshot test saves pictures of the main screens, with the 3-button navigation bar on, as a build artifact.
- **Network check:** runs the same yt-dlp flags on a PC as a second opinion.

YouTube often blocks GitHub's servers with its "confirm you're not a bot" check. When that happens, the tests that need a real download are skipped rather than failed. Phones on home or mobile networks don't normally hit this check.

## Credits and licenses

- [yt-dlp](https://github.com/yt-dlp/yt-dlp) (Unlicense)
- [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) (GPL-3.0)
- [FFmpeg](https://ffmpeg.org) (LGPL/GPL)
- Fonts: [Rubik](https://fonts.google.com/specimen/Rubik) and [Bricolage Grotesque](https://fonts.google.com/specimen/Bricolage+Grotesque), both under the SIL Open Font License 1.1

## Use it responsibly

Melodl is for personal use. Download only what you have the right to keep, and follow YouTube's terms and your local copyright law.
