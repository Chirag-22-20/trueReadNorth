# TrueReadLink release (R8) rules.

# Readable crash reports in Crashlytics.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Gson serialises these by reflection; renaming or stripping fields breaks the server contract.
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-keep class com.sujanix.truereadlink.data.model.** { *; }
-keep class com.sujanix.truereadlink.data.remote.request.** { *; }
-keep class com.sujanix.truereadlink.data.remote.response.** { *; }
-keep class com.sujanix.truereadlink.data.local.entity.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken

# Retrofit interfaces and suspend signatures.
-keep,allowobfuscation interface com.sujanix.truereadlink.data.remote.UserApi
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# AIDL contract with the separately installed Engine APK (descriptor strings must match).
-keep class com.sujanix.trueread.engine.ITrueReadEngine { *; }
-keep class com.sujanix.trueread.engine.ITrueReadEngine$* { *; }

# AWS SDK uses reflection for its config and transfer service.
-keep class com.amazonaws.** { *; }
-dontwarn com.amazonaws.**

# OkHttp optional TLS providers that are not packaged on Android.
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# Release builds drop debug/info logs (intent extras, FCM token, file paths, reading details
# and consumer data went to logcat). Warnings and errors stay for field diagnosis.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# R8 (AGP 8.7) fails optimising CameraX 1.0.1's CameraUseCaseAdapter.updateViewPort
# ("Unused argument with users"); leave that class as it is.
-keepclassmembers class androidx.camera.core.internal.CameraUseCaseAdapter { *; }

# Retrofit 2.9 does not ship R8 full-mode rules (2.10+ does). Without these, release builds lose
# the generic types of service methods: "Response must include generic type" (getMrSubdiv).
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepattributes AnnotationDefault
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-if interface * { @retrofit2.http.* public *** *(...); }
-keep,allowoptimization,allowshrinking,allowobfuscation class <3>
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
