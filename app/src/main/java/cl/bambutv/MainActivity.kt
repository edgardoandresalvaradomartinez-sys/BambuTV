package cl.bambutv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private var mqtt: BambuMqtt? = null
    private var camera: BambuCamera? = null
    private var state = JSONObject()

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

    private val slots = ArrayList<Slot>()

    private var connText = ""
    private var connected = false
    private var wifiText = ""

    private class Slot(
        val root: LinearLayout,
        val circle: View,
        val type: TextView,
        val remain: TextView
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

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

        findViewById<FrameLayout>(R.id.cameraFrame).clipToOutline = true

        val btn = findViewById<Button>(R.id.btnSettings)
        btn.setOnClickListener { openSettings() }
        btn.requestFocus()

        buildSlots()
        renderConn()

        if (savedInstanceState == null && !Prefs.load(this).isComplete) openSettings()
    }

    override fun onResume() {
        super.onResume()
        val cfg = Prefs.load(this)
        if (!cfg.isComplete) {
            setStatusChip("Sin configurar", "#9AA0A8")
            tvFile.text = "Presiona OK en «Configurar» para ingresar los datos."
            return
        }
        state = JSONObject()
        render()

        mqtt = BambuMqtt(
            cfg,
            onReport = { json -> runOnUiThread { onReport(json) } },
            onStatus = { s ->
                runOnUiThread {
                    connText = s
                    connected = s.startsWith("Conectado")
                    renderConn()
                }
            }
        ).also { it.start() }

        if (cfg.camera) {
            tvCameraMsg.text = "Conectando cámara…"
            tvCameraMsg.visibility = View.VISIBLE
            camera = BambuCamera(
                cfg.ip, cfg.code,
                onFrame = { bmp -> runOnUiThread { ivCamera.setImageBitmap(bmp) } },
                onStatus = { s ->
                    runOnUiThread {
                        if (s == null) {
                            tvCameraMsg.visibility = View.GONE
                        } else {
                            tvCameraMsg.text = s
                            tvCameraMsg.visibility = View.VISIBLE
                        }
                    }
                }
            ).also { it.start() }
        } else {
            ivCamera.setImageDrawable(null)
            tvCameraMsg.text = "Cámara desactivada"
            tvCameraMsg.visibility = View.VISIBLE
        }
    }

    override fun onPause() {
        super.onPause()
        mqtt?.stop(); mqtt = null
        camera?.stop(); camera = null
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_SETTINGS) {
            openSettings()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    // ---------- Datos ----------

    private fun onReport(json: JSONObject) {
        val print = json.optJSONObject("print") ?: return
        deepMerge(state, print)
        render()
    }

    /** La A1 manda solo lo que cambia: se acumula, y las listas con "id" (AMS, bandejas) se fusionan por id. */
    private fun deepMerge(target: JSONObject, src: JSONObject) {
        val keys = src.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = src.get(k)
            val existing = target.opt(k)
            when {
                v is JSONObject && existing is JSONObject -> deepMerge(existing, v)
                v is JSONArray && existing is JSONArray && isIdArray(v) && isIdArray(existing) ->
                    mergeById(existing, v)
                else -> target.put(k, v)
            }
        }
    }

    private fun isIdArray(a: JSONArray): Boolean {
        if (a.length() == 0) return false
        for (i in 0 until a.length()) {
            val o = a.opt(i)
            if (o !is JSONObject || !o.has("id")) return false
        }
        return true
    }

    private fun mergeById(target: JSONArray, src: JSONArray) {
        for (i in 0 until src.length()) {
            val o = src.getJSONObject(i)
            val id = o.optString("id")
            var found: JSONObject? = null
            for (j in 0 until target.length()) {
                val t = target.optJSONObject(j)
                if (t != null && t.optString("id") == id) { found = t; break }
            }
            if (found != null) deepMerge(found, o) else target.put(o)
        }
    }

    private fun num(obj: JSONObject?, key: String): Double? {
        val v = obj?.opt(key) ?: return null
        return when (v) {
            is Number -> v.toDouble()
            is String -> v.trim().toDoubleOrNull()
            else -> null
        }
    }

    private fun render() {
        val s = state

        val gcode = s.optString("gcode_state", "")
        val (label, color) = when (gcode) {
            "RUNNING" -> "Imprimiendo" to "#00AE42"
            "PREPARE" -> "Preparando" to "#4FA3FF"
            "SLICING" -> "Laminando" to "#4FA3FF"
            "PAUSE" -> "En pausa" to "#FFB020"
            "FINISH" -> "Terminada" to "#00AE42"
            "FAILED" -> "Falló" to "#FF4D4D"
            "IDLE" -> "Inactiva" to "#9AA0A8"
            "" -> "Esperando datos…" to "#9AA0A8"
            else -> gcode to "#9AA0A8"
        }
        val err = num(s, "print_error")?.toLong() ?: 0L
        if (err != 0L) setStatusChip("$label · error ${String.format("%08X", err)}", "#FF4D4D")
        else setStatusChip(label, color)

        tvFile.text = s.optString("subtask_name", "").ifBlank { s.optString("gcode_file", "") }

        val pct = num(s, "mc_percent")?.toInt() ?: 0
        tvPercent.text = "$pct%"
        progress.progress = pct

        val remain = num(s, "mc_remaining_time")?.toInt()
        val active = gcode == "RUNNING" || gcode == "PAUSE" || gcode == "PREPARE"
        if (remain != null && active) {
            tvRemaining.text = formatMinutes(remain)
            val eta = SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(System.currentTimeMillis() + remain * 60_000L))
            tvEta.text = "termina $eta"
        } else {
            tvRemaining.text = ""
            tvEta.text = ""
        }

        val layer = num(s, "layer_num")?.toInt()
        val total = num(s, "total_layer_num")?.toInt()
        tvLayer.text = if (layer != null && total != null && total > 0) "Capa $layer / $total" else ""

        setTemp(tvNozzle, tvNozzleTarget, num(s, "nozzle_temper"), num(s, "nozzle_target_temper"))
        setTemp(tvBed, tvBedTarget, num(s, "bed_temper"), num(s, "bed_target_temper"))

        val speed = when (num(s, "spd_lvl")?.toInt()) {
            1 -> "Silencioso"; 2 -> "Estándar"; 3 -> "Sport"; 4 -> "Ludicrous"; else -> null
        }
        val fan = num(s, "cooling_fan_speed")?.let { ((it / 15.0) * 10).roundToInt() * 10 }
        tvSpeed.text = listOfNotNull(speed, fan?.let { "Ventilador $it%" }).joinToString("  ·  ")

        renderAms(s)

        wifiText = s.optString("wifi_signal", "")
        renderConn()
    }

    private fun setStatusChip(text: String, hex: String) {
        val c = Color.parseColor(hex)
        tvStatus.text = text
        tvStatus.setTextColor(c)
        tvStatus.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(Color.argb(46, Color.red(c), Color.green(c), Color.blue(c)))
        }
    }

    private fun setTemp(value: TextView, target: TextView, cur: Double?, tgt: Double?) {
        value.text = if (cur != null) "${cur.roundToInt()}°" else "—"
        target.text = if (tgt != null && tgt > 0) "objetivo ${tgt.roundToInt()}°" else "apagada"
    }

    // ---------- AMS lite ----------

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
                setTypeface(typeface, android.graphics.Typeface.BOLD)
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

    private fun renderAms(s: JSONObject) {
        val ams = s.optJSONObject("ams")
        val units = ams?.optJSONArray("ams")
        val trayNow = ams?.optString("tray_now", "")?.toIntOrNull()
        val unit = units?.optJSONObject(0)

        if (unit == null) {
            // Sin AMS: solo bobina externa
            tvAmsTitle.text = "Bobina externa"
            val vt = s.optJSONObject("vt_tray")
            setSlot(slots[0], vt, vt != null)
            for (i in 1 until 4) slots[i].root.visibility = View.INVISIBLE
            slots[0].root.visibility = View.VISIBLE
            return
        }

        val unitId = unit.optString("id", "0").toIntOrNull() ?: 0
        val trays = unit.optJSONArray("tray")
        val externalInUse = trayNow == 254
        tvAmsTitle.text = if (externalInUse) "AMS lite · usando bobina externa" else "AMS lite"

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

        val remain = num(tray, "remain")?.toInt()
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

    private fun renderConn() {
        val text = if (wifiText.isNotBlank()) "$connText · WiFi $wifiText" else connText
        tvConn.text = text
        connDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(if (connected) "#00AE42" else "#FF4D4D"))
        }
    }

    private fun formatMinutes(m: Int): String {
        val h = m / 60
        val min = m % 60
        return if (h > 0) "$h h $min min" else "$min min"
    }
}
