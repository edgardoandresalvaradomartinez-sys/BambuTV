package cl.bambutv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/** Una impresora configurada. */
data class Printer(
    val id: String,
    val name: String,
    val model: String,
    val ip: String,
    val serial: String,
    val code: String,
    val camera: Boolean
) {
    val isComplete: Boolean
        get() = ip.isNotBlank() && serial.isNotBlank() && code.isNotBlank()

    /** A1, A1 mini, P1P y P1S mandan la cámara como JPEG por el puerto 6000. Las demás usan RTSP. */
    val cameraSupported: Boolean
        get() = model in CAMERA_MODELS

    val showsCamera: Boolean
        get() = camera && cameraSupported

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("model", model)
        .put("ip", ip).put("serial", serial).put("code", code).put("camera", camera)

    companion object {
        val MODELS = listOf("A1", "A1 mini", "P1S", "P1P", "X1C / X1E", "P2S", "H2D / H2S")
        val CAMERA_MODELS = setOf("A1", "A1 mini", "P1S", "P1P")
        const val MAX = 6

        fun fromJson(o: JSONObject) = Printer(
            id = o.optString("id").ifBlank { newId() },
            name = o.optString("name"),
            model = o.optString("model", "A1").ifBlank { "A1" },
            ip = o.optString("ip"),
            serial = o.optString("serial"),
            code = o.optString("code"),
            camera = o.optBoolean("camera", true)
        )

        fun newId(): String = System.currentTimeMillis().toString(36) + (100..999).random()
    }
}

object Prefs {
    private const val NAME = "bambu"
    val ROTATE_OPTIONS = listOf(0, 10, 15, 30, 60)

    fun printers(ctx: Context): List<Printer> {
        val sp = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val raw = sp.getString("printers", null)
        if (raw != null) {
            return try {
                val a = JSONArray(raw)
                (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(Printer::fromJson) }
            } catch (_: Exception) { emptyList() }
        }
        // Versión 1.0/1.1: una sola impresora guardada en claves sueltas.
        val ip = sp.getString("ip", "") ?: ""
        if (ip.isBlank()) return emptyList()
        val old = Printer(
            id = Printer.newId(),
            name = "Impresora 1",
            model = "A1",
            ip = ip,
            serial = sp.getString("serial", "") ?: "",
            code = sp.getString("code", "") ?: "",
            camera = sp.getBoolean("camera", true)
        )
        savePrinters(ctx, listOf(old))
        return listOf(old)
    }

    fun savePrinters(ctx: Context, list: List<Printer>) {
        val a = JSONArray()
        list.forEach {
            a.put(it.copy(ip = it.ip.trim(), serial = it.serial.trim().uppercase(), code = it.code.trim(), name = it.name.trim()).toJson())
        }
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putString("printers", a.toString()).apply()
    }

    fun rotateSeconds(ctx: Context): Int =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getInt("rotate", 0)

    fun setRotateSeconds(ctx: Context, s: Int) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putInt("rotate", s).apply()
    }

    fun lastIndex(ctx: Context): Int =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getInt("last", 0)

    fun setLastIndex(ctx: Context, i: Int) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putInt("last", i).apply()
    }
}

/**
 * La impresora usa un certificado autofirmado en la red local,
 * así que se acepta sin validar (solo se usa para conectarse a la IP configurada).
 */
object Tls {
    fun trustAll(): SSLContext {
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf<TrustManager>(tm), SecureRandom())
        return ctx
    }
}
