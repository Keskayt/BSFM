# BSFM update notes

## PA1.03 — Pre-Alpha

### Included in this update
- Added a Shizuku UserService-backed file-access implementation.
- Added experimental Shizuku-assisted directory listing and directory operations.
- Replaced the unsupported direct Shizuku process API approach with the UserService API.
- Fixed scrolling on the main Home, Setup, Settings, information, and Beat Saber tools screens.
- Updated app version metadata and build artifact naming to PA1.03.

### Verification status
- The PA1.03 source compiled successfully in GitHub Actions.
- Protected-folder access has **not yet been confirmed on a physical Quest headset**. Build success confirms compilation only; it does not guarantee access to every Android / Horizon OS protected path.
- Report the exact folder and error if a directory remains inaccessible.

### Known limitations
- Android all-files access alone does not grant access to every protected app-data directory.
- Shizuku must be running and BSFM must be authorized; the UserService must also connect successfully.
- Quest firmware and Android / Horizon OS restrictions may still prevent access to some paths.
- Mod catalog browsing is experimental and is not a complete QMOD installer.
- Installed-mod detection, a persistent Beat Saber version selector, and a deduplicated version-filtered mod catalog are still planned.
- ZIP backup / restore covers only files visible in the Mods folder and may overwrite files during restore.

### Safety
Back up important data before file operations. Test deletion and restore with harmless files before using them on real Beat Saber data.

## PA1.01 — Pre-Alpha

### Included in this update
- Added an in-app **Setup** tab with seven steps covering the project page, APK download, Developer Mode, sideloading, permissions, optional WebADB access, and careful testing.
- Added setup-platform guidance for Windows 10, Windows 11, macOS 16 Tahoe and later, ChromeOS, and Android.
- Clarified that BSFM runs standalone on Quest; a computer or Android device is recommended for installation and troubleshooting, but a PC is not required for everyday use.
- Added the reminder that headset-side authorization may be required when connecting through WebADB.
- Clarified that WebADB is only needed for the additional storage-access step, not normal standalone use.
- Expanded warnings about protected Beat Saber directories and Android / Horizon OS access restrictions.

BSFM remains experimental pre-alpha software. Features and device compatibility may change between builds.
