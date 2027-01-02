package com.retroamp.player.data

import org.json.JSONObject

/**
 * Pure-Kotlin parser, shift-left contract validator, and BLUEPRINT_V5 bridge for
 * Ultra-Amp v3.0 `theme.uadeck.json` manifests.
 *
 * Allows any v3.0 visual blueprint package (`assets/decks/<slug>/theme.uadeck.json`)
 * to load directly into Ultra-Amp's declarative [BlueprintV4Spec] renderer with zero
 * custom Compose boilerplate while enforcing v3.0 navigation, touch-target, bounds,
 * and memory-budget invariants.
 */
data class UaDeckV3Layer(
    val zIndex: Int,
    val id: String,
    val asset: String = "",
    val bounds: BlueprintV4AnchorRect,
    val minTouchDp: Int = 0
)

data class UaDeckV3Manifest(
    val schemaVersion: String,
    val deckId: String,
    val displayName: String,
    val shortLabel: String,
    val category: String,
    val brand: String,
    val description: String,
    val material: String,
    val bezelProfile: String,
    val visualizerVariant: String,
    val archiveMaxMb: Int,
    val bitmapHeapMaxMb: Int,
    val surfaceTokens: Map<String, String>,
    val accentTokens: Map<String, String>,
    val textTokens: Map<String, String>,
    val layers: List<UaDeckV3Layer>,
    val navTabs: List<String>,
    val customTextFieldLabel: String,
    val animationToggleKeys: List<String>,
    val bluetoothNearbyChat: Boolean,
    val multiBluetoothSync: Boolean
) {
    /**
     * Validates v3.0 structural, touch-target, navigation, and memory-budget invariants.
     *
     * @return Empty list when valid, or human-readable contract violation messages.
     */
    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        if (!schemaVersion.startsWith("3.")) {
            errors.add("schemaVersion must be 3.x (got '$schemaVersion')")
        }
        if (!VALID_DECK_ID.matches(deckId)) {
            errors.add("deckId '$deckId' must be lowercase alphanumeric/underscore/hyphen (2..48 chars)")
        }
        if (displayName.isBlank()) {
            errors.add("displayName must not be blank")
        }
        if (!brand.equals("ULTRA-AMP", ignoreCase = true)) {
            errors.add("brand must be 'ULTRA-AMP' (got '$brand')")
        }
        if (archiveMaxMb !in 1..MAX_ARCHIVE_MB) {
            errors.add("budgets.archiveMaxMb must be in 1..$MAX_ARCHIVE_MB (got $archiveMaxMb)")
        }
        if (bitmapHeapMaxMb !in 1..MAX_BITMAP_HEAP_MB) {
            errors.add("budgets.bitmapHeapMaxMb must be in 1..$MAX_BITMAP_HEAP_MB (got $bitmapHeapMaxMb)")
        }
        if (layers.isEmpty()) {
            errors.add("layers must contain at least one layer")
        }
        val seenLayerIds = mutableSetOf<String>()
        layers.forEach { layer ->
            if (layer.id.isBlank() || !seenLayerIds.add(layer.id)) {
                errors.add("Duplicate or blank layer id '${layer.id}'")
            }
            if (!layer.bounds.isValid()) {
                errors.add("Layer '${layer.id}' bounds out of 0..1 range")
            }
            if (layer.minTouchDp in 1 until MIN_TOUCH_DP) {
                errors.add("Layer '${layer.id}' minTouchDp (${layer.minTouchDp}) violates >= ${MIN_TOUCH_DP}dp floor")
            }
        }
        val normalizedTabs = navTabs.map { it.trim().uppercase() }.toSet()
        REQUIRED_NAV_TABS.forEach { required ->
            if (required !in normalizedTabs) {
                errors.add("navigation.tabs missing required v3.0 tab '$required'")
            }
        }
        return errors
    }

    /**
     * Converts this validated v3.0 manifest into a contract-valid [RemotePlayerPackSpec]
     * backed by a [BlueprintV4Spec] layout tree so [BlueprintV4Renderer] renders it natively.
     */
    fun toRemotePlayerPackSpec(): RemotePlayerPackSpec {
        val slug = deckId.replace('_', '-')
        val shellTop = parseHexColor(surfaceTokens.values.elementAtOrNull(0), 0xFF1F1612L)
        val shellMid = parseHexColor(surfaceTokens.values.elementAtOrNull(1), shellTop)
        val shellBottom = parseHexColor(surfaceTokens.values.elementAtOrNull(2), shellMid)
        val screenBg = parseHexColor(
            surfaceTokens.entries.firstOrNull { it.key.contains("screen", ignoreCase = true) }?.value,
            0xFF14100CL
        )
        val primaryAccent = parseHexColor(accentTokens.values.elementAtOrNull(0), 0xFFFFAE42L)
        val secondaryAccent = parseHexColor(accentTokens.values.elementAtOrNull(1), primaryAccent)
        val borderAccent = parseHexColor(
            surfaceTokens.entries.firstOrNull {
                it.key.contains("brass", ignoreCase = true) ||
                    it.key.contains("trim", ignoreCase = true) ||
                    it.key.contains("border", ignoreCase = true)
            }?.value,
            primaryAccent
        )
        val textPrimary = parseHexColor(textTokens.values.elementAtOrNull(0), 0xFFF6EBD4L)
        val textSecondary = parseHexColor(textTokens.values.elementAtOrNull(1), 0xFFB89A63L)

        val safeMaterial = if (material in BlueprintV4Contract.VALID_MATERIALS) material else "WALNUT_BRASS"
        val safeBezel = if (bezelProfile in BlueprintV4Contract.VALID_BEZELS) bezelProfile else "CHAMFERED_BULKHEAD"
        val safeVis = if (visualizerVariant in BlueprintV4Contract.VALID_VISUALIZER_VARIANTS) visualizerVariant else "MIRROR_LED_10"

        val root = BlueprintV4LayoutNode(
            type = "COLUMN",
            id = "${slug}_root",
            children = listOf(
                BlueprintV4LayoutNode(
                    type = "BULKHEAD_HEADER",
                    id = "${slug}_header",
                    title = displayName.uppercase(),
                    subtitle = category.uppercase(),
                    telemetryKeys = listOf("BITRATE", "RESONANCE")
                ),
                BlueprintV4LayoutNode(
                    type = "ROW",
                    id = "${slug}_hero_stage",
                    weight = 1.0f,
                    children = listOf(
                        BlueprintV4LayoutNode(
                            type = "ROTARY_KNOB",
                            id = "${slug}_vol_knob",
                            title = "VOLUME",
                            weight = 0.7f
                        ),
                        BlueprintV4LayoutNode(
                            type = "VISUALIZER_WELL",
                            id = "${slug}_vis_well",
                            variant = safeVis,
                            weight = 1.6f,
                            beatReactive = true
                        ),
                        BlueprintV4LayoutNode(
                            type = "ANALOG_VU",
                            id = "${slug}_vu",
                            variant = "STACKED",
                            weight = 0.7f
                        )
                    )
                ),
                BlueprintV4LayoutNode(
                    type = "NOW_PLAYING_CONSOLE",
                    id = "${slug}_now_playing"
                ),
                BlueprintV4LayoutNode(
                    type = "TRANSPORT_DECK",
                    id = "${slug}_transport_primary",
                    variant = "PRIMARY_PILLS",
                    controls = listOf(
                        BlueprintV4ControlBinding("${slug}_shuf", "SHUF", "", "SHUFFLE", "SECONDARY"),
                        BlueprintV4ControlBinding("${slug}_prev", "PREV", "", "PREV", "PRIMARY"),
                        BlueprintV4ControlBinding("${slug}_play", "PLAY", "", "PLAY_PAUSE", "HERO"),
                        BlueprintV4ControlBinding("${slug}_next", "NEXT", "", "NEXT", "PRIMARY"),
                        BlueprintV4ControlBinding("${slug}_rep", "REP", "", "REPEAT", "SECONDARY")
                    )
                ),
                BlueprintV4LayoutNode(
                    type = "TRANSPORT_DECK",
                    id = "${slug}_nav_bar",
                    variant = "SECONDARY_PILLS",
                    controls = listOf(
                        BlueprintV4ControlBinding("${slug}_lib", "LIBRARY", "", "TOGGLE_DRAWER:QUEUE_DRAWER", "SECONDARY"),
                        BlueprintV4ControlBinding("${slug}_dev", "DEVICES", "", "OPEN_SCANNER", "SECONDARY"),
                        BlueprintV4ControlBinding("${slug}_eq", "EQ", "", "OPEN_PRO_EQ", "SECONDARY"),
                        BlueprintV4ControlBinding("${slug}_chat", "CHAT", "", "TOGGLE_CHAT", "SECONDARY"),
                        BlueprintV4ControlBinding("${slug}_prefs", "PREFS", "", "OPEN_PREFS", "SECONDARY")
                    )
                )
            )
        )

        val drawers = linkedMapOf(
            "QUEUE_DRAWER" to BlueprintV4LayoutNode(
                type = "QUEUE_DRAWER",
                id = "${slug}_queue_drawer",
                title = "PLAYLIST QUEUE"
            )
        )

        val bpV4 = BlueprintV4Spec(
            schemaVersion = 5,
            chassisStyle = "DECLARATIVE_V4",
            lighting = BlueprintV4LightingRig(
                material = safeMaterial,
                bezelProfile = safeBezel,
                audioReactiveGlow = true
            ),
            root = root,
            drawers = drawers
        )

        val assetMap = linkedMapOf<String, String>()
        layers.forEach { layer ->
            if (layer.asset.isNotBlank()) assetMap[layer.id] = layer.asset
        }

        return RemotePlayerPackSpec(
            slug = slug,
            name = displayName,
            shortLabel = shortLabel,
            category = category,
            version = 3,
            author = "Ultra-Amp Studio",
            description = description.ifBlank { "$displayName — Ultra-Amp v3.0 Deck" },
            archetype = "BLUEPRINT_V5",
            palette = RemotePackPalette(
                shellTop = shellTop,
                shellMid = shellMid,
                shellBottom = shellBottom,
                borderAccent = borderAccent,
                primaryAccent = primaryAccent,
                secondaryAccent = secondaryAccent,
                screenBg = screenBg,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                lightMode = false
            ),
            assets = assetMap,
            blueprintV4 = bpV4
        )
    }

    companion object {
        private val VALID_DECK_ID = Regex("^[a-z0-9][a-z0-9_-]{1,48}$")
        private val REQUIRED_NAV_TABS = listOf("DECK", "LIBRARY", "DEVICES", "EQ", "CHAT")
        const val MIN_TOUCH_DP = 48
        const val MAX_ARCHIVE_MB = 25
        const val MAX_BITMAP_HEAP_MB = 80

        /**
         * Returns true when [obj] declares a v3.0 `theme.uadeck.json` payload.
         */
        fun isV3Manifest(obj: JSONObject): Boolean =
            obj.optString("schemaVersion", "").trim().startsWith("3.") &&
                obj.optString("deckId", "").isNotBlank()

        /**
         * Parses a v3.0 `theme.uadeck.json` JSON object into [UaDeckV3Manifest].
         */
        fun fromJson(obj: JSONObject): UaDeckV3Manifest? {
            if (!isV3Manifest(obj)) return null
            val deckId = obj.optString("deckId").trim().lowercase()
            val displayName = obj.optString("displayName").trim()
            val shortLabel = obj.optString("shortLabel", displayName.take(10).uppercase()).trim()
                .ifBlank { displayName.take(10).uppercase() }
            val category = obj.optString("category", "STUDIO V3").trim().ifBlank { "STUDIO V3" }
            val brand = obj.optString("brand", "ULTRA-AMP").trim()
            val description = obj.optString("description", "").trim()
            val material = obj.optString("material", "WALNUT_BRASS").trim().uppercase()
            val bezelProfile = obj.optString("bezelProfile", "CHAMFERED_BULKHEAD").trim().uppercase()
            val visualizerVariant = obj.optString("visualizerVariant", "MIRROR_LED_10").trim().uppercase()

            val budgets = obj.optJSONObject("budgets")
            val archiveMaxMb = budgets?.optInt("archiveMaxMb", 25) ?: 25
            val bitmapHeapMaxMb = budgets?.optInt("bitmapHeapMaxMb", 80) ?: 80

            val tokens = obj.optJSONObject("tokens")
            val surfaceTokens = readStringMap(tokens?.optJSONObject("surface"))
            val accentTokens = readStringMap(tokens?.optJSONObject("accent"))
            val textTokens = readStringMap(tokens?.optJSONObject("text"))

            val layers = mutableListOf<UaDeckV3Layer>()
            obj.optJSONArray("layers")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val bounds = BlueprintV4AnchorRect.fromJson(item.optJSONObject("bounds"))
                        ?: BlueprintV4AnchorRect(0f, 0f, 0f, 0f)
                    layers.add(
                        UaDeckV3Layer(
                            zIndex = item.optInt("zIndex", i),
                            id = item.optString("id", "").trim(),
                            asset = item.optString("asset", "").trim(),
                            bounds = bounds,
                            minTouchDp = item.optInt("minTouchDp", 0)
                        )
                    )
                }
            }

            val navTabs = mutableListOf<String>()
            val navObj = obj.optJSONObject("navigation")
            navObj?.optJSONArray("tabs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val tab = arr.optString(i).trim()
                    if (tab.isNotBlank()) navTabs.add(tab)
                }
            }
            // Also support bottom_nav_bar layer buttons array as fallback
            if (navTabs.isEmpty()) {
                obj.optJSONArray("layers")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        if (item.optString("id").contains("nav", ignoreCase = true)) {
                            item.optJSONArray("tabs")?.let { tArr ->
                                for (j in 0 until tArr.length()) {
                                    val tab = tArr.optString(j).trim()
                                    if (tab.isNotBlank()) navTabs.add(tab)
                                }
                            }
                        }
                    }
                }
            }

            val settingsObj = obj.optJSONObject("settings")
            val customTextFieldLabel = settingsObj?.optString("customTextField", "CUSTOM LABEL").orEmpty()
            val animToggles = mutableListOf<String>()
            settingsObj?.optJSONArray("animationOptions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val key = arr.optString(i).trim()
                    if (key.isNotBlank()) animToggles.add(key)
                }
            }

            val connObj = obj.optJSONObject("connectivity")
            val btNearby = connObj?.optBoolean("btNearbyChat", true) ?: true
            val multiBt = connObj?.optBoolean("multiBtSync", true) ?: true

            return UaDeckV3Manifest(
                schemaVersion = obj.optString("schemaVersion").trim(),
                deckId = deckId,
                displayName = displayName,
                shortLabel = shortLabel,
                category = category,
                brand = brand,
                description = description,
                material = material,
                bezelProfile = bezelProfile,
                visualizerVariant = visualizerVariant,
                archiveMaxMb = archiveMaxMb,
                bitmapHeapMaxMb = bitmapHeapMaxMb,
                surfaceTokens = surfaceTokens,
                accentTokens = accentTokens,
                textTokens = textTokens,
                layers = layers.sortedBy { it.zIndex },
                navTabs = navTabs,
                customTextFieldLabel = customTextFieldLabel,
                animationToggleKeys = animToggles,
                bluetoothNearbyChat = btNearby,
                multiBluetoothSync = multiBt
            )
        }

        private fun readStringMap(obj: JSONObject?): Map<String, String> {
            if (obj == null) return emptyMap()
            val map = linkedMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "").trim()
                if (v.isNotBlank()) map[k] = v
            }
            return map
        }

        private fun parseHexColor(hex: String?, fallback: Long): Long {
            if (hex.isNullOrBlank()) return fallback
            val clean = hex.trim().removePrefix("#")
            return try {
                when (clean.length) {
                    6 -> (0xFF000000L or clean.toLong(16))
                    8 -> clean.toLong(16)
                    else -> fallback
                }
            } catch (_: Exception) {
                fallback
            }
        }
    }
}
