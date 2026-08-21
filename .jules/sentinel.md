## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.

## 2024-08-01 - [Command Injection] Command injection via string concatenation in FFmpegKit
**Vulnerability:** String concatenation was used to construct commands in `FFmpegKit.executeAsync(command)`. Even with manual escaping logic, building commands as single strings using file paths can lead to command/argument injection or application crashes.
**Learning:** Hardcoded manual replacement logic (`.replace(...)`) is brittle and prone to bypasses or incorrect formatting, especially on different operating systems or environments.
**Prevention:** Always use parameterized execution like `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` which explicitly passes arguments safely to the underlying binary without risk of injection.
