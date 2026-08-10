## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-05-18 - Avoid `.get(i)` on ONNX Runtime Direct NIO Buffers in Tight Loops
**Learning:** Calling `.get(i)` on an ONNX Direct Memory/NIO `FloatBuffer` inside a tight loop incurs massive JNI/native-boundary overhead for every iteration.
**Action:** Always replace per-element access loops with a single bulk `.get(array, offset, length)` call into a reusable primitive array allocated outside the loop. Remember to safely save and restore the buffer's `position()` to avoid unintended side effects, and alias nullable reused arrays to local non-nullable references to avoid repeated `!!` checks.
