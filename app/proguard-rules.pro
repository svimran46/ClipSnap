# youtubedl-android parses yt-dlp's JSON into these classes with Jackson (reflection),
# and unpacks its bundled Python/ffmpeg with commons-compress.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-dontwarn com.fasterxml.jackson.databind.ext.**
-keep class org.apache.commons.compress.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.brotli.dec.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.objectweb.asm.**

# Release builds: drop Log.d / Log.v calls (debug detail, e.g. every yt-dlp output line and the
# accessibility service's button-matching notes). Log.i/w/e status lines stay for bug reports.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
