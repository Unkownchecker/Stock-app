package com.officestock.app.data.repository

import com.google.gson.Gson
import com.officestock.app.data.local.LocationEntity
import com.officestock.app.data.local.ProductEntity
import com.officestock.app.data.local.StockBalanceEntity

data class LocationWithPath(
    val location: LocationEntity,
    val path: String,
    val childCount: Int,
    val productCount: Int,
    val totalUnits: Int
)

data class ProductSpotBalance(
    val locationId: String,
    val locationPath: String,
    val locationCode: String,
    val quantity: Int
)

data class RackStockGroup(
    val groupId: String,
    val groupPath: String,
    val totalQuantity: Int,
    val spots: List<ProductSpotBalance>
)

data class ProductWithStock(
    val product: ProductEntity,
    val totalQuantity: Int,
    val spots: List<ProductSpotBalance>
) {
    val isOutOfStock: Boolean get() = totalQuantity <= 0
    val isLowStock: Boolean get() = product.minQuantity > 0 && totalQuantity in 1..product.minQuantity
    val isAlerting: Boolean get() = isOutOfStock || (product.minQuantity > 0 && totalQuantity <= product.minQuantity)
}

data class SyncStatusUi(
    val syncing: Boolean = false,
    val pendingCount: Int = 0,
    val lastSyncAt: Long = 0L,
    val lastError: String? = null,
    val lastWarning: String? = null
)

data class PairingPayload(
    val app: String = "officestock",
    val url: String = "",
    val key: String = ""
)

object StockDomainHelper {
    private val gson = Gson()

    fun buildLocationPathMap(locations: List<LocationEntity>): Map<String, String> {
        val byId = locations.associateBy { it.id }
        val cache = mutableMapOf<String, String>()

        fun resolve(id: String, visited: MutableSet<String>): String {
            cache[id]?.let { return it }
            val node = byId[id] ?: return ""
            if (!visited.add(id)) return node.name
            val parentPath = node.parentId?.let { resolve(it, visited) }.orEmpty()
            val full = if (parentPath.isNotBlank()) "$parentPath › ${node.name}" else node.name
            cache[id] = full
            return full
        }

        locations.forEach { resolve(it.id, mutableSetOf()) }
        return cache
    }

    fun collectDescendantIds(rootId: String, locations: List<LocationEntity>): Set<String> {
        val childrenByParent = locations.groupBy { it.parentId }
        val result = linkedSetOf(rootId)
        val queue = ArrayDeque<String>()
        queue.add(rootId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (child in childrenByParent[current].orEmpty()) {
                if (result.add(child.id)) {
                    queue.add(child.id)
                }
            }
        }
        return result
    }

    fun enrichLocations(
        locations: List<LocationEntity>,
        balances: List<StockBalanceEntity>,
        activeProductIds: Set<String>
    ): List<LocationWithPath> {
        val pathMap = buildLocationPathMap(locations)
        val childrenByParent = locations.groupBy { it.parentId }
        val activeBalances = balances.filter { it.quantity > 0 && it.productId in activeProductIds }
        val balancesByLoc = activeBalances.groupBy { it.locationId }

        return locations.map { loc ->
            val subtreeIds = collectDescendantIds(loc.id, locations)
            val subtreeBalances = subtreeIds.flatMap { balancesByLoc[it].orEmpty() }
            LocationWithPath(
                location = loc,
                path = pathMap[loc.id] ?: loc.name,
                childCount = childrenByParent[loc.id]?.size ?: 0,
                productCount = subtreeBalances.map { it.productId }.distinct().size,
                totalUnits = subtreeBalances.sumOf { it.quantity }
            )
        }.sortedWith(compareBy({ it.path.lowercase() }))
    }

    fun enrichProducts(
        products: List<ProductEntity>,
        locations: List<LocationEntity>,
        balances: List<StockBalanceEntity>
    ): List<ProductWithStock> {
        val locById = locations.associateBy { it.id }
        val pathMap = buildLocationPathMap(locations)
        val balancesByProduct = balances.filter { it.quantity > 0 }.groupBy { it.productId }

        return products.map { product ->
            val spots = balancesByProduct[product.id].orEmpty()
                .mapNotNull { bal ->
                    val loc = locById[bal.locationId] ?: return@mapNotNull null
                    ProductSpotBalance(
                        locationId = loc.id,
                        locationPath = pathMap[loc.id] ?: loc.name,
                        locationCode = loc.code,
                        quantity = bal.quantity
                    )
                }
                .sortedByDescending { it.quantity }
            ProductWithStock(
                product = product,
                totalQuantity = spots.sumOf { it.quantity },
                spots = spots
            )
        }.sortedBy { it.product.name.lowercase() }
    }

    fun createPairingJson(serverUrl: String, officeKey: String): String {
        return gson.toJson(
            PairingPayload(
                app = "officestock",
                url = serverUrl.trim().trimEnd('/'),
                key = officeKey.trim()
            )
        )
    }

    fun parsePairingJson(raw: String): PairingPayload? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return null
        val parsed = runCatching { gson.fromJson(trimmed, PairingPayload::class.java) }.getOrNull() ?: return null
        if (parsed.app != "officestock" || parsed.url.isBlank() || parsed.key.isBlank()) return null
        return parsed
    }

    fun extractLocationIdFromQr(raw: String): String? {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("OFFICESTOCK:LOC:", ignoreCase = true) ->
                trimmed.substringAfter("OFFICESTOCK:LOC:").trim().takeIf { it.isNotBlank() }
            trimmed.startsWith("LOC:", ignoreCase = true) ->
                trimmed.substringAfter("LOC:").trim().takeIf { it.isNotBlank() }
            else -> null
        }
    }

    fun matchesProductQuery(item: ProductWithStock, rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) return true
        val p = item.product
        return p.name.lowercase().contains(q) ||
            p.sku.lowercase().contains(q) ||
            p.barcode.lowercase().contains(q) ||
            p.category.lowercase().contains(q) ||
            p.notes.lowercase().contains(q) ||
            item.spots.any {
                it.locationPath.lowercase().contains(q) ||
                    it.locationCode.lowercase().contains(q)
            }
    }

    fun matchesLocationQuery(loc: LocationWithPath, rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) return true
        return loc.path.lowercase().contains(q) ||
            loc.location.code.lowercase().contains(q) ||
            loc.location.notes.lowercase().contains(q)
    }

    fun groupSpotsByRack(
        spots: List<ProductSpotBalance>,
        locations: List<LocationEntity>
    ): List<RackStockGroup> {
        if (spots.isEmpty()) return emptyList()
        val locById = locations.associateBy { it.id }
        val pathMap = buildLocationPathMap(locations)

        val grouped = linkedMapOf<String, MutableList<ProductSpotBalance>>()
        for (spot in spots) {
            val loc = locById[spot.locationId]
            val groupId = if (loc != null && loc.level == "BIN" && !loc.parentId.isNullOrBlank() && locById.containsKey(loc.parentId)) {
                loc.parentId
            } else {
                spot.locationId
            }
            grouped.getOrPut(groupId) { mutableListOf() }.add(spot)
        }

        return grouped.map { (groupId, groupSpots) ->
            val groupPath = pathMap[groupId] ?: groupSpots.first().locationPath
            RackStockGroup(
                groupId = groupId,
                groupPath = groupPath,
                totalQuantity = groupSpots.sumOf { it.quantity },
                spots = groupSpots.sortedByDescending { it.quantity }
            )
        }.sortedByDescending { it.totalQuantity }
    }

    fun normalizeLocationPart(rawInput: String, level: String): Pair<String, String> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "" to ""

        val upper = trimmed.uppercase()
        val (prefixWord, shortPrefix) = when (level) {
            "ZONE" -> "Zone" to "Z"
            "RACK" -> "Rack" to "R"
            else -> "Shelf" to "S"
        }

        // Handle "Z1" -> ("Zone 1", "Z1"), "R4" -> ("Rack 4", "R4"), "S2" -> ("Shelf 2", "S2")
        val prefixedDigitRegex = Regex("^${shortPrefix}(\\d{1,4})$")
        prefixedDigitRegex.matchEntire(upper)?.let { match ->
            val num = match.groupValues[1]
            return "$prefixWord $num" to "$shortPrefix$num"
        }

        // Handle "Zone 1" / "Rack 4" / "Shelf 2" -> ("Zone 1", "Z1")
        val fullWordRegex = Regex("^${prefixWord}\\s+([A-Za-z0-9]{1,4})$", RegexOption.IGNORE_CASE)
        fullWordRegex.matchEntire(trimmed)?.let { match ->
            val tag = match.groupValues[1].uppercase()
            return "$prefixWord $tag" to "$shortPrefix$tag"
        }

        // Handle bare number or short tag like "1", "4", "A", "B2"
        val bareShortRegex = Regex("^[A-Za-z0-9]{1,4}$")
        if (bareShortRegex.matches(trimmed)) {
            return "$prefixWord $upper" to "$shortPrefix$upper"
        }

        // Custom descriptive name like "Main Store" or "Steel Cabinet"
        val cleanedName = trimmed.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        return cleanedName to ""
    }

    fun findMatchingChildLocation(
        locations: List<LocationEntity>,
        parentId: String?,
        level: String,
        rawInput: String
    ): LocationEntity? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val (normName, normCode) = normalizeLocationPart(trimmed, level)
        return locations.firstOrNull { loc ->
            loc.deletedAt == null &&
                loc.parentId == parentId &&
                (loc.name.equals(trimmed, ignoreCase = true) ||
                    loc.name.equals(normName, ignoreCase = true) ||
                    (loc.code.isNotBlank() && (
                        loc.code.equals(trimmed, ignoreCase = true) ||
                            (normCode.isNotBlank() && (
                                loc.code.equals(normCode, ignoreCase = true) ||
                                    loc.code.endsWith("-$normCode", ignoreCase = true)
                                ))
                        )))
        }
    }
}
