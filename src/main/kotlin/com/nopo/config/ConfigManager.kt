package com.nopo.config

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.google.gson.TypeAdapter
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter
import com.mojang.serialization.JsonOps
import com.nopo.NopoMod
import com.nopo.commands.DoubleOrNothingConfig
import com.nopo.data.Version
import com.nopo.data.VersionTypeAdapter
import com.nopo.data.WardrobeData
import com.nopo.utils.Utils
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.FileReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

object ConfigManager {

    private val configFolder = File(FabricLoader.getInstance().configDir.toFile(), "nopo")
    private val configFile = File(configFolder, "config.json")
    private val rareCropConfigFile = File(configFolder, "rareCropData.json")
    private val wardrobeKeybindsConfigFile = File(configFolder, "wardrobeKeybinds.json")
    private val DONFile = File(configFolder, "doubleOrNothingData.json")
    private val componentTypeAdapter = object : TypeAdapter<Component>() {
        override fun write(out: JsonWriter, value: Component) {
            out.jsonValue(ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, value).getOrThrow().toString())
        }

        override fun read(reader: JsonReader): Component =
            ComponentSerialization.CODEC.decode(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow().first
    }
    val gson = GsonBuilder()
        .setPrettyPrinting()
        .excludeFieldsWithoutExposeAnnotation()
        .registerTypeAdapter(Version::class.java, VersionTypeAdapter())
        .registerTypeAdapter(Component::class.java, componentTypeAdapter)
        .create()

    fun init(): Config {
        configFolder.mkdirs()
        configFile.createNewFile()
        val reader = JsonReader(FileReader(configFile))
        var data = gson.fromJson<Config>(reader, Config::class.java)
        if (data == null) data = Config()
        return data
    }

    // this is crap but i dont want to do some abstracted nonsense
    fun initRareCrops(): RareCropConfigHolder {
        configFolder.mkdirs()
        rareCropConfigFile.createNewFile()
        val reader = JsonReader(FileReader(rareCropConfigFile))
        var data = gson.fromJson<RareCropConfigHolder>(reader, RareCropConfigHolder::class.java)
        if (data == null) data = RareCropConfigHolder()
        return data
    }

    fun initWardrobeKeybinds(): Map<String, List<WardrobeData>> {
        configFolder.mkdirs()
        wardrobeKeybindsConfigFile.createNewFile()
        val reader = JsonReader(FileReader(wardrobeKeybindsConfigFile))
        val type = object : TypeToken<Map<String, List<WardrobeData>>>() {}.type
        val data = gson.fromJson<Map<String, List<WardrobeData>>>(reader, type)
        if (data == null) return emptyMap()
        return data
    }

    fun initDONConfig(): DoubleOrNothingConfig {
        configFolder.mkdirs()
        DONFile.createNewFile()
        val reader = JsonReader(FileReader(DONFile))
        val data = gson.fromJson<DoubleOrNothingConfig>(reader, DoubleOrNothingConfig::class.java)
        if (data == null) return DoubleOrNothingConfig()
        return data
    }

    fun save() {
        val unit = configFolder.resolve("configField.json.temp")
        unit.createNewFile()
        BufferedWriter(OutputStreamWriter(FileOutputStream(unit), StandardCharsets.UTF_8)).use { writer ->
            writer.write(gson.toJson(NopoMod.config))
        }
        move(unit, configFile)
    }

    fun saveRareCrops() {
        val unit = configFolder.resolve("rareCropData.json.temp")
        unit.createNewFile()
        BufferedWriter(OutputStreamWriter(FileOutputStream(unit), StandardCharsets.UTF_8)).use { writer ->
            writer.write(gson.toJson(NopoMod.rareCropConfig))
        }
        move(unit, rareCropConfigFile)
    }

    fun saveDON() {
        val unit = configFolder.resolve("doubleOrNothingData.json.temp")
        unit.createNewFile()
        BufferedWriter(OutputStreamWriter(FileOutputStream(unit), StandardCharsets.UTF_8)).use { writer ->
            writer.write(gson.toJson(NopoMod.DONDataConfig))
        }
        move(unit, DONFile)
    }

    private fun move(source: File, target: File, count: Int = 0) {
        if (count == 6) {
            Utils.sendMessageToPlayer("Config error !")
            return
        }
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (e: AccessDeniedException) {
            Minecraft.getInstance().schedule { move(source, target, count + 1) }
        }
    }
}