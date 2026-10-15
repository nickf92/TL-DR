## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.
## 2024-05-18 - Parameterized execution for FFmpegKit
**Vulnerability:** Command injection and insecure file path handling due to building a single string command to execute with `FFmpegKit.executeAsync`.
**Learning:** Manual escaping of quotes and backslashes in shell commands via Kotlin strings is highly error-prone and does not account for all edge cases when interacting with FFmpegKit parsing logic.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` to pass commands as a safe array of strings, ensuring proper parameterization and avoiding string concatenation for shell commands.
