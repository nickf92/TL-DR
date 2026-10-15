## 2024-05-24 - Pre-compiling Regex in text processing
**Learning:** In a codebase heavily relying on text parsing (STT engine), inline Regex compilation can cause significant overhead.
**Action:** Always pre-compile `Regex` instances into `companion object` constants when used inside text manipulation loops like `TextCleaner.kt` and `BpeTokenizer.kt`.
## 2024-05-24 - Primitive Array Initialization Overhead
**Learning:** In tight audio processing loops, using Kotlin closure-based array initializers like `ShortArray(size) { ... }` or `FloatArray(size) { ... }` generates unnecessary JVM object allocations for closures, creating avoidable GC pressure.
**Action:** Always pre-allocate primitive arrays with an explicit size (e.g., `val arr = ShortArray(size)`) and assign values using a classical `for` loop in hot paths.
