package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.testutil.TestStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps the German translation complete and its placeholders identical to the English text. */
class StringResourcesTest {
    private val english = TestStrings.load("values")
    private val german = TestStrings.load("values-de")
    private val placeholder = Regex("%\\d\\$[sd]|%\\d\\$\\d+d|%[sd]")

    private fun placeholders(text: String) = placeholder.findAll(text).map { it.value }.sorted().toList()

    @Test
    fun `every english string has a german translation`() {
        val missing = english.strings.keys - english.notTranslatable - german.strings.keys
        assertTrue("Missing in values-de: $missing", missing.isEmpty())
        val extra = german.strings.keys - english.strings.keys
        assertTrue("Only in values-de: $extra", extra.isEmpty())
    }

    @Test
    fun `every english plural has a german translation`() {
        assertEquals(english.plurals.keys, german.plurals.keys)
        english.plurals.forEach { (name, forms) ->
            assertTrue("$name needs one and other", forms.keys.containsAll(listOf("one", "other")))
            assertTrue("$name (de) needs one and other", german.plurals.getValue(name).keys.containsAll(listOf("one", "other")))
        }
    }

    @Test
    fun `placeholders match between english and german`() {
        english.strings.filterKeys { it !in english.notTranslatable }.forEach { (name, text) ->
            assertEquals("Placeholders of $name", placeholders(text), placeholders(german.strings.getValue(name)))
        }
        english.plurals.forEach { (name, forms) ->
            forms.forEach { (quantity, text) ->
                assertEquals("Placeholders of $name/$quantity", placeholders(text), placeholders(german.plurals.getValue(name).getValue(quantity)))
            }
        }
    }

    @Test
    fun `resource names are not reserved words`() {
        val reserved = setOf(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
            "default", "do", "double", "else", "enum", "extends", "false", "final", "finally", "float", "for", "fun",
            "goto", "if", "implements", "import", "in", "instanceof", "int", "interface", "is", "long", "native", "new",
            "null", "object", "package", "private", "protected", "public", "return", "short", "static", "strictfp",
            "super", "switch", "synchronized", "this", "throw", "throws", "transient", "true", "try", "typealias",
            "val", "var", "void", "volatile", "when", "while", "as"
        )
        val names = english.strings.keys + english.plurals.keys
        assertTrue("Reserved resource names: ${names.filter { it in reserved }}", names.none { it in reserved })
    }

    @Test
    fun `percent signs are only valid placeholders`() {
        // Lint (and String.format) treat "50% b" as a broken format. Write "percent" instead.
        val valid = Regex("%\\d\\$[sd]|%\\d\\$\\d+d|%d|%s|%%")
        fun stray(text: String) = '%' in valid.replace(text, "")
        listOf("en" to english, "de" to german).forEach { (language, table) ->
            table.strings.forEach { (name, text) ->
                assertTrue("Stray % in $language/$name: $text", !stray(text))
            }
            table.plurals.forEach { (name, forms) ->
                forms.forEach { (quantity, text) ->
                    assertTrue("Stray % in $language/$name/$quantity: $text", !stray(text))
                }
            }
        }
    }

    @Test
    fun `no translation is left empty`() {
        assertTrue(german.strings.filterValues { it.isBlank() }.isEmpty())
    }
}
