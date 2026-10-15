## 2024-05-24 - FFmpegKit Command Injection
**Vulnerability:** Command injection vulnerability via `FFmpegKit.executeAsync(command)` when concatenating file paths into string commands.
**Learning:** Even if quotes are escaped, string commands passed to FFmpegKit can be manipulated if malicious inputs are crafted. Building command strings is inherently unsafe for external command execution.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` to pass arguments safely.

## 2024-05-24 - FFmpegKit Command Injection
**Vulnerability:** Command injection vulnerability via `FFmpegKit.executeAsync(command)` when concatenating file paths into string commands.
**Learning:** Even if quotes are escaped, string commands passed to FFmpegKit can be manipulated if malicious inputs are crafted. Building command strings is inherently unsafe for external command execution.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(arrayOf(...))` to pass arguments safely.
