package com.nopo.utils

import com.google.gson.stream.JsonReader
import com.nopo.NopoMod
import com.nopo.categories.Category
import com.nopo.config.ConfigManager
import com.nopo.screens.ConfigScreen
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer
import net.minecraft.client.gui.components.debug.DebugScreenEntries
import net.minecraft.client.gui.components.debug.DebugScreenEntry
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.Style
import net.minecraft.network.chat.TextColor
import net.minecraft.network.chat.contents.objects.AtlasSprite
import net.minecraft.resources.Identifier
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.ItemStackTemplate
import net.minecraft.world.level.Level
import net.minecraft.world.level.chunk.LevelChunk
import java.awt.Color
import java.lang.reflect.Type
import java.net.URI
import java.nio.file.Files
import java.text.NumberFormat
import java.util.Locale
import java.util.Optional
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.jvm.optionals.getOrElse
import kotlin.math.absoluteValue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

object Utils {

    val chatPrefix = componentBuilder {
        append("[") {
            withColor(1279794)
        }
        append(themedGradient("Nopo"))
        append("] ") {
            withColor(1279794)
        }
    }

    fun debug(message: String) {
        println("[Nopo] $message")
        if (!isDevAllowed()) return
        sendMessageToPlayer(message)
    }

    fun debug(message: Component) {
        if (!isDevAllowed()) return
        sendMessageToPlayer(message)
    }

    fun sendCommandToServer(command: String) {
        Minecraft.getInstance().connection?.sendCommand(command)
    }

    fun sendMessageToPlayer(message: String, prefix: Boolean = true) {
        sendMessageToPlayer(Component.literal(message), prefix)
    }

    fun sendMessageToPlayer(message: Component, prefix: Boolean = true) {
        var finalMessage: Component = message
        if (prefix) {
            finalMessage = componentBuilder {
                append(chatPrefix)
                append(message)
            }
        }
        Minecraft.getInstance().player?.sendSystemMessage(finalMessage)
    }

    fun sendMessageUnlessInConfig(message: String, prefix: Boolean = true) {
        sendMessageUnlessInConfig(Component.literal(message), prefix)
    }

    fun sendMessageUnlessInConfig(message: Component, prefix: Boolean = true) {
        if (isConfigOpen()) return
        var finalMessage: Component = message
        if (prefix) {
            finalMessage = componentBuilder {
                append(chatPrefix)
                append(message)
            }
        }
        Minecraft.getInstance().player?.sendSystemMessage(finalMessage)
    }

    fun componentBuilder(init: MutableComponent.() -> Unit): Component {
        return Component.empty().also(init)
    }

    val ALWAYS get(): (Style?) -> Boolean = { true }

    /**
     * Replace a string within a Component with another string
     * The strings have to exist within 1 sibling
     * AKA they have to have the same Style
     */
    fun Component.replace(
        oldValue: String,
        newValue: String,
        onlyReplaceFirst: Boolean = false,
        predicate: (Style?) -> Boolean = ALWAYS,
    ): MutableComponent? {
        return replace(this, oldValue, newValue, onlyReplaceFirst, predicate)
    }

    fun Component.replace(
        oldValue: Regex,
        newValue: String,
        onlyReplaceFirst: Boolean = false,
        predicate: (Style?) -> Boolean = ALWAYS,
    ): MutableComponent? {
        return replace(this, oldValue, newValue, onlyReplaceFirst, predicate)
    }

    private fun replace(
        component: Component,
        oldValue: Any,
        newValue: String,
        onlyReplaceFirst: Boolean,
        predicate: (Style?) -> Boolean = ALWAYS,
    ): MutableComponent? {
        val newComp = Component.empty()
        var hasEdited = false

        component.visit(
            { style: Style?, string: String? ->
                var edit = string
                if ((!onlyReplaceFirst || !hasEdited) && predicate(style)) {
                    edit = when (oldValue) {
                        is String -> string?.replace(oldValue, newValue)
                        is Regex -> string?.replace(oldValue, newValue)
                        else -> {
                            sendMessageToPlayer("fucked it up")
                            return@visit Optional.empty<Component>()
                        }
                    }
                }
                if (edit != string) hasEdited = true

                val safeStyle = style ?: Style.EMPTY
                newComp.append(Component.literal(edit.orEmpty()).withStyle(safeStyle))
                Optional.empty<Component>()
            },
            Style.EMPTY,
        )

        if (!hasEdited) return null
        return newComp
    }

    @OptIn(ExperimentalAtomicApi::class)
    fun Component.replace(
        oldValue: String,
        newValue: Component,
        onlyReplaceFirst: Boolean = false,
        predicate: (Style?) -> Boolean = ALWAYS,
    ): MutableComponent? {
        val newComp = Component.empty()
        val hasEdited = AtomicBoolean(false)

        this.visit(
            { currentStyle: Style?, string: String? ->
                val safeCurrentStyle = currentStyle ?: Style.EMPTY
                if (string?.contains(oldValue) == true && (!onlyReplaceFirst || !hasEdited.load()) && predicate(style)) {
                    val split = string.split(oldValue)
                    newComp.append(
                        componentBuilder {
                            for ((index, str) in split.withIndex()) {
                                append(Component.literal(str).withStyle(safeCurrentStyle))
                                if (index < split.size - 1) {
                                    if (!onlyReplaceFirst || !hasEdited.load()) {
                                        append(newValue)
                                        hasEdited.store(true)
                                    } else {
                                        append(oldValue) {
                                            style = safeCurrentStyle
                                        }
                                    }
                                }
                            }
                        },
                    )
                } else {
                    newComp.append(Component.literal(string.orEmpty()).withStyle(safeCurrentStyle))
                }
                Optional.empty<Component>()
            },
            Style.EMPTY,
        )

        if (!hasEdited.load()) return null
        return newComp
    }

    fun MutableComponent.append(string: String = "", init: MutableComponent.() -> Unit): MutableComponent {
        return this.append(Component.literal(string).also(init))
    }

    fun MutableComponent.append(comp: Component, init: MutableComponent.() -> Unit): MutableComponent {
        return this.append(comp.copyIfNeeded().also(init))
    }

    fun MutableComponent.appendEmoji(emoji: String, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(createEmoji(emoji).also { withColor(ChatFormatting.WHITE) }.also(init))
    }

    fun MutableComponent.appendWithColor(string: String = "", color: Int, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(Component.literal(string).withColor(color).also(init))
    }

    fun MutableComponent.appendWithColor(comp: Component, color: Int, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(comp.copyIfNeeded().withColor(color).also(init))
    }

    fun MutableComponent.appendWithColor(string: String = "", color: ChatFormatting, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(Component.literal(string).withColor(color).also(init))
    }

    fun MutableComponent.appendWithColor(comp: Component, color: ChatFormatting, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(comp.copyIfNeeded().withColor(color).also(init))
    }

    fun MutableComponent.appendWithColor(string: String = "", color: TextColor, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(Component.literal(string).withColor(color).also(init))
    }

    fun MutableComponent.appendWithColor(comp: Component, color: TextColor, init: MutableComponent.() -> Unit = {}): MutableComponent {
        return this.append(comp.copyIfNeeded().withColor(color).also(init))
    }

    fun Component.copyIfNeeded(): MutableComponent = this as? MutableComponent ?: this.copy()

    fun MutableComponent.withColor(formatting: ChatFormatting): MutableComponent {
        return this.withStyle { it.withColor(formatting) }
    }

    fun MutableComponent.withColor(color: TextColor): MutableComponent {
        return this.withStyle { it.withColor(color) }
    }

    fun blendRGB(start: Color, end: Color, progress: Int, max: Int): Color {
        val percent = (progress.toDouble() / max.toDouble()).coerceAtMost(1.0)
        return blendRGB(start, end, percent)
    }

    fun blendRGB(start: Color, end: Color, percent: Double) = Color(
        (start.red * (1 - percent) + end.red * percent).toInt(),
        (start.green * (1 - percent) + end.green * percent).toInt(),
        (start.blue * (1 - percent) + end.blue * percent).toInt(),
    )

    fun createGradientText(start: Color, end: Color, string: String, animated: Boolean = false): Component {
        if (animated) return createAnimatedText(start, end, string)
        val length = string.length
        val text = componentBuilder {
            for ((index, char) in string.withIndex()) {
                val color = blendRGB(start, end, index, length).rgb
                append(char.toString()) {
                    withColor(color)
                }
            }
        }
        return text
    }

    fun createAnimatedText(start: Color, end: Color, string: String, delay: Int = 1): Component {
        val length = string.length
        val colours = mutableListOf<Int>()
        for (index in 0 until length) {
            colours.add(blendRGB(start, end, index, length).rgb)
        }
        val text = componentBuilder {
            for ((index, char) in string.withIndex()) {
                append(char.toString()) {
                    withColor(colours[(index + getTotalTicks() / delay) % length])
                }
            }
        }
        return text
    }

    private val rainbowColours = listOf(
        ChatFormatting.RED,
        ChatFormatting.GOLD,
        ChatFormatting.YELLOW,
        ChatFormatting.GREEN,
        ChatFormatting.AQUA,
        ChatFormatting.LIGHT_PURPLE,
        ChatFormatting.DARK_PURPLE,
    )

    fun rainbow(string: String, style: Style = Style.EMPTY, delay: Int = 5): Component {
        return componentBuilder {
            for ((index, char) in string.withIndex()) {
                append(char.toString()) {
                    withStyle(style)
                    withColor(rainbowColours[(index + getTotalTicks() / delay) % rainbowColours.size])
                }
            }
        }
    }

    fun themedGradient(string: String): Component {
        // idk if i like this yet
        val start = Color(24, 199, 146)
        val end = Color(22, 166, 149)
        return createGradientText(start, end, string)
    }

    val guiIdentifier = Identifier.withDefaultNamespace("gui")
    val itemsIdentifier = Identifier.withDefaultNamespace("items")

    fun createEmoji(name: String): MutableComponent {
        val emoji = Identifier.fromNamespaceAndPath(NopoMod.MOD_ID, name)
        return Component.`object`(AtlasSprite(guiIdentifier, emoji))
    }

    fun createItem(name: String): MutableComponent {
        val emoji = Identifier.withDefaultNamespace("item/$name")
        return Component.`object`(AtlasSprite(itemsIdentifier, emoji))
    }

    fun isDevAllowed(): Boolean {
        if (NopoMod.config.realDevUnlock.enabled) return true
        return FabricLoader.getInstance().isDevelopmentEnvironment || Minecraft.getInstance().player?.uuid == NopoMod.data?.devs?.first()
    }

    fun isCal(): Boolean {
        return Minecraft.getInstance().player?.uuid.toString() == "eaa5623c-8413-46b7-a74b-2d74a42b2841"
    }

    fun registerDebugScreenEntry(
        name: String,
        condition: () -> Boolean = { true },
        lineBuilder: MutableList<String>.() -> Unit,
    ) {
        val id = Identifier.fromNamespaceAndPath("nopo", name)
        DebugScreenEntries.register(
            id,
            object : DebugScreenEntry {
                override fun display(
                    displayer: DebugScreenDisplayer,
                    level: Level?,
                    clientChunk: LevelChunk?,
                    serverChunk: LevelChunk?,
                ) {
                    if (level == null || !condition()) return
                    displayer.addToGroup(id, buildList(lineBuilder))
                }

                override fun isAllowed(reducedDebugInfo: Boolean) = true
            },
        )
    }

    var Component.hover: Component?
        get() = this.style.hoverEvent?.takeIf {
            it.action() == HoverEvent.Action.SHOW_TEXT
        }?.let { (it as HoverEvent.ShowText).value }
        set(value) {
            value?.let { new -> this.copyIfNeeded().withStyle { it.withHoverEvent(HoverEvent.ShowText(new)) } }
        }

    var Component.stackHover: ItemStack?
        get() = this.style.hoverEvent?.takeIf {
            it.action() == HoverEvent.Action.SHOW_ITEM
        }?.let { (it as HoverEvent.ShowItem).item.create() }
        set(value) {
            value?.let { new -> this.copyIfNeeded().withStyle { it.withHoverEvent(HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(new))) } }
        }

    var Component.command: String?
        get() = this.style.clickEvent?.takeIf {
            it.action() == ClickEvent.Action.RUN_COMMAND
        }?.let { (it as ClickEvent.RunCommand).command }
        set(value) {
            this.copyIfNeeded().withStyle { (it.withClickEvent(ClickEvent.RunCommand(value.orEmpty()))) }
        }

    var Component.suggest: String?
        get() = this.style.clickEvent?.takeIf {
            it.action() == ClickEvent.Action.SUGGEST_COMMAND
        }?.let { (it as ClickEvent.SuggestCommand).command }
        set(value) {
            this.copyIfNeeded().withStyle { (it.withClickEvent(ClickEvent.SuggestCommand(value.orEmpty()))) }
        }

    var Component.url: String?
        get() = this.style.clickEvent?.takeIf {
            it.action() == ClickEvent.Action.OPEN_URL
        }?.let { (it as ClickEvent.OpenUrl).uri.toString() }
        set(value) {
            this.copyIfNeeded().withStyle { (it.withClickEvent(ClickEvent.OpenUrl(URI.create(value.orEmpty())))) }
        }

    var MutableComponent.underlined: Boolean
        get() = this.style.isUnderlined
        set(value) {
            this.withStyle { it.withUnderlined(value) }
        }

    var MutableComponent.bold: Boolean
        get() = this.style.isBold
        set(value) {
            this.withStyle { it.withBold(value) }
        }

    var MutableComponent.strikethrough: Boolean
        get() = this.style.isStrikethrough
        set(value) {
            this.withStyle { it.withStrikethrough(value) }
        }

    var MutableComponent.italic: Boolean
        get() = this.style.isItalic
        set(value) {
            this.withStyle { it.withItalic(value) }
        }

    var MutableComponent.obfuscated: Boolean
        get() = this.style.isObfuscated
        set(value) {
            this.withStyle { it.withObfuscated(value) }
        }

    fun String.cleanColor(): String {
        return this.replace(Regex("§."), "")
    }

    fun Component.append(newText: Component): MutableComponent {
        return this.copyIfNeeded().append(newText)
    }

    fun matcherOrString(component: Component, match: String): Component {
        return matcher(component, match) ?: Component.literal(match)
    }

    fun matcher(component: Component, match: String): Component? {
        var index = 0
        var newComponent: Component = Component.empty()
        var currentString = ""

        component.visit({ style: Style, string: String ->
            if (string.isEmpty()) return@visit Optional.empty()
            for (c in string) {
                if (index >= match.length) {
                    if (!currentString.isEmpty()) {
                        newComponent.append(Component.literal(currentString).withStyle(style))
                    }
                    currentString = ""
                    return@visit Optional.of(newComponent)
                }
                if (c == match[index]) {
                    currentString += c
                    index++
                } else {
                    currentString = ""
                    newComponent = Component.empty()
                    index = 0
                }
            }
            if (!currentString.isEmpty()) {
                newComponent.append(Component.literal(currentString).withStyle(style))
            }
            currentString = ""

            Optional.empty()
        }, Style.EMPTY)
        if (newComponent.string.isEmpty()) return null
        return newComponent
    }

    inline fun <reified T> getJsonFromJar(fileName: String, token: Type? = null): T? {
        try {
            val path = FabricLoader.getInstance().getModContainer("nopo").get()
                .findPath("assets/nopo/$fileName").get()
            val newInputStream = Files.newInputStream(path).reader()
            val jsonReader = JsonReader(newInputStream)
            if (token == null) {
                return ConfigManager.gson.fromJson(jsonReader, T::class.java)
            } else {
                return ConfigManager.gson.fromJson(jsonReader, token)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    private const val FACTOR_SECONDS = 1000L
    private const val FACTOR_MINUTES = FACTOR_SECONDS * 60
    private const val FACTOR_HOURS = FACTOR_MINUTES * 60
    private const val FACTOR_DAYS = FACTOR_HOURS * 24
    private const val FACTOR_YEARS = (FACTOR_DAYS * 365.25).toLong()

    enum class TimeUnit(val factor: Long, private val shortName: String, private val longName: String) {
        YEAR(FACTOR_YEARS, "y", "Year"),
        DAY(FACTOR_DAYS, "d", "Day"),
        HOUR(FACTOR_HOURS, "h", "Hour"),
        MINUTE(FACTOR_MINUTES, "m", "Minute"),
        SECOND(FACTOR_SECONDS, "s", "Second"),
        ;

        fun getName(value: Int, longFormat: Boolean) = if (longFormat) {
            " $longName" + if (value == 1) "" else "s"
        } else shortName
    }

    fun Duration.format(
        biggestUnit: TimeUnit = TimeUnit.YEAR,
        showMilliSeconds: Boolean = this.absoluteValue < 1.seconds,
        longName: Boolean = false,
        maxUnits: Int = -1,
        showSmallerUnits: Boolean = false,
        showNegativeAsSoon: Boolean = true,
    ): String {
        var millis = inWholeMilliseconds.absoluteValue
        val prefix = if (isNegative()) {
            if (showNegativeAsSoon) return "Soon"
            "-"
        } else ""
        val parts = mutableMapOf<TimeUnit, Int>()

        for (unit in TimeUnit.entries) {
            if (unit.ordinal >= biggestUnit.ordinal) {
                val factor = unit.factor
                parts[unit] = (millis / factor).toInt()
                millis %= factor
            }
        }

        val largestNonZeroUnit = parts.firstNotNullOfOrNull { if (it.value != 0) it.key else null } ?: TimeUnit.SECOND

        if (absoluteValue < 1.seconds) {
            val formattedMillis = (millis / 100).toInt()
            return "${prefix}0.${formattedMillis}${TimeUnit.SECOND.getName(formattedMillis, longName)}"
        }

        var currentUnits = 0
        val result = buildString {
            for ((unit, value) in parts) {
                val showUnit = value != 0 || (showSmallerUnits && unit.factor <= largestNonZeroUnit.factor)

                if (showUnit) {
                    val formatted = value.addSeparators()
                    val text = if (unit == TimeUnit.SECOND && showMilliSeconds) {
                        val formattedMillis = (millis / 100).toInt()
                        "$formatted.$formattedMillis"
                    } else formatted

                    val name = unit.getName(value, longName)
                    append("$text$name ")
                    if (maxUnits != -1 && ++currentUnits == maxUnits) break
                }
            }
        }
        return prefix + result.trim()
    }

    val timeRegex = Regex("(?:(?<y>\\d+) ?y(?:\\w* ?)?)?(?:(?<d>\\d+) ?d(?:\\w* ?)?)?(?:(?<h>\\d+) ?h(?:\\w* ?)?)?(?:(?<m>\\d+) ?m(?:\\w* ?)?)?(?:(?<s>\\d+) ?s(?:\\w* ?)?)?")

    fun String.getDuration(): Duration {
        val years = timeRegex.group(this, "y")?.toLong()?.days?.times(365) ?: 0.seconds
        val days = timeRegex.group(this, "d")?.toLong()?.days ?: 0.seconds
        val hours = timeRegex.group(this, "h")?.toLong()?.hours ?: 0.seconds
        val minutes = timeRegex.group(this, "m")?.toLong()?.minutes ?: 0.seconds
        val seconds = timeRegex.group(this, "s")?.toLong()?.seconds ?: 0.seconds
        return years + days + hours + minutes + seconds
    }

    fun Number.addSeparators(): String {
        return NumberFormat.getNumberInstance().format(this)
    }

    fun String.formatDouble(): Double {
        return NumberFormat.getInstance(Locale.US).parse(this).toDouble()
    }

    fun String.formatInt(): Int {
        return this.formatDouble().toInt()
    }

    fun Regex.group(input: String, group: String): String? {
        return this.matchEntire(input)?.groups[group]?.value
    }

    fun drawCenteredText(context: GuiGraphicsExtractor, text: Component, x: Int, y: Int) {
        val font = Minecraft.getInstance().font
        val x = Minecraft.getInstance().window.guiScaledWidth / 2 - font.width(text) / 2 + x
        context.text(font, text, x, y, -1)
    }

    @JvmStatic
    fun prideMonthComponent(): Component {
        return componentBuilder {
            appendEmoji("rainbow_flag")
            appendEmoji("rainbow_flag")
            append(" ")
            append(createGradientText(Color(91, 206, 250), Color(245, 169, 184), "Happy"))
            append(" ")
            append(createGradientText(Color(213, 45, 0), Color(163, 2, 98), "Pride"))
            append(" ")
            appendWithColor("M", 14942979)
            appendWithColor("o", 16747520)
            appendWithColor("n", 16772352)
            appendWithColor("t", 32806)
            appendWithColor("h", 19711)
            appendWithColor("!", 7547266)
            append(" ")
            appendEmoji("trans")
            appendEmoji("trans")
        }
    }

    fun Component.clearObfuscated(): Component {
        val new = Component.empty()
        this.visit({ style: Style, string: String ->
            new.append(Component.literal(string).withStyle(style.withObfuscated(false)))
            Optional.empty()
        }, Style.EMPTY)
        return new
    }

    fun clickSlot(slot: Int, button: Int) {
        val gui = Minecraft.getInstance().gui.screen()
        if (gui is AbstractContainerScreen<*>) {
            val slotObj = gui.menu.getSlot(slot)
            gui.slotClicked(slotObj, slot, button, ContainerInput.PICKUP)
        }
    }

    @JvmStatic
    fun getItemId(stack: ItemStack): String {
        val nbt = stack.get(DataComponents.CUSTOM_DATA)?.copyTag() ?: return ""
        return nbt.get("id")?.asString()?.getOrElse {
            null
        } ?: ""
    }

    fun isConfigOpen(): Boolean {
        return Minecraft.getInstance().gui.screen() is ConfigScreen
    }

    fun getAllCategories(): List<String> {
        val list = mutableListOf<String>()
        for (module in NopoMod.modules) {
            if (module is Category) {
                list.add(module.moduleName)
            }
        }
        return list
    }

    fun getTotalTicks(): Int {
        return Minecraft.getInstance().player?.tickCount ?: 0
    }

    fun hasCosmetics(): Boolean {
        val cosmetics = NopoMod.data?.cosmetics ?: return false
        val uuid = Minecraft.getInstance().player?.uuid ?: return false
        for (data in cosmetics) {
            if (uuid == data.uuid) return true
        }
        return false
    }

    fun getPartyCommand(message: Component, command: String, prefix: String = "Party >"): String? {
        val string = message.string.cleanColor()
        if (!string.startsWith(prefix)) return null
        val split = string.split(command)
        if (split.size < 2) return null
        return split[1].trim()
    }

    fun <T> combineMap(first: Map<T, Int>, second: Map<T, Int>): MutableMap<T, Int> {
        val result = mutableMapOf<T, Int>()

        first.forEach { (key, i) ->
            if (second.contains(key)) result[key] = i + second[key]!!
            else result[key] = i
        }

        second.forEach { (key, i) ->
            if (!result.contains(key)) result[key] = i
        }

        return result
    }

    fun Component.split(char: Char): List<Component> {
        val new = mutableListOf<Component>()
        var current = Component.empty()
        this.visit({ style: Style, string: String ->
            if (string.contains(char)) {
                val split = string.split(char)
                current.append(Component.literal(split.first()).withStyle(style))
                for (s in split.drop(1)) {
                    new.add(current)
                    current = Component.empty()
                    current.append(Component.literal(s).withStyle(style))
                }
            } else current.append(Component.literal(string).withStyle(style))
            Optional.empty()
        }, Style.EMPTY)
        new.add(current)
        return new
    }
}