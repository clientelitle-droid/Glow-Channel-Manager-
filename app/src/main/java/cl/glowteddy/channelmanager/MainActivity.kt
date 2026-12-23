package cl.glowteddy.channelmanager

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val bg = Color.rgb(9, 13, 24)
    private val panel = Color.rgb(17, 25, 42)
    private val mint = Color.rgb(66, 245, 197)
    private val muted = Color.rgb(151, 166, 190)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        setContentView(buildScreen())
    }

    private fun buildScreen(): View {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(24))
            setBackgroundColor(bg)
        }
        content.addView(label("GLOW / CHANNEL MANAGER", 12, mint, true))
        content.addView(label("Centro de control IPTV", 26, Color.WHITE, true).apply {
            setPadding(0, dp(10), 0, dp(4))
        })
        content.addView(label("Verifica, ordena y edita tu lista sin tocar tus otras apps.", 14, muted, false))

        val status = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setBackgroundColor(panel)
        }
        status.addView(label("ESTADO DEL PROYECTO", 11, mint, true))
        status.addView(label("Listo para importar una lista", 18, Color.WHITE, true).apply {
            setPadding(0, dp(8), 0, dp(4))
        })
        status.addView(label("Aún no hay canales cargados. Tus archivos originales no se modifican.", 13, muted, false))
        content.addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) })

        content.addView(sectionTitle("HERRAMIENTAS"))
        content.addView(actionButton("＋  Importar lista M3U / M3U8"))
        content.addView(actionButton("⌁  Verificar canales online / offline"))
        content.addView(actionButton("▤  Editar canales y categorías"))
        content.addView(actionButton("⇧  Exportar M3U8 / JSON / CSV"))

        content.addView(sectionTitle("DISEÑO SEGURO"))
        content.addView(label("•  Trabaja sobre una copia de la lista\n•  Guarda respaldo antes de aplicar cambios\n•  Sin anuncios ni servicios en segundo plano", 13, muted, false))
        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(bg)
            addView(content)
        }
    }

    private fun sectionTitle(value: String) = label(value, 11, mint, true).apply {
        setPadding(0, dp(26), 0, dp(10))
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun actionButton(value: String) = Button(this).apply {
        text = value
        textSize = 14f
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(panel)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(8) }
        isEnabled = false
        alpha = 0.75f
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
