package cl.glowteddy.channelmanager

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

data class Channel(val name: String, val url: String, val category: String, val language: String)

class MainActivity : Activity() {
    private val bg = Color.rgb(9, 13, 24)
    private val panel = Color.rgb(17, 25, 42)
    private val mint = Color.rgb(66, 245, 197)
    private val muted = Color.rgb(151, 166, 190)
    private val channels = mutableListOf<Channel>()
    private lateinit var statusTitle: TextView
    private lateinit var statusDetail: TextView
    private lateinit var channelArea: LinearLayout
    private lateinit var searchBox: EditText
    private val openList = 4101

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
        content.addView(label("Centro de control IPTV", 26, Color.WHITE, true).apply { setPadding(0, dp(10), 0, dp(4)) })
        content.addView(label("Administra tu lista sin modificar el archivo original.", 14, muted, false))
        val status = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setBackgroundColor(panel)
        }
        status.addView(label("ESTADO DE LA LISTA", 11, mint, true))
        statusTitle = label("Listo para importar una lista", 18, Color.WHITE, true).apply { setPadding(0, dp(8), 0, dp(4)) }
        statusDetail = label("Selecciona un archivo M3U o M3U8 desde tu teléfono.", 13, muted, false)
        status.addView(statusTitle)
        status.addView(statusDetail)
        content.addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) })
        content.addView(sectionTitle("HERRAMIENTAS"))
        content.addView(actionButton("＋  Importar lista M3U / M3U8") { choosePlaylist() })
        content.addView(sectionTitle("CANALES IMPORTADOS"))
        searchBox = EditText(this).apply {
            hint = "Buscar nombre, categoría o idioma"
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(panel)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderChannels() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        content.addView(searchBox, LinearLayout.LayoutParams(-1, dp(48)))
        channelArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(channelArea)
        content.addView(sectionTitle("SEGURIDAD"))
        content.addView(label("• Se importa una copia de lectura\n• El archivo original permanece intacto\n• Sin anuncios ni servicios en segundo plano", 13, muted, false))
        renderChannels()
        return ScrollView(this).apply { isFillViewport = true; setBackgroundColor(bg); addView(content) }
    }

    private fun choosePlaylist() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "application/octet-stream"))
        }
        startActivityForResult(intent, openList)
    }

    @Deprecated("Document picker callback supports Android 5")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != openList || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val raw = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                channels.clear()
                channels.addAll(parseM3u(raw))
                statusTitle.text = channels.size.toString() + " canales cargados"
                statusDetail.text = (uri.lastPathSegment ?: "Lista importada") + " • " +
                    channels.map { it.category }.distinct().size + " categorías"
                searchBox.setText("")
                renderChannels()
                toast(if (channels.isEmpty()) "No se encontraron canales válidos." else "Lista importada correctamente.")
            } ?: toast("No se pudo abrir el archivo.")
        } catch (e: Exception) {
            toast("Error al leer el archivo: " + (e.localizedMessage ?: "formato no válido"))
        }
    }

    private fun parseM3u(raw: String): List<Channel> {
        val result = mutableListOf<Channel>()
        var name = ""
        var group = "Sin categoría"
        var language = ""
        for (rawLine in raw.removePrefix("\uFEFF").lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", true)) {
                val comma = line.indexOf(',')
                val meta = if (comma >= 0) line.substring(0, comma) else line
                name = if (comma >= 0) line.substring(comma + 1).trim() else attr(meta, "tvg-name")
                group = attr(meta, "group-title").ifBlank { "Sin categoría" }
                language = attr(meta, "tvg-language")
            } else if (!line.startsWith("#") && (line.startsWith("http://", true) ||
                    line.startsWith("https://", true) || line.startsWith("rtmp://", true) || line.startsWith("rtsp://", true))) {
                val channelName = name.ifBlank { "Canal " + (result.size + 1) }
                result.add(Channel(channelName, line, group, detectLanguage(channelName, group, language)))
                name = ""
                group = "Sin categoría"
                language = ""
            }
        }
        return result
    }

    private fun attr(text: String, key: String): String {
        val pattern = "(?:^|\\s)" + Regex.escape(key) + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s]*))"
        val match = Regex(pattern, RegexOption.IGNORE_CASE).find(text) ?: return ""
        return (match.groups[1]?.value ?: match.groups[2]?.value ?: match.groups[3]?.value ?: "").trim()
    }

    private fun detectLanguage(name: String, group: String, metadata: String): String {
        if (metadata.isNotBlank()) return metadata
        val value = (name + " " + group).lowercase(Locale.ROOT)
        return when {
            listOf("español", "spanish", "latino", "chile", "mexico", "argentina", "es-").any { value.contains(it) } -> "Español (estimado)"
            listOf("english", "eng", "usa", "uk").any { value.contains(it) } -> "Inglés (estimado)"
            listOf("portugu", "brasil", "brazil").any { value.contains(it) } -> "Portugués (estimado)"
            listOf("français", "french", "francia").any { value.contains(it) } -> "Francés (estimado)"
            else -> "No identificado"
        }
    }

    private fun renderChannels() {
        if (!::channelArea.isInitialized) return
        channelArea.removeAllViews()
        val query = if (::searchBox.isInitialized) searchBox.text.toString().trim().lowercase(Locale.ROOT) else ""
        val filtered = channels.filter {
            query.isEmpty() || it.name.lowercase(Locale.ROOT).contains(query) ||
                it.category.lowercase(Locale.ROOT).contains(query) || it.language.lowercase(Locale.ROOT).contains(query)
        }
        if (channels.isEmpty()) {
            channelArea.addView(label("Todavía no hay canales. Importa un archivo para comenzar.", 13, muted, false).apply { setPadding(0, dp(14), 0, dp(8)) })
            return
        }
        channelArea.addView(label("Mostrando " + filtered.size + " de " + channels.size, 12, muted, true).apply { setPadding(0, dp(10), 0, dp(6)) })
        filtered.take(500).forEachIndexed { index, channel ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setBackgroundColor(panel)
            }
            card.addView(label((index + 1).toString() + ". " + channel.name, 14, Color.WHITE, true))
            card.addView(label(channel.category + " • " + channel.language, 12, mint, false).apply { setPadding(0, dp(4), 0, dp(4)) })
            card.addView(label(channel.url, 10, muted, false))
            channelArea.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        }
        if (filtered.size > 500) channelArea.addView(label("Se muestran los primeros 500 resultados para mantener fluida la pantalla.", 12, muted, false))
    }

    private fun sectionTitle(value: String) = label(value, 11, mint, true).apply { setPadding(0, dp(24), 0, dp(10)) }
    private fun label(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun actionButton(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        textSize = 14f
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(panel)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(8) }
        setOnClickListener { action() }
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
