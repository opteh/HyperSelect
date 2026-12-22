package io.github.yilink1.hyperselect

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage

class LegacyEntry : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val isSystem = lpparam.packageName == "android" && lpparam.processName == "android"
        val isChooser = lpparam.packageName == "android" && lpparam.processName == "android:ui"
        if (!isSystem && !isChooser && lpparam.packageName != "com.android.intentresolver") return
        XposedBridge.log("HyperSelect: loaded in ${lpparam.processName}")
        val module = MainHook()
        module.onModuleLoaded(ModuleLoadedParam(lpparam.processName, isSystem))
        if (isSystem) {
            module.onSystemServerStarting(SystemServerStartingParam(lpparam.classLoader))
        } else {
            module.onPackageReady(PackageReadyParam(lpparam.packageName, lpparam.classLoader))
        }
    }
}
