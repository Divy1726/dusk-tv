# Dusk TV for Samsung Tizen

This is the Samsung Web app project, separate from the Android APK. It targets Tizen TV 5.0 or later. The intended test model is the 2025 Samsung UE84AF. Local tests use a simulated AVPlay interface. Final sign-off requires playback on the TV.

## Remote

| Button | In the guide | Watching full screen |
| --- | --- | --- |
| Up / Down | Highlight a channel or group | Change channel in the current group |
| Left | Browse groups | Return to the list |
| Right | Open settings, or choose the focused group | Open settings |
| OK | Watch or select | Show information or retry a failure |
| Hold OK | Toggle a favourite or edit a focused group | Toggle a favourite |
| Back | Leave a menu or show exit confirmation | Return to the guide |
| Play / Pause | Start watching | Pause or resume when supported |

Use **Left → Search** for the on-screen keyboard. Pick **Find** to show matches. With a channel highlighted, **Right** opens channel ordering, hiding, themes, quality, start page, compact rows and preview settings. Hidden channels can be restored from the bottom of the groups list. The remote guide is also in settings.

Optional keys depend on the remote. Red toggles a favourite, green opens search, yellow shows groups, blue opens settings and number keys jump within the current group. Home, power and volume remain Samsung controls.

## Install from the project

1. Use a trusted home network. Connect the computer and TV to the same LAN.
2. On the TV, open Samsung Home → Apps → App Settings. Use the remote or the on-screen number pad to enter **12345** directly. There is no text box. Set Developer Mode to On, enter the computer's local IPv4 address as the host and restart the TV. Do not change the TV's own IP.
3. Open the folder containing config.xml in Visual Studio Code with Samsung's Tizen TV extension. Set the target address to the TV's IP and the host to the computer's IP.
4. Run **Tizen TV: Run Certificate Manager**. Create a Samsung TV author and distributor profile with the connected TV's DUID. Complete Samsung sign-in yourself. Store certificate files and passwords outside the project. For Tizen Studio, permit application installation on the connected device in Device Manager if required.
5. Use **Tizen TV: Build Signed Package**, then **Tizen TV: Launch Application**. An unsigned .wgt is a development archive, not a TV-installable package. Opening the ZIP or copying it to a USB drive does not install it.
6. Check muted preview, favourite persistence, rapid channel changes, Home and return, network recovery, audio and video. Disable Developer Mode after testing when no longer needed.

## Video and data

Samsung AVPlay uses its 1920 × 1080 coordinate system for the UI and video position. Video decoding can be UHD. Max asks for the highest initial adaptive bitrate and allows 3840 × 2160 where the device and stream permit. Auto leaves bitrate selection to the player. Broadcast quality, codecs, firmware and bandwidth determine actual resolution. A label starting with Source is playlist metadata. A decoded 4K UHD label requires stream information at or above 3840 × 2160. There is no artificial resolution conversion.

This local snapshot uses 666 directory entries and 662 channel images from the public Dusk TV 1.1.1 catalogue. The rest show initials. Use authorised sources only. Some providers use HTTP. Availability and programme advertising are controlled by the provider. The local storage on the TV is independent of the Fire Stick. No passwords, certificates or device identifiers are included in the project.

[Samsung device setup](https://developer.samsung.com/smarttv/develop/getting-started/using-sdk/tv-device.html) · [Certificate profile](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/creating-certificates.html) · [Samsung AVPlay](https://developer.samsung.com/smarttv/develop/api-references/samsung-product-api-references/avplay-api.html) · [Playlist attribution](https://github.com/Divy1726/dusk-tv/blob/main/NOTICE.md)

