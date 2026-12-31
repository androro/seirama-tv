<p align="center">
  <strong>English</strong> · <a href="README.id.md" lang="id">Bahasa Indonesia</a>
</p>

<p align="center">
  <img src="app/res/drawable-nodpi/icon.png" width="84" height="84" alt="">
</p>
<h1 align="center">Seirama TV</h1>
<p align="center">
  An Android TV launcher with six themes, customizable widgets, and a screensaver that follows your music.
</p>
<p align="center">
  <strong><a href="https://github.com/androro/seirama-tv/releases/latest/download/SeiramaTV.apk">Download the Android TV APK</a></strong>
  &nbsp; · &nbsp; <a href="https://github.com/androro/seirama-tv/releases/latest">Release and source code</a>
  &nbsp; · &nbsp; <a href="CHANGELOG.md">Changelog</a>
</p>

<p align="center">
  <a href="docs/assets/preview.webp"><img src="docs/assets/preview.webp" width="960" alt="The Ambient screensaver shows an artist photo and synced lyrics, then switches to the home screen with app shortcuts and the Now Playing widget"></a>
  <br>
  <sub>Seirama TV v0.6.0 on Android TV · Ambient and Home · 20 seconds, no sound</sub>
</p>

[Install](#install-the-official-android-tv-apk) · [AI-assisted setup](#install-with-an-ai-assistant) · [Features](#android-tv-features) · [Migration](#android-backup-and-migration) · [Build](#build-from-source) · [Privacy](PRIVACY.md)

<a name="dukungan-perangkat"></a>

## Supported devices

If you use a TV stick or box, follow the instructions for its operating system, even if the TV itself runs a different one.

| Device | Installation | Features |
| --- | --- | --- |
| Android TV and Google TV (Android 8+) | [Official APK](#install-the-official-android-tv-apk) | Home, Explore, apps, widgets, lyrics, security cameras, and screensavers |
| LG webOS | [Build an IPK](#lg-and-samsung) | Shortcuts, recommendations, weather, and screensavers |
| Samsung Tizen | [Build a WGT](#lg-and-samsung) | The same web interface as LG, with Samsung integrations |

<a name="instal-apk-resmi-android-tv"></a>

## Install the official Android TV APK

1. Download [SeiramaTV.apk](https://github.com/androro/seirama-tv/releases/latest/download/SeiramaTV.apk) and copy it to your TV using a USB drive or another transfer method.
2. Open the APK in a file manager on the TV. If Android prompts you, allow installations from that file manager and confirm the installation.
3. Open **Seirama TV** from your apps. You can try the launcher without changing what the **Home** button does.

**Already using the official APK?** Go to **Settings → Advanced → Updates** to check for a new version. If enabled, automatic checks run weekly. Android asks for confirmation before installing an update.

> [!IMPORTANT]
> **Switching from a debug build?** The official APK uses a different signing key. [Back up and verify your settings](#android-backup-and-migration) before uninstalling. Clearing app data also removes local settings.

<a name="mulai-di-android-tv"></a>

## Get started on Android TV

New installations start in English. Choose **Bahasa Indonesia** on the welcome screen or go to **Settings → System → App language**. On LG and Samsung, use **Home Settings → Language**.

- Choose **Quick start** for a five-step setup, **Full setup** to review every feature, or **Set up later** to go straight to Home.
- Open **Settings → System → Setup center** to review permissions and finish skipped steps. Select **Restart setup** to run the wizard again without clearing your settings.
- Use the arrow keys and **OK** to navigate. Hold **OK** on an app icon to see available actions.

<a name="panduan-fitur-android-tv"></a>

## Android TV features

| What you want to do | Where to start |
| --- | --- |
| Change the look of Home | Open **Settings → Personalization → Theme**. Choose Material You Expressive, Material You, Neobrutalism, Nothing, Gallery, or Anime. |
| Show artist photos and lyrics as in the preview | Grant **Media access** under **Music & lyrics** and choose a lyrics provider. Under **Screensaver**, select **Ambient**, enable lyrics, and set **Music background** to **Artist photos**. |
| Use your own photos or illustrations | Set up Gallery or Anime under **Personalization**. Choose a separate **Image collection** for the Ambient screensaver. |
| See the forecast or view a security camera | Select your location in the weather settings. The camera widget appears once you add a camera. |
| Check memory usage on a TV stick | Open **Settings → Performance & storage → Performance monitor**. The default mode is **Balanced**. |

Each TV stores its own settings. Features depend on your hardware, permissions, and the data other apps share. The [detailed Android TV guide](docs/android-tv.md) and [installation troubleshooting guide](docs/instal-dengan-ai.md) are in Indonesian.

<a name="instal-dengan-bantuan-ai"></a>

## Install with an AI assistant

Connect the computer and TV to the same network. [Download the source code](https://github.com/androro/seirama-tv/archive/refs/heads/main.zip), extract the ZIP, and open the folder containing `build.sh` in an assistant that can run commands, such as Codex.

<details>
<summary><strong>Copy this prompt into your AI assistant</strong></summary>

```text
Help me install Seirama TV from this folder. Read AGENTS.md, README.md,
CONTRIBUTING.md, and docs/instal-dengan-ai.md first.
Ask which TV or streaming device I use and help me find its IP address.
Explain each step in plain English. Ask before changing my computer or TV.
Verify the target device before installing. Keep my data, current launcher,
and Home button behavior intact. Let me enter codes and passwords myself
on the device. When finished, verify the installation and show me how
to open Seirama TV.
```

</details>

On Android, these instructions build a debug APK. For in-app updates, use the [official APK](#install-the-official-android-tv-apk). On LG and Samsung, the installation scripts open the app once installed. Enter pairing codes, passwords, and certificate credentials on your own device. Keep them out of chat.

<a name="cadangan-dan-migrasi-android"></a>

## Android backup and migration

The JSON export includes supported settings such as your theme, app order, widgets, and location. **You need to set up camera accounts, passwords, tokens, service keys, local photos, remote mappings, and system permissions separately.**

1. In the current installation, select **Settings → Advanced → Backup & restore → Export settings**.
2. Copy the backup to your computer and verify it before uninstalling. If Seirama TV is your default launcher, make sure another launcher works first.
3. On the destination TV, select **Import settings**. The setup wizard also accepts compatible settings from Free My TV.

<details>
<summary>Copy and verify a backup with ADB</summary>

Use an authorized computer with Python 3 and ADB. From the project folder, replace `SOURCE_IP` and `DESTINATION_IP` with the TV addresses. Keep the JSON file outside the repository because it may contain your location and app list.

```sh
python3 tools/settings.py SOURCE_IP pull ../tv-settings.json
python3 tools/settings.py verify ../tv-settings.json
```

Compare the SHA-256 values and check that the export contains the settings you need. Stop if verification fails or important data is missing.

After installing the destination app, copy the backup to the TV and select **Import settings**. This replaces the export file on the destination TV.

```sh
python3 tools/settings.py DESTINATION_IP push ../tv-settings.json
```

</details>

<a name="membangun-aplikasi"></a>

## Build from source

Run these commands from the project folder. All three platforms use a generic configuration. Building a package leaves your TV unchanged.

### Android

<details>
<summary>Debug APK for Android TV and Google TV</summary>

Install Bash, JDK 17, Android SDK Platform 34, Build Tools 34, and curl. Set `JAVA_HOME` and `ANDROID_HOME`. On Windows, use Git Bash.

```sh
bash build.sh
```

The first build downloads LibVLC from Maven Central and verifies its SHA-256 checksum. The output is `SeiramaTV-debug.apk` with application ID `app.seirama.tv` for ARMv7, ARM64, x86, and x86_64. Keep `out/debug.keystore` private and retain it for future updates to the same debug installation.

To install via ADB, replace `SERIAL` with the identifier of your authorized device. Keep the stock launcher available while testing.

```sh
adb -s SERIAL install -r SeiramaTV-debug.apk
```

</details>

<a name="lg-dan-samsung"></a>

### LG and Samsung

<details>
<summary>webOS and Tizen packages with Python 3.10+</summary>

| Platform | Command | Output |
| --- | --- | --- |
| LG webOS · `app.seirama.tv` | `python3 webos/build.py` | `SeiramaTV-webos.ipk` |
| Samsung Tizen · `SeiramaTV1.SeiramaTV` | `python3 tizen/build.py` | Unsigned `SeiramaTV-tizen.wgt` |

On LG, enable **Developer Mode** before installing. On Samsung, configure a Tizen certificate profile, then run `python3 tizen/build.py --sign PROFILE_NAME`. Keep profiles and keys on your computer. Update web apps manually.

</details>

See the [contribution, testing, and release guide](CONTRIBUTING.md) and [LibVLC sources](SOURCES.md).

<a name="dukung-pengembang"></a>

## Support the developer

All features are free. To make a voluntary contribution, open **Settings → Advanced → About Seirama TV → androro → Support the developer**.

- **Indonesia** · Scan the QRIS code on the TV. Check the amount and the recipient **LuminVer** before confirming. The poster shows **LuminVer - Art**.
- **Worldwide** · [SociaBuzz](https://sociabuzz.com/androro/tribe)

<a name="lisensi"></a>

## License

Seirama TV is an independent project based on [Free My TV](https://github.com/simbasjungles/free-my-tv). Seirama TV as a whole and its original changes are distributed under [GPL-3.0-only](LICENSE), without warranty. The original Free My TV code remains available under the [MIT license](LICENSE-UPSTREAM), © 2026 Free My TV contributors.

Libraries, data, fonts, icons, and photos retain their respective licenses. When distributing a package, include the licenses, attribution, dated changelog, and complete corresponding source code.

[Credits](NOTICE.md) · [Third-party notices](THIRD_PARTY_NOTICES.md) · [Release guide](CONTRIBUTING.md)
