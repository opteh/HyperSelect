package io.github.yilink1.hyperselect

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.io.File

class LegacyEntry : IXposedHookLoadPackage {
    private var chooserHooked = false

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        // lpparam names differ between frameworks for the "android" package, so ask the kernel.
        val cmdline = runCatching {
            File("/proc/self/cmdline").readText().substringBefore('\u0000').trim()
        }.getOrDefault("")
        XposedBridge.log("HyperSelect: entry pkg=${lpparam.packageName} proc=${lpparam.processName} cmdline=$cmdline")

        val isChooser = cmdline == "android:ui"
        val isSystem = !isChooser && lpparam.packageName == "android" && lpparam.processName == "android"
        val isResolver = !isChooser && lpparam.packageName == "com.android.intentresolver"
        if (!isChooser && !isSystem && !isResolver) return
        if (isChooser) {
            if (chooserHooked) return
            chooserHooked = true
        }

        val process = if (isChooser) cmdline else lpparam.processName
        XposedBridge.log("HyperSelect: loaded in $process")
        val module = MainHook()
        module.onModuleLoaded(ModuleLoadedParam(process, isSystem))
        if (isSystem) {
            module.onSystemServerStarting(SystemServerStartingParam(lpparam.classLoader))
        } else {
            // "android" selects the framework chooser classes in MainHook.
            val pkg = if (isChooser) "android" else lpparam.packageName
            module.onPackageReady(PackageReadyParam(pkg, lpparam.classLoader))
        }
    }
}
