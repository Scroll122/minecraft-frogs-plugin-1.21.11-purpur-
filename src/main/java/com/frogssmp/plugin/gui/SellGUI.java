package com.frogssmp.plugin.gui;

import com.frogssmp.plugin.economy.EconomyManager;
import com.frogssmp.plugin.ui.ScoreboardTabManager;
import com.frogssmp.plugin.util.MessageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class SellGUI implements CommandExecutor, TabCompleter, Listener {

    public static final class SellHolder implements InventoryHolder {
        private Inventory inventory;
        private boolean processed = false;

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        public boolean isProcessed() {
            return processed;
        }

        public void setProcessed(boolean processed) {
            this.processed = processed;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    private final JavaPlugin plugin;
    private final EconomyManager economyManager;
    private final ScoreboardTabManager scoreboardTabManager;
    private final Map<Material, Double> sellPrices = new EnumMap<>(Material.class);

    public SellGUI(JavaPlugin plugin, EconomyManager economyManager, ScoreboardTabManager scoreboardTabManager) {
        this.plugin = plugin;
        this.economyManager = economyManager;
        this.scoreboardTabManager = scoreboardTabManager;
        loadPrices();
    }

    private void loadPrices() {
        sellPrices.clear();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("sell-prices");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                Material mat = Material.matchMaterial(key);
                double price = section.getDouble(key, 0.0);
                if (mat != null && price > 0) {
                    sellPrices.put(mat, price);
                }
            }
        }
        if (sellPrices.isEmpty()) {
            sellPrices.put(Material.COBBLESTONE, 1.5);
            sellPrices.put(Material.IRON_INGOT, 18.0);
            sellPrices.put(Material.GOLD_INGOT, 28.0);
            sellPrices.put(Material.EMERALD, 45.0);
            sellPrices.put(Material.DIAMOND, 120.0);
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.sendError(sender, "Команда доступна только игрокам.");
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("hand")) {
            return handleSellHand(player);
        }

        openSellGui(player);
        MessageUtil.playClick(player);
        return true;
    }

    private boolean handleSellHand(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir() || hand.getAmount() <= 0) {
            MessageUtil.sendError(player, "Возьмите предмет в основную руку!");
            return true;
        }

        Double unitPrice = sellPrices.get(hand.getType());
        if (unitPrice == null || unitPrice <= 0) {
            MessageUtil.sendError(player, "Скупщик не покупает этот предмет.");
            return true;
        }

        int amount = hand.getAmount();
        double total = EconomyManager.round(unitPrice * amount);
        player.getInventory().setItemInMainHand(null);
        economyManager.deposit(player.getUniqueId(), total);
        scoreboardTabManager.updateAll();

        MessageUtil.sendSuccess(player, "Продано <#dcfce7>" + amount + " шт. <#86efac>за <#a3e635><bold>" +
                MessageUtil.formatMoney(total) + "$</bold><#86efac>!");
        return true;
    }

    public void openSellGui(Player player) {
        SellHolder holder = new SellHolder();
        Inventory inv = Bukkit.createInventory(
                holder,
                54,
                MessageUtil.mm("<gradient:#16a34a:#a3e635><bold>Скупщик FrogsSMP</bold></gradient>")
        );
        holder.setInventory(inv);

        ItemStack filler = createItem(Material.GREEN_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 45; slot < 54; slot++) {
            inv.setItem(slot, filler);
        }

        inv.setItem(46, createItem(
                Material.BOOK,
                "<#4ade80><bold>Как продать предметы?</bold>",
                List.of(
                        "<#86efac>1. Положите ресурсы в верхние слоты.",
                        "<#86efac>2. Нажмите <#a3e635>«Продать всё» <#86efac>или закройте меню.",
                        "<#86efac>Неподходящие предметы вернутся к вам!",
                        "",
                        "<#4ade80>Совет: <#dcfce7>/sell hand <#86efac>продаёт предмет из руки."
                )
        ));

        inv.setItem(49, createItem(
                Material.EMERALD_BLOCK,
                "<#22c55e><bold>✔ Продать всё</bold>",
                List.of("<#86efac>Продать все подходящие предметы", "<#86efac>и получить деньги на баланс.")
        ));

        inv.setItem(52, createItem(
                Material.BARRIER,
                "<#f87171><bold>✖ Отмена</bold>",
                List.of("<#fca5a5>Вернуть все предметы и закрыть меню")
        ));

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof SellHolder holder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            event.setCancelled(true);
            return;
        }
        if (event.getClickedInventory() == null) {
            return;
        }

        Inventory top = event.getView().getTopInventory();
        if (event.getClickedInventory().equals(top)) {
            int slot = event.getSlot();
            if (slot >= 45 && slot < 54) {
                event.setCancelled(true);
                if (slot == 49 && !holder.isProcessed()) {
                    holder.setProcessed(true);
                    processSale(player, top);
                    player.closeInventory();
                } else if (slot == 52 && !holder.isProcessed()) {
                    holder.setProcessed(true);
                    returnAllItems(player, top);
                    MessageUtil.playClick(player);
                    player.closeInventory();
                }
            }
            return;
        }

        if (event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) {
                return;
            }
            moveToTopArea(clicked, top);
            if (clicked.getAmount() <= 0) {
                event.setCurrentItem(null);
            }
        }
    }

    private void moveToTopArea(ItemStack source, Inventory top) {
        int maxStack = source.getMaxStackSize();
        for (int slot = 0; slot < 45 && source.getAmount() > 0; slot++) {
            ItemStack existing = top.getItem(slot);
            if (existing != null && existing.isSimilar(source) && existing.getAmount() < maxStack) {
                int space = maxStack - existing.getAmount();
                int toMove = Math.min(space, source.getAmount());
                existing.setAmount(existing.getAmount() + toMove);
                source.setAmount(source.getAmount() - toMove);
            }
        }
        for (int slot = 0; slot < 45 && source.getAmount() > 0; slot++) {
            ItemStack existing = top.getItem(slot);
            if (existing == null || existing.getType().isAir()) {
                top.setItem(slot, source.clone());
                source.setAmount(0);
                break;
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof SellHolder)) {
            return;
        }
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot >= 45 && rawSlot < 54) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof SellHolder holder)) {
            return;
        }
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        if (holder.isProcessed()) {
            return;
        }
        holder.setProcessed(true);
        processSale(player, event.getInventory());
    }

    private void processSale(Player player, Inventory inv) {
        double totalMoney = 0.0;
        int soldItemsCount = 0;
        List<ItemStack> unsellable = new ArrayList<>();

        for (int slot = 0; slot < 45; slot++) {
            ItemStack item = inv.getItem(slot);
            if (item == null || item.getType().isAir()) {
                continue;
            }
            inv.setItem(slot, null);

            Double unitPrice = sellPrices.get(item.getType());
            if (unitPrice != null && unitPrice > 0) {
                totalMoney += unitPrice * item.getAmount();
                soldItemsCount += item.getAmount();
            } else {
                unsellable.add(item);
            }
        }

        for (ItemStack item : unsellable) {
            giveOrDrop(player, item);
        }

        totalMoney = EconomyManager.round(totalMoney);
        if (totalMoney > 0) {
            economyManager.deposit(player.getUniqueId(), totalMoney);
            scoreboardTabManager.updateAll();
            MessageUtil.sendSuccess(player, "Продано предметов: <#dcfce7>" + soldItemsCount + " шт. <#86efac>на сумму <#a3e635><bold>" +
                    MessageUtil.formatMoney(totalMoney) + "$</bold><#86efac>!");
        } else if (!unsellable.isEmpty()) {
            MessageUtil.sendError(player, "Скупщик не покупает положенные предметы — они возвращены в инвентарь.");
        }
    }

    private void returnAllItems(Player player, Inventory inv) {
        for (int slot = 0; slot < 45; slot++) {
            ItemStack item = inv.getItem(slot);
            if (item != null && !item.getType().isAir()) {
                inv.setItem(slot, null);
                giveOrDrop(player, item);
            }
        }
    }

    private void giveOrDrop(Player player, ItemStack item) {
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack drop : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }
    }

    private ItemStack createItem(Material material, String name, List<String> loreLines) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(MessageUtil.noItalic(name));
            if (!loreLines.isEmpty()) {
                List<Component> lore = new ArrayList<>();
                for (String line : loreLines) {
                    lore.add(line.isEmpty() ? Component.empty() : MessageUtil.noItalic(line));
                }
                meta.lore(lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1 && "hand".startsWith(args[0].toLowerCase())) {
            return List.of("hand");
        }
        return List.of();
    }
}
