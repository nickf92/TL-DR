## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.

## 2026-08-02 - [CRITICAL] Command Injection in FFmpegKit
**Vulnerability:** Command string concatenation for FFmpeg execution `FFmpegKit.executeAsync("-y -i \"$escapedInput\" ...")` allowed command injection if user-provided files contain specially crafted filenames (e.g. `$(rm -rf /).mp3` escaping the quotes).
**Learning:** Even with basic escaping, executing arbitrary processes with dynamically constructed strings opens up command injection vectors on the host system.
**Prevention:** Always use the argument array variants of execution APIs (e.g., `FFmpegKit.executeWithArgumentsAsync(arrayOf("-i", inputFile, ...))`) to safely pass parameters to external executables, preventing any interpretation of the inputs by a shell.
