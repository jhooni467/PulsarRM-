package com.pulsarrm.nativeplayer

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ningún texto de la app puede quedarse sin traducir y los datos variables deben coincidir en todos los idiomas. */
class LocalizationTest {
    private val root = listOf("src/main", "app/src/main", "../../app/src/main").map(::File).first { it.isDirectory }
    private val pair = Regex("^\"((?:[^\"\\\\]|\\\\.)*)\": \"((?:[^\"\\\\]|\\\\.)*)\",?$")
    private val literal = Regex("\\btr\\(\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val slot = Regex("\\{\\d+\\}")

    private fun unescape(s: String) = Regex("\\\\(.)").replace(s) { if (it.groupValues[1] == "n") "\n" else it.groupValues[1] }

    private fun catalog(tag: String): Map<String, String> = File(root, "assets/i18n/$tag.json").readLines()
        .mapNotNull { pair.find(it) }.associate { unescape(it.groupValues[1]) to unescape(it.groupValues[2]) }

    private val tags = listOf("en-US", "en-GB", "pt-BR", "pt-PT")

    @Test fun everyTextInTheCodeExistsInEveryLanguage() {
        val used = File(root, "java").walkTopDown().filter { it.extension == "kt" && it.name != "L10n.kt" }
            .flatMap { file -> literal.findAll(file.readText()).map { unescape(it.groupValues[1]) } }.toSet()
        assertTrue("no se encontraron textos", used.size > 600)
        for (tag in tags) {
            val missing = used - catalog(tag).keys
            assertTrue("$tag sin traducir: ${missing.take(5)}", missing.isEmpty())
        }
    }

    @Test fun catalogsShareKeysAndPlaceholders() {
        val reference = catalog("en-US").keys
        for (tag in tags) {
            val map = catalog(tag)
            assertTrue("$tag tiene otras claves", map.keys == reference)
            for ((key, value) in map) {
                assertTrue("$tag vacío: $key", value.isNotBlank())
                assertTrue("$tag datos variables: $key", slot.findAll(key).map { it.value }.sorted().toList() == slot.findAll(value).map { it.value }.sorted().toList())
            }
        }
    }

    @Test fun regionalVariantsAreNotTheSameFile() {
        assertTrue(catalog("en-US") != catalog("en-GB"))
        assertTrue(catalog("pt-BR") != catalog("pt-PT"))
    }

    @Test fun spanishIsTheFallbackAndArgumentsAreFilled() {
        L10n.use(AppLanguage.SPANISH, emptyMap())
        assertTrue(tr("{0} canciones", 3) == "3 canciones")
        L10n.use(AppLanguage.ENGLISH_US, mapOf("{0} canciones" to "{0} songs"))
        assertTrue(tr("{0} canciones", 3) == "3 songs")
        assertTrue(tr("Sin clave") == "Sin clave")
        L10n.use(AppLanguage.SPANISH, emptyMap())
        assertTrue(AppLanguage.fromTag(null) == AppLanguage.SPANISH)
    }
}
