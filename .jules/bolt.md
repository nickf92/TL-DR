## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - ONNX Direct NIO Buffer access
**Learning:** Reading from a direct `FloatBuffer` element-by-element (e.g., `floatBuffer.get(i)`) inside tight loops in Java/Kotlin (Android) incurs a heavy JNI overhead, which becomes a severe bottleneck for ML tensor outputs processing (like ONNX logits).
**Action:** Always use a bulk `.get(array, offset, length)` operation into a pre-allocated reusable Kotlin primitive array when working with ONNX NIO Buffers to reduce JNI crossings to O(1) and avoid GC pressure.
