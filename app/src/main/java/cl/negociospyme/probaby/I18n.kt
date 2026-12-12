package cl.negociospyme.probaby

import org.json.JSONObject
import java.util.Locale

/**
 * Traducciones de ProBaby. El texto en español es la clave; las traducciones viven en
 * assets/i18n/en.json y pt.json. Idiomas: español, inglés y portugués.
 */
object I18n {
    val supported = listOf("es", "en", "pt")
    @Volatile var lang = "es"
        private set
    private val cache = HashMap<String, Map<String, String>>()

    /** [pref]: "auto", "es", "en" o "pt". En automático se usa el idioma del teléfono (inglés si no es compatible). */
    fun init(pref: String) {
        lang = if (pref in supported) pref else Locale.getDefault().language.let { if (it in supported) it else "en" }
    }

    val locale: Locale get() = Locale(lang)

    private fun table(): Map<String, String>? {
        if (lang == "es") return null
        return cache.getOrPut(lang) {
            runCatching {
                val o = JSONObject(ProBabyApp.instance.assets.open("i18n/$lang.json").bufferedReader().readText())
                o.keys().asSequence().associateWith { o.getString(it) }
            }.getOrDefault(emptyMap())
        }
    }

    fun t(es: String): String = table()?.get(es) ?: es
}

fun tr(es: String): String = I18n.t(es)
fun trf(es: String, vararg args: Any?): String = String.format(I18n.locale, I18n.t(es), *args)
