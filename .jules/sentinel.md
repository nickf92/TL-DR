## 2024-05-18 - Prevent Command Injection in FFmpegKit
**Vulnerability:** Constructing FFmpegKit commands via string interpolation and `executeAsync` can allow command or argument injection if file paths contain crafted characters, even with rudimentary escaping attempts.
**Learning:** Using `FFmpegKit.executeAsync(String)` with dynamically built strings is inherently risky, as standard escaping mechanisms (`\"`, `\\`) may be insufficient or bypassed by FFmpeg's internal parsing.
**Prevention:** Always use `FFmpegKit.executeWithArgumentsAsync(Array<String>)` to pass arguments discretely. This prevents path strings from being interpreted as multiple arguments or separate commands.
