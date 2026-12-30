# Keep all YapeAlert classes, enums, services, receivers, and models intact under R8
-keep class com.yapealert.app.** { *; }
-keepclassmembers enum com.yapealert.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Kotlin coroutines and standard metadata needed at runtime
-dontwarn java.lang.invoke.StringConcatFactory
-keepattributes SourceFile,LineNumberTable
