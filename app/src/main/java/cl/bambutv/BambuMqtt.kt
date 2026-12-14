package cl.bambutv

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONObject

/**
 * Se conecta al broker MQTT local de la impresora (puerto 8883, TLS)
 * y entrega cada mensaje de estado. Reintenta solo si se corta.
 */
class BambuMqtt(
    private val cfg: Printer,
    private val onReport: (JSONObject) -> Unit,
    private val onStatus: (String) -> Unit
) {
    @Volatile private var running = false
    @Volatile private var client: MqttClient? = null
    private var thread: Thread? = null

    fun start() {
        running = true
        thread = Thread({ loop() }, "bambu-mqtt").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        thread?.interrupt()
        val c = client
        client = null
        Thread {
            try { if (c != null && c.isConnected) c.disconnect(1000) } catch (_: Exception) {}
            try { c?.close() } catch (_: Exception) {}
        }.start()
    }

    private fun loop() {
        while (running) {
            var c: MqttClient? = null
            try {
                onStatus("Conectando a ${cfg.ip}…")
                c = MqttClient(
                    "ssl://${cfg.ip}:8883",
                    "bambutv_" + System.currentTimeMillis(),
                    MemoryPersistence()
                )
                val o = MqttConnectOptions()
                o.setUserName("bblp")
                o.setPassword(cfg.code.toCharArray())
                o.setSocketFactory(Tls.trustAll().socketFactory)
                o.setHttpsHostnameVerificationEnabled(false)
                o.setCleanSession(true)
                o.setKeepAliveInterval(30)
                o.setConnectionTimeout(10)
                o.setAutomaticReconnect(false)

                c.setCallback(object : MqttCallback {
                    override fun connectionLost(cause: Throwable?) {
                        onStatus("Conexión perdida, reintentando…")
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        val payload = message?.payload ?: return
                        try {
                            onReport(JSONObject(String(payload, Charsets.UTF_8)))
                        } catch (_: Exception) {
                        }
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                c.connect(o)
                client = c
                c.subscribe("device/${cfg.serial}/report", 0)

                // Pide el estado completo una vez; después llegan solo los cambios.
                val pushAll = """{"pushing":{"sequence_id":"0","command":"pushall"}}"""
                val msg = MqttMessage(pushAll.toByteArray(Charsets.UTF_8))
                msg.qos = 0
                c.publish("device/${cfg.serial}/request", msg)

                onStatus("Conectado a ${cfg.ip}")
                while (running && c.isConnected) Thread.sleep(1000)
            } catch (e: InterruptedException) {
                break
            } catch (e: Exception) {
                val reason = e.message ?: e.javaClass.simpleName
                onStatus("Sin conexión: $reason")
            } finally {
                try { if (c != null && c.isConnected) c.disconnect(1000) } catch (_: Exception) {}
                try { c?.close() } catch (_: Exception) {}
                if (client === c) client = null
            }
            if (!running) break
            try { Thread.sleep(5000) } catch (_: InterruptedException) { break }
        }
    }
}
