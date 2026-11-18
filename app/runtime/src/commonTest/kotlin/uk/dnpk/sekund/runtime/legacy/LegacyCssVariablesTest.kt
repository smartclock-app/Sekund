package uk.dnpk.sekund.runtime.legacy

import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import uk.dnpk.sekund.runtime.theme.ThemeResolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What an old variables.css looked like: the whole template, with a few values changed. */
private val OLD_VARIABLES_CSS = """
    /* Custom CSS variables - uncomment and modify from variables.template.css */
    :root {
      /* root widget variables */
      --font-scale: 1.2;
      --clock-scale: 1;
      --card-padding: 1.5rem;
      --card-radius: 0.6rem;
      --color-primary: #1a1a1a;
      --color-accent: #f0a;
      --color-background: #f5f5f5;
      --color-text: #1a1a1a;
      --color-error: rgb(200, 0, 0);
      --font-mono: 'SF Mono', monospace;
      --my-own-thing: 3px;
    }
""".trimIndent()

class LegacyCssVariablesTest {
    private val imported = LegacyCssVariables.import(OLD_VARIABLES_CSS)

    @Test
    fun `only changed values with a new equivalent are carried over`() {
        val overrides = imported.theme.overrides
        assertEquals(JsonPrimitive(1.2), overrides["fontScale"])
        assertEquals(JsonPrimitive(24), overrides["cardPadding"])
        assertEquals(null, overrides["clockScale"]) // still the old default
        assertEquals(null, overrides["cardRadius"])
        assertEquals(
            JsonObject(mapOf("accent" to JsonPrimitive("#FF00AA"), "focusRing" to JsonPrimitive("#FF00AA"))),
            overrides["light"],
        )
    }

    @Test
    fun `values that can't be carried over are noted`() {
        assertEquals(2, imported.notes.size)
        assertTrue(imported.notes[0].contains("--color-error"))
        assertTrue(imported.notes[1].contains("--my-own-thing"))
    }

    @Test
    fun `the imported theme is valid`() {
        val resolved = ThemeResolver.resolve(imported.theme, LocalTime(12, 0), emptyList())
        assertEquals(emptyList(), resolved.issues)
    }

    @Test
    fun `comments are ignored and later declarations win`() {
        val declarations = LegacyCssVariables.declarations(":root { /* --a: 1; */ --b: 2; --b: 3 }")
        assertEquals(mapOf("--b" to "3"), declarations)
    }
}
