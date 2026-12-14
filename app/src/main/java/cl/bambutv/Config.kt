package cl.bambutv

import android.content.Context
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class Config(
    val ip: String,
    val serial: String,
    val code: String,
    val camera: Boolean
) {
    val isComplete: Boolean
        get() = ip.isNotBlank() && serial.isNotBlank() && code.isNotBlank()
}

object Prefs {
    private const val NAME = "bambu"

    fun load(ctx: Context): Config {
        val sp = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        return Config(
            ip = sp.getString("ip", "") ?: "",
            serial = sp.getString("serial", "") ?: "",
            code = sp.getString("code", "") ?: "",
            camera = sp.getBoolean("camera", true)
        )
    }

    fun save(ctx: Context, c: Config) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("ip", c.ip.trim())
            .putString("serial", c.serial.trim().uppercase())
            .putString("code", c.code.trim())
            .putBoolean("camera", c.camera)
            .apply()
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
