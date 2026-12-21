# ProGuard / R8 rules for Math Genius (Phase 7 Production Release Hardening)

# 1. Room database & generated implementations
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# 2. Retrofit API interfaces & Kotlin suspend continuation signatures
-keep,allowobfuscation,allowshrinking interface com.mathgenius.app.data.remote.MathGeniusAiApi { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# 3. Kotlinx Serialization DTOs & generated companion/serializer classes
-keepattributes *Annotation*
-keep,includedescriptorclasses class com.mathgenius.app.data.remote.**$$serializer { *; }
-keepclassmembers class com.mathgenius.app.data.remote.** {
    *** Companion;
}
-keepclasseswithmembers class com.mathgenius.app.data.remote.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 4. OkHttp / Retrofit optional platform warnings (safe to silence on Android)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.Platform$Java8
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement

# 5. ML Kit Text Recognition & CameraX reflection safety
-keep class com.google.mlkit.vision.text.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
