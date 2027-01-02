package com.retroamp.player

import com.retroamp.player.data.BlueprintV4Contract
import com.retroamp.player.data.BundledDeckLoader
import com.retroamp.player.data.UaDeckV3Manifest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UaDeckV3LoaderTest {

    private fun readBundledAsset(relPath: String): String {
        val candidates = listOf(
            File("src/main/assets/$relPath"),
            File("app/src/main/assets/$relPath")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Bundled asset not found: $relPath")
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun swingRadio1930sManifestValidatesAndConvertsCleanly() {
        val raw = readBundledAsset("decks/swing-radio-1930s/theme.uadeck.json")
        val manifest = UaDeckV3Manifest.fromJson(JSONObject(raw))
        assertNotNull("swing-radio-1930s manifest must parse", manifest)
        assertTrue("swing-radio-1930s validation errors: ${manifest!!.validate()}", manifest.validate().isEmpty())

        val spec = BundledDeckLoader.parseDeckJson(raw)
        assertNotNull("BundledDeckLoader must load 1930s Swing Radio v3.0 manifest", spec)
        assertEquals("swing-radio-1930s", spec!!.slug)
        assertEquals("1930s Swing Radio", spec.name)
        assertEquals("BLUEPRINT_V5", spec.archetype)
        assertNotNull(spec.blueprintV4)
        assertTrue(BlueprintV4Contract.validate(spec.blueprintV4!!).isEmpty())
    }

    @Test
    fun graffitiCypherManifestValidatesAndConvertsCleanly() {
        val raw = readBundledAsset("decks/graffiti-cypher/theme.uadeck.json")
        val manifest = UaDeckV3Manifest.fromJson(JSONObject(raw))
        assertNotNull("graffiti-cypher manifest must parse", manifest)
        assertTrue("graffiti-cypher validation errors: ${manifest!!.validate()}", manifest.validate().isEmpty())

        val spec = BundledDeckLoader.parseDeckJson(raw)
        assertNotNull("BundledDeckLoader must load Graffiti Cypher v3.0 manifest", spec)
        assertEquals("graffiti-cypher", spec!!.slug)
        assertEquals("Graffiti Cypher", spec.name)
        assertEquals("BLUEPRINT_V5", spec.archetype)
        assertNotNull(spec.blueprintV4)
        assertTrue(BlueprintV4Contract.validate(spec.blueprintV4!!).isEmpty())
    }

    @Test
    fun invalidV3ManifestViolationsAreRejected() {
        val badJson = """
            {
              "schemaVersion": "3.0",
              "deckId": "broken_deck",
              "displayName": "Broken Deck",
              "brand": "ULTRA-AMP",
              "budgets": { "archiveMaxMb": 99, "bitmapHeapMaxMb": 80 },
              "navigation": { "tabs": ["DECK", "LIBRARY", "EQ"] },
              "layers": [
                {
                  "zIndex": 0,
                  "id": "bad_bounds",
                  "bounds": { "x": 0.8, "y": 0.1, "w": 0.5, "h": 0.2 },
                  "minTouchDp": 32
                }
              ]
            }
        """.trimIndent()
        val manifest = UaDeckV3Manifest.fromJson(JSONObject(badJson))!!
        val errors = manifest.validate()
        assertTrue(errors.any { it.contains("archiveMaxMb") })
        assertTrue(errors.any { it.contains("CHAT") })
        assertTrue(errors.any { it.contains("bounds") })
        assertTrue(errors.any { it.contains("minTouchDp") })
        assertNull("Invalid v3.0 manifest must be rejected by BundledDeckLoader", BundledDeckLoader.parseDeckJson(badJson))
    }
}
