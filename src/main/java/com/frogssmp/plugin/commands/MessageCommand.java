package com.frogssmp.plugin.commands;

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
import java.util.Arrays;
import java.util.List;

public final class MessageCommand implements CommandExecutor, TabCompleter {

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length < 2) {
            MessageUtil.sendError(sender, "Использование: <#dcfce7>/msg <игрок> <сообщение>");
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || !target.isOnline()) {
            MessageUtil.sendError(sender, "Игрок <#dcfce7>" + MessageUtil.escape(args[0]) + " <#f87171>не в сети.");
            return true;
        }
        if (sender instanceof Player player && player.getUniqueId().equals(target.getUniqueId())) {
            MessageUtil.sendError(player, "Нельзя отправлять личные сообщения самому себе.");
            return true;
        }

        String rawText = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        String safeText = MessageUtil.escape(rawText);
        String senderName = sender instanceof Player ? MessageUtil.escape(sender.getName()) : "Консоль";
        String targetName = MessageUtil.escape(target.getName());

        sender.sendMessage(MessageUtil.mm(
                "<gradient:#16a34a:#a3e635><bold>[ЛС]</bold></gradient> <#86efac>Вы <dark_gray>→</dark_gray> <#dcfce7>" +
                targetName + "<dark_gray>:</dark_gray> <#f0fdf4>" + safeText
        ));
        target.sendMessage(MessageUtil.mm(
                "<gradient:#16a34a:#a3e635><bold>[ЛС]</bold></gradient> <#dcfce7>" + senderName +
                " <dark_gray>→</dark_gray> <#86efac>Вам<dark_gray>:</dark_gray> <#f0fdf4>" + safeText
        ));

        if (sender instanceof Player player) {
            MessageUtil.playClick(player);
        }
        MessageUtil.playNotify(target);
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase();
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.equals(sender) && p.getName().toLowerCase().startsWith(prefix)) {
                names.add(p.getName());
            }
        }
        return names;
    }
}
