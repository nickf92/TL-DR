## 2024-07-28 - [Privacy/Availability] Unintended Auto-Backup in Privacy-First App
**Vulnerability:** `android:allowBackup="true"` was enabled in `AndroidManifest.xml` in an app designed specifically for privacy-first, on-device only processing of sensitive audio and text.
**Learning:** This exposes sensitive user app data to Google Drive backups by default, contradicting the app's privacy promise. Furthermore, since the database is encrypted using a key derived from the Android Keystore (which is hardware-backed and NOT included in Google Drive backups), restoring the app to a new device from a backup would result in an unusable, corrupted database state.
**Prevention:** Always disable `allowBackup` (`android:allowBackup="false"`) in privacy-focused Android applications, especially when relying on Keystore for database encryption, unless explicitly managing `backupAgent` and `dataExtractionRules`.

## 2024-05-18 - [Fix Argument Injection in FFmpeg execution]
**Vulnerability:** Found a command/argument injection vulnerability in FFmpeg execution `FFmpegKit.executeAsync(command)` where user inputs (paths) were only escaped with `replace` logic and placed directly into a command string instead of safely passed as program arguments.
**Learning:** `FFmpegKit.executeAsync(String)` executes the entire string which can be vulnerable to argument injection or parsing bypass if paths contain quotes or spaces.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` to pass commands as a safe array of strings instead of building a single string command to avoid command/argument injection vulnerabilities.
