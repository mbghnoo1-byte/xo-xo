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

# Keep WebRTC classes if present
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Keep Compose runtime essentials
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep org.json
-keep class org.json.** { *; }
