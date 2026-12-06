-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# youtubedl-android / yausername native wrappers y Apache Commons Compress
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
-keep class org.apache.commons.compress.** { *; }
-dontwarn org.apache.commons.compress.**

# Coroutines y Kotlin
-dontwarn kotlinx.coroutines.**
-dontwarn kotlin.reflect.**

# Room y SQLite
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}

# Google Play Services / Auth
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
