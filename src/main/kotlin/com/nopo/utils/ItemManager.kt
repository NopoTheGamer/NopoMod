package com.nopo.utils

import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.nopo.NopoMod
import com.nopo.config.ConfigManager
import com.nopo.data.BazaarItems
import com.nopo.data.SkyblockItem
import com.nopo.data.SkyblockItems
import java.io.StringReader
import java.net.URI
import java.net.URL

object ItemManager {

    private const val ITEMS_JSON = "https://api.eliteskyblock.com/resources/items"
    private const val ELITE_LB = "https://api.eliteskyblock.com/resources/auctions/neu/average-lbin/1day"
    private const val BZ_JSON = "https://api.hypixel.net/v2/skyblock/bazaar"
    private var items: SkyblockItems? = null
    private var eliteItems: Map<String, Double>? = null
    private var bzItems: BazaarItems? = null

    fun downloadItemsJson() {
        try {
            val connection = URL.of(URI.create(ITEMS_JSON), null).openConnection()
            connection.setRequestProperty("User-Agent", "NopoMod/${NopoMod.CURRENT_VERSION} (https://github.com/NopoTheGamer/NopoMod/issues)")
            val json = connection.getInputStream().use { it.readBytes().toString(Charsets.UTF_8) }
            try {
                items = ConfigManager.gson.fromJson<SkyblockItems>(JsonReader(StringReader(json)), SkyblockItems::class.java)
            } catch (e: Exception) {
                println(json)
                e.printStackTrace()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun downloadLBin() {
        try {
            val connection = URL.of(URI.create(ELITE_LB), null).openConnection()
            connection.setRequestProperty("User-Agent", "NopoMod/${NopoMod.CURRENT_VERSION} (https://github.com/NopoTheGamer/NopoMod/issues)")
            val json = connection.getInputStream().use { it.readBytes().toString(Charsets.UTF_8) }
            val type = object : TypeToken<Map<String, Double>>() {}.type
            try {
                eliteItems = ConfigManager.gson.fromJson<Map<String, Double>>(JsonReader(StringReader(json)), type)
            } catch (e: Exception) {
                println(json)
                e.printStackTrace()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun downloadBazaarJson() {
        try {
            val connection = URL.of(URI.create(BZ_JSON), null).openConnection()
            connection.setRequestProperty("User-Agent", "NopoMod/${NopoMod.CURRENT_VERSION} (https://github.com/NopoTheGamer/NopoMod/issues)")
            val json = connection.getInputStream().use { it.readBytes().toString(Charsets.UTF_8) }
            try {
                bzItems = ConfigManager.gson.fromJson<BazaarItems>(JsonReader(StringReader(json)), BazaarItems::class.java)
            } catch (e: Exception) {
                println(json)
                e.printStackTrace()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getById(id: String): SkyblockItem? {
        val items = items?.items ?: return null
        return items[id]
    }

    fun getByName(name: String?): SkyblockItem? {
        if (name == null) return null
        if (name == "Enchanted Book") return null
        val items = items?.items ?: return null
        for ((_, item) in items) {
            if (item.name.equals(name, ignoreCase = true)) return item
        }
        return null
    }

    fun ahPriceById(id: String?): Double? {
        if (id == null) return null
        val items = eliteItems ?: return null
        return items[id]
    }

    fun ahPriceByName(name: String?): Double? {
        val item = getByName(name)
        return ahPriceById(item?.id)
    }

    fun bzPriceByName(name: String?): Double? {
        return bzPriceById(getByName(name)?.id)
    }

    fun bzPriceById(id: String?): Double? {
        if (id == null) return null
        val items = bzItems ?: return null
        return items.products[id]?.buySummary?.minOfOrNull { it.pricePerUnit ?: Double.MAX_VALUE }
    }

    fun getPriceById(id: String?, source: List<PriceSource> = listOf(PriceSource.AH_BZ, PriceSource.NPC)): Double {
        if (id == null) return 0.0
        for (priceSource in source) {
            if (priceSource == PriceSource.AH_BZ) {
                val ahPrice = ahPriceById(id) ?: 0.0
                if (ahPrice != 0.0) return ahPrice
                val bzPrice = bzPriceById(id) ?: 0.0
                if (bzPrice != 0.0) return bzPrice
            } else if (priceSource == PriceSource.NPC) {
                val price = getById(id)?.npcSellPrice ?: 0.0
                if (price != 0.0) return price
            }
        }
        return 0.0
    }

    fun getPriceByName(name: String?, source: List<PriceSource> = listOf(PriceSource.AH_BZ, PriceSource.NPC)): Double {
        return getPriceById(getByName(name)?.id, source)
    }

    fun SkyblockItem.getPrice(source: List<PriceSource> = listOf(PriceSource.AH_BZ, PriceSource.NPC)): Double {
        return getPriceById(this.id, source)
    }
}

enum class PriceSource {
    AH_BZ,
    NPC
}