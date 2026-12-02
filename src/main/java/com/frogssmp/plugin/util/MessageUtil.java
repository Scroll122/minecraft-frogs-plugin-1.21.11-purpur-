package com.frogssmp.plugin.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class MessageUtil {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String PREFIX = "<gradient:#16a34a:#a3e635><bold>FrogsSMP</bold></gradient> <dark_gray>»</dark_gray> ";
    private static final DecimalFormat MONEY_FORMAT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        MONEY_FORMAT = new DecimalFormat("#,##0.##", symbols);
    }

    private MessageUtil() {
    }

    public static Component mm(String miniMessage) {
        return MM.deserialize(miniMessage);
    }

    public static Component noItalic(String miniMessage) {
        return MM.deserialize("<!italic>" + miniMessage);
    }

    public static Component prefixed(String miniMessage) {
        return MM.deserialize(PREFIX + miniMessage);
    }

    public static String escape(String plain) {
        if (plain == null) {
            return "";
        }
        return MM.escapeTags(plain);
    }

    public static String formatMoney(double amount) {
        return MONEY_FORMAT.format(amount);
    }

    public static Double parseAmount(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        try {
            String normalized = input.trim().replace(',', '.');
            double value = Double.parseDouble(normalized);
            if (!Double.isFinite(value)) {
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static void send(CommandSender sender, String miniMessage) {
        sender.sendMessage(prefixed(miniMessage));
    }

    public static void sendSuccess(CommandSender sender, String miniMessage) {
        sender.sendMessage(prefixed("<#86efac>" + miniMessage));
        if (sender instanceof Player player) {
            playSuccess(player);
        }
    }

    public static void sendError(CommandSender sender, String miniMessage) {
        sender.sendMessage(prefixed("<#f87171>" + miniMessage));
        if (sender instanceof Player player) {
            playError(player);
        }
    }

    public static void playClick(Player player) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
    }

    public static void playSuccess(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.75f, 1.2f);
    }

    public static void playError(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
    }

    public static void playTeleport(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.1f);
    }

    public static void playNotify(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.45f);
    }
}
