## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.
## 2024-08-11 - [Command Injection] FFmpegKit Command Execution Vulnerability
**Vulnerability:** `FFmpegKit.executeAsync()` was called by concatenating a string that included file paths derived from user input, allowing for command or argument injection if a maliciously crafted filename (e.g. containing quotes or bash separators) bypassed simple escaping.
**Learning:** String concatenation for executing shell-like commands is inherently unsafe and brittle.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` to safely pass arguments directly to the binary, bypassing the shell interpreter completely.
