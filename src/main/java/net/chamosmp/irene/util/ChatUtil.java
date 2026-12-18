package net.chamosmp.irene.util;

import net.chamosmp.irene.IrenePlugin;
import net.chamosmp.irene.commands.PingToggleCommand;
import net.chamosmp.sqdlib.paper.util.ColorUtil;
import net.chamosmp.sqdlib.paper.util.DialogUtil;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class ChatUtil extends DeleteMessageUtil {

    private final IrenePlugin plugin;

    public ChatUtil(IrenePlugin plugin, DialogUtil dialogUtil) {
        super(plugin, dialogUtil);
        this.plugin = plugin;
    }

    public @NotNull Component pingCheck(@NotNull Component message, @NotNull String pingChar) {
        @SuppressWarnings("all") final FileConfiguration config = plugin.getConfig();

        @SuppressWarnings("all") final String stringSound = config.getString("pings.sound.name", "block.note_block.banjo").toLowerCase();
        @SuppressWarnings("all")
        Sound sound = Registry.SOUND_EVENT.get(Key.key(stringSound));
        if (sound == null) {
            sound = Sound.BLOCK_NOTE_BLOCK_BIT;
        }
        float volume = config.getInt("pings.sound.volume", 1);
        float pitch = config.getInt("pings.sound.pitch", 1);

        final Sound finalSound = sound;
        String stringMessage = PlainTextComponentSerializer.plainText().serialize(message);
        if (stringMessage.contains(pingChar)) {
            List<String> list = new ArrayList<>();
            for (int i = stringMessage.indexOf(pingChar); stringMessage.indexOf(pingChar, i) != -1; i++) {
                int second = stringMessage.indexOf(" ", i + 1);

                // We are not certain that this may be a ping, but if you just ping a player (without a space), it will ping.
                // To be sure it's a player below snippets check if a player exists with that name and is online
                if (second == -1) {
                    second = stringMessage.length();
                    String key = stringMessage.substring(i + 1, second);
                    message = message.replaceText(builder -> {
                        builder.matchLiteral(pingChar + key);
                        builder.replacement(pingWithPlayer(key, pingChar, finalSound, volume, pitch));
                    });
                    break;
                }

                if (i == -1) return message;

                String key = stringMessage.substring(i + 1, second);
                if (list.contains(key)) {
                    TextColor color = plugin.getConfig().getRichMessage("pings.color", Component.empty().color(NamedTextColor.GOLD)).color();
                    message = message.replaceText(builder -> {
                        builder.matchLiteral(pingChar + key);
                        builder.replacement(Component.text(pingChar + key).color(color));
                    });
                    continue;
                }
                message = message.replaceText(builder -> {
                    builder.matchLiteral(pingChar + key);
                    builder.replacement(pingWithPlayer(key, pingChar, finalSound, volume, pitch));
                });
                list.add(key);
            }
            return message;
        }
        return message;
    }

    private @NotNull Component pingWithPlayer(@NotNull String key, @NotNull String pingChar, Sound sound, float volume, float pitch) {
        Component result = Component.text(pingChar + key);
        Player player = Bukkit.getPlayerExact(key);
        if (player != null && player.isConnected()) {
            boolean bypass = false;
            if (player.getPersistentDataContainer().has(PingToggleCommand.PING_PDC)) {
                bypass = Boolean.TRUE.equals(player.getPersistentDataContainer().get(PingToggleCommand.PING_PDC, PersistentDataType.BOOLEAN));
            }
            boolean soundOnly = plugin.getConfig().getBoolean("pings.toggle-ping.only-sound", true);

            if (bypass && !soundOnly) {
                TextColor color = plugin.getConfig().getRichMessage("pings.color", Component.empty().color(NamedTextColor.GOLD)).color();
                result = result.color(color);
            } else if (bypass) {
                player.getScheduler().run(plugin, _ -> {
                    player.stopSound(sound);
                    player.playSound(player, sound, volume, pitch);
                }, null);
            }
        }
        return result;
    }

    public static @NotNull Component emojiPlaceholder(@NotNull Component message, @NotNull String emojiCharacter, boolean playerHeads, boolean items) {
        String rawText = ColorUtil.deParse(message);
        if (rawText.contains(emojiCharacter)) {
            for (int i = rawText.indexOf(emojiCharacter); rawText.indexOf(emojiCharacter, i) != -1; i++) {
                int second = rawText.indexOf(emojiCharacter, i + 1);
                if (i == -1 || second == -1) return message;

                String key = rawText.substring(i + 1, second);
                message = message.replaceText(b -> {
                    b.matchLiteral(emojiCharacter + key + emojiCharacter);
                    b.replacement(keyEmojiPlaceholder(key, emojiCharacter, playerHeads, items));
                });
            }
            return message;
        }
        return message;
    }

    private static @NotNull Component keyEmojiPlaceholder(@NotNull String key, @NotNull String emojiChar, boolean playerHeads, boolean items) {
        Component result = Component.text(emojiChar + key + emojiChar);

        Material material = null;
        if (!key.toLowerCase().startsWith("legacy_")) {
            material = Material.getMaterial(key.toUpperCase());
        }
        if (material != null && items) {
            result = Component.empty().color(NamedTextColor.WHITE).append(Component.object(ObjectContents.sprite(material.key())));
        } else {
            if (playerHeads && PlayerHeadObjectContents.isValidName(key)) {
                result = Component.empty().color(NamedTextColor.WHITE).append(Component.object(ObjectContents.playerHead(key)));
            }
        }

        return result;
    }
}
