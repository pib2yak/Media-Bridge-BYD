package dev.fcebridge.navprobe

import android.content.Context
import android.os.Bundle
import java.lang.reflect.Method

/**
 * Talks to BYD's cluster service through the system class
 * com.ts.lib.cluster.ClusterCommManager (shipped in ts-framework.jar), by reflection,
 * so nothing from BYD has to be bundled.
 * The bundles below copy what BYD's own navigation app sends
 * (InstrumentMediaManagerImpl in the decompiled launcher).
 */
object Cluster {
    private var mgr: Any? = null
    private var sendM: Method? = null
    private var readyM: Method? = null
    var initMsg = "not initialised"

    fun init(ctx: Context) {
        try {
            val cls = Class.forName("com.ts.lib.cluster.ClusterCommManager", true, ctx.classLoader)
            mgr = cls.getMethod("getInstance", Context::class.java).invoke(null, ctx.applicationContext)
            sendM = cls.getMethod("sendCommand", Integer.TYPE, Bundle::class.java)
            readyM = cls.getMethod("isServiceReady")
            initMsg = "ClusterCommManager loaded"
        } catch (t: Throwable) {
            initMsg = "ClusterCommManager unavailable: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    fun ready(): Boolean {
        return try {
            (readyM?.invoke(mgr) as? Boolean) ?: false
        } catch (t: Throwable) {
            false
        }
    }

    fun send(cmd: Int, b: Bundle): String {
        val m = sendM ?: return "no ClusterCommManager"
        return try {
            val ok = m.invoke(mgr, cmd, b) as? Boolean
            "sendCommand($cmd) DataType=${b.getInt("DataType")} -> $ok"
        } catch (t: Throwable) {
            "sendCommand failed: ${t.cause ?: t}"
        }
    }

    // ---- bundles (all sent on command 16) ----

    private fun nav(dataType: Int, subtype: Int = -1): Bundle = Bundle().apply {
        putInt("msgType", 3)
        if (subtype >= 0) putInt("subtype", subtype)
        putInt("DataType", dataType)
    }

    fun requestMapFocus(mapType: Int) = nav(33).apply { putInt("mapType", mapType) }

    fun abandonMapFocus(mapType: Int) = nav(34).apply { putInt("mapType", mapType) }

    /** naviState: 1 = guidance started, 2 = guidance stopped */
    fun naviState(mapType: Int, naviState: Int) = nav(35, 2).apply {
        putInt("mapType", mapType)
        putInt("naviState", naviState)
    }

    /** The "103" variant the built-in app uses to report foreground state */
    fun naviStateForeground(mapType: Int, naviState: Int, foreground: Boolean, source: String) = nav(103, 103).apply {
        putInt("mapType", mapType)
        putInt("naviState", naviState)
        putInt("isForeground", if (foreground) 1 else 0)
        putString("mapSource", source)
    }

    /** mode: 1 = closed, 2 = turn-by-turn only, 3 = small map, 4 = full map */
    fun displayMode(mode: Int) = nav(30, 3).apply { putInt("mode", mode) }

    /** state: 1 navi closed, 2 small closed, 3 full closed, 4 simple closed,
     *  5 small open, 6 full open, 7 simple open, 8 not activated, 9 privacy not agreed */
    fun presentationState(mapType: Int, state: Int) = nav(31, 15).apply {
        putInt("mapType", mapType)
        putInt("state", state)
    }

    /** DataType 37: the "simple" turn info with text distances (what the built-in app sends) */
    fun tbtSimple(
        icon: Int, road: String, distData: String, distUnit: String,
        nextIcon: Int, nextDist: String, nextUnit: String,
        destDist: String, destUnit: String, destTime: String, arriveDay: String, arriveTime: String
    ) = nav(37, 20).apply {
        putInt("mapType", 1)
        putInt("nextTbtIcon", icon)
        putString("nextRoadName", road)
        putString("nextRoadDistData", distData)
        putString("nextRoadDistUnit", distUnit)
        putInt("nextNextTbtIcon", nextIcon)
        putString("nextNextDistData", nextDist)
        putString("nextNextDistAndUnit", nextUnit)
        putString("distToDestDisData", destDist)
        putString("distToDestDisUnit", destUnit)
        putString("distToDestTime", destTime)
        putString("arriveToDestTimeDay", arriveDay)
        putString("arriveToDestTime", arriveTime)
        putString("multipleText", "")
        putString("multipleText1", "")
        putString("multipleText2", "")
    }

    /** DataType 32: the older turn info with numeric distances. Unit codes: 1 km, 2 miles, 3 m, 4 yards, 5 ft */
    fun tbtNumeric(
        icon: Int, road: String, dist: Float, distUnit: Int,
        nextIcon: Int, nextDist: Float, nextUnit: Int,
        destDist: Float, destUnit: Int, destTimeSec: Int, days: Int, hours: Int, minutes: Int
    ) = nav(32, 7).apply {
        putInt("mapType", 1)
        putInt("nextTbtIcon", icon)
        putString("nextRoadName", road)
        putFloat("nextRoadDist", dist)
        putInt("nextDistUnit", distUnit)
        putInt("nextNextTbtIcon", nextIcon)
        putFloat("nextNextRoadDist", nextDist)
        putInt("nextNextDistUnit", nextUnit)
        putFloat("distToDest", destDist)
        putInt("distToDestUnit", destUnit)
        putInt("toDestTime", destTimeSec)
        putInt("toDestDays", days)
        putInt("toDestHours", hours)
        putInt("toDestMinutes", minutes)
    }
}
