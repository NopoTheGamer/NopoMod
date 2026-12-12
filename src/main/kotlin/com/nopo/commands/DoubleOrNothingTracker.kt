package com.nopo.commands

import com.github.stivais.commodore.Commodore
import com.google.gson.annotations.Expose
import com.nopo.NopoMod
import com.nopo.config.ConfigManager
import com.nopo.config.PositionConfig
import com.nopo.events.ChatEvent
import com.nopo.events.CommandRegistration
import com.nopo.events.GuiRendering
import com.nopo.events.ListCommandExtras
import com.nopo.events.SkyblockFirstJoin
import com.nopo.module.ConfigData
import com.nopo.module.FeatureModule
import com.nopo.utils.HypixelUtils
import com.nopo.utils.ItemManager
import com.nopo.utils.PriceSource
import com.nopo.utils.Utils
import com.nopo.utils.Utils.addSeparators
import com.nopo.utils.Utils.append
import com.nopo.utils.Utils.appendEmoji
import com.nopo.utils.Utils.appendWithColor
import com.nopo.utils.Utils.command
import com.nopo.utils.Utils.hover
import com.nopo.utils.Utils.split
import com.nopo.utils.Utils.suggest
import com.nopo.utils.Utils.withColor
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.abs

object DoubleOrNothingTracker : FeatureModule("doubleOrNothing", NopoMod.config.doubleOrNothingConfig,
    ConfigData(Component.literal("Double Or Nothing Tracker"),
        Utils.componentBuilder {
            append("Tracks profit from the High Class Archfiend Helmet\nYou can use /nopo doubleOrNothingTracker without having the display enabled")
        }
    )
), CommandRegistration, ChatEvent, GuiRendering, SkyblockFirstJoin, ListCommandExtras {

    private fun getConfig() = config as DoubleOrNothingMainConfig

    private val savedDrops get() = NopoMod.DONDataConfig.drops

    /*
    * WOMP WOMP! You just DELETED a Revenant Flesh x98!
    * WOMP WOMP! You just DELETED a Undead Catalyst!
    * JACKPOT! You just DOUBLED a Foul Flesh x3!
     */
    val highClassRegex = Regex("(?<win>WOMP WOMP|JACKPOT)! You just (?:DELETED|DOUBLED) a (?<drop>.*?)(?: x(?<amount>\\d+))?!$")

    private var cachedComponent: Component? = null

    override fun createCommand(): Commodore {
        return Commodore("nopo") {
            literal("doubleOrNothingTracker") {
                runs { amount: Int? ->
                    makeComponent(amount ?: getConfig().amountToShow)
                    val message = cachedComponent ?: return@runs
                    Utils.sendMessageToPlayer(message)
                }
            }
            "feature" {
                moduleName {
                    "setItemsToShow" {
                        runs { amount: Int ->
                            getConfig().amountToShow = amount
                            Utils.sendMessageToPlayer("Set amount of items to show to $amount")
                            makeComponent(amount)
                        }
                    }
                    "toggleNPCPrices" {
                        runs {
                            getConfig().npcPriceOnly = !getConfig().npcPriceOnly
                            if (getConfig().npcPriceOnly) {
                                Utils.sendMessageToPlayer("Double Or Nothing Tracker is now only using NPC prices")
                            } else {
                                Utils.sendMessageToPlayer("Double Or Nothing Tracker is now using AH and BZ prices")
                            }
                            makeComponent(getConfig().amountToShow)
                        }
                    }
                }
            }
        }
    }

    override fun onChat(message: Component, actionBar: Boolean) {
        val string = message.string
        if (highClassRegex.matches(string)) {
            val group = highClassRegex.matchEntire(string) ?: return
            val win = group.groups["win"]?.value == "JACKPOT"
            val drop = group.groups["drop"]?.value ?: return
            var amount = group.groups["amount"]?.value?.toInt() ?: 1
            if (!win) amount = -amount

            var newData = DropData(drop, Utils.matcherOrString(message, drop), 0, 0, amount)
            for (data in savedDrops) {
                if (data.name != drop) continue
                amount += data.amount ?: 0
                newData = data
                break
            }
            savedDrops.remove(newData)
            newData = DropData(newData.name, newData.component, if (win) newData.wins?.plus(1) else newData.wins, if (win) newData.loses else newData.loses?.plus(1), amount)
            savedDrops.add(newData)
            ConfigManager.saveDON()
            if (config.enabled) makeComponent(getConfig().amountToShow)
        }
    }

    private fun makeComponent(amountToShow: Int) {
        val sortedList = savedDrops.toList().sortedBy { data ->
            val price = data.getPrice()
            if (price != 0.0) -abs(price)
            else -abs(data.amount ?: 0).toDouble()
        }

        val message = Utils.componentBuilder {
            var count = 0
            var profit = 0.0
            var loss = 0.0
            sortedList.forEach { data ->
                count += data.amount ?: 0
                val price = data.getPrice()
                if (price > 0) profit += price
                else loss += price
            }
            val overallProfit = profit + loss
            appendWithColor("Total Items won: ", ChatFormatting.GRAY)
            appendWithColor("$count\n", ChatFormatting.YELLOW)
            var amountToDisplay = amountToShow
            for (data in sortedList) {
                val amount = data.amount ?: 0
                amountToDisplay--
                if (amountToDisplay < 0) break
                append {
                    if (amount > 0) appendWithColor("WON ", ChatFormatting.GREEN)
                    else appendWithColor("LOST ", ChatFormatting.RED)
                    appendWithColor("x${abs(amount).addSeparators()} ", ChatFormatting.DARK_GRAY)
                    append(data.component ?: Component.literal(data.name ?: "Unknown Item"))
                    val price = data.getPrice()
                    if (price != 0.0) {
                        append(" ")
                        appendWithColor("(", ChatFormatting.GRAY)
                        appendWithColor("${price.toInt().addSeparators()} Coins", ChatFormatting.GOLD)
                        appendWithColor(")", ChatFormatting.GRAY)
                    }
                    append("\n")
                    hover = Utils.componentBuilder {
                        appendWithColor("Doubled ${data.wins?.addSeparators() ?: 0} times\n", ChatFormatting.GREEN)
                        appendWithColor("Nothing'd ${data.loses?.addSeparators() ?: 0} times", ChatFormatting.RED)
                    }
                }
            }
            append {
                appendWithColor("Total Profit: ", ChatFormatting.GREEN)
                append("${overallProfit.toInt().addSeparators()} Coins")
                if (overallProfit > 0) withColor(ChatFormatting.GOLD)
                else withColor(ChatFormatting.RED)
                hover = Utils.componentBuilder {
                    appendWithColor("Won ${profit.toInt().addSeparators()} Coins\n", ChatFormatting.GOLD)
                    appendWithColor("Lost ${abs(loss).toInt().addSeparators()} Coins", ChatFormatting.RED)
                }
            }
        }
        cachedComponent = message
    }

    override fun render(context: GuiGraphicsExtractor) {
        if (!HypixelUtils.onSkyblock()) return
        if (!getConfig().enabled) return
        val helmet = Minecraft.getInstance().player?.inventory?.getSlot(39)?.get() ?: return
        val itemId = Utils.getItemId(helmet)
        if (itemId != "HIGH_CLASS_ARCHFIEND_HELMET") return
        getConfig().pos.render(context) {
            doRender(context)
        }
    }

    override fun doRender(context: GuiGraphicsExtractor) {
        val components = cachedComponent?.split('\n') ?: return
        for ((i, component) in components.withIndex()) {
            context.text(
                Minecraft.getInstance().font, component, 0, 10 * i, -1
            )
        }
    }

    override fun onSkyblockFirstJoin() {
        makeComponent(getConfig().amountToShow)
    }

    override fun addListCommandData(): Component {
        return Utils.componentBuilder {
            append(" ")
            append {
                append("[")
                appendEmoji("1234") {
                    withColor(ChatFormatting.WHITE)
                }
                suggest = "/nopo feature $moduleName setItemsToShow "
                hover = Component.literal("Click to change amount of items show in the tracker")
                append("]")
                withColor(ChatFormatting.YELLOW)
            }
            append(" ")
            append {
                append("[")
                append(Utils.createItem("iron_chestplate")) {
                    withColor(ChatFormatting.WHITE)
                }
                command = "/nopo feature $moduleName toggleNPCPrices"
                hover = Component.literal("Click to toggle using only NPC prices")
                append("]")
                if (getConfig().npcPriceOnly) withColor(ChatFormatting.GREEN)
                else withColor(ChatFormatting.RED)
            }
        }
    }

    data class DropData(
        @Expose
        var name: String?,
        @Expose
        var component: Component?,
        @Expose
        var wins: Int?,
        @Expose
        var loses: Int?,
        @Expose
        var amount: Int?,
    ) {
        fun getPrice(): Double {
            val source = if (getConfig().npcPriceOnly) listOf(PriceSource.NPC) else listOf(PriceSource.AH_BZ, PriceSource.NPC)
            return ItemManager.getPriceByName(name, source) * (amount ?: 0)
        }
    }

}

class DoubleOrNothingConfig {
    @Expose
    var drops: MutableList<DoubleOrNothingTracker.DropData> = mutableListOf()
}

class DoubleOrNothingMainConfig(x: Int = 100, y: Int = 100, scale: Float = 1f, default: Boolean = true) : PositionConfig(x, y, scale, default) {
    @Expose
    var amountToShow: Int = 10
    @Expose
    var npcPriceOnly: Boolean = false
}