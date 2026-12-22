package com.sqdstudios.irene.util;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.commands.PingToggleCommand;
import com.sqdstudios.sqdlib.paper.config.ConfigReloadable;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class ChatUtil extends DeleteMessageUtil implements ConfigReloadable {

    private static final Map<String, Component> EMOJI_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Pattern> EMOJI_PATTERNS = new ConcurrentHashMap<>();

    private final IrenePlugin plugin;

    private volatile Sound pingSound = Sound.BLOCK_NOTE_BLOCK_BIT;
    private volatile float pingVolume = 1.0F;
    private volatile float pingPitch = 1.0F;
    private volatile TextColor pingColor = NamedTextColor.GOLD;
    private volatile boolean pingOnlySound = true;

    private volatile String cachedPingCharacter;
    private volatile Pattern cachedPingPattern;

    public ChatUtil(IrenePlugin plugin) {
        super(plugin);
        this.plugin = plugin;
        reload();
    }

    /**
     * @param items       whether material emojis (e.g. {@code :ender_pearl:}) are enabled
     * @param playerHeads whether player head emojis are enabled
     */
    public static @NotNull Component emojiPlaceholder(@NotNull Component message, @NotNull String emojiCharacter,
                                                      boolean items, boolean playerHeads) {
        return message.replaceText(TextReplacementConfig.builder()
                .match(EMOJI_PATTERNS.computeIfAbsent(emojiCharacter,
                        character -> Pattern.compile(Pattern.quote(character) + "(\\S+?)" + Pattern.quote(character))))
                .replacement((result, _) -> keyEmojiPlaceholder(result.group(1), emojiCharacter, items, playerHeads))
                .build());
    }

    private static @NotNull Component keyEmojiPlaceholder(@NotNull String key, @NotNull String emojiChar,
                                                          boolean items, boolean playerHeads) {
        String cacheKey = (items ? "i" : "-") + (playerHeads ? "p" : "-") + ":" + emojiChar + ":" + key;
        Component cached = EMOJI_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        Component result = Component.text(emojiChar + key + emojiChar);

        Material material = null;
        if (!key.toLowerCase(Locale.ROOT).startsWith("legacy_")) {
            material = Material.getMaterial(key.toUpperCase(Locale.ROOT));
        }
        if (material != null && items) {
            // noinspection all
            Key materialKey = material.key();
            if (material.isBlock()) {
                Key atlas = Key.key("minecraft", "blocks");
                // noinspection all
                Key sprite = Key.key(materialKey.namespace(), "block/" + materialKey.value());
                result = Component.object(ObjectContents.sprite(atlas, sprite)).color(NamedTextColor.WHITE);
            } else if (material.isItem()) {
                Key atlas = Key.key("minecraft", "items");
                // noinspection all
                Key sprite = Key.key(materialKey.namespace(), "item/" + materialKey.value());
                result = Component.object(ObjectContents.sprite(atlas, sprite)).color(NamedTextColor.WHITE);
            }
        } else {
            if (playerHeads && PlayerHeadObjectContents.isValidName(key)) {
                result = Component.object(ObjectContents.playerHead(key)).color(NamedTextColor.WHITE);
            }
        }

        if (EMOJI_CACHE.size() > 1024) {
            EMOJI_CACHE.clear();
        }
        EMOJI_CACHE.put(cacheKey, result);
        return result;
    }

    @Override
    public void reload() {
        super.reload();

        FileConfiguration config = plugin.getConfig();

        String stringSound = config.getString("pings.sound.name", "block.note_block.banjo").toLowerCase(Locale.ROOT);
        Sound sound = Registry.SOUND_EVENT.get(Key.key(stringSound));
        this.pingSound = sound != null ? sound : Sound.BLOCK_NOTE_BLOCK_BIT;
        this.pingVolume = (float) config.getDouble("pings.sound.volume", 1.0D);
        this.pingPitch = (float) config.getDouble("pings.sound.pitch", 1.0D);
        this.pingColor = config.getRichMessage("pings.color", Component.empty().color(NamedTextColor.GOLD)).color();
        this.pingOnlySound = config.getBoolean("pings.toggle-ping.only-sound", true);
    }

    public @NotNull Component pingCheck(@NotNull Component message, @NotNull String pingChar) {
        return message.replaceText(TextReplacementConfig.builder()
                .match(pingPattern(pingChar))
                .replacement((result, _) -> pingWithPlayer(result.group(1), pingChar))
                .build());
    }

    private Pattern pingPattern(String pingChar) {
        Pattern pattern = cachedPingPattern;
        if (pattern != null && pingChar.equals(cachedPingCharacter)) {
            return pattern;
        }
        pattern = Pattern.compile(Pattern.quote(pingChar) + "(\\S+)");
        cachedPingCharacter = pingChar;
        cachedPingPattern = pattern;
        return pattern;
    }

    private @NotNull Component pingWithPlayer(@NotNull String key, @NotNull String pingChar) {
        Component result = Component.text(pingChar + key);
        Player player = Bukkit.getPlayerExact(key);
        if (player == null) {
            for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                if (onlinePlayer.getName().equalsIgnoreCase(key)) {
                    player = onlinePlayer;
                    break;
                }
            }
        }
        final Player target = player;
        if (target != null && target.isConnected()) {
            boolean pingsEnabled = PingToggleCommand.isPingEnabled(target);

            // An enabled ping always gets both the visual highlight and the sound. If the player
            // opted out, `only-sound` keeps the highlight but suppresses the sound.
            if (pingsEnabled || pingOnlySound) {
                result = result.color(pingColor);
            }

            if (pingsEnabled) {
                Sound sound = pingSound;
                float volume = pingVolume;
                float pitch = pingPitch;
                target.getScheduler().run(plugin, _ -> {
                    target.stopSound(sound);
                    target.playSound(target, sound, volume, pitch);
                }, null);
            }
        }
        return result;
    }
}
