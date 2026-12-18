# Install Flutter TV with a USB stick

You need your TV remote, a USB stick and a phone or computer that can copy files onto it. You can keep the TV’s original Home screen throughout setup.

## 1  Check the TV

Open **Settings → About**. On some TVs this is under **System** or **Device Preferences**.

- Look for **Android TV**, **Google TV** or **Android** version **7 or newer**. Many local brands use Android under a custom menu.
- Check that the TV has a file manager that can open installation files. Some USB menus only play music, photos and video.
- LG webOS, Samsung Tizen and Roku TVs cannot install Android APK files directly. A compatible Android TV box connected to HDMI can run them instead.
- If the manufacturer blocks installing apps, stop here. Do not unlock, reset or root the TV.

## 2  Get the installers

An APK is an Android app installer. Tap a file name below to download it. Both apps work independently. If you only want to change your Home screen, download the first file.

| Download | What it adds |
| --- | --- |
| [Flutter-TV.apk](https://github.com/shiva396/flutter_tv/releases/download/v0.7.0/Flutter-TV.apk) | Home screen, shortcuts, skins and TV information |
| [Binge-Watch.apk](https://github.com/shiva396/flutter_tv/releases/download/v0.7.0/Binge-Watch.apk) | Optional movie and series browser and video player |

Copy the downloaded APK files to the USB stick, outside any folders. Skip the source code ZIP files. You don’t need a developer account or USB debugging.

**Already using a developer build?** These [public installers](https://github.com/shiva396/flutter_tv/releases/tag/v0.7.0) use a different signing key. If Android refuses an update, keep using your existing build until you have backed up your settings and confirmed that the original Home app works. Uninstalling deletes local app data.

## 3  Open the files on the TV

1. Plug the USB stick into the TV. Open **Apps → Files** or **File Manager**, then choose **USB**.
2. Select **Flutter-TV.apk** and press **OK**.
3. If Android asks for permission, choose **Settings**, allow this file manager to install apps, then go Back. On Android 7 the option may be called **Unknown sources** in Security. Keep Play Protect enabled. Stop if Android warns the file is harmful.
4. Choose **Install**, then **Open**. Try the arrow keys and launch a familiar app.
5. To add the player, return to Files and repeat with **Binge-Watch.apk**. Reopen Flutter TV. Binge Watch should appear first.
6. Turn off the install permission you enabled. Remove the USB stick after both installations finish.

Menu names vary by manufacturer. [Android’s installation permission guide](https://developer.android.com/distribute/marketing-tools/alternative-distribution) explains the version differences.

## 4  Try the remote

- **Left / Right** move between apps. **OK** opens one. **Down** takes you to Favorites.
- **Up → RAM → OK** opens About this TV. Choose **Skin** to try a new color. The microphone test is optional.
- In Binge Watch, choose the magnifying glass, type a title and select **Enter**. **Find sources** means playback availability still needs checking.

## 5  Make it Home only if you want to

Press Home. If Android asks, choose Flutter TV and **Just once** first. Only select **Always** after testing. Some TVs offer **Settings → Apps → Default apps → Home app**. If you see neither option, launch Flutter TV from Apps like any other app.

To go back, choose the original launcher under **Home app**. Confirm the Home button works before uninstalling Flutter TV. Keep the original Home app installed and enabled.

## If something goes wrong

| What you see | Try this |
| --- | --- |
| USB shows photos only | Use a file manager from the TV’s own store, if available. |
| App not installed | Check storage, Android version and whether the TV allows APKs. For updates use a build from the same signer. Uninstalling erases app settings. |
| No Wi-Fi name | Connection can still work. Some Android versions hide network names until you grant optional location access. |
| No voice input | Many TV remotes reserve the mic for voice assistants. All main controls work without it. |
| Search finds a movie but it won’t play | Try another available source or a compatible local video. A listing alone doesn’t include the movie. |
