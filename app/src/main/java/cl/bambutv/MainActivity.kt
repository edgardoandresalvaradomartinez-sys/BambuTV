package cl.bambutv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private object Mode { const val SINGLE = 0; const val GRID = 1 }

    private var conns: List<PrinterConn> = emptyList()
    private var idx = 0
    private var mode = Mode.GRID
    private var rotateSec = 0
    private val handler = Handler(Looper.getMainLooper())
    private val rotateTick = object : Runnable {
        override fun run() {
            if (mode == Mode.SINGLE && conns.size > 1 && rotateSec > 0) {
                idx = (idx + 1) % conns.size
                showSingle()
            }
        }
    }

    // Vista de una impresora
    private lateinit var single: View
    private lateinit var cameraFrame: FrameLayout
    private lateinit var ivCamera: ImageView
    private lateinit var tvCameraMsg: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvLayer: TextView
    private lateinit var tvFile: TextView
    private lateinit var tvPercent: TextView
    private lateinit var tvRemaining: TextView
    private lateinit var tvEta: TextView
    private lateinit var progress: ProgressBar
    private lateinit var tvNozzle: TextView
    private lateinit var tvNozzleTarget: TextView
    private lateinit var tvBed: TextView
    private lateinit var tvBedTarget: TextView
    private lateinit var tvAmsTitle: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var amsSlots: LinearLayout
    private lateinit var tvConn: TextView
    private lateinit var connDot: View
    private lateinit var tvTitle: TextView
    private lateinit var tvModel: TextView
    private lateinit var tvPage: TextView
    private lateinit var navPrev: View
    private lateinit var navNext: View
    private lateinit var btnRotate: Button
    private lateinit var btnAll: Button

    // Vista de todas
    private lateinit var grid: View
    private lateinit var gridArea: LinearLayout
    private lateinit var gridSummary: TextView
    private lateinit var btnRotateG: Button
    private val cards = ArrayList<Card>()

    private val slots = ArrayList<Slot>()

    private class Slot(val root: LinearLayout, val circle: View, val type: TextView, val remain: TextView)

    private class Card(
        val root: LinearLayout, val camera: ImageView, val camMsg: TextView,
        val name: TextView, val chip: TextView, val percent: TextView,
        val remaining: TextView, val eta: TextView, val bar: ProgressBar, val temps: TextView
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        single = findViewById(R.id.single)
        cameraFrame = findViewById(R.id.cameraFrame)
        ivCamera = findViewById(R.id.camera)
        tvCameraMsg = findViewById(R.id.cameraMsg)
        tvStatus = findViewById(R.id.status)
        tvLayer = findViewById(R.id.layer)
        tvFile = findViewById(R.id.file)
        tvPercent = findViewById(R.id.percent)
        tvRemaining = findViewById(R.id.remaining)
        tvEta = findViewById(R.id.eta)
        progress = findViewById(R.id.progress)
        tvNozzle = findViewById(R.id.nozzle)
        tvNozzleTarget = findViewById(R.id.nozzleTarget)
        tvBed = findViewById(R.id.bed)
        tvBedTarget = findViewById(R.id.bedTarget)
        tvAmsTitle = findViewById(R.id.amsTitle)
        tvSpeed = findViewById(R.id.speed)
        amsSlots = findViewById(R.id.amsSlots)
        tvConn = findViewById(R.id.conn)
        connDot = findViewById(R.id.connDot)
        tvTitle = findViewById(R.id.title)
        tvModel = findViewById(R.id.model)
        tvPage = findViewById(R.id.page)
        navPrev = findViewById(R.id.navPrev)
        navNext = findViewById(R.id.navNext)
        btnRotate = findViewById(R.id.btnRotate)
        btnAll = findViewById(R.id.btnAll)

        grid = findViewById(R.id.grid)
        gridArea = findViewById(R.id.gridArea)
        gridSummary = findViewById(R.id.gridSummary)
        btnRotateG = findViewById(R.id.btnRotateG)

        cameraFrame.clipToOutline = true

        findViewById<Button>(R.id.btnSettings).setOnClickListener { openSettings() }
        findViewById<Button>(R.id.btnSettingsG).setOnClickListener { openSettings() }
        btnAll.setOnClickListener { showGrid() }
        btnRotate.setOnClickListener { cycleRotate() }
        btnRotateG.setOnClickListener { cycleRotate() }
        navPrev.setOnClickListener { step(-1) }
        navNext.setOnClickListener { step(1) }

        buildSlots()

        if (savedInstanceState == null && Prefs.printers(this).none { it.isComplete }) openSettings()
        idx = Prefs.lastIndex(this)
    }

    override fun onResume() {
        super.onResume()
        rotateSec = Prefs.rotateSeconds(this)
        val list = Prefs.printers(this)
        conns = list.map { PrinterConn(it) }
        if (idx !in conns.indices) idx = 0
        conns.forEachIndexed { i, c ->
            c.onChange = {
                if (mode == Mode.SINGLE && i == idx) renderSingle()
                else if (mode == Mode.GRID) { updateCard(i); renderSummary() }
            }
            c.onFrame = {
                if (mode == Mode.SINGLE && i == idx) renderCamera()
                else if (mode == Mode.GRID) updateCardCamera(i)
            }
            c.start()
        }
        updateRotateLabels()
        if (conns.size <= 1) mode = Mode.SINGLE
        if (mode == Mode.GRID) showGrid() else showSingle()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(rotateTick)
        conns.forEach { it.onChange = null; it.onFrame = null; it.stop() }
        Prefs.setLastIndex(this, idx)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> { openSettings(); return true }
                KeyEvent.KEYCODE_BACK -> if (mode == Mode.SINGLE && conns.size > 1) { showGrid(); return true }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    val f = currentFocus
                    if (mode == Mode.SINGLE && conns.size > 1 && (f == null || f === cameraFrame)) {
                        step(if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                        return true
                    }
                }
            }
        } else if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_BACK &&
            mode == Mode.SINGLE && conns.size > 1) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    // ---------- Navegación ----------

    private fun step(d: Int) {
        if (conns.size < 2) return
        idx = (idx + d + conns.size) % conns.size
        showSingle()
    }

    private fun showSingle() {
        mode = Mode.SINGLE
        grid.visibility = View.GONE
        single.visibility = View.VISIBLE
        val multi = conns.size > 1
        val vis = if (multi) View.VISIBLE else View.GONE
        navPrev.visibility = vis; navNext.visibility = vis; tvPage.visibility = vis
        btnRotate.visibility = vis; btnAll.visibility = vis
        renderSingle()
        renderCamera()
        if (!btnAll.hasFocus() && !btnRotate.hasFocus() && !findViewById<View>(R.id.btnSettings).hasFocus()) {
            if (multi) cameraFrame.requestFocus() else findViewById<View>(R.id.btnSettings).requestFocus()
        }
        scheduleRotate()
    }

    private fun showGrid() {
        if (conns.size < 2) { showSingle(); return }
        mode = Mode.GRID
        handler.removeCallbacks(rotateTick)
        single.visibility = View.GONE
        grid.visibility = View.VISIBLE
        buildGrid()
        cards.forEachIndexed { i, _ -> updateCard(i); updateCardCamera(i) }
        renderSummary()
        cards.getOrNull(idx)?.root?.requestFocus()
    }

    private fun cycleRotate() {
        val opts = Prefs.ROTATE_OPTIONS
        rotateSec = opts[(opts.indexOf(rotateSec) + 1).mod(opts.size)]
        Prefs.setRotateSeconds(this, rotateSec)
        updateRotateLabels()
        scheduleRotate()
    }

    private fun updateRotateLabels() {
        val t = if (rotateSec == 0) "↻ Rotar: no" else "↻ Rotar cada $rotateSec s"
        btnRotate.text = t
        btnRotateG.text = t
        findViewById<TextView>(R.id.gridHint).text =
            if (rotateSec == 0) "Flechas para moverte · OK abre la impresora en grande"
            else "Flechas para moverte · OK abre la impresora en grande y pasan solas cada $rotateSec s"
    }

    private fun scheduleRotate() {
        handler.removeCallbacks(rotateTick)
        if (mode == Mode.SINGLE && conns.size > 1 && rotateSec > 0) handler.postDelayed(rotateTick, rotateSec * 1000L)
    }

    // ---------- Una impresora ----------

    private fun current(): PrinterConn? = conns.getOrNull(idx)

    private fun renderSingle() {
        val c = current()
        if (c == null) {
            tvTitle.text = "Bambu TV"
            tvModel.text = ""
            setStatusChip(tvStatus, "Sin configurar", "#9AA0A8")
            tvFile.text = "Presiona OK en «Configurar» para agregar tu impresora."
            tvConn.text = ""
            dot(false)
            return
        }
        val s = c.state
        tvTitle.text = c.printer.name.ifBlank { "Impresora ${idx + 1}" }
        tvModel.text = c.printer.model
        tvPage.text = "${idx + 1} de ${conns.size}"

        val (label, color) = c.status()
        setStatusChip(tvStatus, label, color)

        tvFile.text = if (!c.printer.isComplete) "Faltan datos: completa IP, número de serie y código en «Configurar»."
        else s.optString("subtask_name", "").ifBlank { s.optString("gcode_file", "") }

        val pct = c.num("mc_percent")?.toInt() ?: 0
        tvPercent.text = "$pct%"
        progress.progress = pct

        val remain = c.num("mc_remaining_time")?.toInt()
        if (remain != null && c.isActive) {
            tvRemaining.text = PrinterConn.formatMinutes(remain)
            tvEta.text = "termina " + eta(remain)
        } else {
            tvRemaining.text = ""
            tvEta.text = ""
        }

        val layer = c.num("layer_num")?.toInt()
        val total = c.num("total_layer_num")?.toInt()
        tvLayer.text = if (layer != null && total != null && total > 0) "Capa $layer / $total" else ""

        setTemp(tvNozzle, tvNozzleTarget, c.num("nozzle_temper"), c.num("nozzle_target_temper"))
        setTemp(tvBed, tvBedTarget, c.num("bed_temper"), c.num("bed_target_temper"))

        val speed = when (c.num("spd_lvl")?.toInt()) {
            1 -> "Silencioso"; 2 -> "Estándar"; 3 -> "Sport"; 4 -> "Ludicrous"; else -> null
        }
        val fan = c.num("cooling_fan_speed")?.let { ((it / 15.0) * 10).roundToInt() * 10 }
        tvSpeed.text = listOfNotNull(speed, fan?.let { "Ventilador $it%" }).joinToString("  ·  ")

        renderAms(c)

        val wifi = s.optString("wifi_signal", "")
        tvConn.text = if (wifi.isNotBlank()) "${c.connText} · WiFi $wifi" else c.connText
        dot(c.connected)
    }

    private fun renderCamera() {
        val c = current() ?: return
        ivCamera.setImageBitmap(c.frame)
        val msg = c.cameraMsg
        if (msg == null) {
            tvCameraMsg.visibility = View.GONE
        } else {
            tvCameraMsg.text = msg
            tvCameraMsg.visibility = View.VISIBLE
        }
    }

    private fun dot(on: Boolean) {
        connDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(if (on) "#00AE42" else "#FF4D4D"))
        }
    }

    private fun eta(min: Int): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(System.currentTimeMillis() + min * 60_000L))

    private fun setStatusChip(tv: TextView, text: String, hex: String) {
        val c = Color.parseColor(hex)
        tv.text = text
        tv.setTextColor(c)
        tv.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(Color.argb(46, Color.red(c), Color.green(c), Color.blue(c)))
        }
    }

    private fun setTemp(value: TextView, target: TextView, cur: Double?, tgt: Double?) {
        value.text = if (cur != null) "${cur.roundToInt()}°" else "—"
        target.text = if (tgt != null && tgt > 0) "objetivo ${tgt.roundToInt()}°" else "apagada"
    }

    // ---------- AMS ----------

    private fun buildSlots() {
        amsSlots.removeAllViews()
        slots.clear()
        for (i in 0 until 4) {
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(10), dp(4), dp(8))
            }
            val circle = View(this)
            root.addView(circle, LinearLayout.LayoutParams(dp(34), dp(34)))
            val type = TextView(this).apply {
                setTextColor(Color.WHITE)
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
            }
            root.addView(type, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) })
            val remain = TextView(this).apply {
                setTextColor(Color.parseColor("#9AA0A8"))
                textSize = 12f
                gravity = Gravity.CENTER
                maxLines = 1
            }
            root.addView(remain)

            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            if (i > 0) lp.marginStart = dp(8)
            amsSlots.addView(root, lp)
            slots.add(Slot(root, circle, type, remain))
            setSlot(slots[i], null, false)
        }
    }

    private fun renderAms(c: PrinterConn) {
        val s = c.state
        val lite = c.printer.model.startsWith("A1")
        val amsName = if (lite) "AMS lite" else "AMS"
        val ams = s.optJSONObject("ams")
        val units = ams?.optJSONArray("ams")
        val trayNow = ams?.optString("tray_now", "")?.toIntOrNull()
        val unit = units?.optJSONObject(0)

        if (unit == null) {
            tvAmsTitle.text = "Bobina externa"
            val vt = s.optJSONObject("vt_tray")
            setSlot(slots[0], vt, vt != null)
            for (i in 1 until 4) slots[i].root.visibility = View.INVISIBLE
            slots[0].root.visibility = View.VISIBLE
            return
        }

        val unitId = unit.optString("id", "0").toIntOrNull() ?: 0
        val trays = unit.optJSONArray("tray")
        val more = (units.length() > 1)
        tvAmsTitle.text = when {
            trayNow == 254 -> "$amsName · usando bobina externa"
            more -> "$amsName 1 de ${units.length()}"
            else -> amsName
        }

        for (i in 0 until 4) {
            var tray: JSONObject? = null
            if (trays != null) {
                for (j in 0 until trays.length()) {
                    val t = trays.optJSONObject(j) ?: continue
                    if (t.optString("id") == i.toString()) tray = t
                }
            }
            val inUse = trayNow != null && trayNow < 254 && trayNow / 4 == unitId && trayNow % 4 == i
            slots[i].root.visibility = View.VISIBLE
            setSlot(slots[i], tray, inUse)
        }
    }

    private fun setSlot(slot: Slot, tray: JSONObject?, inUse: Boolean) {
        val type = tray?.optString("tray_type", "").orEmpty()
        val hex = tray?.optString("tray_color", "").orEmpty()
        val empty = type.isBlank()

        val color = if (!empty && hex.length >= 6) {
            try { Color.parseColor("#" + hex.substring(0, 6)) } catch (_: Exception) { Color.DKGRAY }
        } else Color.TRANSPARENT

        slot.circle.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            if (empty) setStroke(dp(2), Color.parseColor("#3A3F46"), dp(4).toFloat(), dp(3).toFloat())
            else setStroke(dp(1), Color.parseColor("#4A5058"))
        }

        slot.type.text = if (empty) "Vacío" else type
        slot.type.setTextColor(if (empty) Color.parseColor("#5E646C") else Color.WHITE)

        val remain = PrinterConn.num(tray, "remain")?.toInt()
        slot.remain.text = when {
            inUse -> "en uso"
            empty -> " "
            remain != null && remain >= 0 -> "$remain%"
            else -> "—"
        }
        slot.remain.setTextColor(Color.parseColor(if (inUse) "#00AE42" else "#9AA0A8"))

        slot.root.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor(if (inUse) "#14301F" else "#1F2328"))
            if (inUse) setStroke(dp(2), Color.parseColor("#00AE42"))
        }
    }

    // ---------- Todas ----------

    private fun buildGrid() {
        gridArea.removeAllViews()
        cards.clear()
        val n = conns.size
        val cols = if (n <= 4) 2 else 3
        val rows = (n + cols - 1) / cols
        var k = 0
        for (r in 0 until rows) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val rlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            if (r > 0) rlp.topMargin = dp(14)
            gridArea.addView(row, rlp)
            for (col in 0 until cols) {
                val clp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                if (col > 0) clp.marginStart = dp(14)
                if (k < n) {
                    val card = makeCard(k, cols == 3)
                    row.addView(card.root, clp)
                    cards.add(card)
                } else {
                    row.addView(View(this), clp)
                }
                k++
            }
        }
    }

    private fun cardBg(): StateListDrawable {
        fun shape(stroke: Boolean) = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(Color.parseColor("#171A1E"))
            if (stroke) setStroke(dp(3), Color.parseColor("#00AE42"))
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(true))
            addState(intArrayOf(), shape(false))
        }
    }

    private fun makeCard(i: Int, narrow: Boolean): Card {
        val root = LinearLayout(this).apply {
            orientation = if (narrow) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            background = cardBg()
            isFocusable = true
            isClickable = true
            setPadding(dp(3), dp(3), dp(3), dp(3))
            clipToOutline = true
            setOnClickListener { idx = i; showSingle() }
        }
        val camBox = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(13).toFloat()
                setColor(Color.BLACK)
            }
            clipToOutline = true
        }
        val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        camBox.addView(iv, FrameLayout.LayoutParams(-1, -1))
        val camMsg = TextView(this).apply {
            setTextColor(Color.parseColor("#7A808A"))
            textSize = 12f
            gravity = Gravity.CENTER
        }
        camBox.addView(camMsg, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        root.addView(camBox, if (narrow) LinearLayout.LayoutParams(-1, 0, 1f) else LinearLayout.LayoutParams(0, -1, 1.15f))

        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(if (narrow) 8 else 10), dp(12), dp(10))
        }
        root.addView(info, if (narrow) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -1, 1f))

        val c = conns[i]
        val name = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 16f; setTypeface(typeface, Typeface.BOLD)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            text = c.printer.name.ifBlank { "Impresora ${i + 1}" }
        }
        val model = TextView(this).apply {
            setTextColor(Color.parseColor("#7A808A")); textSize = 11f; text = c.printer.model
            setPadding(dp(6), 0, 0, 0)
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        head.addView(name, LinearLayout.LayoutParams(-2, -2).apply { weight = 0f })
        head.addView(model)
        info.addView(head)

        val chip = TextView(this).apply {
            textSize = 12f; setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(2), dp(10), dp(2)); maxLines = 1
        }
        info.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })

        if (!narrow) info.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))

        val pctRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        val pct = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = if (narrow) 26f else 34f
            setTypeface(typeface, Typeface.BOLD); includeFontPadding = false
        }
        pctRow.addView(pct)
        val remCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        val rem = TextView(this).apply { setTextColor(Color.WHITE); textSize = 15f; setTypeface(typeface, Typeface.BOLD); maxLines = 1 }
        val eta = TextView(this).apply { setTextColor(Color.parseColor("#9AA0A8")); textSize = 11f; maxLines = 1 }
        remCol.addView(rem); remCol.addView(eta)
        pctRow.addView(remCol, LinearLayout.LayoutParams(0, -2, 1f))
        info.addView(pctRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(if (narrow) 4 else 0) })

        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressDrawable = resources.getDrawable(R.drawable.progress_bar, theme)
        }
        info.addView(bar, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(6) })

        val temps = TextView(this).apply { setTextColor(Color.parseColor("#9AA0A8")); textSize = 12f; maxLines = 1 }
        info.addView(temps, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        return Card(root, iv, camMsg, name, chip, pct, rem, eta, bar, temps)
    }

    private fun updateCard(i: Int) {
        val card = cards.getOrNull(i) ?: return
        val c = conns[i]
        val (label, color) = c.status()
        setStatusChip(card.chip, label, color)
        val hasData = c.state.length() > 0 && c.gcodeState.isNotBlank()
        val pct = c.num("mc_percent")?.toInt()
        card.percent.text = if (hasData && pct != null) "$pct%" else "—"
        card.bar.progress = pct ?: 0
        val remain = c.num("mc_remaining_time")?.toInt()
        when {
            remain != null && c.isActive -> { card.remaining.text = PrinterConn.formatMinutes(remain); card.eta.text = "termina " + eta(remain) }
            c.gcodeState == "FINISH" -> { card.remaining.text = "Lista"; card.eta.text = "" }
            !c.connected && c.printer.isComplete -> { card.remaining.text = ""; card.eta.text = "reintentando…" }
            else -> { card.remaining.text = ""; card.eta.text = "" }
        }
        val n = c.num("nozzle_temper")?.roundToInt()?.let { "$it°" } ?: "—"
        val b = c.num("bed_temper")?.roundToInt()?.let { "$it°" } ?: "—"
        card.temps.text = android.text.Html.fromHtml(
            "Boquilla <b><font color='#FF8A4C'>$n</font></b> &nbsp; Cama <b><font color='#FFB547'>$b</font></b>"
        )
    }

    private fun updateCardCamera(i: Int) {
        val card = cards.getOrNull(i) ?: return
        val c = conns[i]
        card.camera.setImageBitmap(c.frame)
        val msg = c.cameraMsg
        card.camMsg.text = msg ?: ""
        card.camMsg.visibility = if (msg == null) View.GONE else View.VISIBLE
    }

    private fun renderSummary() {
        val on = conns.count { it.connected }
        val printing = conns.count { it.gcodeState == "RUNNING" }
        gridSummary.text = "$on de ${conns.size} conectadas" + if (printing > 0) " · $printing imprimiendo" else ""
    }
}
