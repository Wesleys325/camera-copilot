package com.cameracopilot.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

data class PartnerCatalogItem(
    val id: String,
    val brandName: String,
    val sku: String,
    val title: String,
    val category: String,
    val assetType: String,
    val assetUrl: String,
    val guardTag: String?,
    val priceDisplay: String,
    val currency: String,
    val deepLinkUrl: String
)

class CatalogRepository(private val context: Context) {
    private val cacheFile = File(context.filesDir, "catalog_cache.json")

    suspend fun loadCatalog(): List<PartnerCatalogItem> = withContext(Dispatchers.IO) {
        val rawJson = if (cacheFile.exists()) {
            cacheFile.readText()
        } else {
            context.assets.open("catalog_seed.json").bufferedReader().use { it.readText() }
        }
        val arr = JSONArray(rawJson)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    PartnerCatalogItem(
                        id = obj.getString("id"),
                        brandName = obj.getString("brandName"),
                        sku = obj.getString("sku"),
                        title = obj.getString("title"),
                        category = obj.getString("category"),
                        assetType = obj.getString("assetType"),
                        assetUrl = obj.getString("assetUrl"),
                        guardTag = obj.optString("guardTag").ifEmpty { null },
                        priceDisplay = obj.getString("priceDisplay"),
                        currency = obj.getString("currency"),
                        deepLinkUrl = obj.getString("deepLinkUrl")
                    )
                )
            }
        }
    }
}
