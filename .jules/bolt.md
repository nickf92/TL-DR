## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-05-24 - Bulk buffer reads for ONNX runtime optimizations
**Learning:** Calling `.get(i)` inside tight loops on ONNX Runtime Direct NIO Buffers (like `FloatBuffer`) incurs massive JNI and bounds-checking overhead.
**Action:** When extracting data from `FloatBuffer`, pre-allocate a reusable Kotlin primitive array outside the loop and use a bulk `.get(array, offset, length)` operation, remembering to explicitly save and restore the buffer's position.
