# Progress messages are left out of the release build.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
# Readable crash reports.
-keepattributes SourceFile,LineNumberTable
# Optional logging and security libraries that OkHttp looks for but doesn't need on Android.
-dontwarn org.slf4j.**
