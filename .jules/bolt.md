## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2025-02-15 - NIO Buffer Access Overhead
**Learning:** Calling `.get(i)` inside tight loops on ONNX Runtime Direct NIO Buffers (e.g., `FloatBuffer`) causes massive JNI/bounds-checking overhead.
**Action:** Use a bulk `.get(array, offset, length)` operation into a reusable Kotlin primitive array pre-allocated outside the loop. Always explicitly save and restore the buffer's `position()` to avoid unintended side effects.
