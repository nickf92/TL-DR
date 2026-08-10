## 2024-05-15 - [FFmpegKit Command Injection]
**Vulnerability:** Command injection and brittle path handling when manually escaping strings and concatenating them into a single command for `FFmpegKit.executeAsync`.
**Learning:** `FFmpegKit.executeAsync(String command)` is vulnerable to injection if input paths (which can contain spaces, quotes, or shell variables) are not perfectly sanitized.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` which passes arguments safely bypassing shell parsing.
