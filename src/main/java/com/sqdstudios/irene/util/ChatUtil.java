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
import org.jetbrains.annotations.UnknownNullability;
import org.jspecify.annotations.NullMarked;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@NullMarked
public class ChatUtil extends DeleteMessageUtil implements ConfigReloadable {

    private static final Map<String, Component> EMOJI_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Pattern> EMOJI_PATTERNS = new ConcurrentHashMap<>();
    private static final Map<String, TextReplacementConfig> EMOJI_REPLACEMENTS = new ConcurrentHashMap<>();

    private final IrenePlugin plugin;

    private volatile Sound pingSound = Sound.BLOCK_NOTE_BLOCK_BIT;
    private volatile float pingVolume = 1.0F;
    private volatile float pingPitch = 1.0F;
    private volatile TextColor pingColor = NamedTextColor.GOLD;
    private volatile boolean pingOnlySound = true;

    private volatile @UnknownNullability String cachedPingCharacter;
    private volatile @UnknownNullability Pattern cachedPingPattern;

    public ChatUtil(IrenePlugin plugin) {
        super(plugin);
        this.plugin = plugin;
        reload();
    }

    /**
     * @param items       whether material emojis (e.g. {@code :ender_pearl:}) are enabled
     * @param playerHeads whether player head emojis are enabled
     */
    public static Component emojiPlaceholder(Component message, String emojiCharacter, boolean items, boolean playerHeads) {
        String configKey = (items ? "i" : "-") + (playerHeads ? "p" : "-") + ":" + emojiCharacter;
        TextReplacementConfig replacement = EMOJI_REPLACEMENTS.get(configKey);
        if (replacement == null) {
            Pattern pattern = EMOJI_PATTERNS.computeIfAbsent(emojiCharacter,
                    character -> Pattern.compile(Pattern.quote(character) + "(\\S+?)" + Pattern.quote(character)));
            replacement = TextReplacementConfig.builder()
                    .match(pattern)
                    .replacement((result, _) -> keyEmojiPlaceholder(result.group(1), emojiCharacter, items, playerHeads))
                    .build();
            if (EMOJI_REPLACEMENTS.size() > 64) {
                EMOJI_REPLACEMENTS.clear();
            }
            EMOJI_REPLACEMENTS.put(configKey, replacement);
        }
        return message.replaceText(replacement);
    }

    private static Component keyEmojiPlaceholder(String key, String emojiChar, boolean items, boolean playerHeads) {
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

    public Component pingCheck(Component message, String pingChar) {
        PingContext context = new PingContext();
        TextReplacementConfig replacement = TextReplacementConfig.builder()
                .match(pingPattern(pingChar))
                .replacement((result, _) -> pingWithPlayer(result.group(1), pingChar, context))
                .build();
        Component result = message.replaceText(replacement);

        if (!context.pinged.isEmpty()) {
            Sound sound = pingSound;
            float volume = pingVolume;
            float pitch = pingPitch;
            for (Player target : context.pinged.values()) {
                target.getScheduler().run(plugin, _ -> {
                    target.stopSound(sound);
                    target.playSound(target, sound, volume, pitch);
                }, null);
            }
        }
        return result;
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

    private Component pingWithPlayer(String key, String pingChar, PingContext context) {
        Component result = Component.text(pingChar + key);
        Player target = context.resolve(key);
        if (target != null && target.isConnected()) {
            boolean pingsEnabled = PingToggleCommand.isPingEnabled(target);

            // An enabled ping always gets both the visual highlight and the sound. If the player
            // opted out, `only-sound` keeps the highlight but suppresses the sound.
            if (pingsEnabled || pingOnlySound) {
                result = result.color(pingColor);
            }

            if (pingsEnabled) {
                // Deduplicate targets so mentioning the same player several times in one message
                // only schedules one sound task.
                context.pinged.putIfAbsent(target.getUniqueId(), target);
            }
        }
        return result;
    }

    private static final class PingContext {
        private final Map<UUID, Player> pinged = new LinkedHashMap<>();
        private @UnknownNullability Map<String, Player> lowercaseNameIndex;

        private @UnknownNullability Player resolve(String key) {
            Player player = Bukkit.getPlayerExact(key);
            if (player != null) {
                return player;
            }
            Map<String, Player> index = lowercaseNameIndex;
            if (index == null) {
                index = new HashMap<>();
                for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                    index.putIfAbsent(onlinePlayer.getName().toLowerCase(Locale.ROOT), onlinePlayer);
                }
                lowercaseNameIndex = index;
            }
            return index.get(key.toLowerCase(Locale.ROOT));
        }
    }
}
