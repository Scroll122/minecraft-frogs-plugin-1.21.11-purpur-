package com.frogssmp.plugin.ui;

import com.frogssmp.plugin.economy.EconomyManager;
import com.frogssmp.plugin.util.MessageUtil;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class ScoreboardTabManager {

    private final JavaPlugin plugin;
    private final EconomyManager economyManager;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private BukkitTask task;

    public ScoreboardTabManager(JavaPlugin plugin, EconomyManager economyManager) {
        this.plugin = plugin;
        this.economyManager = economyManager;
    }

    public void start() {
        stop();
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 1L, 20L);
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
        boards.clear();
    }

    public void removePlayer(Player player) {
        boards.remove(player.getUniqueId());
    }

    public void updateAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            updatePlayer(player);
        }
    }

    public void updatePlayer(Player player) {
        if (!player.isOnline()) {
            return;
        }

        double balance = economyManager.getBalance(player.getUniqueId());
        String formattedBalance = MessageUtil.formatMoney(balance);
        int online = Bukkit.getOnlinePlayers().size();
        int maxPlayers = Bukkit.getMaxPlayers();
        int ping = player.getPing();
        double tpsValue = Math.min(20.0, Bukkit.getTPS()[0]);
        String tps = String.format(Locale.US, "%.1f", tpsValue);
        String worldName = formatWorld(player.getWorld());
        Location loc = player.getLocation();

        updateScoreboard(player, formattedBalance, online, maxPlayers, ping, worldName, loc);
        updateTab(player, formattedBalance, online, maxPlayers, tps);
    }

    private void updateScoreboard(Player player, String balance, int online, int maxPlayers,
                                  int ping, String worldName, Location loc) {
        Scoreboard board = boards.computeIfAbsent(player.getUniqueId(), uuid ->
                Bukkit.getScoreboardManager().getNewScoreboard());

        Objective objective = board.getObjective("frogssmp");
        if (objective == null) {
            objective = board.registerNewObjective(
                    "frogssmp",
                    Criteria.DUMMY,
                    MessageUtil.mm("<gradient:#16a34a:#a3e635><bold>  FrogsSMP  </bold></gradient>")
            );
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            objective.numberFormat(NumberFormat.blank());
        }

        String pingColor = ping < 80 ? "<#4ade80>" : (ping < 160 ? "<#facc15>" : "<#f87171>");
        String escapedName = MessageUtil.escape(player.getName());

        setLine(objective, 11, "<#166534>━━━━━━━━━━━━━━━");
        setLine(objective, 10, "<#86efac>Игрок: <#dcfce7>" + escapedName);
        setLine(objective, 9, "<#86efac>Баланс: <#a3e635>" + balance + "$");
        setLine(objective, 8, "");
        setLine(objective, 7, "<#86efac>Онлайн: <#dcfce7>" + online + "<#4ade80>/" + maxPlayers);
        setLine(objective, 6, "<#86efac>Пинг: " + pingColor + ping + " мс");
        setLine(objective, 5, "");
        setLine(objective, 4, "<#86efac>Мир: <#dcfce7>" + worldName);
        setLine(objective, 3, "<#86efac>Координаты: <#dcfce7>" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ());
        setLine(objective, 2, "<#166534>━━━━━━━━━━━━━━━");
        setLine(objective, 1, "<gradient:#22c55e:#a3e635>FrogsSMP • Выживание</gradient>");

        if (player.getScoreboard() != board) {
            player.setScoreboard(board);
        }
    }

    private void setLine(Objective objective, int scoreValue, String miniMessage) {
        Score score = objective.getScore("line_" + scoreValue);
        score.setScore(scoreValue);
        score.numberFormat(NumberFormat.blank());
        if (miniMessage.isEmpty()) {
            score.customName(Component.empty());
        } else {
            score.customName(MessageUtil.mm(miniMessage));
        }
    }

    private void updateTab(Player player, String balance, int online, int maxPlayers, String tps) {
        Component header = MessageUtil.mm(
                "\n<gradient:#16a34a:#a3e635><bold>  FrogsSMP  </bold></gradient>\n" +
                "<#86efac>Уютное выживание • 1.21.11\n"
        );
        Component footer = MessageUtil.mm(
                "\n<#4ade80>Онлайн: <#dcfce7>" + online + "/" + maxPlayers +
                "  <dark_gray>|</dark_gray>  <#4ade80>TPS: <#dcfce7>" + tps + "\n" +
                "<#4ade80>Баланс: <#a3e635>" + balance + "$\n"
        );
        player.sendPlayerListHeaderAndFooter(header, footer);

        String escapedName = MessageUtil.escape(player.getName());
        if (player.isOp() || player.hasPermission("frogssmp.admin")) {
            player.playerListName(MessageUtil.mm(
                    "<gradient:#15803d:#84cc16><bold>[АДМИН]</bold></gradient> <#dcfce7>" + escapedName
            ));
        } else {
            player.playerListName(MessageUtil.mm(
                    "<#4ade80>● <#dcfce7>" + escapedName
            ));
        }
    }

    private String formatWorld(World world) {
        return switch (world.getEnvironment()) {
            case NORMAL -> "Обычный";
            case NETHER -> "Незер";
            case THE_END -> "Энд";
            default -> world.getName();
        };
    }
}
