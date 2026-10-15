## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-05-25 - ONNX JNI Bulk Buffer Access
**Learning:** In tight ML processing loops (e.g., SmolLM token generation in `TextCleaner.kt`), calling `.get(i)` element-wise on a Direct NIO `FloatBuffer` causes severe JNI crossing overhead.
**Action:** Use a bulk `FloatBuffer.get(float[])` read into a pre-allocated, reusable primitive array to minimize JNI boundary crossings when reading logits tensors. Always explicitly save and restore the buffer `.position()` to prevent state corruption.
