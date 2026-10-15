## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2026-08-03 - Optimizing ONNX Direct NIO Buffer reads
**Learning:** Reading element-by-element from Direct NIO Buffers (like `FloatBuffer.get(i)`) returned by ONNX Runtime inside tight decoding loops incurs huge JNI and bounds-checking overhead.
**Action:** Always pre-allocate a reusable Kotlin primitive array (e.g., `FloatArray`) outside the loop and use a bulk `.get(array, offset, limit)` read before iterating.
