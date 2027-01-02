package com.retroamp.player.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONObject

/**
 * Loads and contract-validates bundled player decks packaged inside
 * `app/src/main/assets/decks/<slug>/theme.uadeck.json` (v3.0 Visual-to-Code manifests)
 * or `app/src/main/assets/decks/<slug>/deck.json` (`BLUEPRINT_V4` / `BLUEPRINT_V5`).
 */
object BundledDeckLoader {
    private const val ASSETS_DECKS_DIR = "decks"
    private const val V3_MANIFEST_FILENAME = "theme.uadeck.json"
    private const val LEGACY_DECK_FILENAME = "deck.json"

    /**
     * Pure-Kotlin parser and shift-left validator for either a v3.0 `theme.uadeck.json`
     * manifest or a `BLUEPRINT_V4`/`BLUEPRINT_V5` `deck.json` payload.
     * Rejects retired `SKIN_1TO1` specs and any blueprint failing its contract validator.
     */
    fun parseDeckJson(rawJson: String): RemotePlayerPackSpec? {
        return try {
            val obj = JSONObject(rawJson)
            if (UaDeckV3Manifest.isV3Manifest(obj)) {
                val manifest = UaDeckV3Manifest.fromJson(obj) ?: return null
                if (manifest.validate().isNotEmpty()) return null
                val spec = manifest.toRemotePlayerPackSpec()
                val bp = spec.blueprintV4 ?: return null
                if (BlueprintV4Contract.validate(bp).isNotEmpty()) return null
                return spec
            }
            val spec = RemotePlayerPackSpec.fromJson(obj) ?: return null
            if (spec.archetype.equals("SKIN_1TO1", ignoreCase = true)) return null
            val bp = spec.blueprintV4 ?: return null
            val errors = BlueprintV4Contract.validate(bp)
            if (errors.isNotEmpty()) return null
            spec
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Discovers all valid bundled decks under `assets/decks/<slug>/`.
     */
    fun listBundledDecks(context: Context): List<RemotePlayerPackSpec> {
        val slugs = try {
            context.assets.list(ASSETS_DECKS_DIR)?.sorted().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        val result = mutableListOf<RemotePlayerPackSpec>()
        for (slug in slugs) {
            loadBundledDeck(context, slug)?.let { result.add(it) }
        }
        return result
    }

    /**
     * Loads a single validated bundled deck by slug, preferring `theme.uadeck.json` (v3.0)
     * and falling back to `deck.json` (`BLUEPRINT_V4` / `BLUEPRINT_V5`).
     */
    fun loadBundledDeck(context: Context, slug: String): RemotePlayerPackSpec? {
        val candidates = listOf(
            "$ASSETS_DECKS_DIR/$slug/$V3_MANIFEST_FILENAME",
            "$ASSETS_DECKS_DIR/$slug/$LEGACY_DECK_FILENAME"
        )
        for (path in candidates) {
            try {
                val text = context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseDeckJson(text)?.let { return it }
            } catch (_: Exception) {
                // Try next manifest candidate
            }
        }
        return null
    }

    /**
     * Decodes optional transparent WebP/PNG cutout or actor assets inside
     * `assets/decks/<slug>/assets/` keyed by lowercase filename without extension.
     */
    fun loadBundledCutoutAssets(context: Context, slug: String): Map<String, ImageBitmap> {
        val assetSubDir = "$ASSETS_DECKS_DIR/$slug/assets"
        val files = try {
            context.assets.list(assetSubDir).orEmpty()
        } catch (_: Exception) {
            return emptyMap()
        }
        val out = linkedMapOf<String, ImageBitmap>()
        for (name in files) {
            val lower = name.lowercase()
            if (!lower.endsWith(".webp") && !lower.endsWith(".png")) continue
            val key = lower.substringBeforeLast('.')
            try {
                context.assets.open("$assetSubDir/$name").use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()?.let { bmp ->
                        out[key] = bmp
                    }
                }
            } catch (_: Exception) {
                // Skip unreadable asset cleanly
            }
        }
        return out
    }
}
