package dev.fcebridge.navprobe

import android.app.Activity
import android.app.ActivityOptions
import android.app.Presentation
import android.content.Intent
import android.graphics.Color
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private val tag = "NavProbe"
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var logView: TextView
    private lateinit var logScroll: ScrollView
    private lateinit var iconView: TextView
    private lateinit var roadEdit: EditText
    private lateinit var pkgEdit: EditText
    private lateinit var displayEdit: EditText
    private var icon = 1
    private var stepping = false
    private var presentation: Presentation? = null

    private val stepper = object : Runnable {
        override fun run() {
            if (!stepping) return
            if (icon > 60) {
                stepping = false
                log("Step-through finished at 60")
                return
            }
            sendBoth()
            icon++
            iconView.text = "icon $icon"
            ui.postDelayed(this, 2500)
        }
    }

    // ---------------------------------------------------------------- UI

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Cluster.init(this)
        Hud.init(this)

        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        val leftScroll = ScrollView(this).apply { addView(left) }

        logView = TextView(this).apply { textSize = 13f; setTextIsSelectable(true); setPadding(24, 24, 24, 24) }
        logScroll = ScrollView(this).apply { addView(logView) }

        val root = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(leftScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        root.addView(logScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        setContentView(root)

        left.addView(title("1. Status"))
        left.addView(row(btn("Refresh status") { status() }, btn("Clear log") { logView.text = "" }))

        left.addView(title("2. Start / stop (copies the built-in app)"))
        left.addView(row(
            btn("START: focus + navi on + HUD on") { startAll() },
            btn("STOP: navi off + release") { stopAll() }
        ))

        left.addView(title("3. Individual messages"))
        left.addView(row(btn("Claim map focus") { send(Cluster.requestMapFocus(1)) },
            btn("Release map focus") { send(Cluster.abandonMapFocus(1)) }))
        left.addView(row(btn("Navi state ON") { send(Cluster.naviState(1, 1)) },
            btn("Navi state OFF") { send(Cluster.naviState(1, 2)) }))
        left.addView(row(btn("Foreground ON (103)") { send(Cluster.naviStateForeground(1, 1, true, "dev.fcebridge.navprobe")) },
            btn("Foreground OFF (103)") { send(Cluster.naviStateForeground(1, 1, false, "dev.fcebridge.navprobe")) }))

        left.addView(title("4. Cluster view mode"))
        left.addView(row(btn("Closed") { send(Cluster.displayMode(1)) },
            btn("Turns only") { send(Cluster.displayMode(2)) },
            btn("Small map") { send(Cluster.displayMode(3)) },
            btn("Full map") { send(Cluster.displayMode(4)) }))
        left.addView(title("5. Map window state (what the cluster should show)"))
        left.addView(row(btn("Closed (1)") { send(Cluster.presentationState(1, 1)) },
            btn("Simple open (7)") { send(Cluster.presentationState(1, 7)) },
            btn("Small open (5)") { send(Cluster.presentationState(1, 5)) },
            btn("Full open (6)") { send(Cluster.presentationState(1, 6)) }))

        left.addView(title("6. Turn arrow and road name"))
        roadEdit = EditText(this).apply { setText("Test Street"); inputType = InputType.TYPE_CLASS_TEXT }
        left.addView(roadEdit)
        iconView = TextView(this).apply { text = "icon $icon"; textSize = 22f; gravity = Gravity.CENTER }
        left.addView(row(btn("-") { icon = maxOf(0, icon - 1); iconView.text = "icon $icon" },
            iconView,
            btn("+") { icon++; iconView.text = "icon $icon" }))
        left.addView(row(btn("Send arrow (cluster 37)") { send(tbt37(icon)) },
            btn("Send arrow (cluster 32)") { send(tbt32(icon)) }))
        left.addView(row(btn("Send arrow (HUD)") { hudArrow() },
            btn("Send to all") { sendBoth() }))
        left.addView(row(btn("Step through icons (2.5 s each)") { toggleStepping() }))

        left.addView(title("7. Cluster screen window"))
        left.addView(row(btn("Show test window on cluster") { showClusterWindow() },
            btn("Close window") { closeClusterWindow() }))
        pkgEdit = EditText(this).apply { setText("app.comaps"); inputType = InputType.TYPE_CLASS_TEXT }
        displayEdit = EditText(this).apply { setText("1"); inputType = InputType.TYPE_CLASS_NUMBER }
        left.addView(TextView(this).apply { text = "App package and display id:" })
        left.addView(row(pkgEdit, displayEdit))
        left.addView(row(btn("Launch that app on that display") { launchOnDisplay() }))

        log("Nav Probe ready. Run this with the car parked.")
        status()
    }

    private fun title(t: String) = TextView(this).apply {
        text = t; textSize = 17f; setTypeface(typeface, android.graphics.Typeface.BOLD); setPadding(0, 28, 0, 6)
    }

    private fun btn(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text; isAllCaps = false; setOnClickListener { action() }
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEach { addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) }
    }

    private fun log(msg: String) {
        Log.i(tag, msg)
        val t = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        logView.append("$t  $msg\n")
        logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
    }

    // ---------------------------------------------------------------- actions

    private fun status() {
        log(Cluster.initMsg + "; service ready = " + Cluster.ready())
        log(Hud.initMsg)
        val mode = Settings.Global.getInt(contentResolver, "moet_extension_navi_display_mode", -999)
        val focus = Settings.Global.getInt(contentResolver, "moet_extension_navi_focus_map", -999)
        log("Setting navi_display_mode = $mode (1 closed, 2 turns, 3 small, 4 full; -999 = missing)")
        log("Setting navi_focus_map = $focus (0/1 built-in, 2 CarPlay, 3 Android Auto; -999 = missing)")
        val dm = getSystemService(DISPLAY_SERVICE) as DisplayManager
        dm.displays.forEach {
            val p = Point(); it.getRealSize(p)
            log("Display ${it.displayId}: ${it.name} ${p.x}x${p.y} flags=0x${Integer.toHexString(it.flags)}")
        }
    }

    private fun send(b: Bundle) = log(Cluster.send(16, b))

    private fun road() = roadEdit.text.toString().ifBlank { "Test Street" }

    private fun tbt37(i: Int) = Cluster.tbtSimple(i, road(), "250", "m", i, "1.2", "km", "5.4", "km", "12 min", "0", "14:35")

    private fun tbt32(i: Int) = Cluster.tbtNumeric(i, road(), 250f, 3, i, 1.2f, 1, 5.4f, 1, 720, 0, 0, 12)

    private fun hudArrow() {
        log(Hud.call("setNameNextRoad", road()))
        log(Hud.call("setEasyNavGuideInfo", icon, 250L, 1))
    }

    private fun sendBoth() {
        send(tbt37(icon))
        send(tbt32(icon))
        hudArrow()
        log(">>> icon $icon sent. Note what the cluster and HUD show.")
    }

    private fun startAll() {
        send(Cluster.requestMapFocus(1))
        send(Cluster.naviState(1, 1))
        send(Cluster.naviStateForeground(1, 1, true, "dev.fcebridge.navprobe"))
        log(Hud.call("setNaviState", 2))
    }

    private fun stopAll() {
        stepping = false
        ui.removeCallbacks(stepper)
        send(Cluster.naviState(1, 2))
        send(Cluster.presentationState(1, 1))
        send(Cluster.abandonMapFocus(1))
        log(Hud.call("setNaviState", 4))
        closeClusterWindow()
    }

    private fun toggleStepping() {
        stepping = !stepping
        if (stepping) {
            log("Stepping from icon $icon. Watch the cluster and HUD and note each number.")
            ui.post(stepper)
        } else {
            ui.removeCallbacks(stepper)
            log("Stepping stopped at icon $icon")
        }
    }

    private fun clusterDisplay(): Display? {
        val dm = getSystemService(DISPLAY_SERVICE) as DisplayManager
        val wanted = displayEdit.text.toString().toIntOrNull()
        return dm.displays.firstOrNull { it.displayId == wanted }
            ?: dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull()
            ?: dm.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
    }

    private fun showClusterWindow() {
        val d = clusterDisplay()
        if (d == null) { log("No second display found"); return }
        try {
            closeClusterWindow()
            val tv = TextView(this).apply {
                text = "NAV PROBE\ncluster window test"
                setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#1565C0"))
                textSize = 56f; gravity = Gravity.CENTER
            }
            val p = Presentation(this, d)
            p.setContentView(tv)
            p.show()
            presentation = p
            log("Window shown on display ${d.displayId}. The cluster may also need 'Full map open (6)' above.")
        } catch (t: Throwable) {
            log("Window failed: $t")
        }
    }

    private fun closeClusterWindow() {
        try { presentation?.dismiss() } catch (t: Throwable) { }
        presentation = null
    }

    private fun launchOnDisplay() {
        val pkg = pkgEdit.text.toString().trim()
        val id = displayEdit.text.toString().toIntOrNull() ?: 1
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) { log("$pkg is not installed or has no launcher entry"); return }
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            val opts = ActivityOptions.makeBasic()
            opts.setLaunchDisplayId(id)
            startActivity(intent, opts.toBundle())
            log("Asked Android to start $pkg on display $id")
        } catch (t: Throwable) {
            log("Launch failed: $t")
        }
    }

    override fun onDestroy() {
        ui.removeCallbacks(stepper)
        closeClusterWindow()
        super.onDestroy()
    }
}
