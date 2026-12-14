package ca.sekhrit.alarmpro.testutil

import ca.sekhrit.alarmpro.util.Strings
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Lets JVM unit tests use the real texts from the strings.xml files under res, so code that
 * builds localized text can be tested without an Android device.
 */
object TestStrings {
    class Table(
        val strings: Map<String, String>,
        val plurals: Map<String, Map<String, String>>,
        /** Strings marked translatable="false", such as the app name. */
        val notTranslatable: Set<String> = emptySet()
    )

    private val resDir: File = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }

    fun load(folder: String): Table {
        val file = File(resDir, "$folder/strings.xml")
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val strings = linkedMapOf<String, String>()
        val plurals = linkedMapOf<String, Map<String, String>>()
        val notTranslatable = linkedSetOf<String>()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            val name = node.getAttribute("name")
            when (node.tagName) {
                "string" -> {
                    strings[name] = unescape(node.textContent)
                    if (node.getAttribute("translatable") == "false") notTranslatable += name
                }
                "plurals" -> {
                    val items = linkedMapOf<String, String>()
                    val list = node.getElementsByTagName("item")
                    for (j in 0 until list.length) {
                        val item = list.item(j) as Element
                        items[item.getAttribute("quantity")] = unescape(item.textContent)
                    }
                    plurals[name] = items
                }
            }
        }
        return Table(strings, plurals, notTranslatable)
    }

    /** Installs the English ("values") or another language's table, e.g. "values-de". */
    fun install(folder: String = "values", locale: Locale = Locale.ENGLISH) {
        val table = load(folder)
        val fallback = if (folder == "values") table else load("values")
        val names = fieldNames("ca.sekhrit.alarmpro.R\$string")
        val pluralNames = fieldNames("ca.sekhrit.alarmpro.R\$plurals")
        Strings.installResolver(object : Strings.Resolver {
            override fun string(id: Int, args: Array<out Any>): String {
                val name = names[id] ?: error("Unknown string id $id")
                val text = table.strings[name] ?: fallback.strings.getValue(name)
                return if (args.isEmpty()) text else String.format(locale, text, *args)
            }

            override fun plural(id: Int, quantity: Int, args: Array<out Any>): String {
                val name = pluralNames[id] ?: error("Unknown plurals id $id")
                val forms = table.plurals[name] ?: fallback.plurals.getValue(name)
                val key = pluralKey(folder, quantity)
                val text = forms[key] ?: forms.getValue("other")
                return String.format(locale, text, *args)
            }
        })
    }

    fun uninstall() = Strings.installResolver(null)

    // English and German share the same plural rule: "one" for exactly 1.
    private fun pluralKey(folder: String, quantity: Int): String =
        if (quantity == 1) "one" else "other"

    private fun fieldNames(className: String): Map<Int, String> =
        Class.forName(className).fields.associate { it.getInt(null) to it.name }

    /** Android resource escapes: \' \" \n \@ \? \\ and \uXXXX. */
    fun unescape(raw: String): String {
        val text = raw.trim().let { if (it.length >= 2 && it.startsWith("\"") && it.endsWith("\"")) it.substring(1, it.length - 1) else it }
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                when (val next = text[i + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'u' -> {
                        out.append(text.substring(i + 2, i + 6).toInt(16).toChar())
                        i += 4
                    }
                    else -> out.append(next)
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }
}
