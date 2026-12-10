package com.nopo.features.slayer

import com.github.stivais.commodore.Commodore
import com.google.gson.annotations.Expose
import com.nopo.NopoMod
import com.nopo.config.ConfigManager
import com.nopo.config.ModuleConfig
import com.nopo.events.ChatEvent
import com.nopo.events.CommandRegistration
import com.nopo.events.ListCommandExtras
import com.nopo.events.TickEvent
import com.nopo.events.WorldChange
import com.nopo.module.ConfigData
import com.nopo.module.FeatureModule
import com.nopo.utils.HypixelUtils
import com.nopo.utils.IslandType
import com.nopo.utils.PartyApi
import com.nopo.utils.Utils
import com.nopo.utils.Utils.append
import com.nopo.utils.Utils.appendEmoji
import com.nopo.utils.Utils.appendWithColor
import com.nopo.utils.Utils.cleanColor
import com.nopo.utils.Utils.command
import com.nopo.utils.Utils.componentBuilder
import com.nopo.utils.Utils.hover
import com.nopo.utils.Utils.withColor
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component

object BossesSinceDrop : FeatureModule("killsSinceSlayerDrop", NopoMod.config.bossesSinceDrop,
    ConfigData(
        Component.literal("Kills Since Slayer Drop"),
        componentBuilder {
            append("Tells you how many Slayer kills it took since last time you got that drop")
        }
    )), ChatEvent, WorldChange, CommandRegistration, ListCommandExtras, TickEvent {

    private fun getConfig() = config as BossesSinceDropConfig

    /*
    * "   Wolf Slayer LVL 8 - Next LVL in 260,232 XP!"
    * "   Zombie Slayer LVL 9 - LVL MAXED OUT!"
     */
    private val bossTypeRegex = Regex(" +(?<slayer>Wolf|Zombie|Blaze|Vampire|Spider|Enderman|Guardian) Slayer LVL \\d.*")

    /*
    * VERY RARE DROP! (Critical VI) (+218%  Magic Find)
    * RARE DROP! (4x Hamster Wheel) (+218%  Magic Find)
    * INSANE DROP! (Shard of the Shredded) (+170%  Magic Find)
    * INSANE DROP! (Warden Heart)
    * CRAZY RARE DROP! (Judgement Core) (+236%  Magic Find)
    * VERY RARE DROP! (◆ Spirit Rune I) (+218%  Magic Find)
     */
    private val dropRegex = Regex("(?:VERY RARE|RARE|INSANE|CRAZY RARE) DROP! \\((?<amount>\\d+x )?(?<item>[^)]+)\\)(?: .+)?")

    /*
    * WOMP WOMP! You just DELETED a Revenant Flesh x98!
    * WOMP WOMP! You just DELETED a Undead Catalyst!
    * JACKPOT! You just DOUBLED a Foul Flesh x3!
     */
    private val highClassRegex = Regex("(?<win>WOMP WOMP|JACKPOT)! You just (?:DELETED|DOUBLED) a (?<drop>.*?)( x\\d+)?!$")

    /*
    * RARE DROP! Revenant Fragment (2.25% Chance)
    * RARE DROP! Sven Fragment (0.75% Chance)
    * RARE DROP! Voidgloom Fragment (5% Chance)
    * RARE DROP! Tarantula Fragment (10% Chance)
    * RARE DROP! Inferno Fragment (3.5% Chance)
     */
    private val fragmentRegex = Regex("RARE DROP! (?<item>.* Fragment) \\([\\d.]+% Chance\\)")

    private var currentBoss: SlayerType? = null
    private var hasWorldChanged = false
    private var ticksUntilSend = -1
    private var queued = mutableMapOf<String, DropData>()

    init {
        for (type in SlayerType.entries) {
            if (!getConfig().bossMap.contains(type)) {
                getConfig().bossMap[type] = BossesSinceDropConfig.SlayerData()
            }
        }
    }

    override fun onChat(message: Component, actionBar: Boolean) {
        if (actionBar) return
        if (!HypixelUtils.onSkyblock()) return
        doSlayerDrop(message)
        doPartyCommand(message)
    }

    fun doSlayerDrop(message: Component) {
        val string = message.string.cleanColor()
        if (bossTypeRegex.matches(string)) {
            val group = bossTypeRegex.matchEntire(string)?.groups["slayer"]?.value
            for (type in SlayerType.entries) {
                if (type.display == group) {
                    currentBoss = type
                    break
                }
            }
            getConfig().bossMap[currentBoss]?.kills++
            ConfigManager.save()
            hasWorldChanged = false
            return
        }

        if (dropRegex.matches(string) || fragmentRegex.matches(string)) {
            var currentBoss = currentBoss
            if (IslandType.RIFT.isActive()) currentBoss = SlayerType.VAMPIRE
            if (currentBoss == null) {
                Utils.debug("dropped $string but no current boss")
                return
            }
            val drop = dropRegex.matchEntire(string)?.groups["item"]?.value ?: fragmentRegex.matchEntire(string)?.groups["item"]?.value ?: return
            val bossData = getConfig().bossMap[currentBoss]
            if (hasWorldChanged && bossData?.drops[drop] == null) {
                Utils.debug("dropped $string but world swap and boss hasn't dropped this")
                return
            }
            val currentKills = bossData?.kills ?: 0
            val lastDropped = bossData?.drops[drop] ?: 0
            bossData?.drops[drop] = currentKills
            val sinceLast = currentKills - lastDropped
            ConfigManager.save()

            queued[drop] = DropData(drop, message, sinceLast)
            ticksUntilSend = 20
            return
        }

        if (highClassRegex.matches(string)) {
            val group = highClassRegex.matchEntire(string) ?: return
            val win = group.groups["win"]?.value == "JACKPOT"
            val drop = group.groups["drop"]?.value ?: return
            if (queued.contains(drop)) {
                val data = queued[drop] ?: return
                if (win) {
                    data.highClass = HighClass.DOUBLE
                } else {
                    data.highClass = HighClass.NOTHING
                }
                queued[drop] = data
            }
            return
        }
    }

    fun doPartyCommand(message: Component) {
        if (!getConfig().partyCommands) return
        val drop = Utils.getPartyCommand(message, "!since") ?: return
        for (entry in getConfig().bossMap) {
            val lastDropped = entry.value.drops.entries.firstOrNull { it.key.equals(drop, ignoreCase = true) }
            if (lastDropped == null) continue
            val currentKills = getConfig().bossMap[entry.key]?.kills ?: 0
            val sinceLast = currentKills - lastDropped.value
            Utils.sendCommandToServer("pc Bosses since last ${lastDropped.key}: $sinceLast")
        }
    }

    override fun onWorldChange() {
        hasWorldChanged = true
    }

    override fun createCommand(): Commodore {
        return Commodore("nopo") {
            "slayer" {
                runs {
                    for (slayer in SlayerType.entries) {
                        val data = getConfig().bossMap[slayer]
                        if (slayer == SlayerType.GUARDIAN && (data == null || data.kills == 0)) {
                            continue
                        }
                        val kills = data?.kills ?: 0
                        Utils.sendMessageToPlayer(
                            componentBuilder {
                                append(slayer.display)
                                append(": $kills kills")
                            }
                        )
                    }
                }
            }
            "feature" {
                moduleName {
                    "partyCommand" {
                        runs {
                            Utils.sendMessageUnlessInConfig(
                                componentBuilder {
                                    append("!since party command for drops is now ")
                                    getConfig().partyCommands = !getConfig().partyCommands
                                    if (getConfig().partyCommands) {
                                        append("enabled")
                                    } else {
                                        append("disabled")
                                    }
                                    withColor(ChatFormatting.YELLOW)
                                    ConfigManager.save()
                                }
                            )
                        }
                    }
                    "partyMessage" {
                        runs {
                            Utils.sendMessageUnlessInConfig(
                                componentBuilder {
                                    append("Sending rng drops to party chat is now ")
                                    getConfig().sendToPartyChat = !getConfig().sendToPartyChat
                                    if (getConfig().sendToPartyChat) {
                                        append("enabled")
                                    } else {
                                        append("disabled")
                                    }
                                    withColor(ChatFormatting.YELLOW)
                                    ConfigManager.save()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun addListCommandData(): Component {
        return componentBuilder {
            append(" ")
            append {
                append("[")
                appendEmoji("singer") {
                    withColor(ChatFormatting.WHITE)
                }
                command = "/nopo feature $moduleName partyCommand"
                hover = componentBuilder {
                    append("Click to toggle !since (drop) party command")
                }
                append("]")
                if (getConfig().partyCommands) withColor(ChatFormatting.GREEN)
                else withColor(ChatFormatting.RED)
            }
            append {
                append("[")
                appendEmoji("speech_balloon") {
                    withColor(ChatFormatting.WHITE)
                }
                command = "/nopo feature $moduleName partyMessage"
                hover = componentBuilder {
                    append("Click to toggle sending RNG drops to party chat")
                }
                append("]")
                if (getConfig().sendToPartyChat) withColor(ChatFormatting.GREEN)
                else withColor(ChatFormatting.RED)
            }
        }
    }

    override fun onTick(totalTicks: Int) {
        ticksUntilSend--

        if (ticksUntilSend > 0) return
        if (queued.isEmpty()) return
        if (!config.enabled) return

        var partyChatMessage = ""
        for ((drop, data) in queued) {
            val dropComponent = Utils.matcherOrString(data.wholeMessage, drop)
            val message = componentBuilder {
                append("Took ${data.sinceLast} boss")
                if (data.sinceLast != 1) append("es")
                append(" to drop ")
                append(dropComponent)
                if (data.highClass == HighClass.NOTHING) {
                    appendWithColor(" ANDDDDDD", ChatFormatting.RED)
                    append(" it's gone!")
                }
                if (data.highClass == HighClass.DOUBLE) {
                    appendWithColor(" LUCKILY", ChatFormatting.GREEN)
                    append(" it got doubled!")
                }
            }
            Utils.sendMessageToPlayer(message)
            if (partyChatMessage.isEmpty()) partyChatMessage = message.string
            else {
                val newMessage = "$partyChatMessage | ${message.string}"
                if (newMessage.length < 252) partyChatMessage = newMessage
            }
        }
        if (getConfig().sendToPartyChat) PartyApi.sendPartyMessage(partyChatMessage)
        queued.clear()
    }
}

class BossesSinceDropConfig : ModuleConfig() {

    @Expose
    val bossMap = mutableMapOf<SlayerType, SlayerData>()

    data class SlayerData(
        @Expose var kills: Int = 0,
        // This stores what number kill was the last time you got the drop
        // NOT how many you have dropped
        @Expose var drops: MutableMap<String, Int> = mutableMapOf()
    )

    @Expose
    var partyCommands = true
    @Expose
    var sendToPartyChat = true
}

enum class SlayerType(val display: String) {
    ZOMBIE("Zombie"),
    SPIDER("Spider"),
    WOLF("Wolf"),
    ENDERMAN("Enderman"),
    VAMPIRE("Vampire"),
    BLAZE("Blaze"),
    GUARDIAN("Guardian"),
}

enum class HighClass {
    NONE,
    DOUBLE,
    NOTHING,
}

data class DropData(
    val item: String,
    val wholeMessage: Component,
    val sinceLast: Int,
    var highClass: HighClass = HighClass.NONE
)