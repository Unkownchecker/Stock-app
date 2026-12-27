package com.officestock.app

import com.officestock.app.data.local.LocationEntity
import com.officestock.app.data.local.ProductEntity
import com.officestock.app.data.local.StockBalanceEntity
import com.officestock.app.data.local.StockMovementEntity
import com.officestock.app.data.repository.StockDomainHelper
import com.officestock.app.util.ExportUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockDomainHelperTest {

    @Test
    fun locationHierarchyBuildsBreadcrumbsAndAggregatesDescendantStock() {
        val zone = LocationEntity("z1", null, "ZONE", "Store Room", "SR", "OFFICESTOCK:LOC:z1", "", null, 1L, 1L, null)
        val rack = LocationEntity("r1", "z1", "RACK", "Rack A", "SR-A", "OFFICESTOCK:LOC:r1", "", null, 1L, 1L, null)
        val bin1 = LocationEntity("b1", "r1", "BIN", "Shelf 1", "SR-A-1", "OFFICESTOCK:LOC:b1", "", null, 1L, 1L, null)
        val bin2 = LocationEntity("b2", "r1", "BIN", "Shelf 2", "SR-A-2", "OFFICESTOCK:LOC:b2", "", null, 1L, 1L, null)
        val locs = listOf(zone, rack, bin1, bin2)

        val prod = ProductEntity("p1", "A4 Paper Box", "PAP-A4", "123456", "Stationery", "box", 4, "", null, 1L, 1L, null)
        val bals = listOf(
            StockBalanceEntity("p1::b1", "p1", "b1", 3, 1L),
            StockBalanceEntity("p1::b2", "p1", "b2", 2, 1L)
        )

        val enrichedLocs = StockDomainHelper.enrichLocations(locs, bals, setOf("p1"))
        val zoneItem = enrichedLocs.first { it.location.id == "z1" }
        val bin1Item = enrichedLocs.first { it.location.id == "b1" }

        assertEquals("Store Room", zoneItem.path)
        assertEquals(5, zoneItem.totalUnits)
        assertEquals(1, zoneItem.productCount)
        assertEquals("Store Room › Rack A › Shelf 1", bin1Item.path)
        assertEquals(3, bin1Item.totalUnits)

        val enrichedProducts = StockDomainHelper.enrichProducts(listOf(prod), locs, bals)
        assertEquals(5, enrichedProducts.first().totalQuantity)
        assertEquals(2, enrichedProducts.first().spots.size)
        assertEquals(false, enrichedProducts.first().isLowStock)
    }

    @Test
    fun pairingAndLocationQrParsingWorks() {
        val json = StockDomainHelper.createPairingJson("https://office-stock-sync.example.workers.dev/", "secret-key")
        val parsed = StockDomainHelper.parsePairingJson(json)
        assertNotNull(parsed)
        assertEquals("https://office-stock-sync.example.workers.dev", parsed?.url)
        assertEquals("secret-key", parsed?.key)

        assertNull(StockDomainHelper.parsePairingJson("https://random-qr.example"))
        assertEquals("loc_123", StockDomainHelper.extractLocationIdFromQr("OFFICESTOCK:LOC:loc_123"))
        assertEquals("loc_456", StockDomainHelper.extractLocationIdFromQr("LOC:loc_456"))
        assertNull(StockDomainHelper.extractLocationIdFromQr("8901234567890"))
    }

    @Test
    fun csvExportProperlyEscapesCommasAndQuotes() {
        val zone = LocationEntity("z1", null, "ZONE", "Room, 1", "R1", "OFFICESTOCK:LOC:z1", "", null, 1L, 1L, null)
        val prod = ProductEntity("p1", "Cable \"HDMI\" 2m", "CBL-1", "111", "IT", "pcs", 5, "Line 1", null, 1L, 1L, null)
        val bals = listOf(StockBalanceEntity("p1::z1", "p1", "z1", 2, 1L))
        val items = StockDomainHelper.enrichProducts(listOf(prod), listOf(zone), bals)

        val csv = ExportUtils.buildInventoryCsv(items)
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"Cable \"\"HDMI\"\" 2m\""))
        assertTrue(csv.contains("LOW STOCK"))
        assertTrue(csv.contains("\"Room, 1: 2\""))

        val movCsv = ExportUtils.buildMovementsCsv(
            listOf(
                StockMovementEntity("m1", "p1", "Cable", "OUT", -2, "z1", "Room, 1", null, "", "To dev", "s1", "Afsar", 1700000000000L, true)
            )
        )
        assertTrue(movCsv.contains("OUT,Cable,-2,\"Room, 1\""))
    }

    @Test
    fun searchMatchesProductNameBarcodeAndLocationCode() {
        val zone = LocationEntity("z1", null, "ZONE", "Store Room", "SR-01", "OFFICESTOCK:LOC:z1", "Near door", null, 1L, 1L, null)
        val prod = ProductEntity("p1", "HP 88A Toner", "TON-88", "890999", "Printer", "pcs", 2, "Black ink", null, 1L, 1L, null)
        val bals = listOf(StockBalanceEntity("p1::z1", "p1", "z1", 4, 1L))
        val items = StockDomainHelper.enrichProducts(listOf(prod), listOf(zone), bals)
        val locs = StockDomainHelper.enrichLocations(listOf(zone), bals, setOf("p1"))

        assertTrue(StockDomainHelper.matchesProductQuery(items.first(), "toner"))
        assertTrue(StockDomainHelper.matchesProductQuery(items.first(), "890999"))
        assertTrue(StockDomainHelper.matchesProductQuery(items.first(), "sr-01"))
        assertTrue(StockDomainHelper.matchesProductQuery(items.first(), "store room"))
        assertEquals(false, StockDomainHelper.matchesProductQuery(items.first(), "stapler"))

        assertTrue(StockDomainHelper.matchesLocationQuery(locs.first(), "sr-01"))
        assertTrue(StockDomainHelper.matchesLocationQuery(locs.first(), "near door"))
        assertEquals(false, StockDomainHelper.matchesLocationQuery(locs.first(), "basement"))
    }
}
