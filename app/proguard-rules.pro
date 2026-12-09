# R8 规则。
#
# 以前这里是 `-keep class com.eta.preciseclock.** { *; }`，等于对应用自身代码完全不做裁剪和重命名，
# 只有依赖库那半边被压缩，minify 的收益大半被抵消。现在改成只保留真正需要的入口：
# Manifest 里声明的四大组件、BuildConfig、R 都由 AGP 自动保留，无需手写；
# 应用内没有反射调用，剩下的只有 kotlinx.serialization 的序列化器查找。

# 序列化器按「类 → Companion.serializer()」查找，注解与内部类属性要留着
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# 生成的 $$serializer 类，以及带 serializer() 的 Companion
-keepclassmembers class **$$serializer {
    *** descriptor;
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 导航路由用 @Serializable 标记，SavedState 恢复时按类名找回
-keep,includedescriptorclasses class com.eta.preciseclock.** {
    *** Companion;
}
-keepclasseswithmembers class com.eta.preciseclock.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.eta.preciseclock.** { *; }
