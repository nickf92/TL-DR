## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-05-25 - Avoid Direct JNI Buffer Access in Tight Loops
**Learning:** Calling `.get(i)` on ONNX Runtime Direct NIO Buffers (like `FloatBuffer`) inside tight loops incurs massive JNI and bounds-checking overhead, which severely degrades performance, especially in STT token generation loops.
**Action:** Always pre-allocate a reusable Kotlin primitive array outside the loop and use a bulk `.get(array, offset, length)` operation to copy the required data into the array before iterating over the primitive array.
