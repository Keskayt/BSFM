# BSFM update notes

## vPA1.01 — Pre-Alpha

### Included in this update
- Added an in-app **Setup** tab with seven steps covering the project page, APK download, Developer Mode, sideloading, permissions, optional WebADB access, and careful testing.
- Added setup-platform guidance for Windows 10, Windows 11, macOS 16 Tahoe and later, ChromeOS, and Android.
- Clarified that BSFM runs standalone on Quest; a computer or Android device is recommended for installation and troubleshooting, but a PC is not required for everyday use.
- Added the reminder that headset-side authorization may be required when connecting through WebADB.
- Clarified that WebADB is only needed for the additional storage-access step, not normal standalone use.
- Expanded warnings about protected Beat Saber directories and Android / Horizon OS access restrictions.

### Existing experimental capabilities
- File browsing and basic file operations for accessible storage.
- Beat Saber installation detection and folder-access diagnostics.
- Experimental mod catalog / mod-folder tools, subject to the current build's access and compatibility limitations.
- Shizuku connection-state checks and basic storage diagnostics.

### Known limitations
- Full access to protected Beat Saber directories is not guaranteed.
- WebADB/AppOps access depends on the headset OS, app permissions, and correct package configuration.
- Shizuku being installed or authorized does not automatically mean privileged file operations are implemented.
- Back up important data before deletion, restore, or other file operations.

### Planned for a future update — not included in vPA1.01
- Installed-mod detection in a dedicated Mods screen.
- A persistent Beat Saber game-version selector.
- A single deduplicated mod catalog filtered to the selected game version.
- Clear installed / compatible status for catalog entries.

BSFM remains experimental pre-alpha software. Features and device compatibility may change between builds.
