## 2026-08-09 - [Command Injection via FFmpegKit]
**Vulnerability:** Command injection through crafted file paths passed to `FFmpegKit.executeAsync(stringCommand)`.
**Learning:** Even with basic escaping, passing complex file paths via string concatenation into `executeAsync` is unsafe and can lead to argument injection if file paths contain spaces or quotes.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` to construct commands safely, delegating argument parsing securely.
