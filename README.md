<p align="center">
  <img src="docs/logo.png" width="96" alt="LiteBlur icon">
</p>

<h1 align="center">LiteBlur</h1>

<p align="center">
  LiteBlur's SystemUI tweaks for HyperOS, built as an LSPosed module.<br>
  Control Center animation, resource presets and a static blur power menu — without modifying system APKs.
</p>

<p align="center">
  <a href="https://github.com/Katilmamiofficial/LiteBlur/releases/latest"><img src="https://img.shields.io/github/v/release/Katilmamiofficial/LiteBlur?style=for-the-badge&label=release&color=6750A4&labelColor=1C1B1F" alt="Latest release"></a>
  <a href="https://github.com/Katilmamiofficial/LiteBlur/releases"><img src="https://img.shields.io/github/downloads/Katilmamiofficial/LiteBlur/total?style=for-the-badge&label=downloads&color=625B71&labelColor=1C1B1F" alt="Downloads"></a>
  <img src="https://img.shields.io/badge/HyperOS-2%20%7C%203%20%7C%204-7D5260?style=for-the-badge&labelColor=1C1B1F" alt="Supports HyperOS 2, 3 and 4">
  <img src="https://img.shields.io/badge/scope-SystemUI%20%2B%20plugin-6750A4?style=for-the-badge&labelColor=1C1B1F" alt="LSPosed scope">
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> ·
  <a href="#installation">Installation</a> ·
  <a href="#presets">Presets</a> ·
  <a href="#troubleshooting">Troubleshooting</a> ·
  <a href="#for-developers">For developers</a>
</p>

## Screenshots

<p align="center">
  <img src="docs/screenshots/settings-light.png" width="40%" alt="LiteBlur in light mode">&nbsp;<img src="docs/screenshots/settings-dark.png" width="40%" alt="LiteBlur in dark mode">
</p>

<p align="center"><sub>Light and dark appearance, selectable in Settings along with the language.</sub></p>

## Features

- **Presets in one tap** — start from `Basic` or `Animation`, then customize any individual toggle.
- **Power menu blur** — adds the same static screenshot blur as Control Center behind the power menu, replacing the gray low-end background.
- **Full animation** — makes Control Center use its full animation on low-end devices.
- **Monet interface** — the settings screen follows your wallpaper colors; pick Dynamic to follow the system, or force Light or Dark from the settings screen.
- **Two languages, three themes** — English and Türkçe, plus Dynamic, Light and Dark appearance in the in-app settings screen.
- **Restart SystemUI** — built-in root button, so you do not need a terminal after changing settings.

## Installation

**Requirements:** HyperOS 2, 3 or 4 · rooted device with LSPosed installed.

1. Download `LiteBlur-release.apk` from the [latest release](https://github.com/Katilmamiofficial/LiteBlur/releases/latest).
2. Install the APK.
3. Enable **LiteBlur** in the LSPosed manager.
4. Select both **SystemUI** (`com.android.systemui`) and **MIUI SystemUI plugin** (`miui.systemui.plugin`) in the module scope.
5. Open LiteBlur, choose a preset and adjust anything you want.
6. Tap **Restart SystemUI** in the app, or reboot the device.

> [!IMPORTANT]
> Settings are read when SystemUI starts. Changes take effect after SystemUI restarts.
>
> If you installed an older build signed with a different key, uninstall it once before installing a signed release build. Later updates install over it normally.

## Presets

| Preset | What it does |
| --- | --- |
| **Basic** | Applies LiteBlur's base resource overrides, control-panel flag and default sizes. Stock low-end animations stay as they are. |
| **Animation** | Everything in Basic, plus forces the full Control Center animation on low-end devices. |
| **Custom** | Shown automatically when you change any setting manually. |


## Troubleshooting

**Nothing changed after saving a setting**
Tap **Restart SystemUI** in the app or reboot. The module reads settings only when SystemUI starts.

**Power menu has no blur**
- Make sure both `com.android.systemui` and `miui.systemui.plugin` are enabled in the LSPosed scope.
- Check that root access is granted for the SystemUI restart.
- Open the power menu once, then check logs:

```bash
logcat | grep LiteBlur
```

A working blur logs `Power menu blur applied (...)`. If capture is unavailable, it logs `Power menu blur skipped...` and keeps the stock background.

**Animation preset does nothing**
Enable the module for `miui.systemui.plugin` and restart SystemUI.

**Secure content looks black in the power menu background**
The blur is based on a screen capture; protected windows such as banking apps may be captured as black. The power menu falls back to the stock background whenever capture fails.

## For developers

<details>
<summary><strong>How it works</strong></summary>

- **Package:** `com.katilmami.liteblur` · **Scope:** `com.android.systemui`, `miui.systemui.plugin`
- **Resources:** `Resources` getters and `SystemUIResourcesHelper` are hooked. Resource IDs are resolved at runtime with `getIdentifier`; resources missing from the stock APK get synthetic IDs.
- **Animation:** `MainPanelController$Companion.getLowEndAnim()` returns `false` when enabled; the method is discovered by name under `miui.systemui.*`.
- **Power menu blur:** before `MiuiGlobalActionsDialog.showDialog()`, the screen is captured at half resolution. HyperOS 2 Control Center capture values are used: capture blur radius `75` (`150` screen pixels) and tint `0x4D555555` with `SRC_ATOP`. If capture-time blur/tint APIs are unavailable, a `RenderEffect` blur of radius `150` with the same tint is applied.
- **Version support:** class and method discovery happens at runtime through `ClassLoader` hooks, with no hardcoded obfuscation maps. HyperOS 1 is not supported.
- **Settings:** stored in `SharedPreferences("settings")`, read once per SystemUI process.
- **Logs:** tag `[LiteBlur]`.
- **Design:** Material 3 Expressive with dynamic Monet colors from Android's `system_accent*` / `system_neutral*` palettes.

</details>

<details>
<summary><strong>Build & release signing</strong></summary>

Requires JDK 17, Android SDK 34 and Gradle 8.x.

```bash
gradle :app:assembleDebug
```

Two repositories are used:

- **`Katilmamiofficial/liteblur-lsposed`** — development repository. Pushing to
  it only runs **Debug Build** (`.github/workflows/debug.yml`): it builds
  `LiteBlur-debug.apk` and uploads it as a workflow artifact
  (`LiteBlur-debug-<version>-build.<n>-<sha>.apk`, kept for 14 days). The
  release workflow is disabled there.
- **`Katilmamiofficial/LiteBlur`** — public main repository for stable releases.
  Code is transferred here manually from the development repository. Pushing a
  `v*` tag or manually dispatching **Release Build**
  (`.github/workflows/release.yml`) runs `:app:assembleRelease`, renders the
  release page from `.github/release-notes.md.tmpl`, attaches the screenshots
  from `docs/screenshots/` and publishes `LiteBlur-release.apk` as a GitHub
  Release.

Release signing uses the same four `SIGNING_*` secrets listed below and they must
be added to the **LiteBlur** repository. The release workflow stops with a clear
error if they are missing, so a debug-signed APK is never published as a stable
release.

PKCS12 is the recommended keystore format:

```bash
keytool -genkeypair -v -keystore release.p12 -storetype PKCS12 \
  -alias liteblur -keyalg RSA -keysize 2048 -validity 10000
```

Add these repository secrets under **Settings → Secrets and variables → Actions**:

| Secret | Value |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | `base64 -w0 release.p12` |
| `SIGNING_STORE_PASSWORD` | Keystore password |
| `SIGNING_KEY_ALIAS` | Key alias, e.g. `liteblur` |
| `SIGNING_KEY_PASSWORD` | Key password (same as store password for PKCS12) |

For local signed builds, create a git-ignored `keystore.properties`:

```properties
storeFile=/absolute/path/to/release.p12
storePassword=...
keyAlias=liteblur
keyPassword=...
storeType=PKCS12
```

Then run `gradle :app:assembleRelease`. Signing files (`*.p12`, `*.jks`,
`keystore.properties`) are ignored by git. Keep the keystore and passwords safe;
losing them means future builds cannot update the installed app without an
uninstall.

</details>

## Repository activity

<p align="center">
  <a href="https://github.com/Katilmamiofficial/LiteBlur">
    <img src="docs/logo.png" width="88" alt="LiteBlur icon">
  </a>
</p>

<p align="center">
  <a href="https://github.com/Katilmamiofficial/LiteBlur/releases/latest"><img src="https://img.shields.io/github/v/release/Katilmamiofficial/LiteBlur?style=for-the-badge&label=latest%20release&color=6750A4&labelColor=1C1B1F" alt="Latest release"></a>
  <a href="https://github.com/Katilmamiofficial/LiteBlur/commits/main"><img src="https://img.shields.io/github/last-commit/Katilmamiofficial/LiteBlur?style=for-the-badge&label=last%20commit&color=625B71&labelColor=1C1B1F" alt="Last commit"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/github/commit-activity/m/Katilmamiofficial/LiteBlur?style=flat-square&label=commits%2Fmonth&color=6750A4&labelColor=1C1B1F" alt="Commit activity">
  <img src="https://img.shields.io/github/stars/Katilmamiofficial/LiteBlur?style=flat-square&label=stars&color=625B71&labelColor=1C1B1F" alt="Stars">
  <img src="https://img.shields.io/github/forks/Katilmamiofficial/LiteBlur?style=flat-square&label=forks&color=7D5260&labelColor=1C1B1F" alt="Forks">
</p>
