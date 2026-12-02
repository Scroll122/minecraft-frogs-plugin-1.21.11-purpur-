package com.frogssmp.plugin.mechanics;

import com.frogssmp.plugin.economy.EconomyManager;
import com.frogssmp.plugin.ui.ScoreboardTabManager;
import com.frogssmp.plugin.util.MessageUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.block.data.type.Door;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CustomMechanicsManager implements Listener {

    private static final Set<Material> HARVESTABLE_CROPS = EnumSet.of(
            Material.WHEAT,
            Material.CARROTS,
            Material.POTATOES,
            Material.BEETROOTS,
            Material.NETHER_WART
    );

    private final JavaPlugin plugin;
    private final EconomyManager economyManager;
    private final ScoreboardTabManager scoreboardTabManager;
    private final Map<UUID, Long> lilyCooldowns = new HashMap<>();
    private final Map<UUID, Long> campfireCooldowns = new HashMap<>();

    public CustomMechanicsManager(JavaPlugin plugin, EconomyManager economyManager, ScoreboardTabManager scoreboardTabManager) {
        this.plugin = plugin;
        this.economyManager = economyManager;
        this.scoreboardTabManager = scoreboardTabManager;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLilyPadStep(PlayerMoveEvent event) {
        if (!plugin.getConfig().getBoolean("mechanics.lilypad-boost", true)) {
            return;
        }
        Location to = event.getTo();
        if (to == null || event.getFrom().getBlockX() == to.getBlockX()
                && event.getFrom().getBlockY() == to.getBlockY()
                && event.getFrom().getBlockZ() == to.getBlockZ()) {
            return;
        }

        Player player = event.getPlayer();
        Block feet = to.getBlock();
        Block below = to.clone().subtract(0, 0.2, 0).getBlock();
        if (feet.getType() != Material.LILY_PAD && below.getType() != Material.LILY_PAD) {
            return;
        }

        long now = System.currentTimeMillis();
        Long last = lilyCooldowns.get(player.getUniqueId());
        if (last != null && now - last < 1500L) {
            return;
        }
        lilyCooldowns.put(player.getUniqueId(), now);

        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 45, 0, true, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 45, 1, true, false, true));
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, to.clone().add(0, 0.25, 0), 8, 0.3, 0.1, 0.3, 0.02);
        player.playSound(to, Sound.ENTITY_FROG_LONG_JUMP, 0.6f, 1.15f);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        Player player = event.getPlayer();

        if (plugin.getConfig().getBoolean("mechanics.right-click-harvest", true)
                && HARVESTABLE_CROPS.contains(block.getType())
                && !player.isSneaking()) {
            if (handleCropHarvest(player, block)) {
                event.setCancelled(true);
                return;
            }
        }

        if (plugin.getConfig().getBoolean("mechanics.double-doors", true)
                && Tag.WOODEN_DOORS.isTagged(block.getType())
                && !player.isSneaking()) {
            handleDoubleDoor(block);
            return;
        }

        if (plugin.getConfig().getBoolean("mechanics.campfire-heal", true)
                && (block.getType() == Material.CAMPFIRE || block.getType() == Material.SOUL_CAMPFIRE)
                && player.getInventory().getItemInMainHand().getType().isAir()) {
            handleCampfireHeal(player, block);
        }
    }

    private boolean handleCropHarvest(Player player, Block block) {
        if (!(block.getBlockData() instanceof Ageable ageable)) {
            return false;
        }
        if (ageable.getAge() < ageable.getMaximumAge()) {
            return false;
        }

        ItemStack tool = player.getInventory().getItemInMainHand();
        Collection<ItemStack> drops = block.getDrops(tool, player);
        Material seedMaterial = getSeedMaterial(block.getType());

        boolean seedConsumed = false;
        World world = block.getWorld();
        Location dropLoc = block.getLocation().add(0.5, 0.35, 0.5);

        for (ItemStack drop : drops) {
            if (drop == null || drop.getType().isAir() || drop.getAmount() <= 0) {
                continue;
            }
            if (!seedConsumed && drop.getType() == seedMaterial) {
                seedConsumed = true;
                if (drop.getAmount() > 1) {
                    ItemStack remainder = drop.clone();
                    remainder.setAmount(drop.getAmount() - 1);
                    world.dropItemNaturally(dropLoc, remainder);
                }
            } else {
                world.dropItemNaturally(dropLoc, drop);
            }
        }

        ageable.setAge(0);
        block.setBlockData(ageable, true);
        world.spawnParticle(Particle.HAPPY_VILLAGER, dropLoc, 6, 0.25, 0.2, 0.25, 0.01);
        player.playSound(dropLoc, Sound.ITEM_CROP_PLANT, 0.7f, 1.15f);
        return true;
    }

    private Material getSeedMaterial(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> crop;
        };
    }

    private void handleDoubleDoor(Block clickedBlock) {
        if (!(clickedBlock.getBlockData() instanceof Door door)) {
            return;
        }
        BlockFace partnerOffset = getPartnerDoorOffset(door.getFacing(), door.getHinge());
        if (partnerOffset == null) {
            return;
        }
        Block partnerBlock = clickedBlock.getRelative(partnerOffset);
        if (partnerBlock.getType() != clickedBlock.getType()
                || !(partnerBlock.getBlockData() instanceof Door partnerDoor)) {
            return;
        }
        if (partnerDoor.getHalf() != door.getHalf()
                || partnerDoor.getFacing() != door.getFacing()
                || partnerDoor.getHinge() == door.getHinge()) {
            return;
        }

        boolean newOpenState = !door.isOpen();
        partnerDoor.setOpen(newOpenState);
        partnerBlock.setBlockData(partnerDoor, true);

        Block otherHalf = door.getHalf() == Bisected.Half.BOTTOM
                ? partnerBlock.getRelative(BlockFace.UP)
                : partnerBlock.getRelative(BlockFace.DOWN);
        if (otherHalf.getType() == partnerBlock.getType() && otherHalf.getBlockData() instanceof Door otherDoor) {
            otherDoor.setOpen(newOpenState);
            otherHalf.setBlockData(otherDoor, true);
        }
    }

    private BlockFace getPartnerDoorOffset(BlockFace facing, Door.Hinge hinge) {
        return switch (facing) {
            case NORTH -> hinge == Door.Hinge.LEFT ? BlockFace.EAST : BlockFace.WEST;
            case SOUTH -> hinge == Door.Hinge.LEFT ? BlockFace.WEST : BlockFace.EAST;
            case EAST -> hinge == Door.Hinge.LEFT ? BlockFace.SOUTH : BlockFace.NORTH;
            case WEST -> hinge == Door.Hinge.LEFT ? BlockFace.NORTH : BlockFace.SOUTH;
            default -> null;
        };
    }

    private void handleCampfireHeal(Player player, Block block) {
        if (!(block.getBlockData() instanceof Campfire campfire) || !campfire.isLit()) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = campfireCooldowns.get(player.getUniqueId());
        if (last != null && now - last < 30_000L) {
            long wait = (30_000L - (now - last) + 999L) / 1000L;
            player.sendActionBar(MessageUtil.mm("<#86efac>Костёр восстанавливает силы — подождите <#dcfce7>" + wait + " сек."));
            return;
        }
        campfireCooldowns.put(player.getUniqueId(), now);
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 120, 0, true, false, true));
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, block.getLocation().add(0.5, 0.8, 0.5), 10, 0.3, 0.3, 0.3, 0.02);
        player.playSound(block.getLocation(), Sound.BLOCK_CAMPFIRE_CRACKLE, 0.9f, 1.1f);
        player.sendActionBar(MessageUtil.mm("<#4ade80>Вы согрелись у костра! <#a3e635>(+Регенерация)"));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOreBreak(BlockBreakEvent event) {
        if (!plugin.getConfig().getBoolean("mechanics.ore-rewards", true)) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.containsEnchantment(Enchantment.SILK_TOUCH)) {
            return;
        }

        double reward = switch (event.getBlock().getType()) {
            case DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE -> 15.0;
            case EMERALD_ORE, DEEPSLATE_EMERALD_ORE -> 20.0;
            default -> 0.0;
        };
        if (reward <= 0.0) {
            return;
        }

        economyManager.deposit(player.getUniqueId(), reward);
        scoreboardTabManager.updatePlayer(player);
        player.sendActionBar(MessageUtil.mm("<#4ade80>+ " + MessageUtil.formatMoney(reward) + "$ <#86efac>за добычу ценной руды"));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        if (!plugin.getConfig().getBoolean("mechanics.mob-rewards", true)) {
            return;
        }
        LivingEntity entity = event.getEntity();
        Player killer = entity.getKiller();
        if (killer == null) {
            return;
        }

        double reward = getMobReward(entity);
        if (reward <= 0.0) {
            return;
        }

        economyManager.deposit(killer.getUniqueId(), reward);
        scoreboardTabManager.updatePlayer(killer);
        killer.sendActionBar(MessageUtil.mm("<#a3e635>+ " + MessageUtil.formatMoney(reward) + "$ <#86efac>за победу над врагом"));
    }

    private double getMobReward(LivingEntity entity) {
        EntityType type = entity.getType();
        if (type == EntityType.ENDER_DRAGON || type == EntityType.WITHER) {
            return 100.0;
        }
        if (type == EntityType.WARDEN || type == EntityType.ELDER_GUARDIAN) {
            return 45.0;
        }
        if (type == EntityType.BLAZE || type == EntityType.WITHER_SKELETON || type == EntityType.ENDERMAN) {
            return 10.0;
        }
        if (entity instanceof Monster) {
            return 4.0;
        }
        return 0.0;
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!plugin.getConfig().getBoolean("mechanics.death-coords", true)) {
            return;
        }
        Player player = event.getPlayer();
        Location loc = player.getLocation();
        String worldName = switch (loc.getWorld().getEnvironment()) {
            case NORMAL -> "Обычный мир";
            case NETHER -> "Незер";
            case THE_END -> "Энд";
            default -> loc.getWorld().getName();
        };
        MessageUtil.send(player, "<#86efac>Вы погибли в мире <#dcfce7>" + worldName +
                " <#86efac>на координатах <#a3e635>X: " + loc.getBlockX() +
                ", Y: " + loc.getBlockY() + ", Z: " + loc.getBlockZ() + "<#86efac>.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAsyncChat(AsyncChatEvent event) {
        if (!plugin.getConfig().getBoolean("mechanics.chat-mentions", true)) {
            return;
        }
        String plain = PlainTextComponentSerializer.plainText().serialize(event.message()).toLowerCase();
        Player sender = event.getPlayer();

        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!online.equals(sender) && plain.contains(online.getName().toLowerCase())) {
                    MessageUtil.playNotify(online);
                }
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        lilyCooldowns.remove(uuid);
        campfireCooldowns.remove(uuid);
    }
}
