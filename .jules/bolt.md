## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-11-20 - Bulk reading JNI Direct Buffers
**Learning:** Calling `.get(i)` inside a tight loop on a direct `FloatBuffer` from JNI (e.g. in ONNX Runtime ML code) is extremely slow due to boundary crossing overhead for every iteration.
**Action:** Always replace element-wise buffer reads with bulk reads (`floatBuffer.get(array, offset, length)`) into a reusable standard Kotlin array (e.g. `FloatArray`) allocated outside the loop to avoid GC pressure.
