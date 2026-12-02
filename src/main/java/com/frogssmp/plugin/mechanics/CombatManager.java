package com.frogssmp.plugin.mechanics;

import com.frogssmp.plugin.util.MessageUtil;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CombatManager implements Listener {

    private final JavaPlugin plugin;
    private final Map<UUID, Long> combatUntil = new HashMap<>();

    public CombatManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    private long getTagDurationMs() {
        return Math.max(0L, plugin.getConfig().getLong("combat.pvp-tag-seconds", 15L)) * 1000L;
    }

    public boolean isInCombat(Player player) {
        if (player.isOp() || player.hasPermission("frogssmp.admin")) {
            return false;
        }
        Long until = combatUntil.get(player.getUniqueId());
        if (until == null) {
            return false;
        }
        if (System.currentTimeMillis() >= until) {
            combatUntil.remove(player.getUniqueId());
            return false;
        }
        return true;
    }

    public long getRemainingSeconds(Player player) {
        Long until = combatUntil.get(player.getUniqueId());
        if (until == null) {
            return 0L;
        }
        long diff = until - System.currentTimeMillis();
        return diff <= 0 ? 0L : (diff + 999L) / 1000L;
    }

    public void tag(Player player) {
        long duration = getTagDurationMs();
        if (duration <= 0) {
            return;
        }
        boolean wasInCombat = isInCombat(player);
        combatUntil.put(player.getUniqueId(), System.currentTimeMillis() + duration);
        if (!wasInCombat && !player.isOp() && !player.hasPermission("frogssmp.admin")) {
            MessageUtil.send(player, "<#f87171>Вы вступили в PvP-бой! Телепортация заблокирована на <#dcfce7>" +
                    (duration / 1000L) + " сек.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPvpDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }

        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        tag(victim);
        tag(attacker);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        combatUntil.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        combatUntil.remove(event.getPlayer().getUniqueId());
    }
}
