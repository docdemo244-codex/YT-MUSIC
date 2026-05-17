# ProGuard rules for YT Music
-keep class com.ytmusic.app.** { *; }
-keep class androidx.media3.** { *; }
-keep class io.ktor.** { *; }
-keepattributes Signature
-keepattributes *Annotation*

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class * {
    @kotlinx.serialization.* <fields>;
}
-keep,includedescriptorclasses class com.ytmusic.app.**$$serializer { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Coil
-dontwarn coil.**

# Koin
-keep class org.koin.** { *; }

# NewPipeExtractor - Rhino JS engine (requerido para descifrado de firmas de YouTube)
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-keep class org.schabi.newpipe.extractor.** { *; }
