## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.
## 2024-05-24 - [Command Injection via FFmpegKit]
**Vulnerability:** Constructing shell commands for FFmpegKit via string concatenation and manual escaping.
**Learning:** Using `FFmpegKit.executeAsync(commandString)` with manually escaped user inputs (like file paths) is vulnerable to command injection if the escaping is incomplete or flawed.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` to pass commands as a safe array of strings instead of building a single string command.
