# Dusk TV

A live TV player for Fire TV and Android TV. Browse by category, preview a channel with the sound off, then press OK to watch full screen.

[**Download Dusk TV 2.0 for Android**](https://github.com/Divy1726/dusk-tv/raw/main/apk/DuskTV-2.0.apk) · [SHA-256](apk/SHA256SUMS) · [Remote guide](docs/controls.md) · [Changes](CHANGELOG.md)

![Dusk TV with the News group, favourites and a muted live preview](docs/guide.png)

## Dusk Home 2.1

[**Download Dusk Home 2.1 for Fire TV**](https://github.com/Divy1726/dusk-tv/raw/main/apk/DuskHome-2.1.apk) · [Setup and controls](home/README.md) · [SHA-256](apk/SHA256SUMS)

The optional launcher puts YouTube, Channels and Settings on one screen. Install both APKs to open Dusk TV from Channels. Select the pencil and press **Down → Personalise** to change the wallpaper, tint, motion and widgets.

![Dusk Home with Alpine Glow, a clock, weather and three glass cards](docs/home.png)

## Compatibility

| Device | Support |
| --- | --- |
| Android TV / Google TV | Targets Android 7.0 or later, D-pad remote recommended |
| Android-based Fire TV | Fire TV Stick 3rd gen running Fire OS 7 tested on v1.1 |
| Samsung Tizen TV | Use a compatible HDMI stick. A native [Samsung TV app](https://developer.samsung.com/smarttv/develop/faq/application-testing.html) needs a separate web package. |
| Fire TV with Vega OS | Requires a [Vega port](https://developer.amazon.com/apps-and-games/blogs/2026/10/port-your-tv-app-to-react-native-with-adbt). |

## Languages and sources

Open **Menu → Languages** in Dusk TV or **Settings → Dusk TV languages** on Dusk Home. Select languages with OK, then press Right and Apply. A channel matches if any directory language tag is selected. All languages also includes unclassified channels. Tags describe the channel and do not change audio tracks.

Search for **Sony SAB**, **SAB TV** or **sub tv** with Hindi enabled to open official YouTube or Sony LIV show links. This is an on-demand shortcut. No verified public live Sony SAB feed was found.

## Watch

Install the signed debug APK on Android 7.0 or newer. Open **Dusk TV** from Apps. On a Fire TV Stick with the companion Dusk Home already configured, choose **Channels**. The player works independently of that launcher.

| Remote | Action |
| --- | --- |
| Left | Open groups, including Search and Favourites |
| Up / Down | Browse channels or switch while watching |
| OK | Open the preview full screen |
| Hold OK | Add or remove a favourite |
| Menu | Change order, visibility, theme, preview, quality or start group |
| Back | Return to the list, then exit |

**Max** favours the highest supported video resolution up to 1080p. If playback stalls, choose **Menu → Quality → Auto**. The actual picture depends on the source and connection.

## Playlist and privacy

The bundled India snapshot contains 748 channels, 740 local logos and eight initials fallbacks. The default Gujarati, Hindi and English selection shows 345 channels. Availability varies by region and time. At app startup, the optional daily update check contacts raw.githubusercontent.com for a newer version of this repository’s playlist. A validated update takes effect on the next cold start. Choose Menu → Channel updates to turn checks off. Open only streams you have permission to watch.

Preferences, favourites and recent channels stay on the device. Preview and playback contact third-party providers, some over plain HTTP. Providers can see connection information and may include advertising. See [sources and attribution](NOTICE.md).

## Build

Use JDK 17 or 21, Android SDK 35 and an Android SDK location set via ANDROID_HOME or local.properties. The Gradle 8.13 wrapper downloads dependencies on the first build.

~~~sh
./gradlew assembleDebug
~~~

Windows PowerShell users can run `.\gradlew.bat assembleDebug`. The output is in `build/outputs/apk/debug/`. Use `adb install -r apk/DuskTV-2.0.apk` to install the published build on a connected device.

The published APK is a development build. A fresh local build uses your Android debug certificate. Android requires the same signing key for an in-place update. Keep your original key private. Uninstalling the app clears local preferences.

## Maintain

- The player and remote UI are in [TV.java](src/main/java/in/div/tv/TV.java).
- Edit [india.m3u](src/main/assets/india.m3u) and increase the dusk-version number for each validated update and keep tvg-id values stable to preserve favourites. A dusk-logo value points to the matching WebP file under src/main/assets/logos.
- Run `python tools/verify.py` to check the playlist, packaged assets and APK checksum. This check does not contact streaming providers.
- For a new version, increment versionCode and versionName, build with the original local signing key, update the versioned APK, checksum, download link and changelog together. Verify the app on a real remote before tagging.
