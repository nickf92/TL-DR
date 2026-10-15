## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - ONNX floatBuffer performance fix (Direct NIO Buffers)
**Learning:** In hot STT generation loops interacting with ONNX Runtime Direct NIO Buffers (like `FloatBuffer`), avoiding `.get(i)` is critical to prevent JNI/bounds-checking overhead on every iteration.
**Action:** Always pre-allocate a reusable Kotlin primitive array (`FloatArray`) outside the generation loop. Inside the loop, use a bulk `.get(array, offset, length)` operation, explicitly saving and restoring the buffer's `.position()` to prevent side effects in subsequent operations.
