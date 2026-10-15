## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-08-19 - JNI Overhead in ONNX Direct NIO Buffers
**Learning:** Accessing `FloatBuffer` elements individually using `.get(i)` inside tight loops (like logits processing) causes massive JNI boundary-crossing overhead, as these are often Direct NIO Buffers backed by native memory.
**Action:** Always pre-allocate a primitive array (e.g., `FloatArray`) outside the loop and use a bulk `.get(array, offset, length)` operation to read from the buffer, wrapping it in `buffer.position()` saves and restores to prevent side effects.
