package com.frogssmp.plugin.commands;

import com.frogssmp.plugin.home.HomeManager;
import com.frogssmp.plugin.mechanics.CombatManager;
import com.frogssmp.plugin.util.MessageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class HomeCommands implements CommandExecutor, TabCompleter, Listener {

    private final JavaPlugin plugin;
    private final HomeManager homeManager;
    private final CombatManager combatManager;
    private final Map<UUID, BukkitTask> pendingTeleports = new HashMap<>();
    private final Map<UUID, Location> startLocations = new HashMap<>();

    public HomeCommands(JavaPlugin plugin, HomeManager homeManager, CombatManager combatManager) {
        this.plugin = plugin;
        this.homeManager = homeManager;
        this.combatManager = combatManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.sendError(sender, "Команда доступна только игрокам.");
            return true;
        }

        String homeName = args.length > 0 ? args[0].toLowerCase() : "home";
        return switch (command.getName().toLowerCase()) {
            case "sethome" -> handleSetHome(player, homeName);
            case "home" -> handleHome(player, homeName, args.length == 0);
            case "delhome" -> handleDelHome(player, homeName);
            default -> false;
        };
    }

    private boolean handleSetHome(Player player, String homeName) {
        if (!homeName.matches("[a-zA-Zа-яА-ЯёЁ0-9_-]{1,16}")) {
            MessageUtil.sendError(player, "Название дома должно содержать 1–16 символов (буквы, цифры, _ или -).");
            return true;
        }

        Location loc = player.getLocation();
        if (!homeManager.isSafeToSetHome(loc)) {
            MessageUtil.sendError(player, "Нельзя установить точку дома в воздухе, воде, лаве или опасном месте! Встаньте на твёрдый блок.");
            return true;
        }

        UUID uuid = player.getUniqueId();
        Set<String> homes = homeManager.getHomeNames(uuid);
        int limit = homeManager.getHomeLimit(player);

        if (!homeManager.hasHome(uuid, homeName) && homes.size() >= limit) {
            MessageUtil.sendError(player, "Достигнут лимит точек дома (<#dcfce7>" + limit + "<#f87171>)! Удалите лишний через /delhome.");
            return true;
        }

        homeManager.setHome(uuid, homeName, loc);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, loc.clone().add(0, 1.0, 0), 12, 0.4, 0.4, 0.4, 0.02);
        MessageUtil.sendSuccess(player, "Точка дома <#dcfce7>" + MessageUtil.escape(homeName) + " <#86efac>установлена!");
        return true;
    }

    private boolean handleHome(Player player, String homeName, boolean defaultArg) {
        if (player.isDead()) {
            MessageUtil.sendError(player, "Нельзя телепортироваться после смерти.");
            return true;
        }
        if (combatManager.isInCombat(player)) {
            MessageUtil.sendError(player, "Вы в PvP-бою! Подождите <#dcfce7>" +
                    combatManager.getRemainingSeconds(player) + " сек.");
            return true;
        }

        UUID uuid = player.getUniqueId();
        Set<String> homes = homeManager.getHomeNames(uuid);

        if (homes.isEmpty()) {
            MessageUtil.sendError(player, "У вас нет сохранённых домов. Используйте <#dcfce7>/sethome<#f87171>.");
            return true;
        }

        String targetHome = homeName;
        if (defaultArg && !homeManager.hasHome(uuid, targetHome)) {
            if (homes.size() == 1) {
                targetHome = homes.iterator().next();
            } else {
                sendClickableHomesList(player, homes);
                MessageUtil.playClick(player);
                return true;
            }
        }

        Location targetLoc = homeManager.getHome(uuid, targetHome);
        if (targetLoc == null || targetLoc.getWorld() == null) {
            MessageUtil.sendError(player, "Дом <#dcfce7>" + MessageUtil.escape(targetHome) + " <#f87171>не найден.");
            sendClickableHomesList(player, homes);
            return true;
        }

        cancelPending(uuid);
        int warmup = homeManager.getWarmupSeconds();
        if (warmup <= 0) {
            preloadAndTeleport(player, targetLoc, targetHome);
            return true;
        }

        startLocations.put(uuid, player.getLocation().clone());
        MessageUtil.send(player, "<#86efac>Телепортация в дом <#dcfce7>" + MessageUtil.escape(targetHome) +
                " <#86efac>через <#a3e635>" + warmup + " сек.<#86efac> Не двигайтесь и не получайте урон!");

        final String finalHome = targetHome;
        BukkitTask task = new BukkitRunnable() {
            int remaining = warmup;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || combatManager.isInCombat(player)) {
                    cancelPending(uuid);
                    cancel();
                    return;
                }
                if (remaining <= 0) {
                    pendingTeleports.remove(uuid);
                    startLocations.remove(uuid);
                    preloadAndTeleport(player, targetLoc, finalHome);
                    cancel();
                    return;
                }
                player.sendActionBar(MessageUtil.mm(
                        "<#4ade80>Телепортация домой через <#a3e635><bold>" + remaining + "</bold> <#4ade80>сек..."
                ));
                player.getWorld().spawnParticle(
                        Particle.HAPPY_VILLAGER,
                        player.getLocation().add(0, 1.0, 0),
                        6, 0.35, 0.4, 0.35, 0.01
                );
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
                remaining--;
            }
        }.runTaskTimer(plugin, 0L, 20L);

        pendingTeleports.put(uuid, task);
        return true;
    }

    private void preloadAndTeleport(Player player, Location loc, String homeName) {
        if (!player.isOnline() || player.isDead() || loc.getWorld() == null) {
            return;
        }
        loc.getWorld().getChunkAtAsync(loc.getBlockX() >> 4, loc.getBlockZ() >> 4).thenAccept(chunk -> {
            if (!player.isOnline() || player.isDead()) {
                return;
            }
            if (!homeManager.isSafeArrivalSpot(loc)) {
                MessageUtil.sendError(player, "Точка дома <#dcfce7>" + MessageUtil.escape(homeName) +
                        " <#f87171>заблокирована или опасна (блоки/лава/вода)!");
                return;
            }
            if (player.isInsideVehicle()) {
                player.leaveVehicle();
            }
            player.setFallDistance(0.0f);
            player.teleportAsync(loc).thenAccept(success -> {
                if (success) {
                    player.setFallDistance(0.0f);
                    player.setNoDamageTicks(40);
                    loc.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, loc.clone().add(0, 1.0, 0), 14, 0.4, 0.5, 0.4, 0.03);
                    MessageUtil.send(player, "<#86efac>Вы телепортировались в дом <#dcfce7>" + MessageUtil.escape(homeName) + "<#86efac>!");
                    MessageUtil.playTeleport(player);
                } else {
                    MessageUtil.sendError(player, "Не удалось выполнить телепортацию.");
                }
            });
        });
    }

    private void sendClickableHomesList(Player player, Set<String> homes) {
        StringBuilder sb = new StringBuilder("<#86efac>Ваши дома: ");
        boolean first = true;
        for (String h : homes) {
            if (!first) {
                sb.append("<#4ade80>, ");
            }
            String safe = MessageUtil.escape(h);
            sb.append("<click:run_command:'/home ").append(safe).append("'>")
              .append("<hover:show_text:'<#4ade80>Нажмите для телепортации в ").append(safe).append("'>")
              .append("<#dcfce7><underlined>").append(safe).append("</underlined></hover></click>");
            first = false;
        }
        Component line = MessageUtil.prefixed(sb.toString());
        player.sendMessage(line);
    }

    private boolean handleDelHome(Player player, String homeName) {
        if (homeManager.deleteHome(player.getUniqueId(), homeName)) {
            MessageUtil.sendSuccess(player, "Точка дома <#dcfce7>" + MessageUtil.escape(homeName) + " <#86efac>удалена.");
        } else {
            MessageUtil.sendError(player, "Дом с названием <#dcfce7>" + MessageUtil.escape(homeName) + " <#f87171>не найден.");
        }
        return true;
    }

    private void cancelPending(UUID uuid) {
        BukkitTask existing = pendingTeleports.remove(uuid);
        if (existing != null) {
            existing.cancel();
        }
        startLocations.remove(uuid);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        Location start = startLocations.get(uuid);
        if (start == null || event.getTo() == null) {
            return;
        }
        Location to = event.getTo();
        if (!Objects.equals(start.getWorld(), to.getWorld())
                || start.getBlockX() != to.getBlockX()
                || start.getBlockY() != to.getBlockY()
                || start.getBlockZ() != to.getBlockZ()) {
            cancelPending(uuid);
            player.sendActionBar(MessageUtil.mm("<#f87171>Телепортация отменена из-за движения!"));
            MessageUtil.sendError(player, "Телепортация отменена: вы сдвинулись с места.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (pendingTeleports.containsKey(player.getUniqueId())) {
            cancelPending(player.getUniqueId());
            player.sendActionBar(MessageUtil.mm("<#f87171>Телепортация отменена из-за урона!"));
            MessageUtil.sendError(player, "Телепортация отменена: вы получили урон.");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancelPending(event.getPlayer().getUniqueId());
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) {
            return List.of();
        }
        String cmd = command.getName().toLowerCase();
        if (cmd.equals("home") || cmd.equals("delhome")) {
            String prefix = args[0].toLowerCase();
            List<String> matches = new ArrayList<>();
            for (String home : homeManager.getHomeNames(player.getUniqueId())) {
                if (home.toLowerCase().startsWith(prefix)) {
                    matches.add(home);
                }
            }
            return matches;
        }
        return List.of();
    }
}
