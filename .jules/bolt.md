## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - Bulk FloatBuffer extraction for tight ONNX model loops
**Learning:** Calling `.get(i)` inside tight generation loops for NIO FloatBuffers (especially Direct ones from ONNX models) causes massive bounds-checking/JNI overhead on the JVM, significantly slowing down token generation.
**Action:** When extracting data from NIO `FloatBuffer` instances, avoid iterating with `.get(i)`. Pre-allocate a primitive `FloatArray` outside the loop, correctly save/restore the buffer's position, and use a bulk `.get(array, offset, length)` to retrieve data into the array. Iterate over the local primitive array instead.
