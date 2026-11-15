package dev.fcebridge.navprobe

import android.content.Context

/**
 * HUD calls through android.hardware.bydauto.whud.BYDAutoWhudDevice, by reflection.
 * Whether this class exists for normal apps is one of the things this probe checks.
 */
object Hud {
    private var dev: Any? = null
    var initMsg = "not initialised"

    fun init(ctx: Context) {
        try {
            val cls = Class.forName("android.hardware.bydauto.whud.BYDAutoWhudDevice", true, ctx.classLoader)
            dev = cls.getMethod("getInstance", Context::class.java).invoke(null, ctx.applicationContext)
            initMsg = "BYDAutoWhudDevice loaded"
        } catch (t: Throwable) {
            initMsg = "BYDAutoWhudDevice unavailable: ${t.javaClass.simpleName}: ${t.cause?.message ?: t.message}"
        }
    }

    fun call(name: String, vararg args: Any): String {
        val d = dev ?: return "HUD: class not available"
        return try {
            val types = args.map {
                when (it) {
                    is Int -> Integer.TYPE
                    is Long -> java.lang.Long.TYPE
                    else -> it.javaClass
                }
            }.toTypedArray()
            val r = d.javaClass.getMethod(name, *types).invoke(d, *args)
            "HUD $name(${args.joinToString()}) -> $r"
        } catch (t: Throwable) {
            "HUD $name failed: ${t.cause ?: t}"
        }
    }
}
