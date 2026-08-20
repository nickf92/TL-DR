## 2024-05-24 - Command Injection in FFmpegKit
**Vulnerability:** Constructing string-based commands for FFmpegKit using unsanitized file paths (even if attempting naive `.replace` escaping) allows for command injection.
**Learning:** Naive `.replace()` escaping for absolute paths is insufficient and error-prone. The `executeAsync(String command)` method interprets the entire string as a command line, making it susceptible to injection if a malicious filename is used.
**Prevention:** Always use `executeWithArgumentsAsync(arrayOf(...))` which explicitly passes arguments as an array, completely bypassing shell-like command interpretation and mitigating injection risks.
