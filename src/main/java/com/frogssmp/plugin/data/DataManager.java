package com.frogssmp.plugin.data;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

public final class DataManager {

    private final JavaPlugin plugin;
    private final File dataFile;
    private FileConfiguration dataConfig;

    public DataManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        load();
    }

    public synchronized void load() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().warning("Не удалось создать папку плагина!");
        }
        if (!dataFile.exists()) {
            try {
                if (!dataFile.createNewFile()) {
                    plugin.getLogger().warning("Не удалось создать файл data.yml.");
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Ошибка при создании data.yml", e);
            }
        }
        this.dataConfig = YamlConfiguration.loadConfiguration(dataFile);
    }

    public synchronized FileConfiguration getConfig() {
        return dataConfig;
    }

    public synchronized void save() {
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Ошибка при сохранении data.yml", e);
        }
    }
}
