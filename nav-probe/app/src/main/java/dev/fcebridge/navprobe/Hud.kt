package dev.fcebridge.navprobe

import android.content.Context
import java.lang.reflect.Method

/**
 * Direct HUD access using Android Automotive's CarPropertyManager.
 *
 * BYD's BYDAutoWhudDevice -> WhudManagerImpl ultimately writes the same
 * vendor properties through CarPropertyManager, so this avoids loading
 * BYDAutoWhudDevice from another system APK.
 */
object Hud {

    // BYD WHUD vendor property IDs
    private const val PROP_NAVI_STATE = 557872432
    private const val PROP_EASY_NAV_GUIDE = 558986545

    private var car: Any? = null
    private var propertyManager: Any? = null
    private var setProperty: Method? = null

    var initMsg = "not initialised"
        private set

    fun init(ctx: Context) {
        try {
            val carClass = Class.forName("android.car.Car")

            // android.car.Car.createCar(Context)
            car = carClass
                .getMethod("createCar", Context::class.java)
                .invoke(null, ctx.applicationContext)

            // Car.PROPERTY_SERVICE is normally "property".
            propertyManager = carClass
                .getMethod("getCarManager", String::class.java)
                .invoke(car, "property")

            if (propertyManager == null) {
                initMsg = "CarPropertyManager unavailable"
                return
            }

            setProperty = propertyManager!!.javaClass.getMethod(
                "setProperty",
                Class::class.java,
                Integer.TYPE,
                Integer.TYPE,
                Object::class.java
            )

            initMsg =
                "CarPropertyManager loaded: ${propertyManager!!.javaClass.name}"

        } catch (t: Throwable) {
            initMsg =
                "HUD property access unavailable: ${t.javaClass.simpleName}: " +
                "${t.cause?.message ?: t.message}"
        }
    }

    /**
     * BYD HUD navigation state.
     *
     * From the factory navigation / CarPlay code:
     *   2 = navigation ON
     *   4 = navigation OFF
     */
    fun setNaviState(state: Int): String {
        return write(
            Integer::class.java,
            PROP_NAVI_STATE,
            state
        )
    }

    /**
     * BYD HUD simplified navigation instruction.
     *
     * Values are:
     *   [0] turn/icon type
     *   [1] distance
     *   [2] distance unit
     *
     * BYD's own code passes this directly to property 558986545.
     */
    fun setEasyNavGuideInfo(
        type: Int,
        distance: Long,
        unit: Int
    ): String {

        val value = arrayOf(
            type.toLong(),
            distance,
            unit.toLong()
        )

        return write(
            Array<Long>::class.java,
            PROP_EASY_NAV_GUIDE,
            value
        )
    }

    private fun write(
        type: Class<*>,
        property: Int,
        value: Any
    ): String {

        val mgr = propertyManager
            ?: return "HUD: CarPropertyManager unavailable"

        val method = setProperty
            ?: return "HUD: setProperty unavailable"

        return try {
            method.invoke(
                mgr,
                type,
                property,
                0,      // global area
                value
            )

            "HUD property $property -> OK"

        } catch (t: Throwable) {
            val cause = t.cause ?: t

            "HUD property $property failed: " +
                "${cause.javaClass.name}: ${cause.message}"
        }
    }
}
