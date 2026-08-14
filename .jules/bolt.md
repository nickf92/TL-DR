## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - ONNX Runtime Direct NIO Buffers Overhead
**Learning:** Calling `.get(i)` inside tight loops on ONNX Runtime Direct NIO Buffers (like `FloatBuffer`) incurs massive JNI/bounds-checking overhead.
**Action:** Use a bulk `.get(array, offset, length)` operation. To prevent GC pressure, allocate a reusable Kotlin primitive array outside the loop, and explicitly save/restore the buffer's `position()` to avoid unintended side effects.
