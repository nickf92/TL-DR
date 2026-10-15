## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.

## 2024-08-17 - Prevent Command/Argument Injection in FFmpegKit
**Vulnerability:** Constructing FFmpeg commands as single strings and using `FFmpegKit.executeAsync` can lead to command and argument injection if input files contain malicious names (even if escaped).
**Learning:** `FFmpegKit` provides `executeWithArgumentsAsync` to pass parameters as a safe array of strings, which avoids shell interpretation of characters entirely.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` for FFmpeg commands instead of `executeAsync` with string concatenation.
