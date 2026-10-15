## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - ONNX Direct NIO FloatBuffer reads
**Learning:** Calling `.get(i)` inside tight loops when reading ONNX Direct NIO `FloatBuffer`s incurs massive JNI/bounds-checking overhead.
**Action:** Use a bulk `.get(array, offset, length)` operation, allocating the reusable array outside the loop to minimize GC pressure, and always save/restore the buffer's `position()`.
