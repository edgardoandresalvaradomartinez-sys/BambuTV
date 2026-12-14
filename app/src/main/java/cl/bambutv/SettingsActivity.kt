package cl.bambutv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

/** Lista de impresoras + formulario para agregar o editar una. */
class SettingsActivity : Activity() {

    private lateinit var box: LinearLayout
    private lateinit var scroll: ScrollView
    private var printers = mutableListOf<Printer>()
    private var editing: Printer? = null
    private var inForm = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0E1012")); isFillViewport = true }
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(28), dp(32), dp(28))
        }
        scroll.addView(box, ViewGroup.LayoutParams(-1, -2))
        setContentView(scroll)

        printers = Prefs.printers(this).toMutableList()
        if (printers.isEmpty()) showForm(null) else showList()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && inForm && printers.isNotEmpty()) {
            showList(); return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    // ---------- Lista ----------

    private fun showList() {
        inForm = false
        box.removeAllViews()
        title("Impresoras")
        note("Elige una para editarla, o agrega otra. Puedes tener hasta ${Printer.MAX}.")
        printers.forEachIndexed { i, p ->
            val label = "${p.name.ifBlank { "Impresora ${i + 1}" }}   ·   ${p.model}   ·   ${p.ip.ifBlank { "sin IP" }}" +
                (if (p.isComplete) "" else "   ·   faltan datos")
            val b = rowButton(label)
            b.setOnClickListener { showForm(p) }
            box.addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(if (i == 0) 18 else 8) })
            if (i == 0) b.requestFocus()
        }
        if (printers.size < Printer.MAX) {
            val add = pillButton("＋ Agregar impresora", primary = false)
            add.setOnClickListener { showForm(null) }
            box.addView(add, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(16) })
        }
        val done = pillButton("Listo", primary = true)
        done.setOnClickListener { finish() }
        box.addView(done, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(12) })
        scroll.scrollTo(0, 0)
    }

    // ---------- Formulario ----------

    private fun showForm(p: Printer?) {
        inForm = true
        editing = p
        box.removeAllViews()
        title(if (p == null) "Agregar impresora" else "Editar impresora")
        note("En la pantalla de la impresora: la IP está en Ajustes → Red (WLAN); el código de acceso en Ajustes → Modo solo LAN; el número de serie en Ajustes → Dispositivo (o en Bambu Handy).")

        label("Nombre (ej: Taller 1)")
        val name = field(p?.name ?: "Impresora ${printers.size + 1}", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)

        label("Modelo")
        var model = p?.model ?: "A1"
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val camNote = TextView(this).apply { setTextColor(Color.parseColor("#FFB020")); textSize = 14f }
        val camera = CheckBox(this).apply {
            text = "Mostrar cámara"
            setTextColor(Color.WHITE)
            textSize = 18f
            isChecked = p?.camera ?: true
        }
        val chipViews = ArrayList<Button>()
        fun refreshChips() {
            chipViews.forEach { b ->
                val on = b.tag == model
                b.background = chipBg(on)
                b.setTextColor(if (on) Color.WHITE else Color.parseColor("#B8BEC6"))
            }
            val ok = model in Printer.CAMERA_MODELS
            camNote.visibility = if (ok) View.GONE else View.VISIBLE
            camNote.text = "Este modelo envía la cámara en otro formato: se verán los datos, pero sin imagen."
            camera.isEnabled = ok
        }
        Printer.MODELS.forEach { m ->
            val b = Button(this).apply {
                text = m; tag = m; isAllCaps = false; textSize = 14f
                minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
                setPadding(dp(14), dp(6), dp(14), dp(6))
                stateListAnimator = null
                setOnClickListener { model = m; refreshChips() }
            }
            chipViews.add(b)
            chips.addView(b, LinearLayout.LayoutParams(-2, dp(36)).apply { marginEnd = dp(8) })
        }
        val hs = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        hs.addView(chips)
        box.addView(hs, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        label("IP de la impresora (ej: 192.168.1.50)")
        val ip = field(p?.ip ?: "", InputType.TYPE_CLASS_TEXT)
        label("Número de serie")
        val serial = field(p?.serial ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        label("Código de acceso (8 caracteres)")
        val code = field(p?.code ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)

        box.addView(camera, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(16) })
        box.addView(camNote)
        refreshChips()

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val save = pillButton("Guardar", primary = true)
        actions.addView(save)
        if (p != null) {
            val del = pillButton("Borrar", primary = false)
            del.setTextColor(Color.parseColor("#FF6B6B"))
            del.setOnClickListener {
                printers.removeAll { it.id == p.id }
                Prefs.savePrinters(this, printers)
                Toast.makeText(this, "Impresora borrada", Toast.LENGTH_SHORT).show()
                if (printers.isEmpty()) showForm(null) else showList()
            }
            actions.addView(del, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) })
        }
        if (printers.isNotEmpty()) {
            val cancel = pillButton("Cancelar", primary = false)
            cancel.setOnClickListener { showList() }
            actions.addView(cancel, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) })
        }
        box.addView(actions, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(22) })

        save.setOnClickListener {
            val np = Printer(
                id = p?.id ?: Printer.newId(),
                name = name.text.toString().trim().ifBlank { "Impresora ${printers.size + 1}" },
                model = model,
                ip = ip.text.toString().trim(),
                serial = serial.text.toString().trim().uppercase(),
                code = code.text.toString().trim(),
                camera = camera.isChecked
            )
            if (!np.isComplete) {
                Toast.makeText(this, "Completa IP, número de serie y código", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val i = printers.indexOfFirst { it.id == np.id }
            if (i >= 0) printers[i] = np else printers.add(np)
            Prefs.savePrinters(this, printers)
            if (printers.size == 1 && p == null) finish() else showList()
        }
        name.requestFocus()
        scroll.scrollTo(0, 0)
    }

    // ---------- Piezas ----------

    private fun title(t: String) {
        box.addView(TextView(this).apply {
            text = t; setTextColor(Color.WHITE); textSize = 28f; setTypeface(typeface, Typeface.BOLD)
        })
    }

    private fun note(t: String) {
        box.addView(TextView(this).apply {
            text = t; setTextColor(Color.parseColor("#B8BEC6")); textSize = 16f
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun label(t: String) {
        box.addView(TextView(this).apply {
            text = t; setTextColor(Color.parseColor("#B8BEC6")); textSize = 16f
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
    }

    private fun field(value: String, type: Int): EditText {
        val e = EditText(this).apply {
            setText(value); inputType = type; maxLines = 1; setSingleLine(true)
            setTextColor(Color.WHITE); textSize = 20f
        }
        box.addView(e, LinearLayout.LayoutParams(-1, -2))
        return e
    }

    private fun focusBg(normal: String, focused: String, radius: Int): StateListDrawable {
        fun s(c: String) = GradientDrawable().apply { cornerRadius = dp(radius).toFloat(); setColor(Color.parseColor(c)) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), s(focused))
            addState(intArrayOf(), s(normal))
        }
    }

    private fun chipBg(on: Boolean): StateListDrawable =
        if (on) focusBg("#1E6B3C", "#00AE42", 18) else focusBg("#23272C", "#3A7A55", 18)

    private fun pillButton(t: String, primary: Boolean): Button = Button(this).apply {
        text = t; isAllCaps = false; textSize = 16f; setTextColor(Color.WHITE)
        background = if (primary) focusBg("#1E6B3C", "#00AE42", 22) else focusBg("#23272C", "#00AE42", 22)
        minHeight = 0; minimumHeight = 0
        setPadding(dp(22), dp(10), dp(22), dp(10))
        stateListAnimator = null
    }

    private fun rowButton(t: String): Button = Button(this).apply {
        text = t; isAllCaps = false; textSize = 17f; setTextColor(Color.WHITE)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        background = focusBg("#171A1E", "#1E6B3C", 14)
        setPadding(dp(18), dp(14), dp(18), dp(14))
        stateListAnimator = null
    }
}
