## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-05-25 - ONNX Buffer Access
**Learning:** Calling `.get(i)` element-by-element inside a hot loop on a NIO buffer is very slow due to JNI boundary crossings or bounds checking.
**Action:** Always use a bulk copy (`floatBuffer.get(arr, 0, length)`) into a reusable, locally-scoped primitive array when reading from ONNX direct buffers to prevent massive JNI overhead.
