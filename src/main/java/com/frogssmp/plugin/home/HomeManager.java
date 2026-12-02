package com.frogssmp.plugin.home;

import com.frogssmp.plugin.data.DataManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public final class HomeManager {

    private static final Set<Material> DANGEROUS_SURFACES = EnumSet.of(
            Material.LAVA, Material.MAGMA_BLOCK, Material.CACTUS,
            Material.FIRE, Material.SOUL_FIRE, Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE, Material.POWDER_SNOW, Material.SWEET_BERRY_BUSH
    );

    private final JavaPlugin plugin;
    private final DataManager dataManager;

    public HomeManager(JavaPlugin plugin, DataManager dataManager) {
        this.plugin = plugin;
        this.dataManager = dataManager;
    }

    public int getHomeLimit(Player player) {
        if (player.isOp() || player.hasPermission("frogssmp.admin") || player.hasPermission("frogssmp.homes.unlimited")) {
            return Integer.MAX_VALUE;
        }
        return plugin.getConfig().getInt("homes.default-limit", 3);
    }

    public int getWarmupSeconds() {
        return Math.max(0, plugin.getConfig().getInt("homes.warmup-seconds", 3));
    }

    public Set<String> getHomeNames(UUID uuid) {
        ConfigurationSection section = dataManager.getConfig().getConfigurationSection("homes." + uuid);
        if (section == null) {
            return Collections.emptySet();
        }
        return new LinkedHashSet<>(section.getKeys(false));
    }

    public boolean hasHome(UUID uuid, String name) {
        return dataManager.getConfig().contains("homes." + uuid + "." + name.toLowerCase());
    }

    public void setHome(UUID uuid, String name, Location loc) {
        String path = "homes." + uuid + "." + name.toLowerCase();
        saveLocation(path, loc);
        dataManager.save();
    }

    public Location getHome(UUID uuid, String name) {
        String path = "homes." + uuid + "." + name.toLowerCase();
        return loadLocation(path);
    }

    public boolean deleteHome(UUID uuid, String name) {
        String key = name.toLowerCase();
        if (!hasHome(uuid, key)) {
            return false;
        }
        dataManager.getConfig().set("homes." + uuid + "." + key, null);
        dataManager.save();
        return true;
    }

    public void setSpawn(Location loc) {
        saveLocation("spawn", loc);
        if (loc.getWorld() != null) {
            loc.getWorld().setSpawnLocation(loc);
        }
        dataManager.save();
    }

    public Location getSpawn() {
        Location saved = loadLocation("spawn");
        if (saved != null) {
            return saved;
        }
        for (World world : Bukkit.getWorlds()) {
            if (world.getEnvironment() == World.Environment.NORMAL) {
                return world.getSpawnLocation();
            }
        }
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    public boolean isSafeToSetHome(Location loc) {
        World world = loc.getWorld();
        if (world == null) {
            return false;
        }
        if (loc.getBlockY() <= world.getMinHeight() || loc.getBlockY() >= world.getMaxHeight() - 1) {
            return false;
        }
        Block below = loc.clone().subtract(0, 1, 0).getBlock();
        Block feet = loc.getBlock();
        Block head = loc.clone().add(0, 1, 0).getBlock();

        if (!below.getType().isSolid() || DANGEROUS_SURFACES.contains(below.getType())) {
            return false;
        }
        if (feet.isLiquid() || head.isLiquid()) {
            return false;
        }
        return !DANGEROUS_SURFACES.contains(feet.getType()) && !DANGEROUS_SURFACES.contains(head.getType());
    }

    public boolean isSafeArrivalSpot(Location loc) {
        World world = loc.getWorld();
        if (world == null) {
            return false;
        }
        Block below = loc.clone().subtract(0, 1, 0).getBlock();
        Block feet = loc.getBlock();
        Block head = loc.clone().add(0, 1, 0).getBlock();

        if (DANGEROUS_SURFACES.contains(below.getType())
                || DANGEROUS_SURFACES.contains(feet.getType())
                || DANGEROUS_SURFACES.contains(head.getType())) {
            return false;
        }
        if (feet.isLiquid() || head.isLiquid()) {
            return false;
        }
        return feet.isPassable() && head.isPassable();
    }

    private void saveLocation(String path, Location loc) {
        if (loc.getWorld() == null) {
            return;
        }
        dataManager.getConfig().set(path + ".world", loc.getWorld().getName());
        dataManager.getConfig().set(path + ".x", loc.getX());
        dataManager.getConfig().set(path + ".y", loc.getY());
        dataManager.getConfig().set(path + ".z", loc.getZ());
        dataManager.getConfig().set(path + ".yaw", (double) loc.getYaw());
        dataManager.getConfig().set(path + ".pitch", (double) loc.getPitch());
    }

    private Location loadLocation(String path) {
        if (!dataManager.getConfig().contains(path + ".world")) {
            return null;
        }
        String worldName = dataManager.getConfig().getString(path + ".world");
        if (worldName == null) {
            return null;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }
        double x = dataManager.getConfig().getDouble(path + ".x");
        double y = dataManager.getConfig().getDouble(path + ".y");
        double z = dataManager.getConfig().getDouble(path + ".z");
        float yaw = (float) dataManager.getConfig().getDouble(path + ".yaw");
        float pitch = (float) dataManager.getConfig().getDouble(path + ".pitch");
        return new Location(world, x, y, z, yaw, pitch);
    }
}
