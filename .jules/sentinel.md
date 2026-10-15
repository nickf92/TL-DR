## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.
## 2024-10-31 - Command Injection Risk in FFmpegKit
**Vulnerability:** Command string concatenation using `FFmpegKit.executeAsync(command)` allows argument/command injection if a malicious filename bypasses custom string escaping logic.
**Learning:** Manual escaping of quotes and backslashes for bash commands is brittle. Android apps processing untrusted files must avoid shell interpretation.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` to pass commands as a safe array of strings, ensuring arguments are handled directly by the library without shell interpretation.
