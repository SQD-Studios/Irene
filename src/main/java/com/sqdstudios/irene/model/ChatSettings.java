package com.sqdstudios.irene.model;

import org.bukkit.configuration.file.FileConfiguration;
import org.jspecify.annotations.NullMarked;

import java.util.Locale;

@NullMarked
public record ChatSettings(
        boolean chatHeadsEnabled,
        String chatHeadsType,
        boolean emojisEnabled,
        String emojiCharacter,
        boolean emojiItems,
        boolean emojiPlayerHeads,
        boolean emojiCurrentItem,
        boolean pingsEnabled,
        String pingCharacter,
        String miniMessageFormatting
) {

    public static ChatSettings load(FileConfiguration config) {
        final boolean chatHeadsEnabled = config.isConfigurationSection("chat-heads")
                ? config.getBoolean("chat-heads.enabled", false)
                : config.getBoolean("chat-heads", false);

        return new ChatSettings(
                chatHeadsEnabled,
                config.getString("chat-heads.type", "").toLowerCase(Locale.ROOT),
                config.getBoolean("emojis.enabled", true),
                config.getString("emojis.character", ":"),
                config.getBoolean("emojis.items", false),
                config.getBoolean("emojis.player-heads", false),
                config.getBoolean("emojis.current-item", false),
                config.getBoolean("pings.enabled", true),
                config.getString("pings.ping-character", "@"),
                config.getString("minimessage-formatting", "NONE")
        );
    }
}
