## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - ONNX Direct NIO Buffer Access Optimization
**Learning:** Accessing Java NIO `FloatBuffer` instances (like those returned by ONNX Runtime) using item-by-item `.get(i)` inside tight loops incurs huge JNI overhead and bounds-checking costs, severely impacting text generation token loops.
**Action:** When working with ONNX tensor buffers, always use bulk array reads `.get(array, 0, length)` with a pre-allocated reusable Kotlin primitive array. Be careful to save and restore the buffer's `position()` state to avoid bugs.
