package com.nopo.data

import com.google.gson.annotations.Expose
import com.google.gson.annotations.SerializedName
import com.nopo.utils.ItemManager
import com.nopo.utils.Rarity

data class SkyblockItems(
    @Expose
    val items: Map<String, SkyblockItem>?
)

data class SkyblockItem(
    @Expose val name: String?,
    @Expose @SerializedName("tier") val rarity: Rarity?,
    @Expose @SerializedName("npc_sell_price") val npcSellPrice: Double?,
    @Expose val id: String?
) {
    fun getLowBin(): Double? {
        return ItemManager.ahPriceById(id)
    }
}

data class BazaarItems(
    @Expose
    val products: Map<String, BazaarItem?>
)

data class BazaarItem(
    @Expose @SerializedName("quick_status")
    val quickStatus: QuickStatus?,
    @Expose @SerializedName("buy_summary")
    val buySummary: List<Summary>?,
    @Expose @SerializedName("sell_summary")
    val sellSummary: List<Summary>?,
)

data class QuickStatus(
    @Expose val sellPrice: Double?,
    @Expose val buyPrice: Double?,
)

data class Summary(
    @Expose val pricePerUnit: Double?,
)