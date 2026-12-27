# Dusk Home 2.1

A lightweight Fire TV launcher with custom-drawn scenery. Tested on a third-generation Fire TV Stick running Fire OS 7. Requires Android API 24 or later. The launcher and [Dusk TV](../README.md) install independently.

## Install

Download [Dusk Home](../apk/DuskHome-2.1.apk) and compare its SHA-256 digest with [SHA256SUMS](../apk/SHA256SUMS). This APK uses a local debug certificate. Keep the same signing key for updates. With an authorised ADB connection to your own stick, run from the repository root

~~~sh
adb install -r apk/DuskHome-2.1.apk
adb shell am start -n in.div.home/.Home
~~~

Install [Dusk TV](../apk/DuskTV-2.0.apk) for Channels and the Fire TV YouTube app for YouTube. To pin an app installed later, select Settings and press Up.

## Remote

| Input | Result |
| --- | --- |
| Left / Right | Focus a tile |
| OK | Launch the selected app or open Settings |
| Up on the pencil | Manage installed apps and pins |
| Down on the pencil | Edit Home, change tile order or start on boot |
| Down on the pencil → Personalise | Choose wallpaper, glass tint, widgets or motion |
| Settings → Open Amazon Fire TV | Open the stock launcher temporarily |
| Settings → Dusk TV languages | Filter Dusk TV 2.0 across categories, favourites, recent channels and search |
| Back on the main screen | Return focus to the first tile |

The optional **Dusk Home shortcut** accessibility service requests key filtering to handle Home and observes Amazon launcher window transitions. It cannot read window content. Enable it only if you trust the app and your device exposes the service in Accessibility settings. Disable the service and turn off Start on boot to stop redirection. Fire OS versions vary in their handling of Home and boot. Keep the stock launcher installed.

## Wallpapers and themes

Choose Alpine Glow, Northern Lights, Blue Hour, Ember Dunes, Silk Waves or one of three classic scenes. Pair any scene with Crystal, Rose Quartz, Polar Blue or Graphite. Motion applies to entry and focus transitions.

For a custom landscape JPG, open the launcher once, select **Wallpaper → My photo** to initialise the folder, then run

~~~sh
adb push wallpaper.jpg /sdcard/Android/data/in.div.home/files/wallpaper.jpg
~~~

Choose **My photo** again. Photos are centre-cropped and stay on the device.

## Widgets and privacy

Clock and date follow device time. Weather starts with Ahmedabad. Under **Personalise → Clock, date & weather**, switch individual widgets off, search for a city or refresh. The app requests current conditions from [Open-Meteo](https://open-meteo.com/) using city coordinates, with a 30-minute cache while Home is active. City searches go to its [geocoding service](https://open-meteo.com/en/docs/geocoding-api) using GeoNames data. The service sees your network address. No GPS permission is requested. Weather data by Open-Meteo under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

## Build locally

Use Windows, PowerShell 7.3+, JDK 21, Android SDK platform 35 and build-tools 35.0.0. Set ANDROID_HOME and put JDK tools on PATH. From the repository root run

~~~powershell
pwsh -File ./home/build.ps1
~~~

The APK is written to home/build/DuskHome-local.apk. The script generates a development key in the ignored build directory. Back it up privately for local updates. A new key cannot update a differently signed APK in place.
