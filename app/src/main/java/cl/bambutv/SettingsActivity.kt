package cl.bambutv

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Toast

class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val ip = findViewById<EditText>(R.id.ip)
        val serial = findViewById<EditText>(R.id.serial)
        val code = findViewById<EditText>(R.id.code)
        val camera = findViewById<CheckBox>(R.id.camera)

        val cfg = Prefs.load(this)
        ip.setText(cfg.ip)
        serial.setText(cfg.serial)
        code.setText(cfg.code)
        camera.isChecked = cfg.camera

        findViewById<Button>(R.id.save).setOnClickListener {
            val newCfg = Config(
                ip = ip.text.toString(),
                serial = serial.text.toString(),
                code = code.text.toString(),
                camera = camera.isChecked
            )
            if (!newCfg.isComplete) {
                Toast.makeText(this, "Completa IP, número de serie y código", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            Prefs.save(this, newCfg)
            finish()
        }
    }
}
