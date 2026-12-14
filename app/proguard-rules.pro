# Keep JNI entry points and native bridge class
-keep class com.example.rustcam.engine.NativeEngine {
    native <methods>;
    *;
}
-keepclasseswithmembernames class * {
    native <methods>;
}
