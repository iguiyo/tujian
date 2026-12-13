# JNI 通过固定类名与方法名调用 llama.cpp，混淆时保持桥接声明不变。
-keep class com.iguiyo.tujian.ai.LlamaNative { *; }

# 发布包去掉调试日志（不影响 Toast / 界面提示）
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
}
