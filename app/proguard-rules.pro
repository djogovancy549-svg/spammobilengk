# Obfuscation & Release Hardening Rules
-keepattributes Signature,InnerClasses,EnclosingMethod

# Keep data model classes intact
-keep class com.example.model.** { *; }

# Strip debug/verbose/info logs in release builds to avoid leaking runtime details
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
