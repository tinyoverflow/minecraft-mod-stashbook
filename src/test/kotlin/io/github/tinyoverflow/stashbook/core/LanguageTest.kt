package io.github.tinyoverflow.stashbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LanguageTest {
    private val entry = Regex("""^\s*"([^"]+)":\s*"(.*)",?$""", RegexOption.MULTILINE)
    private val placeholder = Regex("""%(?:\d+\$)?[sd]""")

    private fun placeholders(language: String): Map<String, List<String>> {
        val text = checkNotNull(javaClass.getResource("/assets/stashbook/lang/$language.json")).readText()
        return entry.findAll(text).associate { (_, key, value) -> key to placeholder.findAll(value).map { it.value }.sorted().toList() }
    }

    private operator fun MatchResult.component1() = groupValues[0]
    private operator fun MatchResult.component2() = groupValues[1]
    private operator fun MatchResult.component3() = groupValues[2]

    @Test fun `beide Sprachen haben dieselben Schluessel und Platzhalter`() {
        val german = placeholders("de_de")
        assertTrue(german.size > 50, "Nur ${german.size} Texte gelesen")
        assertEquals(german, placeholders("en_us"))
    }
}
