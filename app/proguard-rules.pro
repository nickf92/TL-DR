# ProGuard rules for Sherpa-ONNX
-keep class com.k2fsa.sherpa.onnx.** { *; }

# ProGuard rules for FFmpegKit
-keep class com.arthenica.ffmpegkit.** { *; }
-keep class com.arthenica.smartexception.** { *; }

# ProGuard rules for SQLCipher
-keep,includedescriptorclasses class net.zetetic.database.** { *; }
-keep,includedescriptorclasses interface net.zetetic.database.** { *; }

# Room Database Rules
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class it.tldl.app.core.database.** { *; }
-dontwarn androidx.room.paging.**

