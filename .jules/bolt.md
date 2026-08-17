## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## $(date +%Y-%m-%d) - Optimize FloatBuffer JNI access overhead
**Learning:** Calling `.get(i)` inside a tight loop on a DirectByteBuffer (`FloatBuffer` from ONNX) causes huge JNI boundary crossing overhead and destroys performance.
**Action:** Use bulk `.get(array, offset, length)` to extract primitive data into a reusable Kotlin primitive array when processing ML tensors or ONNX buffers.
