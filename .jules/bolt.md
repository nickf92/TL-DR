## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-05-25 - ONNX FloatBuffer Loop Overhead
**Learning:** Calling `.get(i)` element-by-element inside tight token generation loops on Direct NIO `FloatBuffer` instances causes massive JNI boundary-crossing and bounds-checking overhead, significantly slowing down local LLMs (like SmolLM).
**Action:** Use a reusable primitive `FloatArray` (allocated outside the main loop) and perform a bulk `floatBuffer.get(arr, 0, length)` operation, iterating over the array natively on the JVM heap. Ensure the buffer's position is saved and restored explicitly.
