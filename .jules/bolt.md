## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-05-25 - ONNX JNI Optimization in Kotlin
**Learning:** Iterating over an NIO `FloatBuffer` element-by-element using `.get(i)` inside a hot loop causes massive JNI boundary-crossing overhead in Android/Kotlin apps using ONNX Runtime.
**Action:** Always prefer bulk reading with `FloatBuffer.get(array, offset, length)` into a pre-allocated, reusable Kotlin primitive array when processing ML tensors or logits. Remember to explicitly track and reset the `FloatBuffer.position()`.
