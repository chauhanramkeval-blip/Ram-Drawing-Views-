# Preserve JNI bridge class and native entry points for ProGuard/R8
-keep class com.dwgpro.engine.DwgNativeBridge {
    native <methods>;
    public static *;
}
-keep class com.dwgpro.engine.DwgNativeBridge$NativeResult { *; }
-keep class com.dwgpro.engine.DwgEngineManager { *; }
