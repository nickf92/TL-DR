## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.

## 2026-07-30 - [CRITICAL] FFmpeg Command Injection Vulnerability
**Vulnerability:** Constructing FFmpeg commands using string concatenation and `FFmpegKit.executeAsync` opens up the application to command/argument injection attacks if an attacker can manipulate the input file path.
**Learning:** Even with basic escaping like replacing `\` and `"`, shell execution APIs that parse full strings are inherently risky and can often be bypassed.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` which passes command arguments as an array of strings. This delegates the argument separation to the API itself, completely bypassing the risks of string-based injection.
