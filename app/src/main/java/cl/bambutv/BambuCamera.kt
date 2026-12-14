package cl.bambutv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.net.ssl.SSLSocket

/**
 * Cámara de la A1 / P1: stream propio de imágenes JPEG por TLS en el puerto 6000.
 * Se envía un paquete de autenticación de 80 bytes y luego llegan cuadros con
 * una cabecera de 16 bytes (los primeros 4 = tamaño del JPEG, little-endian).
 */
class BambuCamera(
    private val ip: String,
    private val accessCode: String,
    private val onFrame: (Bitmap) -> Unit,
    private val onStatus: (String?) -> Unit
) {
    @Volatile private var running = false
    @Volatile private var socket: Socket? = null
    private var thread: Thread? = null

    fun start() {
        running = true
        thread = Thread({ loop() }, "bambu-camera").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        thread?.interrupt()
        try { socket?.close() } catch (_: Exception) {}
    }

    private fun authPacket(): ByteArray {
        val b = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(0x40)
        b.putInt(0x3000)
        b.putInt(0)
        b.putInt(0)
        b.put(padded("bblp", 32))
        b.put(padded(accessCode, 32))
        return b.array()
    }

    private fun padded(s: String, len: Int): ByteArray {
        val out = ByteArray(len)
        val src = s.toByteArray(Charsets.US_ASCII)
        System.arraycopy(src, 0, out, 0, minOf(src.size, len))
        return out
    }

    private fun loop() {
        var gotFrame = false
        while (running) {
            try {
                onStatus(if (gotFrame) "Reconectando cámara…" else "Conectando cámara…")
                val raw = Socket()
                raw.connect(InetSocketAddress(ip, 6000), 5000)
                raw.soTimeout = 15000
                val s = Tls.trustAll().socketFactory.createSocket(raw, ip, 6000, true) as SSLSocket
                socket = s
                s.startHandshake()

                val out = s.outputStream
                out.write(authPacket())
                out.flush()

                val inp = DataInputStream(BufferedInputStream(s.inputStream))
                val header = ByteArray(16)
                while (running) {
                    inp.readFully(header)
                    val size = ByteBuffer.wrap(header, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    if (size <= 0 || size > 8_000_000) throw IllegalStateException("Cuadro inválido")
                    val jpg = ByteArray(size)
                    inp.readFully(jpg)
                    val bmp = BitmapFactory.decodeByteArray(jpg, 0, size)
                    if (bmp != null) {
                        if (!gotFrame) onStatus(null)
                        gotFrame = true
                        onFrame(bmp)
                    }
                }
            } catch (e: Exception) {
                if (!running) break
                gotFrame = false
                onStatus("Cámara sin señal\n(${e.message ?: e.javaClass.simpleName})")
            } finally {
                try { socket?.close() } catch (_: Exception) {}
                socket = null
            }
            try { Thread.sleep(5000) } catch (_: InterruptedException) { break }
        }
    }
}
