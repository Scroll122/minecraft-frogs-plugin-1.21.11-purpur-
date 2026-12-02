package com.frogssmp.plugin.gui;

import com.frogssmp.plugin.data.DataManager;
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
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AuctionGUI implements CommandExecutor, TabCompleter, Listener {

    private static final int ITEMS_PER_PAGE = 45;

    public static final class AuctionListing {
        private final UUID id;
        private final UUID sellerUuid;
        private final String sellerName;
        private final ItemStack item;
        private final double price;
        private final long createdAt;

        public AuctionListing(UUID id, UUID sellerUuid, String sellerName, ItemStack item, double price, long createdAt) {
            this.id = id;
            this.sellerUuid = sellerUuid;
            this.sellerName = sellerName;
            this.item = item;
            this.price = price;
            this.createdAt = createdAt;
        }

        public UUID getId() {
            return id;
        }

        public UUID getSellerUuid() {
            return sellerUuid;
        }

        public String getSellerName() {
            return sellerName;
        }

        public ItemStack getItem() {
            return item;
        }

        public double getPrice() {
            return price;
        }

        public long getCreatedAt() {
            return createdAt;
        }
    }

    public static final class AuctionHolder implements InventoryHolder {
        private final int page;
        private final Map<Integer, UUID> slotListings = new HashMap<>();
        private Inventory inventory;

        public AuctionHolder(int page) {
            this.page = page;
        }

        public int getPage() {
            return page;
        }

        public Map<Integer, UUID> getSlotListings() {
            return slotListings;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    private final DataManager dataManager;
    private final EconomyManager economyManager;
    private final ScoreboardTabManager scoreboardTabManager;
    private final List<AuctionListing> listings = new ArrayList<>();

    public AuctionGUI(DataManager dataManager, EconomyManager economyManager, ScoreboardTabManager scoreboardTabManager) {
        this.dataManager = dataManager;
        this.economyManager = economyManager;
        this.scoreboardTabManager = scoreboardTabManager;
        loadListings();
    }

    private void loadListings() {
        listings.clear();
        ConfigurationSection section = dataManager.getConfig().getConfigurationSection("auctions");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                String sellerStr = section.getString(key + ".sellerUuid");
                String sellerName = section.getString(key + ".sellerName", "Игрок");
                double price = section.getDouble(key + ".price", 0.0);
                long createdAt = section.getLong(key + ".createdAt", System.currentTimeMillis());
                String base64 = section.getString(key + ".item");
                if (sellerStr == null || base64 == null || price <= 0) {
                    continue;
                }
                UUID sellerUuid = UUID.fromString(sellerStr);
                byte[] bytes = Base64.getDecoder().decode(base64);
                ItemStack item = ItemStack.deserializeBytes(bytes);
                listings.add(new AuctionListing(id, sellerUuid, sellerName, item, price, createdAt));
            } catch (Exception ignored) {
            }
        }
        listings.sort(Comparator.comparingLong(AuctionListing::getCreatedAt).reversed());
    }

    private void saveListing(AuctionListing listing) {
        String path = "auctions." + listing.getId();
        String base64 = Base64.getEncoder().encodeToString(listing.getItem().serializeAsBytes());
        dataManager.getConfig().set(path + ".sellerUuid", listing.getSellerUuid().toString());
        dataManager.getConfig().set(path + ".sellerName", listing.getSellerName());
        dataManager.getConfig().set(path + ".price", listing.getPrice());
        dataManager.getConfig().set(path + ".createdAt", listing.getCreatedAt());
        dataManager.getConfig().set(path + ".item", base64);
        dataManager.save();
    }

    private void deleteListingFromDisk(UUID id) {
        dataManager.getConfig().set("auctions." + id, null);
        dataManager.save();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.sendError(sender, "Команда доступна только игрокам.");
            return true;
        }

        if (args.length == 0) {
            openAuction(player, 0);
            MessageUtil.playClick(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("sell")) {
            if (args.length < 2) {
                MessageUtil.sendError(player, "Использование: <#dcfce7>/ah sell <цена>");
                return true;
            }
            Double parsed = MessageUtil.parseAmount(args[1]);
            if (parsed == null || parsed <= 0.0 || parsed > 1_000_000_000.0) {
                MessageUtil.sendError(player, "Цена должна быть от 0.01$ до 1,000,000,000$.");
                return true;
            }
            double price = EconomyManager.round(parsed);
            if (price <= 0.0) {
                MessageUtil.sendError(player, "Минимальная цена: <#dcfce7>0.01$");
                return true;
            }

            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType().isAir() || hand.getAmount() <= 0) {
                MessageUtil.sendError(player, "Возьмите предмет в основную руку!");
                return true;
            }

            AuctionListing listing = new AuctionListing(
                    UUID.randomUUID(),
                    player.getUniqueId(),
                    player.getName(),
                    hand.clone(),
                    price,
                    System.currentTimeMillis()
            );
            player.getInventory().setItemInMainHand(null);
            listings.add(0, listing);
            saveListing(listing);

            MessageUtil.sendSuccess(player, "Предмет выставлен на аукцион за <#a3e635><bold>" +
                    MessageUtil.formatMoney(price) + "$</bold><#86efac>!");
            return true;
        }

        MessageUtil.sendError(player, "Использование: <#dcfce7>/ah <#f87171>или <#dcfce7>/ah sell <цена>");
        return true;
    }

    public void openAuction(Player player, int requestedPage) {
        int totalPages = Math.max(1, (int) Math.ceil((double) listings.size() / ITEMS_PER_PAGE));
        int page = Math.max(0, Math.min(requestedPage, totalPages - 1));

        AuctionHolder holder = new AuctionHolder(page);
        Inventory inv = Bukkit.createInventory(
                holder,
                54,
                MessageUtil.mm("<gradient:#16a34a:#a3e635><bold>Аукцион FrogsSMP</bold></gradient> <dark_gray>(" + (page + 1) + "/" + totalPages + ")")
        );
        holder.setInventory(inv);

        if (listings.isEmpty()) {
            inv.setItem(22, createSimpleItem(
                    Material.PAPER,
                    "<#86efac><bold>Аукцион пока пуст</bold>",
                    List.of("<#4ade80>Выставьте предмет командой <#dcfce7>/ah sell <цена>")
            ));
        } else {
            int start = page * ITEMS_PER_PAGE;
            int end = Math.min(listings.size(), start + ITEMS_PER_PAGE);
            for (int i = start; i < end; i++) {
                int slot = i - start;
                AuctionListing listing = listings.get(i);
                holder.getSlotListings().put(slot, listing.getId());
                inv.setItem(slot, createDisplayItem(listing, player.getUniqueId()));
            }
        }

        ItemStack filler = createSimpleItem(Material.GREEN_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 45; slot < 54; slot++) {
            inv.setItem(slot, filler);
        }

        if (page > 0) {
            inv.setItem(45, createSimpleItem(
                    Material.ARROW,
                    "<#4ade80><bold>« Предыдущая страница</bold>",
                    List.of("<#86efac>Перейти на страницу " + page)
            ));
        }

        inv.setItem(48, createSimpleItem(
                Material.SUNFLOWER,
                "<#a3e635><bold>Ваш баланс</bold>",
                List.of(
                        "<#dcfce7>" + MessageUtil.formatMoney(economyManager.getBalance(player.getUniqueId())) + "$",
                        "",
                        "<#86efac>Продать предмет: <#dcfce7>/ah sell <цена>"
                )
        ));

        inv.setItem(49, createSimpleItem(
                Material.EMERALD,
                "<#4ade80><bold>Страница " + (page + 1) + " из " + totalPages + "</bold>",
                List.of("<#86efac>Всего лотов: <#dcfce7>" + listings.size(), "<#4ade80>▶ Нажмите, чтобы обновить")
        ));

        if (page + 1 < totalPages) {
            inv.setItem(53, createSimpleItem(
                    Material.ARROW,
                    "<#4ade80><bold>Следующая страница »</bold>",
                    List.of("<#86efac>Перейти на страницу " + (page + 2))
            ));
        }

        player.openInventory(inv);
    }

    private ItemStack createDisplayItem(AuctionListing listing, UUID viewerUuid) {
        ItemStack display = listing.getItem().clone();
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            List<Component> lore = meta.hasLore() && meta.lore() != null
                    ? new ArrayList<>(meta.lore())
                    : new ArrayList<>();
            lore.add(Component.empty());
            lore.add(MessageUtil.noItalic("<#166534>━━━━━━━━━━━━━━━"));
            lore.add(MessageUtil.noItalic("<#86efac>Продавец: <#dcfce7>" + MessageUtil.escape(listing.getSellerName())));
            lore.add(MessageUtil.noItalic("<#86efac>Цена: <#a3e635><bold>" + MessageUtil.formatMoney(listing.getPrice()) + "$</bold>"));
            if (listing.getSellerUuid().equals(viewerUuid)) {
                lore.add(MessageUtil.noItalic("<#facc15>▶ Нажмите, чтобы снять с продажи"));
            } else {
                lore.add(MessageUtil.noItalic("<#4ade80>▶ Нажмите, чтобы купить"));
            }
            meta.lore(lore);
            display.setItemMeta(meta);
        }
        return display;
    }

    private ItemStack createSimpleItem(Material material, String name, List<String> loreLines) {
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
        if (!(event.getView().getTopInventory().getHolder() instanceof AuctionHolder holder)) {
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
        int page = holder.getPage();

        if (slot == 45 && page > 0) {
            MessageUtil.playClick(player);
            openAuction(player, page - 1);
            return;
        }
        if (slot == 49) {
            MessageUtil.playClick(player);
            openAuction(player, page);
            return;
        }
        if (slot == 53) {
            int totalPages = Math.max(1, (int) Math.ceil((double) listings.size() / ITEMS_PER_PAGE));
            if (page + 1 < totalPages) {
                MessageUtil.playClick(player);
                openAuction(player, page + 1);
            }
            return;
        }

        UUID listingId = holder.getSlotListings().get(slot);
        if (listingId == null) {
            return;
        }

        AuctionListing listing = findListing(listingId);
        if (listing == null) {
            MessageUtil.sendError(player, "Этот лот уже куплен или снят с продажи.");
            openAuction(player, page);
            return;
        }

        if (listing.getSellerUuid().equals(player.getUniqueId())) {
            if (!listings.remove(listing)) {
                return;
            }
            deleteListingFromDisk(listing.getId());
            giveOrDrop(player, listing.getItem().clone());
            MessageUtil.sendSuccess(player, "Вы сняли предмет с аукциона.");
            openAuction(player, page);
            return;
        }

        ItemStack itemToGive = listing.getItem().clone();
        if (!canFit(player.getInventory(), itemToGive)) {
            MessageUtil.sendError(player, "В вашем инвентаре недостаточно места!");
            return;
        }

        if (!economyManager.withdraw(player.getUniqueId(), listing.getPrice())) {
            MessageUtil.sendError(player, "Недостаточно средств! Нужно: <#a3e635>" +
                    MessageUtil.formatMoney(listing.getPrice()) + "$");
            return;
        }

        if (!listings.remove(listing)) {
            economyManager.deposit(player.getUniqueId(), listing.getPrice());
            MessageUtil.sendError(player, "Этот лот только что купили.");
            openAuction(player, page);
            return;
        }

        deleteListingFromDisk(listing.getId());
        economyManager.deposit(listing.getSellerUuid(), listing.getPrice());
        giveOrDrop(player, itemToGive);

        MessageUtil.sendSuccess(player, "Вы купили лот за <#a3e635><bold>" +
                MessageUtil.formatMoney(listing.getPrice()) + "$</bold><#86efac>!");

        Player seller = Bukkit.getPlayer(listing.getSellerUuid());
        if (seller != null && seller.isOnline()) {
            MessageUtil.send(seller, "<#86efac>Игрок <#dcfce7>" + MessageUtil.escape(player.getName()) +
                    " <#86efac>купил ваш лот на аукционе за <#a3e635><bold>" +
                    MessageUtil.formatMoney(listing.getPrice()) + "$</bold><#86efac>!");
            MessageUtil.playNotify(seller);
        }

        scoreboardTabManager.updateAll();
        openAuction(player, page);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof AuctionHolder) {
            event.setCancelled(true);
        }
    }

    private AuctionListing findListing(UUID id) {
        for (AuctionListing l : listings) {
            if (l.getId().equals(id)) {
                return l;
            }
        }
        return null;
    }

    private boolean canFit(PlayerInventory inv, ItemStack item) {
        int remaining = item.getAmount();
        for (ItemStack slot : inv.getStorageContents()) {
            if (slot == null || slot.getType().isAir()) {
                remaining -= item.getMaxStackSize();
            } else if (slot.isSimilar(item)) {
                remaining -= (slot.getMaxStackSize() - slot.getAmount());
            }
            if (remaining <= 0) {
                return true;
            }
        }
        return false;
    }

    private void giveOrDrop(Player player, ItemStack item) {
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack drop : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1 && "sell".startsWith(args[0].toLowerCase())) {
            return List.of("sell");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("sell")) {
            return List.of("100", "500", "1000");
        }
        return List.of();
    }
}
