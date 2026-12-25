package com.officestock.app.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.google.gson.GsonBuilder
import com.officestock.app.data.local.LocationEntity
import com.officestock.app.data.local.ProductEntity
import com.officestock.app.data.local.StockBalanceEntity
import com.officestock.app.data.local.StockMovementEntity
import com.officestock.app.data.repository.ProductWithStock
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportUtils {

    fun escapeCsv(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (!needsQuotes) {
            value
        } else {
            "\"${value.replace("\"", "\"\"")}\""
        }
    }

    fun buildInventoryCsv(items: List<ProductWithStock>): String {
        val sb = StringBuilder("\uFEFF") // UTF-8 BOM for clean Excel opening
        sb.appendLine("Product,SKU,Barcode,Category,Unit,Total Qty,Min Qty,Status,Storage Locations,Notes")
        for (item in items) {
            val status = when {
                item.isOutOfStock -> "OUT OF STOCK"
                item.isLowStock -> "LOW STOCK"
                else -> "OK"
            }
            val spotsText = item.spots.joinToString(" | ") { "${it.locationPath}: ${it.quantity}" }
            val p = item.product
            sb.appendLine(
                listOf(
                    p.name,
                    p.sku,
                    p.barcode,
                    p.category,
                    p.unit,
                    item.totalQuantity.toString(),
                    p.minQuantity.toString(),
                    status,
                    spotsText,
                    p.notes
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    fun buildMovementsCsv(movements: List<StockMovementEntity>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("Date Time,Type,Product,Qty Change,From Location,To Location,Staff,Reason")
        for (m in movements) {
            val dt = fmt.format(Date(m.createdAt))
            val qtyStr = when (m.type) {
                "IN" -> "+${kotlin.math.abs(m.quantityDelta)}"
                "OUT" -> "-${kotlin.math.abs(m.quantityDelta)}"
                else -> m.quantityDelta.toString()
            }
            sb.appendLine(
                listOf(
                    dt,
                    m.type,
                    m.productName,
                    qtyStr,
                    m.fromLocationLabel,
                    m.toLocationLabel,
                    m.staffName,
                    m.reason
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    fun buildBackupJson(
        officeName: String,
        exportedAt: Long,
        locations: List<LocationEntity>,
        products: List<ProductEntity>,
        balances: List<StockBalanceEntity>,
        movements: List<StockMovementEntity>
    ): String {
        val payload = mapOf(
            "app" to "OfficeStock",
            "officeName" to officeName,
            "exportedAt" to exportedAt,
            "locations" to locations,
            "products" to products,
            "balances" to balances,
            "movements" to movements
        )
        return GsonBuilder().setPrettyPrinting().create().toJson(payload)
    }

    fun shareTextFile(
        context: Context,
        fileName: String,
        mimeType: String,
        content: String,
        chooserTitle: String
    ) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, chooserTitle)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
