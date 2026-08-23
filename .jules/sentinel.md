## 2024-05-24 - Command Injection Vulnerability in FFmpegKit
**Vulnerability:** Command injection due to building FFmpeg string arguments using untrusted input (absolute path to audio files).
**Learning:** `FFmpegKit.executeAsync` expects a single string argument and can be susceptible to command injection if arguments are built with unsafe input.
**Prevention:** Use `FFmpegKit.executeWithArgumentsAsync` and supply an array of strings, properly isolating flags from values to avoid command injection entirely.
## 2024-05-24 - Command Injection Vulnerability in FFmpegKit
**Vulnerability:** Command injection due to building FFmpeg string arguments using untrusted input (absolute path to audio files).
**Learning:** `FFmpegKit.executeAsync` expects a single string argument and can be susceptible to command injection if arguments are built with unsafe input. Always append to `.jules/sentinel.md` rather than overwriting it, as that destroys previous agent learnings.
**Prevention:** Use `FFmpegKit.executeWithArgumentsAsync` and supply an array of strings, properly isolating flags from values to avoid command injection entirely. When updating agent journals, use append `>>` in shell scripts instead of overwrite `>`.
