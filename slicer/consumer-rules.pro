# Keep all JNI-bound classes, methods, and callbacks used by liborcacore.so
-keep class org.orcaport.mobile.engine.** { *; }
-keepclassmembers class org.orcaport.mobile.engine.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
