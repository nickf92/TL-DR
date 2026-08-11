## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-05-24 - ONNX Direct Buffer Access Overhead
**Learning:** In tight ONNX generation loops, repeatedly calling `floatBuffer.get(i)` causes massive JNI/bounds-checking overhead.
**Action:** When working with direct NIO buffers in performance-critical paths, always pre-allocate a reusable Kotlin primitive array outside the loop and use a bulk `.get(array, offset, length)` operation, remembering to safely save and restore the buffer's position.
