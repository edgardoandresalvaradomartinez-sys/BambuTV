package cl.bambutv

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Conexión a una impresora: estado MQTT acumulado + último cuadro de la cámara.
 * Todo lo que cambia se publica en el hilo principal.
 */
class PrinterConn(val printer: Printer) {

    var state = JSONObject(); private set
    var connText = ""; private set
    var connected = false; private set
    var frame: Bitmap? = null; private set
    var cameraMsg: String? = null; private set

    /** Se llama (en el hilo principal) cuando cambian los datos o la conexión. */
    var onChange: (() -> Unit)? = null
    /** Se llama (en el hilo principal) con cada cuadro nuevo de la cámara. */
    var onFrame: (() -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())
    private var mqtt: BambuMqtt? = null
    private var camera: BambuCamera? = null
    @Volatile private var alive = false

    fun start() {
        if (alive) return
        alive = true
        state = JSONObject()
        if (!printer.isComplete) {
            connText = "Faltan datos"
            return
        }
        mqtt = BambuMqtt(
            printer,
            onReport = { json -> main.post { if (alive) onReport(json) } },
            onStatus = { s ->
                main.post {
                    if (!alive) return@post
                    connText = s
                    connected = s.startsWith("Conectado")
                    onChange?.invoke()
                }
            }
        ).also { it.start() }

        cameraMsg = when {
            !printer.cameraSupported -> "Cámara no disponible\nen este modelo"
            !printer.camera -> "Cámara desactivada"
            else -> "Conectando cámara…"
        }
        if (printer.showsCamera) {
            camera = BambuCamera(
                printer.ip, printer.code,
                onFrame = { bmp ->
                    main.post {
                        if (!alive) return@post
                        frame = bmp
                        onFrame?.invoke()
                    }
                },
                onStatus = { s ->
                    main.post {
                        if (!alive) return@post
                        cameraMsg = s
                        if (s != null) frame = null
                        onFrame?.invoke()
                    }
                }
            ).also { it.start() }
        }
    }

    fun stop() {
        alive = false
        mqtt?.stop(); mqtt = null
        camera?.stop(); camera = null
        frame = null
        connected = false
    }

    private fun onReport(json: JSONObject) {
        val print = json.optJSONObject("print") ?: return
        deepMerge(state, print)
        onChange?.invoke()
    }

    // ---------- Lectura del estado ----------

    fun num(key: String): Double? = num(state, key)

    val gcodeState: String get() = state.optString("gcode_state", "")

    /** Texto y color del estado general (considera la conexión). */
    fun status(): Pair<String, String> {
        if (!printer.isComplete) return "Sin configurar" to "#9AA0A8"
        val offline = connText.startsWith("Sin conexión") || connText.startsWith("Conexión perdida")
        if (offline) return "Sin conexión" to "#FF4D4D"
        if (!connected && state.length() == 0) return "Conectando…" to "#9AA0A8"
        val (label, color) = when (gcodeState) {
            "RUNNING" -> "Imprimiendo" to "#00AE42"
            "PREPARE" -> "Preparando" to "#4FA3FF"
            "SLICING" -> "Laminando" to "#4FA3FF"
            "PAUSE" -> "En pausa" to "#FFB020"
            "FINISH" -> "Terminada" to "#00AE42"
            "FAILED" -> "Falló" to "#FF4D4D"
            "IDLE" -> "Inactiva" to "#9AA0A8"
            "" -> "Esperando datos…" to "#9AA0A8"
            else -> gcodeState to "#9AA0A8"
        }
        val err = num("print_error")?.toLong() ?: 0L
        return if (err != 0L) "$label · error ${String.format("%08X", err)}" to "#FF4D4D" else label to color
    }

    val isActive: Boolean
        get() = gcodeState == "RUNNING" || gcodeState == "PAUSE" || gcodeState == "PREPARE"

    companion object {
        fun num(obj: JSONObject?, key: String): Double? {
            val v = obj?.opt(key) ?: return null
            return when (v) {
                is Number -> v.toDouble()
                is String -> v.trim().toDoubleOrNull()
                else -> null
            }
        }

        fun formatMinutes(m: Int): String {
            val h = m / 60
            val min = m % 60
            return if (h > 0) "$h h $min min" else "$min min"
        }

        /** La impresora manda solo lo que cambia: se acumula, y las listas con "id" (AMS, bandejas) se fusionan por id. */
        fun deepMerge(target: JSONObject, src: JSONObject) {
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
    }
}
