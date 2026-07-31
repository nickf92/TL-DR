## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.

## 2026-07-31 - [Command Injection] FFmpegKit string command execution
**Vulnerability:** Constructing FFmpeg commands by string concatenation and passing them to `FFmpegKit.executeAsync(command)` even with manual escaping creates a command injection vulnerability.
**Learning:** Maliciously crafted file paths or filenames could bypass basic regex replacements and execute arbitrary FFmpeg commands.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` to safely pass commands as a string array.
