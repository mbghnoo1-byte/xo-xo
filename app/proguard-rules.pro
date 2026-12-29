# R8 / ProGuard Rules for XO Release

# Strip debug, verbose, and info logging
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep Firebase Messaging & Google Play Services
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**

# Keep WebRTC & Stream WebRTC classes
-keep class io.getstream.** { *; }
-keep class org.webrtc.** { *; }
-dontwarn io.getstream.**
-dontwarn org.webrtc.**

# Keep XO data, crypto, and notifications packages
-keep class com.xo.app.data.** { *; }
-keep class com.xo.app.crypto.** { *; }
-keep class com.xo.app.notifications.** { *; }

# Keep @Keep annotated symbols
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclasseswithmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}

# Keep Compose runtime essentials
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep org.json
-keep class org.json.** { *; }
