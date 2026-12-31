# Keep Room 3 entities, Kotlin serialization, Hilt, ONNX Runtime, ML Kit, Media3, and PDFBox
-keepattributes *Annotation*,InnerClasses,Signature,EnclosingMethod,SourceFile,LineNumberTable
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
    static *** Companion;
}
-keepclassmembers class * extends kotlinx.serialization.internal.GeneratedSerializer { *; }
-keepclassmembers class com.omnisense.** {
    *** serializer();
}

# ONNX Runtime JNI classes
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# SQLite bundled JNI
-keep class androidx.sqlite.driver.bundled.** { *; }

# ML Kit / Play Services optional references
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# MediaPipe Image Generator, Google Flogger (stack-based caller lookup), & Protobuf
-keep class com.google.mediapipe.** { *; }
-keep class com.google.common.flogger.** { *; }
-keep class * extends com.google.common.flogger.backend.LoggerBackend { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.common.flogger.**
-dontwarn com.google.protobuf.**

# Media3 local playback
-keep class androidx.media3.exoplayer.** { *; }
-dontwarn androidx.media3.**

# PDFBox Android font/codec optional dependencies
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.apache.commons.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
