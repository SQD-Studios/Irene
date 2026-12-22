package com.sqdstudios.irene.renderer;

import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class ChatFormatParser {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final Map<String, Component> PARSED_CACHE = new ConcurrentHashMap<>();
    private static final int MAX_CACHE_SIZE = 1024;
    private static final String MESSAGE_PLACEHOLDER = "%message%";

    private static final boolean papiAvailable = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");

    private ChatFormatParser() {
    }

    static Component parse(@Nullable Player player, String format, Map<?, ?> placeholders) {
        String message = applyPlaceholders(format, placeholders);
        boolean cacheable = !hasExternalPlaceholder(message);
        if (cacheable) {
            Component cached = PARSED_CACHE.get(message);
            if (cached != null) {
                return cached;
            }
        } else if (papiAvailable) {
            message = PlaceholderAPI.setPlaceholders(player, message);
        }

        Component parsed = MINI_MESSAGE.deserialize(message);
        if (cacheable) {
            if (PARSED_CACHE.size() >= MAX_CACHE_SIZE) {
                PARSED_CACHE.clear();
            }
            PARSED_CACHE.put(message, parsed);
        }
        return parsed;
    }

    private static String applyPlaceholders(String format, Map<?, ?> placeholders) {
        if (placeholders.isEmpty() || format.indexOf('%') < 0) {
            return format;
        }
        String result = format;
        for (Map.Entry<?, ?> entry : placeholders.entrySet()) {
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            String token = '%' + String.valueOf(entry.getKey()) + '%';
            if (result.contains(token)) {
                result = result.replace(token, value.toString());
            }
        }
        return result;
    }

    /**
     * @return whether the message still contains a {@code %...%} token other than Irene's own
     * {@code %message%} marker, which is the only case where PlaceholderAPI can change the output.
     */
    private static boolean hasExternalPlaceholder(String message) {
        int index = message.indexOf('%');
        while (index >= 0) {
            if (message.startsWith(MESSAGE_PLACEHOLDER, index)) {
                index = message.indexOf('%', index + MESSAGE_PLACEHOLDER.length());
                continue;
            }
            return true;
        }
        return false;
    }
}
