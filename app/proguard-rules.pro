# GRAV-0 R8/ProGuard rules (lean release configuration; no blanket -dontshrink / -dontobfuscate)

# Keep readable source file & line numbers in crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# AndroidViewModel subclasses are instantiated reflectively by ViewModelProvider
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}

# Preserve enum values()/valueOf() metadata for safe lookup across R8 optimization
-keepclassmembers enum com.example.game.GameLanguage {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve FileProvider referenced in AndroidManifest.xml under R8 + shrinkResources
-keep class androidx.core.content.FileProvider { *; }

# Ensure BuildConfig version constants remain readable if inspected by diagnostics
-keepclassmembers class com.example.BuildConfig {
    public static final java.lang.String VERSION_NAME;
    public static final int VERSION_CODE;
}
