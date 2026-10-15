## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-05-25 - ONNX Runtime Direct NIO Buffer overhead
**Learning:** Calling `.get(i)` on ONNX Runtime Direct NIO Buffers (like `FloatBuffer`) inside tight loops causes massive JNI and bounds-checking overhead, which severely degrades inference performance on Android.
**Action:** Always pre-allocate a reusable Kotlin primitive array (e.g., `FloatArray`) and use a bulk `.get(array, offset, length)` operation before iterating over the data.
