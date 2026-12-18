package com.preciseclock.lh.ui

// 预测返回手势开关：照 tiann/KernelSU 的实现，用 HiddenApiBypass 反射调用
// ApplicationInfo.setEnableOnBackInvokedCallback，然后重建 Activity 让系统重新登记回调。
// manifest 已声明 android:enableOnBackInvokedCallback="true"（API33+ 生效）。

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import org.lsposed.hiddenapibypass.HiddenApiBypass

/** 把系统预测返回回调开关设为 [enable]，并重建当前 Activity 使其生效。 */
internal fun applyPredictiveBack(context: Context, enable: Boolean) {
    if (Build.VERSION.SDK_INT < 33) return
    try {
        HiddenApiBypass.addHiddenApiExemptions("Landroid/content/pm/ApplicationInfo;->setEnableOnBackInvokedCallback")
        val appInfoClass = Class.forName("android.content.pm.ApplicationInfo")
        val method = appInfoClass.getDeclaredMethod(
            "setEnableOnBackInvokedCallback",
            Boolean::class.javaPrimitiveType
        )
        method.isAccessible = true
        method.invoke(context.applicationInfo, enable)
    } catch (_: Throwable) {
        // 厂商/系统拒绝反射时保持 manifest 默认行为（常开），不影响其它功能。
    }
    findActivity(context)?.recreate()
}

private fun findActivity(context: Context): Activity? {
    var c = context
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
