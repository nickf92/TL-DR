## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - Bulk loading FloatBuffer in TextCleaner.kt
**Learning:** Calling `floatBuffer.get(i)` inside a hot loop traversing ONNX outputs introduces severe JNI boundary crossing and bounds-checking overhead per token.
**Action:** Always pre-allocate a reusable Kotlin primitive array and use bulk `floatBuffer.get(array, offset, length)` to move data out of direct NIO buffers before processing in tight loops.
