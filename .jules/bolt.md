## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - JNI overhead in ONNX NIO Buffer access
**Learning:** Calling `.get(i)` on a direct NIO `FloatBuffer` (like those returned by ONNX Runtime) inside a tight loop incurs massive JNI and bounds-checking overhead, completely bottlenecking performance when evaluating logits.
**Action:** Always use a bulk `.get(array, offset, length)` operation into a pre-allocated, reusable Kotlin primitive array outside the loop. Remember to save and restore the `FloatBuffer`'s `position()` to avoid unintended side-effects.
