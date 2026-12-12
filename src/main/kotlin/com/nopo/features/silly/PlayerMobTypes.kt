package com.nopo.features.silly

import com.github.stivais.commodore.Commodore
import com.nopo.NopoMod
import com.nopo.events.CommandRegistration
import com.nopo.events.EntityNameEvent
import com.nopo.module.ConfigData
import com.nopo.module.FeatureModule
import com.nopo.utils.HypixelUtils
import com.nopo.utils.Utils
import com.nopo.utils.Utils.withColor
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Player
import kotlin.random.Random

object PlayerMobTypes : FeatureModule("playerMobTypes", NopoMod.config.playerMobTypesConfig, ConfigData(
    Component.literal("Player Mob Types"),
    Component.literal("Adds Mob Type icons before every players ign\nRandom based on ign")
)), EntityNameEvent, CommandRegistration {

    private val mobTypes = listOf(
        "\uE070" to ChatFormatting.GRAY,
        "\uE071" to ChatFormatting.GREEN,
        "\uE072" to ChatFormatting.BLUE,
        "\uE073" to ChatFormatting.DARK_PURPLE,
        "\uE074" to ChatFormatting.DARK_RED,
        "\uE075" to ChatFormatting.GRAY,
        "\uE087" to ChatFormatting.GREEN,
        "\uE076" to ChatFormatting.GREEN,
        "\uE077" to ChatFormatting.LIGHT_PURPLE,
        "\uE078" to ChatFormatting.DARK_PURPLE,
        "\uE079" to ChatFormatting.WHITE,
        "\uE07A" to ChatFormatting.AQUA,
        "\uE07B" to ChatFormatting.YELLOW,
        "\uE07C" to ChatFormatting.DARK_RED,
        "\uE07D" to ChatFormatting.RED,
        "\uE07E" to ChatFormatting.DARK_GREEN,
        "\uE07F" to ChatFormatting.DARK_GREEN,
        "\uE080" to ChatFormatting.YELLOW,
        "\uE081" to ChatFormatting.WHITE,
        "\uE082" to ChatFormatting.GOLD,
        "\uE083" to ChatFormatting.GOLD,
        "\uE088" to ChatFormatting.YELLOW,
        "\uE084" to ChatFormatting.DARK_GREEN,
        "\uE085" to ChatFormatting.DARK_GRAY,
        "\uE086" to ChatFormatting.DARK_GREEN,
    )

    override fun onEntityName(
        entity: Player,
        original: Component
    ): Component? {
        if (!config.enabled) return null
        if (!HypixelUtils.onSkyblock()) return null

        return Utils.componentBuilder {
            append(getMobTypeComponent(entity.name.string))
            append(" ")
            append(original)
        }
    }

    fun getMobTypeComponent(ign: String): Component {
        return Utils.componentBuilder {
            val rand = Random(ign.hashCode())
            val usedTypes = mutableListOf<Int>()
            for (i in 0 until rand.nextInt(1, 4)) {
                var type = rand.nextInt(mobTypes.size)
                while (type in usedTypes) {
                    type = (type + 1) % mobTypes.size
                }
                usedTypes.add(type)
                val mobType = mobTypes[type]
                append(Component.literal(mobType.first).withColor(mobType.second))
            }
        }
    }

    override fun createCommand(): Commodore {
        return Commodore("nopo") {
            literal("mobType").executable {
                runs { ign: String? ->
                    if (ign == null) {
                        Utils.sendMessageToPlayer("Put in an IGN to see their mob types!")
                        return@runs
                    }
                    Utils.sendMessageToPlayer(
                        Utils.componentBuilder {
                            append(getMobTypeComponent(ign))
                            append(" ")
                            append(ign)
                        }
                    )
                }
            }
        }
    }
}