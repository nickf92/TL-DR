## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-07-30 - ONNX Runtime DirectBuffer overhead
**Learning:** Calling `.get(i)` inside a tight loop on a Direct NIO `FloatBuffer` returned by ONNX Runtime incurs massive JNI/bounds-checking overhead per element. In large vocabulary language models, this creates a severe bottleneck (e.g. millions of calls per token generation).
**Action:** Always allocate a reusable `FloatArray` outside the loop, use `buffer.position(offset)` and `buffer.get(array, 0, length)` to copy the data in bulk across the boundary once, and iterate over the Kotlin array instead.
