# BSFM — Beat Saber File Manager

**Development version:** `vAlpha.1.00`

An Android/Meta Quest-oriented file manager with Beat Saber-aware tools planned as first-class features.

## Current prototype (0.1.0)
- Dark hybrid UI with Home, Files, Beat Saber, Discover, and Settings sections.
- Shared-storage permission flow (`MANAGE_EXTERNAL_STORAGE`), with a permission prompt on Home and Files.
- Browse accessible shared storage.
- Create folders and inspect file sizes / modified dates.
- Confirm-before-delete dialog.
- Storage usage overview.
- Home and Files shortcuts for the Beat Saber OBB and app-data folders.
- Beat Saber package detection and separate Shizuku-installed / folder-access error messages.
- GitHub Actions workflow to build a debug APK.

## Important limitations
- This is an early foundation, not a finished file manager or mod manager.
- Android all-files access does not grant access to every protected app-private directory.
- Shizuku privileged file operations, MBF integration, GitHub mod discovery, `.qmod` installation, and `.whacker` routing are not implemented yet. Detecting that the Shizuku app is installed is not the same as connecting to its service.
- Deletion currently uses the filesystem API; add backup/undo and more robust safeguards before broad release.
- Test on a Quest 3 before relying on any filesystem behavior.

## Build
Requires JDK 17 and Android SDK Platform 35:
```bash
gradle assembleDebug
```
APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Cloud build
Push to GitHub and open Actions → Build BSFM APK. Download the `BSFM-debug-apk` artifact from the workflow run.


## vPA1.01 Pre-Alpha feature build

This development build adds:
- Live Quest mod catalog loading from the public BSQMods feed
- Direct QMOD downloads when the feed exposes a verified release asset URL
- APK handoff to Android's package installer
- Accessible Beat Saber Mods folder listing and individual file deletion
- ZIP backup and ZIP restore of the visible Mods folder
- Catalog display of dependency and target-game-version metadata
- Storage analyzer for up to 4,000 readable files
- Basic diagnostics for storage permission, Shizuku state, Beat Saber detection, and Mods folder readability

Important limitations:
- Mod catalog entries without a direct release URL are shown without a download action.
- Downloading a QMOD is not the same as installing it. Full QMOD extraction, dependency resolution, compatibility enforcement, and privileged protected-folder writes are not implemented in this build.
- Backup/restore is not a full game backup. It only archives files visible in the Beat Saber Mods folder. Restore can overwrite files in that folder and should only be used after making a fresh backup.
- Shizuku connection status is displayed, but Shizuku-powered file operations are not implemented yet.
- MBF is not treated as a private API. Its supported browser workflow remains separate.
- Storage scans can only inspect files Horizon OS makes accessible to BSFM.

This is an experimental pre-alpha build. Download and use at your own risk. Back up important data before file operations.
