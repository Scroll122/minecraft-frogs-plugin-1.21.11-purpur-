package com.frogssmp.plugin.commands;

import com.frogssmp.plugin.economy.EconomyManager;
import com.frogssmp.plugin.ui.ScoreboardTabManager;
import com.frogssmp.plugin.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class EconomyCommands implements CommandExecutor, TabCompleter {

    private final EconomyManager economyManager;
    private final ScoreboardTabManager scoreboardTabManager;

    public EconomyCommands(EconomyManager economyManager, ScoreboardTabManager scoreboardTabManager) {
        this.economyManager = economyManager;
        this.scoreboardTabManager = scoreboardTabManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        return switch (command.getName().toLowerCase()) {
            case "bal" -> handleBal(sender, args);
            case "pay" -> handlePay(sender, args);
            case "baltop" -> handleBalTop(sender);
            case "eco" -> handleEco(sender, args);
            default -> false;
        };
    }

    private boolean handleBal(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                MessageUtil.sendError(sender, "Использование: <#dcfce7>/bal <игрок>");
                return true;
            }
            double balance = economyManager.getBalance(player.getUniqueId());
            MessageUtil.sendSuccess(player, "Ваш баланс: <#a3e635><bold>" + MessageUtil.formatMoney(balance) + "$</bold>");
            return true;
        }

        UUID targetUuid = economyManager.findPlayerUuid(args[0]);
        if (targetUuid == null || !economyManager.hasAccount(targetUuid)) {
            MessageUtil.sendError(sender, "Игрок <#dcfce7>" + MessageUtil.escape(args[0]) + " <#f87171>не найден.");
            return true;
        }
        String targetName = economyManager.getPlayerName(targetUuid);
        double balance = economyManager.getBalance(targetUuid);
        MessageUtil.sendSuccess(sender, "Баланс игрока <#dcfce7>" + MessageUtil.escape(targetName) +
                "<#86efac>: <#a3e635><bold>" + MessageUtil.formatMoney(balance) + "$</bold>");
        return true;
    }

    private boolean handlePay(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.sendError(sender, "Команда доступна только игрокам.");
            return true;
        }
        if (args.length < 2) {
            MessageUtil.sendError(player, "Использование: <#dcfce7>/pay <игрок> <сумма>");
            return true;
        }

        UUID targetUuid = economyManager.findPlayerUuid(args[0]);
        if (targetUuid == null || !economyManager.hasAccount(targetUuid)) {
            MessageUtil.sendError(player, "Игрок <#dcfce7>" + MessageUtil.escape(args[0]) + " <#f87171>не найден.");
            return true;
        }
        if (targetUuid.equals(player.getUniqueId())) {
            MessageUtil.sendError(player, "Нельзя переводить деньги самому себе!");
            return true;
        }

        Double parsed = MessageUtil.parseAmount(args[1]);
        if (parsed == null || parsed <= 0.0) {
            MessageUtil.sendError(player, "Укажите корректную сумму больше 0.");
            return true;
        }
        double amount = EconomyManager.round(parsed);
        if (amount <= 0.0) {
            MessageUtil.sendError(player, "Минимальная сумма перевода: <#dcfce7>0.01$");
            return true;
        }

        if (!economyManager.withdraw(player.getUniqueId(), amount)) {
            double current = economyManager.getBalance(player.getUniqueId());
            MessageUtil.sendError(player, "Недостаточно средств! Ваш баланс: <#a3e635>" +
                    MessageUtil.formatMoney(current) + "$");
            return true;
        }

        economyManager.deposit(targetUuid, amount);
        String targetName = economyManager.getPlayerName(targetUuid);
        String formattedAmount = MessageUtil.formatMoney(amount);

        MessageUtil.sendSuccess(player, "Вы перевели <#a3e635><bold>" + formattedAmount + "$</bold> <#86efac>игроку <#dcfce7>" +
                MessageUtil.escape(targetName) + "<#86efac>.");

        Player targetPlayer = Bukkit.getPlayer(targetUuid);
        if (targetPlayer != null && targetPlayer.isOnline()) {
            MessageUtil.send(targetPlayer, "<#86efac>Вы получили <#a3e635><bold>" + formattedAmount +
                    "$</bold> <#86efac>от игрока <#dcfce7>" + MessageUtil.escape(player.getName()) + "<#86efac>.");
            MessageUtil.playNotify(targetPlayer);
        }

        scoreboardTabManager.updateAll();
        return true;
    }

    private boolean handleBalTop(CommandSender sender) {
        List<EconomyManager.BalanceEntry> top = economyManager.getTopBalances(10);
        if (top.isEmpty()) {
            MessageUtil.sendError(sender, "Список игроков пока пуст.");
            return true;
        }

        sender.sendMessage(MessageUtil.mm(
                "\n<gradient:#16a34a:#a3e635><bold>  ✦ Топ-10 богатейших игроков FrogsSMP ✦</bold></gradient>"
        ));
        for (int i = 0; i < top.size(); i++) {
            EconomyManager.BalanceEntry entry = top.get(i);
            int place = i + 1;
            String placeColor = switch (place) {
                case 1 -> "<#facc15><bold>";
                case 2 -> "<#e2e8f0><bold>";
                case 3 -> "<#fb923c><bold>";
                default -> "<#4ade80>";
            };
            sender.sendMessage(MessageUtil.mm(
                    " " + placeColor + "#" + place + "</bold> <#dcfce7>" + MessageUtil.escape(entry.name()) +
                    " <dark_gray>—</dark_gray> <#a3e635>" + MessageUtil.formatMoney(entry.balance()) + "$"
            ));
        }
        sender.sendMessage(MessageUtil.mm(""));
        if (sender instanceof Player player) {
            MessageUtil.playClick(player);
        }
        return true;
    }

    private boolean handleEco(CommandSender sender, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("frogssmp.admin")) {
            MessageUtil.sendError(sender, "У вас нет прав для использования этой команды.");
            return true;
        }
        if (args.length < 3) {
            MessageUtil.sendError(sender, "Использование: <#dcfce7>/eco <give|take|set> <игрок> <сумма>");
            return true;
        }

        String action = args[0].toLowerCase();
        UUID targetUuid = economyManager.findPlayerUuid(args[1]);
        if (targetUuid == null) {
            Player online = Bukkit.getPlayerExact(args[1]);
            if (online != null) {
                targetUuid = online.getUniqueId();
                economyManager.createAccountIfAbsent(targetUuid, online.getName());
            } else {
                MessageUtil.sendError(sender, "Игрок <#dcfce7>" + MessageUtil.escape(args[1]) + " <#f87171>не найден.");
                return true;
            }
        }

        Double parsed = MessageUtil.parseAmount(args[2]);
        if (parsed == null || parsed < 0.0) {
            MessageUtil.sendError(sender, "Укажите корректную сумму.");
            return true;
        }

        double amount = EconomyManager.round(parsed);
        if (!action.equals("set") && amount <= 0.0) {
            MessageUtil.sendError(sender, "Сумма должна быть больше 0.");
            return true;
        }

        String targetName = economyManager.getPlayerName(targetUuid);
        switch (action) {
            case "give" -> {
                economyManager.deposit(targetUuid, amount);
                MessageUtil.sendSuccess(sender, "Выдано <#a3e635>" + MessageUtil.formatMoney(amount) +
                        "$ <#86efac>игроку <#dcfce7>" + MessageUtil.escape(targetName) + "<#86efac>.");
            }
            case "take" -> {
                double current = economyManager.getBalance(targetUuid);
                double next = Math.max(0.0, current - amount);
                economyManager.setBalance(targetUuid, next);
                MessageUtil.sendSuccess(sender, "Снято <#a3e635>" + MessageUtil.formatMoney(amount) +
                        "$ <#86efac>у игрока <#dcfce7>" + MessageUtil.escape(targetName) + "<#86efac>.");
            }
            case "set" -> {
                economyManager.setBalance(targetUuid, amount);
                MessageUtil.sendSuccess(sender, "Баланс игрока <#dcfce7>" + MessageUtil.escape(targetName) +
                        " <#86efac>установлен на <#a3e635>" + MessageUtil.formatMoney(amount) + "$<#86efac>.");
            }
            default -> {
                MessageUtil.sendError(sender, "Использование: <#dcfce7>/eco <give|take|set> <игрок> <сумма>");
                return true;
            }
        }

        scoreboardTabManager.updateAll();
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        String cmd = command.getName().toLowerCase();
        if (cmd.equals("bal") && args.length == 1) {
            return filterPrefix(economyManager.getKnownPlayerNames(), args[0]);
        }
        if (cmd.equals("pay")) {
            if (args.length == 1) {
                return filterPrefix(economyManager.getKnownPlayerNames(), args[0]);
            }
            if (args.length == 2) {
                return filterPrefix(List.of("100", "500", "1000"), args[1]);
            }
        }
        if (cmd.equals("eco") && (sender.isOp() || sender.hasPermission("frogssmp.admin"))) {
            if (args.length == 1) {
                return filterPrefix(List.of("give", "take", "set"), args[0]);
            }
            if (args.length == 2) {
                return filterPrefix(economyManager.getKnownPlayerNames(), args[1]);
            }
            if (args.length == 3) {
                return filterPrefix(List.of("100", "1000", "5000"), args[2]);
            }
        }
        return List.of();
    }

    private List<String> filterPrefix(List<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        List<String> result = new ArrayList<>();
        for (String opt : options) {
            if (opt.toLowerCase().startsWith(lower)) {
                result.add(opt);
            }
        }
        return result;
    }
}
