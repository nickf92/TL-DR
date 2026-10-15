## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.

## 2024-08-02 - ONNX FloatBuffer iteration overhead
**Learning:** In ONNX decoding loops, using `.get(i)` on Direct NIO Buffers (like `FloatBuffer`) inside a tight loop causes massive JNI and bounds-checking overhead.
**Action:** Always pre-allocate a primitive array (e.g., `FloatArray`) outside the loop, reposition the buffer using `.position()`, and use a bulk `.get(array, offset, length)` to copy the necessary data into the primitive array before iterating over it locally.
