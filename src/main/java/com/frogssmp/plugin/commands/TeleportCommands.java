package com.frogssmp.plugin.commands;

import com.frogssmp.plugin.home.HomeManager;
import com.frogssmp.plugin.mechanics.CombatManager;
import com.frogssmp.plugin.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

public final class TeleportCommands implements CommandExecutor, TabCompleter {

    private static final Set<Material> UNSAFE_BLOCKS = EnumSet.of(
            Material.LAVA, Material.WATER, Material.MAGMA_BLOCK, Material.CACTUS,
            Material.FIRE, Material.SOUL_FIRE, Material.SWEET_BERRY_BUSH,
            Material.POWDER_SNOW, Material.CAMPFIRE, Material.SOUL_CAMPFIRE,
            Material.POINTED_DRIPSTONE, Material.VOID_AIR
    );

    private final JavaPlugin plugin;
    private final HomeManager homeManager;
    private final CombatManager combatManager;
    private final Map<UUID, Long> rtpCooldowns = new HashMap<>();
    private final Set<UUID> rtpSearching = new HashSet<>();
    private final Map<UUID, LinkedHashMap<UUID, Long>> tpaRequests = new HashMap<>();
    private final Map<String, Long> tpaPairCooldown = new HashMap<>();

    public TeleportCommands(JavaPlugin plugin, HomeManager homeManager, CombatManager combatManager) {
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

        return switch (command.getName().toLowerCase()) {
            case "rtp" -> handleRtp(player);
            case "tpa" -> handleTpa(player, args);
            case "tpaccept" -> handleTpAccept(player, args);
            case "tpdeny" -> handleTpDeny(player, args);
            case "spawn" -> handleSpawn(player);
            case "setspawn" -> handleSetSpawn(player);
            default -> false;
        };
    }

    private boolean handleRtp(Player player) {
        if (player.isDead()) {
            MessageUtil.sendError(player, "Нельзя использовать /rtp после смерти.");
            return true;
        }
        if (combatManager.isInCombat(player)) {
            MessageUtil.sendError(player, "Вы в PvP-бою! Подождите <#dcfce7>" +
                    combatManager.getRemainingSeconds(player) + " сек.");
            return true;
        }
        UUID uuid = player.getUniqueId();
        if (rtpSearching.contains(uuid)) {
            MessageUtil.sendError(player, "Поиск безопасной точки уже выполняется, подождите...");
            return true;
        }

        int cooldownSec = plugin.getConfig().getInt("rtp.cooldown-seconds", 60);
        boolean bypass = player.isOp() || player.hasPermission("frogssmp.admin");
        if (!bypass && rtpCooldowns.containsKey(uuid)) {
            long elapsed = (System.currentTimeMillis() - rtpCooldowns.get(uuid)) / 1000L;
            long remaining = cooldownSec - elapsed;
            if (remaining > 0) {
                MessageUtil.sendError(player, "Подождите ещё <#dcfce7>" + remaining + " сек. <#f87171>перед следующим /rtp.");
                return true;
            }
        }

        World overworld = getOverworld(player);
        if (overworld == null) {
            MessageUtil.sendError(player, "Основной мир недоступен.");
            return true;
        }

        int borderHalf = Math.max(64, (int) (overworld.getWorldBorder().getSize() / 2.0) - 16);
        int configMin = plugin.getConfig().getInt("rtp.min-radius", 250);
        int configMax = plugin.getConfig().getInt("rtp.max-radius", 3500);
        int maxRadius = Math.min(configMax, borderHalf);
        int minRadius = Math.min(configMin, Math.max(16, maxRadius / 2));

        Location borderCenter = overworld.getWorldBorder().getCenter();
        rtpSearching.add(uuid);
        MessageUtil.send(player, "<#86efac>Ищем безопасную точку для телепортации...");
        MessageUtil.playClick(player);

        findSafeLocationAsync(overworld, borderCenter, minRadius, maxRadius, 16).thenAccept(location -> {
            rtpSearching.remove(uuid);
            if (!player.isOnline() || player.isDead() || combatManager.isInCombat(player)) {
                return;
            }
            if (location == null) {
                MessageUtil.sendError(player, "Не удалось найти безопасную точку. Попробуйте ещё раз!");
                return;
            }
            rtpCooldowns.put(uuid, System.currentTimeMillis());
            if (player.isInsideVehicle()) {
                player.leaveVehicle();
            }
            player.setFallDistance(0.0f);
            player.teleportAsync(location).thenAccept(success -> {
                if (success) {
                    player.setFallDistance(0.0f);
                    player.setNoDamageTicks(60);
                    player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60, 4, true, false, false));
                    overworld.spawnParticle(Particle.HAPPY_VILLAGER, location.clone().add(0, 1.0, 0), 16, 0.5, 0.5, 0.5, 0.03);
                    MessageUtil.send(player, "<#86efac>Вы телепортировались на <#dcfce7>X: " +
                            location.getBlockX() + ", Y: " + location.getBlockY() + ", Z: " + location.getBlockZ());
                    MessageUtil.playTeleport(player);
                } else {
                    MessageUtil.sendError(player, "Ошибка при телепортации.");
                }
            });
        });
        return true;
    }

    private World getOverworld(Player player) {
        if (player.getWorld().getEnvironment() == World.Environment.NORMAL) {
            return player.getWorld();
        }
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() == World.Environment.NORMAL) {
                return w;
            }
        }
        return null;
    }

    private CompletableFuture<Location> findSafeLocationAsync(World world, Location center,
                                                            int minRadius, int maxRadius, int attemptsLeft) {
        if (attemptsLeft <= 0) {
            return CompletableFuture.completedFuture(null);
        }

        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble() * Math.PI * 2.0;
        double distance = minRadius + random.nextDouble() * Math.max(1, maxRadius - minRadius);
        int x = center.getBlockX() + (int) Math.round(Math.cos(angle) * distance);
        int z = center.getBlockZ() + (int) Math.round(Math.sin(angle) * distance);

        return world.getChunkAtAsync(x >> 4, z >> 4, true).thenCompose(chunk -> {
            int y = world.getHighestBlockYAt(x, z);
            int minY = world.getMinHeight() + 2;

            while (y > minY) {
                Block block = world.getBlockAt(x, y, z);
                if (block.isPassable() && !block.isLiquid() && !UNSAFE_BLOCKS.contains(block.getType())) {
                    y--;
                } else {
                    break;
                }
            }

            if (y <= minY || y >= world.getMaxHeight() - 3) {
                return findSafeLocationAsync(world, center, minRadius, maxRadius, attemptsLeft - 1);
            }

            Block ground = world.getBlockAt(x, y, z);
            Block feet = world.getBlockAt(x, y + 1, z);
            Block head = world.getBlockAt(x, y + 2, z);

            if (!isSafeSpot(ground, feet, head)) {
                return findSafeLocationAsync(world, center, minRadius, maxRadius, attemptsLeft - 1);
            }

            Location safeLoc = new Location(world, x + 0.5, y + 1.0, z + 0.5,
                    random.nextFloat() * 360.0f, 0.0f);
            if (!world.getWorldBorder().isInside(safeLoc)) {
                return findSafeLocationAsync(world, center, minRadius, maxRadius, attemptsLeft - 1);
            }
            return CompletableFuture.completedFuture(safeLoc);
        });
    }

    private boolean isSafeSpot(Block ground, Block feet, Block head) {
        Material groundType = ground.getType();
        if (!groundType.isSolid() || UNSAFE_BLOCKS.contains(groundType)) {
            return false;
        }
        if (feet.isLiquid() || head.isLiquid()) {
            return false;
        }
        if (!feet.isPassable() || !head.isPassable()) {
            return false;
        }
        return !UNSAFE_BLOCKS.contains(feet.getType()) && !UNSAFE_BLOCKS.contains(head.getType());
    }

    private boolean handleTpa(Player sender, String[] args) {
        if (combatManager.isInCombat(sender)) {
            MessageUtil.sendError(sender, "Вы в PvP-бою! Подождите <#dcfce7>" +
                    combatManager.getRemainingSeconds(sender) + " сек.");
            return true;
        }
        if (args.length < 1) {
            MessageUtil.sendError(sender, "Использование: <#dcfce7>/tpa <игрок>");
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || !target.isOnline()) {
            MessageUtil.sendError(sender, "Игрок <#dcfce7>" + MessageUtil.escape(args[0]) + " <#f87171>не в сети.");
            return true;
        }
        if (target.getUniqueId().equals(sender.getUniqueId())) {
            MessageUtil.sendError(sender, "Нельзя отправить запрос самому себе!");
            return true;
        }

        String pairKey = sender.getUniqueId() + ":" + target.getUniqueId();
        long now = System.currentTimeMillis();
        Long lastSent = tpaPairCooldown.get(pairKey);
        if (lastSent != null && now - lastSent < 10_000L) {
            long wait = (10_000L - (now - lastSent) + 999L) / 1000L;
            MessageUtil.sendError(sender, "Подождите <#dcfce7>" + wait + " сек. <#f87171>перед повторным запросом этому игроку.");
            return true;
        }
        tpaPairCooldown.put(pairKey, now);

        LinkedHashMap<UUID, Long> targetQueue = tpaRequests.computeIfAbsent(target.getUniqueId(), k -> new LinkedHashMap<>());
        cleanExpired(targetQueue);
        targetQueue.remove(sender.getUniqueId());
        targetQueue.put(sender.getUniqueId(), now);

        String senderEscaped = MessageUtil.escape(sender.getName());
        MessageUtil.sendSuccess(sender, "Запрос на телепортацию отправлен игроку <#dcfce7>" + MessageUtil.escape(target.getName()) + "<#86efac>.");

        MessageUtil.send(target, "<#86efac>Игрок <#dcfce7><bold>" + senderEscaped + "</bold> <#86efac>хочет телепортироваться к вам.");
        target.sendMessage(MessageUtil.mm(
                "  <click:run_command:'/tpaccept " + senderEscaped + "'>" +
                "<hover:show_text:'<#4ade80>Нажмите, чтобы принять запрос'>" +
                "<#22c55e><bold>[Принять]</bold></hover></click>" +
                "   " +
                "<click:run_command:'/tpdeny " + senderEscaped + "'>" +
                "<hover:show_text:'<#f87171>Нажмите, чтобы отклонить запрос'>" +
                "<#ef4444><bold>[Отклонить]</bold></hover></click>"
        ));
        MessageUtil.playNotify(target);
        return true;
    }

    private boolean handleTpAccept(Player target, String[] args) {
        if (target.isDead()) {
            MessageUtil.sendError(target, "Нельзя принять запрос после смерти.");
            return true;
        }
        if (combatManager.isInCombat(target)) {
            MessageUtil.sendError(target, "Нельзя принимать телепортацию в PvP-бою!");
            return true;
        }

        UUID requesterUuid = popRequest(target, args.length > 0 ? args[0] : null);
        if (requesterUuid == null) {
            MessageUtil.sendError(target, "У вас нет активных запросов на телепортацию.");
            return true;
        }

        Player requester = Bukkit.getPlayer(requesterUuid);
        if (requester == null || !requester.isOnline()) {
            MessageUtil.sendError(target, "Игрок вышел из игры.");
            return true;
        }
        if (requester.isDead()) {
            MessageUtil.sendError(target, "Игрок сейчас мёртв и не может телепортироваться.");
            return true;
        }
        if (combatManager.isInCombat(requester)) {
            MessageUtil.sendError(target, "Игрок <#dcfce7>" + MessageUtil.escape(requester.getName()) + " <#f87171>сейчас в PvP-бою.");
            MessageUtil.sendError(requester, "Телепортация отменена: вы вступили в PvP-бой.");
            return true;
        }

        MessageUtil.sendSuccess(target, "Вы приняли запрос от игрока <#dcfce7>" + MessageUtil.escape(requester.getName()) + "<#86efac>.");
        MessageUtil.send(requester, "<#86efac>Игрок <#dcfce7>" + MessageUtil.escape(target.getName()) + " <#86efac>принял ваш запрос!");
        if (requester.isInsideVehicle()) {
            requester.leaveVehicle();
        }
        requester.setFallDistance(0.0f);
        Location dest = target.getLocation().clone();
        requester.teleportAsync(dest).thenAccept(ok -> {
            if (ok) {
                requester.setFallDistance(0.0f);
                requester.setNoDamageTicks(40);
                dest.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, dest.clone().add(0, 1.0, 0), 14, 0.4, 0.5, 0.4, 0.03);
                MessageUtil.playTeleport(requester);
            } else {
                MessageUtil.sendError(requester, "Не удалось выполнить телепортацию.");
            }
        });
        return true;
    }

    private boolean handleTpDeny(Player target, String[] args) {
        UUID requesterUuid = popRequest(target, args.length > 0 ? args[0] : null);
        if (requesterUuid == null) {
            MessageUtil.sendError(target, "У вас нет активных запросов на телепортацию.");
            return true;
        }

        Player requester = Bukkit.getPlayer(requesterUuid);
        if (requester != null && requester.isOnline()) {
            MessageUtil.sendError(requester, "Игрок <#dcfce7>" + MessageUtil.escape(target.getName()) + " <#f87171>отклонил ваш запрос.");
        }
        MessageUtil.send(target, "<#86efac>Запрос на телепортацию отклонён.");
        MessageUtil.playClick(target);
        return true;
    }

    private UUID popRequest(Player target, String requesterName) {
        LinkedHashMap<UUID, Long> queue = tpaRequests.get(target.getUniqueId());
        if (queue == null || queue.isEmpty()) {
            return null;
        }
        cleanExpired(queue);
        if (queue.isEmpty()) {
            return null;
        }

        if (requesterName != null) {
            Player exact = Bukkit.getPlayerExact(requesterName);
            if (exact != null && queue.remove(exact.getUniqueId()) != null) {
                return exact.getUniqueId();
            }
            for (UUID id : new ArrayList<>(queue.keySet())) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && p.getName().equalsIgnoreCase(requesterName)) {
                    queue.remove(id);
                    return id;
                }
            }
            return null;
        }

        UUID last = null;
        for (UUID id : queue.keySet()) {
            last = id;
        }
        if (last != null) {
            queue.remove(last);
        }
        return last;
    }

    private void cleanExpired(LinkedHashMap<UUID, Long> queue) {
        long expireMs = plugin.getConfig().getLong("tpa.expire-seconds", 60L) * 1000L;
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> it = queue.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue() > expireMs) {
                it.remove();
            }
        }
    }

    private boolean handleSpawn(Player player) {
        if (player.isDead()) {
            MessageUtil.sendError(player, "Нельзя телепортироваться после смерти.");
            return true;
        }
        if (combatManager.isInCombat(player)) {
            MessageUtil.sendError(player, "Вы в PvP-бою! Подождите <#dcfce7>" +
                    combatManager.getRemainingSeconds(player) + " сек.");
            return true;
        }
        Location spawn = homeManager.getSpawn();
        if (spawn == null || spawn.getWorld() == null) {
            MessageUtil.sendError(player, "Точка спавна ещё не настроена.");
            return true;
        }
        spawn.getWorld().getChunkAtAsync(spawn.getBlockX() >> 4, spawn.getBlockZ() >> 4).thenAccept(chunk -> {
            if (!player.isOnline() || player.isDead()) {
                return;
            }
            if (player.isInsideVehicle()) {
                player.leaveVehicle();
            }
            player.setFallDistance(0.0f);
            player.teleportAsync(spawn).thenAccept(ok -> {
                if (ok) {
                    player.setFallDistance(0.0f);
                    player.setNoDamageTicks(40);
                    spawn.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, spawn.clone().add(0, 1.0, 0), 12, 0.4, 0.4, 0.4, 0.02);
                    MessageUtil.send(player, "<#86efac>Вы телепортировались на <#a3e635>спавн<#86efac>!");
                    MessageUtil.playTeleport(player);
                } else {
                    MessageUtil.sendError(player, "Не удалось телепортироваться на спавн.");
                }
            });
        });
        return true;
    }

    private boolean handleSetSpawn(Player player) {
        if (!player.isOp() && !player.hasPermission("frogssmp.admin")) {
            MessageUtil.sendError(player, "У вас нет прав для установки спавна.");
            return true;
        }
        homeManager.setSpawn(player.getLocation());
        MessageUtil.sendSuccess(player, "Точка спавна сервера успешно установлена!");
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String cmd = command.getName().toLowerCase();
        String prefix = args[0].toLowerCase();
        List<String> result = new ArrayList<>();

        if (cmd.equals("tpa")) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.equals(sender) && p.getName().toLowerCase().startsWith(prefix)) {
                    result.add(p.getName());
                }
            }
        } else if ((cmd.equals("tpaccept") || cmd.equals("tpdeny")) && sender instanceof Player target) {
            LinkedHashMap<UUID, Long> queue = tpaRequests.get(target.getUniqueId());
            if (queue != null) {
                cleanExpired(queue);
                for (UUID id : queue.keySet()) {
                    Player req = Bukkit.getPlayer(id);
                    if (req != null && req.getName().toLowerCase().startsWith(prefix)) {
                        result.add(req.getName());
                    }
                }
            }
        }
        return result;
    }
}
