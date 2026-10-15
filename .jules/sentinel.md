## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.
## 2025-02-27 - FFmpegKit Command Injection Fix
**Vulnerability:** String-based command construction via `executeAsync` in `FFmpegAudioDecoder.kt` allowed for argument injection and improper path handling if file paths contained unescaped characters.
**Learning:** Manual path escaping string logic (`.replace("\\", "\\\\").replace("\"", "\\\"")`) is error-prone and doesn't fully protect against command injection when building string commands.
**Prevention:** Always use argument arrays and `executeWithArgumentsAsync` when interacting with FFmpegKit to ensure safe execution and correct handling of file paths, preventing argument/command injection.
