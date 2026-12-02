package com.frogssmp.plugin.economy;

import com.frogssmp.plugin.data.DataManager;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class EconomyManager {

    public record BalanceEntry(UUID uuid, String name, double balance) {
    }

    private final JavaPlugin plugin;
    private final DataManager dataManager;

    public EconomyManager(JavaPlugin plugin, DataManager dataManager) {
        this.plugin = plugin;
        this.dataManager = dataManager;
    }

    public double getStartingBalance() {
        return plugin.getConfig().getDouble("economy.starting-balance", 1000.0);
    }

    public boolean hasAccount(UUID uuid) {
        return dataManager.getConfig().contains("players." + uuid + ".balance");
    }

    public boolean createAccountIfAbsent(UUID uuid, String name) {
        String base = "players." + uuid;
        boolean isNew = !hasAccount(uuid);
        boolean changed = false;

        if (name != null && !name.isBlank()) {
            String previousName = dataManager.getConfig().getString(base + ".name");
            if (!name.equals(previousName)) {
                dataManager.getConfig().set(base + ".name", name);
                changed = true;
            }
        }
        if (isNew) {
            dataManager.getConfig().set(base + ".balance", round(getStartingBalance()));
            changed = true;
        }
        if (changed) {
            dataManager.save();
        }
        return isNew;
    }

    public double getBalance(UUID uuid) {
        return dataManager.getConfig().getDouble("players." + uuid + ".balance", 0.0);
    }

    public String getPlayerName(UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }
        String stored = dataManager.getConfig().getString("players." + uuid + ".name");
        if (stored != null && !stored.isBlank()) {
            return stored;
        }
        String offlineName = Bukkit.getOfflinePlayer(uuid).getName();
        return offlineName != null ? offlineName : uuid.toString().substring(0, 8);
    }

    public UUID findPlayerUuid(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Player exact = Bukkit.getPlayerExact(name);
        if (exact != null) {
            return exact.getUniqueId();
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(name)) {
                return online.getUniqueId();
            }
        }
        ConfigurationSection playersSection = dataManager.getConfig().getConfigurationSection("players");
        if (playersSection != null) {
            for (String key : playersSection.getKeys(false)) {
                String storedName = playersSection.getString(key + ".name");
                if (storedName != null && storedName.equalsIgnoreCase(name)) {
                    try {
                        return UUID.fromString(key);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }
        return null;
    }

    public void setBalance(UUID uuid, double amount) {
        double sanitized = round(Math.max(0.0, amount));
        dataManager.getConfig().set("players." + uuid + ".balance", sanitized);
        dataManager.save();
    }

    public void deposit(UUID uuid, double amount) {
        if (amount <= 0 || !Double.isFinite(amount)) {
            return;
        }
        double current = getBalance(uuid);
        setBalance(uuid, current + amount);
    }

    public boolean withdraw(UUID uuid, double amount) {
        if (amount <= 0 || !Double.isFinite(amount)) {
            return false;
        }
        double current = getBalance(uuid);
        if (current + 1e-6 < amount) {
            return false;
        }
        setBalance(uuid, Math.max(0.0, current - amount));
        return true;
    }

    public List<BalanceEntry> getTopBalances(int limit) {
        List<BalanceEntry> entries = new ArrayList<>();
        ConfigurationSection section = dataManager.getConfig().getConfigurationSection("players");
        if (section == null) {
            return entries;
        }
        for (String key : section.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                double balance = section.getDouble(key + ".balance", 0.0);
                String name = getPlayerName(uuid);
                entries.add(new BalanceEntry(uuid, name, balance));
            } catch (IllegalArgumentException ignored) {
            }
        }
        entries.sort(Comparator.comparingDouble(BalanceEntry::balance).reversed());
        if (entries.size() > limit) {
            return new ArrayList<>(entries.subList(0, limit));
        }
        return entries;
    }

    public List<String> getKnownPlayerNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            names.add(p.getName());
        }
        ConfigurationSection section = dataManager.getConfig().getConfigurationSection("players");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String stored = section.getString(key + ".name");
                if (stored != null && names.stream().noneMatch(n -> n.equalsIgnoreCase(stored))) {
                    names.add(stored);
                }
            }
        }
        return names;
    }

    public static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
