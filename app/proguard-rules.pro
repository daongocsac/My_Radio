# Keep Room entities, DAOs, TypeConverters, and database subclasses
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * {
    @androidx.room.TypeConverter *;
}

# Keep Media3 / ExoPlayer classes referenced via reflection
-keep class androidx.media3.exoplayer.hls.** { *; }
-dontwarn androidx.media3.**

# Keep OkHttp / Okio optional platform annotations quiet
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# Preserve line numbers for readable crash reports
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,RuntimeVisibleAnnotations
