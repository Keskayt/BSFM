# BSFM — Beat Saber File Manager

**Current development version:** `PA1.03` (Pre-Alpha)

BSFM is an experimental Android / Meta Quest file manager focused on accessible storage and Beat Saber-related tools.

## PA1.03 — current build

### What's new
- Added a Shizuku UserService-backed file-access implementation, replacing the unsupported direct process API approach.
- Added Shizuku-assisted directory listing and experimental directory creation / deletion paths.
- Fixed scrolling across the main Home, Setup, Settings, information, and Beat Saber tools screens.
- Updated the app version to PA1.03.

**Important testing status:** PA1.03 has compiled successfully in GitHub Actions. Protected-folder access still needs verification on an actual Quest headset. A successful build does not prove that every Android / Horizon OS protected directory will be accessible.

## Current experimental capabilities
- Home, Files, Beat Saber, Discover, Setup, and Settings sections.
- Shared-storage permission flow and browsing of accessible storage.
- Basic file and folder operations where the active access method permits them.
- Beat Saber installation / folder diagnostics.
- Shizuku connection and permission checks, with a UserService intended to perform privileged file operations.
- Mod catalog browsing from the public BSQMods feed.
- Accessible Mods-folder listing, ZIP backup / restore, and storage analysis.
- In-app setup guide covering Developer Mode, sideloading, permissions, and optional WebADB setup.

## Known limitations
- Android all-files access does not grant access to every protected app-data directory.
- Shizuku UserService integration is experimental. Its actual access to protected Beat Saber folders depends on Quest firmware, Shizuku state, authorization, and the target path.
- Do not assume a folder is empty if it cannot be read; report the exact error and test on-device.
- Mod catalog discovery is not a complete mod installer. Full QMOD extraction, dependency resolution, compatibility enforcement, and reliable protected-folder installation are not complete.
- Installed-mod detection and a persistent Beat Saber version selector with a deduplicated, version-filtered catalog remain planned work.
- ZIP backup / restore only covers files visible in the selected Mods folder; it is not a full game backup. Restore can overwrite files.
- Back up important data before file operations. Test destructive actions only with harmless test files.

## Build

Requires JDK 17 and Android SDK Platform 35:

```bash
gradle assembleDebug
```

The GitHub Actions workflow renames the debug APK to `bsfm.pa1.03.apk` and uploads it as the `BSFM-PA1.03-debug-apk` artifact.

## Setup

BSFM runs directly on a standalone Quest. A computer or Android device is recommended for sideloading and troubleshooting, but a PC is not required for everyday standalone use. Developer Mode must be enabled before sideloading.

See the in-app **Setup** tab and the [project website](https://keskayt.github.io/BSFM/) for the setup walkthrough. WebADB is an optional additional storage-access step, not a requirement for normal app use.

## Safety

This is experimental pre-alpha software. File operations may cause data loss. Back up important data before using BSFM, and do not rely on it as the only copy of important files.
