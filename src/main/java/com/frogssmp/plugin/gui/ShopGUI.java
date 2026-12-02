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
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ShopGUI implements CommandExecutor, Listener {

    public enum Category {
        BLOCKS("Блоки"),
        FOOD("Еда"),
        ORES("Руды"),
        TOOLS_RARE("Инструменты и Редкое");

        private final String title;

        Category(String title) {
            this.title = title;
        }

        public String getTitle() {
            return title;
        }
    }

    public record ShopItem(Material material, String displayName, int amount, double price) {
    }

    public static final class ShopMainHolder implements InventoryHolder {
        private Inventory inventory;

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    public static final class ShopCategoryHolder implements InventoryHolder {
        private final Category category;
        private final Map<Integer, ShopItem> slotItems = new HashMap<>();
        private Inventory inventory;

        public ShopCategoryHolder(Category category) {
            this.category = category;
        }

        public Category getCategory() {
            return category;
        }

        public Map<Integer, ShopItem> getSlotItems() {
            return slotItems;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    private final EconomyManager economyManager;
    private final ScoreboardTabManager scoreboardTabManager;
    private final Map<Category, List<ShopItem>> catalog = new EnumMap<>(Category.class);

    public ShopGUI(EconomyManager economyManager, ScoreboardTabManager scoreboardTabManager) {
        this.economyManager = economyManager;
        this.scoreboardTabManager = scoreboardTabManager;
        initCatalog();
    }

    private void initCatalog() {
        catalog.put(Category.BLOCKS, List.of(
                new ShopItem(Material.OAK_LOG, "Дубовое бревно", 16, 90.0),
                new ShopItem(Material.SPRUCE_LOG, "Еловое бревно", 16, 90.0),
                new ShopItem(Material.BIRCH_LOG, "Берёзовое бревно", 16, 90.0),
                new ShopItem(Material.STONE, "Камень", 32, 90.0),
                new ShopItem(Material.DEEPSLATE_BRICKS, "Глубинные кирпичи", 32, 110.0),
                new ShopItem(Material.GLASS, "Стекло", 16, 120.0),
                new ShopItem(Material.BRICKS, "Кирпичи", 16, 140.0),
                new ShopItem(Material.QUARTZ_BLOCK, "Кварцевый блок", 16, 220.0),
                new ShopItem(Material.GLOWSTONE, "Светокамень", 8, 180.0),
                new ShopItem(Material.SEA_LANTERN, "Морской фонарь", 4, 260.0),
                new ShopItem(Material.OBSIDIAN, "Обсидиан", 4, 350.0),
                new ShopItem(Material.ENDER_CHEST, "Эндер-сундук", 1, 650.0),
                new ShopItem(Material.SHULKER_BOX, "Шалкеровый ящик", 1, 1800.0)
        ));

        catalog.put(Category.FOOD, List.of(
                new ShopItem(Material.BREAD, "Хлеб", 16, 90.0),
                new ShopItem(Material.BAKED_POTATO, "Печёный картофель", 16, 95.0),
                new ShopItem(Material.PUMPKIN_PIE, "Тыквенный пирог", 8, 110.0),
                new ShopItem(Material.COOKED_PORKCHOP, "Жареная свинина", 16, 150.0),
                new ShopItem(Material.COOKED_BEEF, "Жареная говядина", 16, 160.0),
                new ShopItem(Material.CAKE, "Торт", 1, 180.0),
                new ShopItem(Material.GOLDEN_CARROT, "Золотая морковь", 8, 240.0),
                new ShopItem(Material.GOLDEN_APPLE, "Золотое яблоко", 1, 450.0)
        ));

        catalog.put(Category.ORES, List.of(
                new ShopItem(Material.COAL, "Уголь", 16, 90.0),
                new ShopItem(Material.COPPER_INGOT, "Медный слиток", 16, 110.0),
                new ShopItem(Material.REDSTONE, "Красная пыль", 16, 120.0),
                new ShopItem(Material.LAPIS_LAZULI, "Лазурит", 16, 130.0),
                new ShopItem(Material.QUARTZ, "Кварц Незера", 16, 150.0),
                new ShopItem(Material.IRON_INGOT, "Железный слиток", 8, 180.0),
                new ShopItem(Material.GOLD_INGOT, "Золотой слиток", 8, 260.0),
                new ShopItem(Material.EMERALD, "Изумруд", 4, 320.0),
                new ShopItem(Material.DIAMOND, "Алмаз", 1, 450.0),
                new ShopItem(Material.NETHERITE_SCRAP, "Незеритовый лом", 1, 1500.0)
        ));

        catalog.put(Category.TOOLS_RARE, List.of(
                new ShopItem(Material.IRON_SWORD, "Железный меч", 1, 150.0),
                new ShopItem(Material.IRON_PICKAXE, "Железная кирка", 1, 180.0),
                new ShopItem(Material.BLAZE_ROD, "Огненный стержень", 4, 220.0),
                new ShopItem(Material.ENDER_PEARL, "Жемчуг Края", 4, 240.0),
                new ShopItem(Material.NAME_TAG, "Бирка", 1, 250.0),
                new ShopItem(Material.SADDLE, "Седло", 1, 350.0),
                new ShopItem(Material.DIAMOND_SWORD, "Алмазный меч", 1, 650.0),
                new ShopItem(Material.DIAMOND_AXE, "Алмазный топор", 1, 700.0),
                new ShopItem(Material.DIAMOND_PICKAXE, "Алмазная кирка", 1, 750.0),
                new ShopItem(Material.NETHERITE_INGOT, "Незеритовый слиток", 1, 2800.0),
                new ShopItem(Material.TOTEM_OF_UNDYING, "Тотем бессмертия", 1, 3500.0),
                new ShopItem(Material.ELYTRA, "Элитры", 1, 9500.0)
        ));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.sendError(sender, "Команда доступна только игрокам.");
            return true;
        }
        openMainMenu(player);
        MessageUtil.playClick(player);
        return true;
    }

    public void openMainMenu(Player player) {
        ShopMainHolder holder = new ShopMainHolder();
        Inventory inv = Bukkit.createInventory(
                holder,
                27,
                MessageUtil.mm("<gradient:#16a34a:#a3e635><bold>Магазин FrogsSMP</bold></gradient>")
        );
        holder.setInventory(inv);

        ItemStack darkFiller = createGuiItem(Material.GREEN_STAINED_GLASS_PANE, " ", List.of());
        ItemStack lightFiller = createGuiItem(Material.LIME_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, (i % 2 == 0) ? darkFiller : lightFiller);
        }

        inv.setItem(10, createGuiItem(
                Material.GRASS_BLOCK,
                "<#4ade80><bold>Блоки</bold>",
                List.of("<#86efac>Строительные и декоративные блоки", "", "<#a3e635>▶ Нажмите, чтобы открыть")
        ));
        inv.setItem(12, createGuiItem(
                Material.GOLDEN_CARROT,
                "<#4ade80><bold>Еда</bold>",
                List.of("<#86efac>Провизия для долгих путешествий", "", "<#a3e635>▶ Нажмите, чтобы открыть")
        ));
        inv.setItem(14, createGuiItem(
                Material.DIAMOND,
                "<#4ade80><bold>Руды</bold>",
                List.of("<#86efac>Ценные минералы и слитки", "", "<#a3e635>▶ Нажмите, чтобы открыть")
        ));
        inv.setItem(16, createGuiItem(
                Material.NETHERITE_PICKAXE,
                "<#4ade80><bold>Инструменты и Редкое</bold>",
                List.of("<#86efac>Снаряжение, незерит и артефакты", "", "<#a3e635>▶ Нажмите, чтобы открыть")
        ));

        inv.setItem(22, createGuiItem(
                Material.EMERALD,
                "<#a3e635><bold>Ваш баланс</bold>",
                List.of("<#dcfce7>" + MessageUtil.formatMoney(economyManager.getBalance(player.getUniqueId())) + "$")
        ));

        player.openInventory(inv);
    }

    public void openCategoryMenu(Player player, Category category) {
        ShopCategoryHolder holder = new ShopCategoryHolder(category);
        Inventory inv = Bukkit.createInventory(
                holder,
                54,
                MessageUtil.mm("<gradient:#16a34a:#a3e635><bold>Магазин • " + category.getTitle() + "</bold></gradient>")
        );
        holder.setInventory(inv);

        ItemStack border = createGuiItem(Material.GREEN_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 45; slot < 54; slot++) {
            inv.setItem(slot, border);
        }

        List<ShopItem> items = catalog.getOrDefault(category, List.of());
        int[] contentSlots = {
                10, 11, 12, 13, 14, 15, 16,
                19, 20, 21, 22, 23, 24, 25,
                28, 29, 30, 31, 32, 33, 34
        };

        for (int i = 0; i < Math.min(items.size(), contentSlots.length); i++) {
            int slot = contentSlots[i];
            ShopItem shopItem = items.get(i);
            holder.getSlotItems().put(slot, shopItem);
            inv.setItem(slot, createShopDisplayItem(shopItem));
        }

        inv.setItem(45, createGuiItem(
                Material.ARROW,
                "<#4ade80><bold>« Назад к категориям</bold>",
                List.of("<#86efac>Вернуться в главное меню магазина")
        ));

        inv.setItem(49, createGuiItem(
                Material.EMERALD,
                "<#a3e635><bold>Ваш баланс</bold>",
                List.of("<#dcfce7>" + MessageUtil.formatMoney(economyManager.getBalance(player.getUniqueId())) + "$")
        ));

        player.openInventory(inv);
    }

    private ItemStack createShopDisplayItem(ShopItem shopItem) {
        ItemStack item = new ItemStack(shopItem.material(), shopItem.amount());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(MessageUtil.noItalic("<#dcfce7><bold>" + shopItem.displayName() + "</bold> <#86efac>(x" + shopItem.amount() + ")"));
            List<Component> lore = new ArrayList<>();
            lore.add(MessageUtil.noItalic("<#166534>━━━━━━━━━━━━━━━"));
            lore.add(MessageUtil.noItalic("<#86efac>Цена: <#a3e635><bold>" + MessageUtil.formatMoney(shopItem.price()) + "$</bold>"));
            lore.add(Component.empty());
            lore.add(MessageUtil.noItalic("<#4ade80>ЛКМ: <#dcfce7>купить x" + shopItem.amount() + " за " +
                    MessageUtil.formatMoney(shopItem.price()) + "$"));
            if (shopItem.material().getMaxStackSize() >= shopItem.amount() * 4) {
                int bulkAmount = shopItem.amount() * 4;
                double bulkPrice = EconomyManager.round(shopItem.price() * 4.0);
                lore.add(MessageUtil.noItalic("<#4ade80>ПКМ: <#dcfce7>купить x" + bulkAmount + " за " +
                        MessageUtil.formatMoney(bulkPrice) + "$"));
            }
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createGuiItem(Material material, String name, List<String> loreLines) {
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

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder topHolder = event.getView().getTopInventory().getHolder();
        if (!(topHolder instanceof ShopMainHolder) && !(topHolder instanceof ShopCategoryHolder)) {
            return;
        }

        event.setCancelled(true);
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        int slot = event.getSlot();
        if (topHolder instanceof ShopMainHolder) {
            switch (slot) {
                case 10 -> {
                    MessageUtil.playClick(player);
                    openCategoryMenu(player, Category.BLOCKS);
                }
                case 12 -> {
                    MessageUtil.playClick(player);
                    openCategoryMenu(player, Category.FOOD);
                }
                case 14 -> {
                    MessageUtil.playClick(player);
                    openCategoryMenu(player, Category.ORES);
                }
                case 16 -> {
                    MessageUtil.playClick(player);
                    openCategoryMenu(player, Category.TOOLS_RARE);
                }
                default -> {
                }
            }
            return;
        }

        ShopCategoryHolder catHolder = (ShopCategoryHolder) topHolder;
        if (slot == 45) {
            MessageUtil.playClick(player);
            openMainMenu(player);
            return;
        }

        ShopItem shopItem = catHolder.getSlotItems().get(slot);
        if (shopItem == null) {
            return;
        }

        boolean isBulk = event.getClick() == ClickType.RIGHT
                && shopItem.material().getMaxStackSize() >= shopItem.amount() * 4;
        int buyAmount = isBulk ? shopItem.amount() * 4 : shopItem.amount();
        double buyPrice = EconomyManager.round(isBulk ? shopItem.price() * 4.0 : shopItem.price());

        if (!canFit(player.getInventory(), shopItem.material(), buyAmount)) {
            MessageUtil.sendError(player, "В вашем инвентаре недостаточно места!");
            return;
        }

        if (!economyManager.withdraw(player.getUniqueId(), buyPrice)) {
            MessageUtil.sendError(player, "Недостаточно средств! Нужно: <#a3e635>" +
                    MessageUtil.formatMoney(buyPrice) + "$");
            return;
        }

        giveCleanStacks(player.getInventory(), shopItem.material(), buyAmount);
        scoreboardTabManager.updateAll();
        MessageUtil.sendSuccess(player, "Вы купили <#dcfce7>" + shopItem.displayName() + " x" + buyAmount +
                " <#86efac>за <#a3e635><bold>" + MessageUtil.formatMoney(buyPrice) + "$</bold><#86efac>!");

        event.getView().getTopInventory().setItem(49, createGuiItem(
                Material.EMERALD,
                "<#a3e635><bold>Ваш баланс</bold>",
                List.of("<#dcfce7>" + MessageUtil.formatMoney(economyManager.getBalance(player.getUniqueId())) + "$")
        ));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder topHolder = event.getView().getTopInventory().getHolder();
        if (topHolder instanceof ShopMainHolder || topHolder instanceof ShopCategoryHolder) {
            event.setCancelled(true);
        }
    }

    private void giveCleanStacks(PlayerInventory inv, Material material, int totalAmount) {
        int maxStack = material.getMaxStackSize();
        int remaining = totalAmount;
        while (remaining > 0) {
            int stackSize = Math.min(maxStack, remaining);
            inv.addItem(new ItemStack(material, stackSize));
            remaining -= stackSize;
        }
    }

    private boolean canFit(PlayerInventory inv, Material material, int amount) {
        ItemStack probe = new ItemStack(material, 1);
        int maxStack = material.getMaxStackSize();
        int remaining = amount;
        for (ItemStack slot : inv.getStorageContents()) {
            if (slot == null || slot.getType().isAir()) {
                remaining -= maxStack;
            } else if (slot.isSimilar(probe)) {
                remaining -= (maxStack - slot.getAmount());
            }
            if (remaining <= 0) {
                return true;
            }
        }
        return false;
    }
}
