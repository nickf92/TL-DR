## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - Avoiding micro-optimizations with no measurable impact
**Learning:** In Kotlin, primitive array builder functions like `ShortArray(size) { i -> ... }` are `inline` functions that compile directly to a virtually identical `for` loop in JVM bytecode without closure allocation overhead. Replacing them with manual array instantiation and `for` loops is a micro-optimization that yields zero measurable performance improvement and sacrifices readability.
**Action:** Do not attempt to "optimize" Kotlin's standard library inline array builders into manual `for` loops. Focus on real bottlenecks like JNI boundary crossing or large algorithmic inefficiencies.

## 2024-05-24 - JNI FloatBuffer access overhead in ML loops
**Learning:** Accessing a direct JNI `FloatBuffer` element-by-element using `.get(i)` inside a tight generation loop (like LLM token sampling) causes massive JNI bounds-checking overhead, significantly slowing down text generation.
**Action:** When interacting with ONNX Runtime Direct NIO Buffers (e.g., `FloatBuffer`), use a bulk `.get(array, offset, length)` operation. Pre-allocate the reusable Kotlin primitive array outside the loop to prevent GC pressure, and explicitly save/restore the buffer's `position()`.
