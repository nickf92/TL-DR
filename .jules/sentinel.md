## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.
## 2024-05-24 - [Command Injection in FFmpegKit]
**Vulnerability:** Command injection in FFmpeg audio decoder due to concatenating variables (like file paths) into a single command string for `FFmpegKit.executeAsync`.
**Learning:** Using `replace("\\", "\\\\")` on paths is not enough to secure against injection if the concatenated string is parsed by a shell or FFmpegKit's internal command parser.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync` and pass a string array, allowing the arguments to be handled safely without explicit quoting or concatenation.
