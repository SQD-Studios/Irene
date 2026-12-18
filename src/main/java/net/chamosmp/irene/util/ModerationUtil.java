package net.chamosmp.irene.util;

import com.google.common.base.Strings;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.chamosmp.irene.IrenePlugin;
import net.chamosmp.sqdlib.paper.util.ColorUtil;
import net.chamosmp.sqdlib.paper.util.ConfigUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ModerationUtil {

    private boolean isEnabled;
    private ConfigurationSection checkSection;
    private ConfigurationSection wordFilterSection;
    private ConfigurationSection config;

    /**
     * The prefix for all messages
     */
    public Component messagePrefix;


    private final IrenePlugin plugin;

    // Used for "spam protection"
    private final Map<UUID, Instant> oldMessageTime = new HashMap<>();

    private final Map<Player, List<String>> messageMap = new HashMap<>();

    public ModerationUtil(IrenePlugin plugin) {
        this.plugin = plugin;

        reloadConfig();
    }

    public ModerationResult moderateMessage(Player player, Component message) {
        return moderateMessage(player, ColorUtil.deParse(message));
    }

    public ModerationResult moderateMessage(Player player, String message) {
        if (isEnabled) {
            if (!limitedLength(player, message) && !spam(player, message) && !worldFilter(player, message))
                return ModerationResult.PASS;
            else
                return ModerationResult.FAIL;
        }
        return ModerationResult.PASS; // It should always return true if moderation is disabled
    }

    public boolean limitedLength(Player player, String message) {
        ConfigurationSection limitedLength = checkSection.getConfigurationSection("limited-length");
        if (limitedLength == null) return false;


        int length = limitedLength.getInt("length");
        if (0 > length) return false;


        if (message.length() > length) {
            ConfigurationSection action = limitedLength.getConfigurationSection("action");
            if (action == null) return false;
            PunishType.of(action.getString("action")).punish(player, plugin, action.getString("reason"), action.getInt("duration"));

            String punishString = action.getString("message");
            if (punishString != null) {
                player.sendMessage(ColorUtil.parse(null, messagePrefix + punishString, Map.of("a_size", length, "p_size", message.length())));
            }
            return action.getBoolean("block-message");
        }
        return false;
    }

    public boolean spam(Player player, String message) {
        ConfigurationSection spamSection = checkSection.getConfigurationSection("spam");
        if (spamSection == null) return false;
        ConfigurationSection action = spamSection.getConfigurationSection("action");
        if (action == null) return false;

        boolean spam = false;

        Instant oldMessageInstant = oldMessageTime.get(player.getUniqueId());
        Instant now = Instant.now();
        if (oldMessageInstant != null) {
            int spamTime = spamSection.getInt("time-between-message");

            if (Duration.between(oldMessageInstant, now).getSeconds() < spamTime) {
                PunishType.of(action.getString("action")).punish(player, plugin, action.getString("reason"), action.getInt("duration"));

                String punishString = action.getString("too-quick-message");
                messagePlayer(player, punishString);

                spam = action.getBoolean("block-message");
            }
            oldMessageTime.put(player.getUniqueId(), now);
        } else {
            oldMessageTime.put(player.getUniqueId(), now);
        }

        boolean tooSimilar = false;
        List<String> messageList = messageMap.get(player);
        if (messageList != null && !messageList.isEmpty()) {
            int sameThreshold = spamSection.getInt("how-many-same-characters-to-flag");
            String messagePunish = action.getString("too-similiar-message");
            for (String s : messageList) {
                if (sameThreshold > 0) {
                    if (s.equalsIgnoreCase(message)) {
                        tooSimilar = action.getBoolean("block-message");
                        PunishType.of(action.getString("action")).punish(player, plugin, action.getString("reason"), action.getInt("duration"));
                        messagePlayer(player, messagePunish);
                        break;
                    }

                    int commonChars = countCommonCharacters(s, message);
                    if (commonChars >= sameThreshold) {
                        tooSimilar = action.getBoolean("block-message");
                        PunishType.of(action.getString("action")).punish(player, plugin, action.getString("reason"), action.getInt("duration"));
                        messagePlayer(player, messagePunish);
                        break;
                    }
                }
            }
        }

        List<String> oldList = messageMap.get(player);
        if (oldList != null) {
            if (oldList.size() >= checkSection.getInt("spam.clear-message-cache-after", 3)) {
                oldList.clear();
            }

            List<String> list = new ArrayList<>(oldList);

            list.add(message);
            messageMap.put(player, list);
        } else {
            messageMap.put(player, new ArrayList<>(List.of(message)));
        }

        return spam || tooSimilar;
    }

    @SuppressWarnings("all")
    public boolean worldFilter(Player player, String message) {
        if (wordFilterSection == null) return false;

        AtomicBoolean passes = new AtomicBoolean(true);

        wordFilterSection.getKeys(false).forEach(key -> {
            ConfigurationSection worldFilter = wordFilterSection.getConfigurationSection(key);
            if (worldFilter == null) return;

            List<String> rawPatterns = worldFilter.getStringList("patterns");
            List<String> rawExclusions = worldFilter.getStringList("exclusions");

            for (String pattern : rawPatterns) {
                Matcher matcher = Pattern.compile(pattern).matcher(message);
                if (matcher.find()) {
                    ConfigurationSection action = worldFilter.getConfigurationSection("action");
                    if (action == null) return;

                    passes.set(action.getBoolean("block-message", true));

                    for (String exclusion : rawExclusions) {
                        Matcher matcher2 = Pattern.compile(exclusion).matcher(message);
                        if (matcher2.find()) {
                            passes.set(true);
                        }
                    }

                    if (passes.get()) continue;

                    messagePlayer(player, action.getString("message", "Reason: You send a link"));
                    PunishType.of(
                            action.getString("action", "none")
                    ).punish(player, plugin, action.getString("reason"), action.getInt("duration"));

                    break;
                }
            }
        });
        return !passes.get();
    }

    public Component censorWordFilter(Component message) {
        if (!isEnabled) return message;
        if (wordFilterSection == null) return message;
        if (!config.getBoolean("moderation.censor.enabled")) return message;

        AtomicBoolean passes = new AtomicBoolean(true);
        AtomicReference<Component> messageRef = new AtomicReference<>(message);
        String stringMessage = PlainTextComponentSerializer.plainText().serialize(message);

        wordFilterSection.getKeys(false).forEach(key -> {
            ConfigurationSection worldFilter = wordFilterSection.getConfigurationSection(key);
            if (worldFilter == null) return;

            List<String> rawPatterns = worldFilter.getStringList("patterns");
            List<String> rawExclusions = worldFilter.getStringList("exclusions");

            for (String pattern : rawPatterns) {
                Matcher matcher = Pattern.compile(pattern).matcher(stringMessage);
                if (matcher.find()) {
                    passes.set(false);

                    for (String exclusion : rawExclusions) {
                        Matcher matcher2 = Pattern.compile(exclusion).matcher(stringMessage);
                        if (matcher2.find()) {
                            passes.set(true);
                        }
                    }

                    if (passes.get()) continue;

                    int length = matcher.end() - matcher.start();
                    if (!config.getBoolean("moderation.censor.match-censored-length")) {
                        length = config.getInt("moderation.censor.censor-char-length");
                    }
                    String censorChar = config.getString("moderation.censor.censor-char", "*");
                    String replacement = Strings.repeat(censorChar, length);

                    messageRef.set(message.replaceText(builder -> {
                        builder.matchLiteral(matcher.group());
                        builder.replacement(replacement);
                    }));

                    break;
                }
            }
        });

        return messageRef.get();
    }

    private int countCommonCharacters(String s1, String s2) {
        int[] count1 = new int[256];
        int[] count2 = new int[256];
        for (char c : s1.toLowerCase().toCharArray()) if (c < 256) count1[c]++;
        for (char c : s2.toLowerCase().toCharArray()) if (c < 256) count2[c]++;
        int common = 0;
        for (int i = 0; i < 256; i++) common += Math.min(count1[i], count2[i]);
        return common;
    }

    private void messagePlayer(@NotNull Player player, @Nullable String message) {
        if (message == null || message.isEmpty()) return;
        player.sendMessage(messagePrefix.append(ColorUtil.parse(message)));
    }

    public void reloadConfig() {
        this.config = ConfigUtil.loadDataFile(plugin, "moderation.yml");

        this.isEnabled = config.getBoolean("moderation.enabled", false);
        this.checkSection = config.getConfigurationSection("moderation.checks");
        this.messagePrefix = config.getRichMessage("moderation.messages-prefix", Component.empty());
        this.wordFilterSection = config.getConfigurationSection("moderation.word-filter");
    }
}
