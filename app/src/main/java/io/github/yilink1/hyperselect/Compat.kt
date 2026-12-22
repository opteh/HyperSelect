package io.github.yilink1.hyperselect

import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Member

/** Minimal libxposed-like layer on top of the legacy Xposed API. */
class ModuleLoadedParam(val processName: String, val isSystemServer: Boolean)
class PackageReadyParam(val packageName: String, val classLoader: ClassLoader)
class SystemServerStartingParam(val classLoader: ClassLoader)

class Chain(private val member: Member, val thisObject: Any?, private val rawArgs: Array<Any?>) {
    var proceeded = false
        private set
    var result: Any? = null
        private set
    var error: Throwable? = null
        private set
    val args: List<Any?> get() = rawArgs.toList()

    fun proceed(): Any? = call(rawArgs)
    fun proceed(newArgs: Array<*>): Any? = call(Array(newArgs.size) { newArgs[it] })

    private fun call(a: Array<Any?>): Any? {
        proceeded = true
        try {
            result = XposedBridge.invokeOriginalMethod(member, thisObject, a)
            error = null
            return result
        } catch (e: InvocationTargetException) {
            error = e.cause ?: e
            throw error!!
        }
    }
}

class HookBuilder(private val member: Member) {
    fun intercept(block: (Chain) -> Any?) {
        XposedBridge.hookMethod(member, object : XC_MethodReplacement() {
            override fun replaceHookedMethod(param: MethodHookParam): Any? {
                val chain = Chain(param.method, param.thisObject, param.args)
                return try {
                    block(chain)
                } catch (t: Throwable) {
                    // Original method failed: pass its exception to the caller.
                    if (t === chain.error) throw t
                    // Module code failed: behave as if there was no hook.
                    XposedBridge.log(t)
                    if (!chain.proceeded) chain.proceed()
                    else chain.error?.let { throw it } ?: chain.result
                }
            }
        })
    }
}

abstract class XposedModule {
    fun hook(member: Member) = HookBuilder(member)

    fun log(priority: Int, tag: String, msg: String, t: Throwable? = null) {
        XposedBridge.log("$tag: $msg")
        if (t != null) XposedBridge.log(t)
    }

    open fun onModuleLoaded(param: ModuleLoadedParam) {}
    open fun onPackageReady(param: PackageReadyParam) {}
    open fun onSystemServerStarting(param: SystemServerStartingParam) {}
}
