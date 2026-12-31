package com.sqdstudios.irene.util;

import com.google.common.base.Strings;
import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import com.sqdstudios.irene.api.moderation.PunishType;
import com.sqdstudios.sqdlib.paper.config.ConfigReloadable;
import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import com.sqdstudios.sqdlib.paper.util.ConfigUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@NullMarked
public class ModerationUtil implements ConfigReloadable {

    private static final PlainTextComponentSerializer PLAIN_TEXT_COMPONENT_SERIALIZER = PlainTextComponentSerializer.plainText();

    private static final Pattern UPPERCASE_PATTERN = Pattern.compile("\\p{Lu}+");
    private final IrenePlugin plugin;
    // Used for "spam protection". Keyed by UUID so quitting players do not leak.
    private final Map<UUID, Long> oldMessageTime = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> messageMap = new ConcurrentHashMap<>();
    // Per-player violation counters used by progressive moderation. In-memory on purpose,
    // so they last for the server session even if a player reconnects.
    private final Map<UUID, Map<String, Integer>> progressiveCounts = new ConcurrentHashMap<>();
    /**
     * The prefix for all messages
     */
    public volatile Component messagePrefix = Component.empty();
    private volatile Settings settings = Settings.disabled();
    private volatile PrivateMessagingConfig privateMessaging = PrivateMessagingConfig.disabled();
    private volatile Map<String, Settings> channelSettings = Map.of();

    public ModerationUtil(IrenePlugin plugin) {
        this.plugin = plugin;

        reload();
    }

    private static boolean isExcluded(WordFilter filter, String message) {
        for (Pattern exclusion : filter.exclusions) {
            if (exclusion.matcher(message).find()) {
                return true;
            }
        }
        return false;
    }

    public ModerationResult moderatePrivateMessage(Player player, String message) {
        Settings current = settings;
        if (!current.enabled) {
            return ModerationResult.PASS;
        }

        PrivateMessagingConfig privateConfig = privateMessaging;
        if (!privateConfig.enabled) {
            return ModerationResult.PASS;
        }

        Checks checks = current.checks;
        if (privateConfig.antiCaps && antiCapsBlock(player, message, checks.caps, current.messagePrefix, current.progressiveEnabled)) {
            return ModerationResult.FAIL;
        }
        if (privateConfig.antiFlood && antiFlood(player, message, checks.flood, current.messagePrefix, current.progressiveEnabled)) {
            return ModerationResult.FAIL;
        }
        if (privateConfig.limitedLength && limitedLength(player, message, checks.length, current.messagePrefix, current.progressiveEnabled)) {
            return ModerationResult.FAIL;
        }
        if (privateConfig.allWordFilters && worldFilter(player, message, current)) {
            return ModerationResult.FAIL;
        }
        if (!privateConfig.wordFilters.isEmpty()
                && worldFilter(player, message, current, filter -> privateConfig.wordFilters.contains(filter.key.toLowerCase(Locale.ROOT)))) {
            return ModerationResult.FAIL;
        }
        return ModerationResult.PASS;
    }

    public ModerationResult moderateMessage(Player player, Component message, @Nullable ChatChannel channel) {
        return moderateMessage(player, PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(message), channel);
    }

    public ModerationResult moderateMessage(Player player, String message, @Nullable ChatChannel channel) {
        Settings current = settingsFor(channel);
        if (!current.enabled) {
            return ModerationResult.PASS;
        }

        Checks checks = current.checks;
        boolean blocked = limitedLength(player, message, checks.length, current.messagePrefix, current.progressiveEnabled)
                || antiFlood(player, message, checks.flood, current.messagePrefix, current.progressiveEnabled)
                || antiCapsBlock(player, message, checks.caps, current.messagePrefix, current.progressiveEnabled)
                || spam(player, message, checks.spam, current.messagePrefix, current.progressiveEnabled)
                || worldFilter(player, message, current);

        return blocked ? ModerationResult.FAIL : ModerationResult.PASS;
    }

    private boolean antiCapsBlock(Player player, String message, CapsConfig caps, Component prefix, boolean progressiveEnabled) {
        if (!caps.enabled) return false;

        String key = "checks.anti-caps";
        int violationNumber = progressiveEnabled ? progressiveCount(player, key) + 1 : 0;
        ProgressiveEntry progressive = progressiveEnabled ? findProgressive(caps.progressive, violationNumber) : null;
        CapsConfig effective = resolveCaps(caps, progressive);

        if (!effective.enabled || !effective.block || effective.max < 0) return false;

        int capitalLetters = countCapitalLetters(message);
        if (capitalLetters <= effective.max) return false;

        ActionConfig action = effective.action;
        if (action == null) return false;

        if (progressiveEnabled) recordProgressive(player, key);
        action.type.punish(player, plugin, action.reason, action.duration);
        if (action.message != null) {
            player.sendMessage(ColorUtil.parse(null, prefix + action.message, Map.of("a_size", effective.max, "p_size", capitalLetters)));
        }
        return true;
    }

    public Component antiCapsLowercase(Component message, String stringMessage, @Nullable ChatChannel channel) {
        return antiCapsLowercase(message, stringMessage, null, channel);
    }

    public Component antiCapsLowercase(Component message, String stringMessage, @Nullable Player player, @Nullable ChatChannel channel) {
        Settings current = settingsFor(channel);
        if (!current.enabled) return message;
        CapsConfig caps = current.checks.caps;
        if (!caps.enabled) return message;

        String key = "checks.anti-caps";
        boolean canProgress = current.progressiveEnabled && player != null;
        int violationNumber = canProgress ? progressiveCount(player, key) + 1 : 0;
        ProgressiveEntry progressive = canProgress ? findProgressive(caps.progressive, violationNumber) : null;
        CapsConfig effective = resolveCaps(caps, progressive);

        if (!effective.enabled || effective.block || effective.max < 0) return message;

        if (countCapitalLetters(stringMessage) <= effective.max) return message;
        if (canProgress) recordProgressive(player, key);

        return message.replaceText(builder -> builder
                .match(UPPERCASE_PATTERN)
                .replacement((matchResult, componentBuilder) ->
                        componentBuilder.content(matchResult.group().toLowerCase(Locale.ROOT)).build()));
    }

    private boolean antiFlood(Player player, String message, FloodConfig flood, Component prefix, boolean progressiveEnabled) {
        if (!flood.enabled) return false;

        String key = "checks.anti-flood";
        int violationNumber = progressiveEnabled ? progressiveCount(player, key) + 1 : 0;
        ProgressiveEntry progressive = progressiveEnabled ? findProgressive(flood.progressive, violationNumber) : null;
        FloodConfig effective = resolveFlood(flood, progressive);

        if (!effective.enabled || effective.max <= 0) return false;
        ActionConfig action = effective.action;
        if (action == null) return false;
        if (!hasRepeatedCharacters(message, effective.max)) return false;

        if (progressiveEnabled) recordProgressive(player, key);
        action.type.punish(player, plugin, action.reason, action.duration);
        messagePlayer(player, action.message, prefix);
        return action.block;
    }

    private int countCapitalLetters(String message) {
        int count = 0;
        for (int i = 0; i < message.length(); ) {
            int codePoint = message.codePointAt(i);
            if (Character.isUpperCase(codePoint)) count++;
            i += Character.charCount(codePoint);
        }
        return count;
    }

    private boolean hasRepeatedCharacters(String message, int maxRepeatedCharacters) {
        int previousCodePoint = -1;
        int consecutive = 0;
        for (int i = 0; i < message.length(); ) {
            int codePoint = message.codePointAt(i);
            i += Character.charCount(codePoint);
            if (Character.isWhitespace(codePoint)) continue;

            int normalized = Character.toLowerCase(codePoint);
            if (normalized == previousCodePoint) {
                consecutive++;
            } else {
                previousCodePoint = normalized;
                consecutive = 1;
            }

            if (consecutive > maxRepeatedCharacters) return true;
        }
        return false;
    }

    private boolean limitedLength(Player player, String message, LengthConfig limitedLength, Component prefix, boolean progressiveEnabled) {
        String key = "checks.limited-length";
        int violationNumber = progressiveEnabled ? progressiveCount(player, key) + 1 : 0;
        ProgressiveEntry progressive = progressiveEnabled ? findProgressive(limitedLength.progressive, violationNumber) : null;
        LengthConfig effective = resolveLength(limitedLength, progressive);

        if (effective.length < 0) return false;
        if (message.length() <= effective.length) return false;

        ActionConfig action = effective.action;
        if (action == null) return false;

        if (progressiveEnabled) recordProgressive(player, key);
        action.type.punish(player, plugin, action.reason, action.duration);
        if (action.message != null) {
            player.sendMessage(ColorUtil.parse(null, prefix + action.message, Map.of("a_size", effective.length, "p_size", message.length())));
        }
        return action.block;
    }

    private boolean spam(Player player, String message, SpamConfig spamSection, Component prefix, boolean progressiveEnabled) {
        String key = "checks.spam";
        int violationNumber = progressiveEnabled ? progressiveCount(player, key) + 1 : 0;
        ProgressiveEntry progressive = progressiveEnabled ? findProgressive(spamSection.progressive, violationNumber) : null;
        SpamConfig effective = resolveSpam(spamSection, progressive);

        ActionConfig action = effective.action;
        if (action == null) return false;
        if (effective.timeBetween <= 0 && effective.sameThreshold <= 0) return false;

        final UUID uuid = player.getUniqueId();
        final long nowMillis = System.currentTimeMillis();

        boolean spam = false;
        boolean triggered = false;

        Long oldMessageMillis = effective.timeBetween > 0 ? oldMessageTime.put(uuid, nowMillis) : null;
        if (oldMessageMillis != null && nowMillis - oldMessageMillis < effective.timeBetween * 1000L) {
            triggered = true;
            action.type.punish(player, plugin, action.reason, action.duration);
            messagePlayer(player, action.tooQuickMessage, prefix);
            spam = action.block;
        }

        boolean tooSimilar = false;
        boolean similarTriggered = false;
        if (effective.sameThreshold > 0) {
            List<String> messageList = messageMap.computeIfAbsent(
                    uuid, _ -> Collections.synchronizedList(new ArrayList<>())
            );

            synchronized (messageList) {
                for (String previous : messageList) {
                    if (previous.equalsIgnoreCase(message)
                            || countCommonCharacters(previous, message) >= effective.sameThreshold) {
                        similarTriggered = true;
                        tooSimilar = action.block;
                        action.type.punish(player, plugin, action.reason, action.duration);
                        messagePlayer(player, action.tooSimilarMessage, prefix);
                        break;
                    }
                }

                if (messageList.size() >= effective.clearAfter) {
                    messageList.clear();
                }
                messageList.add(message);
            }
        }

        if (progressiveEnabled && (triggered || similarTriggered)) {
            recordProgressive(player, key);
        }

        return spam || tooSimilar;
    }

    public boolean worldFilter(Player player, String message) {
        return worldFilter(player, message, settings);
    }

    private boolean worldFilter(Player player, String message, Settings current) {
        return worldFilter(player, message, current, null);
    }

    private boolean worldFilter(Player player, String message, Settings current, @Nullable Predicate<WordFilter> selector) {
        if (!current.enabled) return false;

        for (WordFilter filter : current.wordFilters) {
            if (selector != null && !selector.test(filter)) continue;
            if (!filter.pattern.matcher(message).find()) continue;
            if (isExcluded(filter, message)) continue;

            String key = "word-filter:" + filter.key.toLowerCase(Locale.ROOT);
            int violationNumber = current.progressiveEnabled ? progressiveCount(player, key) + 1 : 0;
            ProgressiveEntry progressive = current.progressiveEnabled
                    ? findProgressive(filter.progressive, violationNumber)
                    : null;
            ActionConfig action = resolveAction(filter.action, progressive);
            if (action == null) continue;

            if (current.progressiveEnabled) recordProgressive(player, key);
            messagePlayer(player, action.message, current.messagePrefix);
            action.type.punish(player, plugin, action.reason, action.duration);
            return action.block;
        }
        return false;
    }

    public Component censorWordFilter(Component message, String stringMessage, @Nullable ChatChannel channel) {
        Settings current = settingsFor(channel);
        if (!current.enabled) return message;
        if (!current.censorEnabled) return message;

        List<WordFilter> filters = current.wordFilters;
        if (filters.isEmpty()) return message;

        Component result = message;
        String censorCharacter = current.censorChar;

        for (WordFilter filter : filters) {
            Matcher matcher = filter.pattern.matcher(stringMessage);
            if (!matcher.find()) continue;
            if (isExcluded(filter, stringMessage)) continue;

            String matched = matcher.group();
            if (matched.isEmpty()) continue;

            int length = current.censorMatchLength ? matched.length() : current.censorCharLength;
            if (length <= 0) continue;

            String replacement = Strings.repeat(censorCharacter, length);
            result = result.replaceText(builder -> {
                builder.matchLiteral(matched);
                builder.replacement(replacement);
            });
        }

        return result;
    }

    private int countCommonCharacters(String s1, String s2) {
        String a = s1.toLowerCase(Locale.ROOT);
        String b = s2.toLowerCase(Locale.ROOT);
        int[] counts = new int[256];
        for (int i = 0; i < a.length(); i++) {
            char c = a.charAt(i);
            if (c < 256) counts[c]++;
        }
        int common = 0;
        for (int i = 0; i < b.length(); i++) {
            char c = b.charAt(i);
            if (c < 256 && counts[c] > 0) {
                counts[c]--;
                common++;
            }
        }
        return common;
    }

    private void messagePlayer(Player player, @Nullable String message, Component prefix) {
        if (message == null || message.isEmpty()) return;
        player.sendMessage(prefix.append(ColorUtil.parse(message)));
    }

    private Settings settingsFor(@Nullable ChatChannel channel) {
        if (channel == null) return settings;
        Settings channelSetting = channelSettings.get(channel.name());
        if (channelSetting == null) {
            channelSetting = channelSettings.get(channel.setCommand());
        }
        return channelSetting != null ? channelSetting : settings;
    }

    private int progressiveCount(Player player, String checkKey) {
        Map<String, Integer> counts = progressiveCounts.get(player.getUniqueId());
        return counts == null ? 0 : counts.getOrDefault(checkKey, 0);
    }

    private void recordProgressive(Player player, String checkKey) {
        progressiveCounts.computeIfAbsent(player.getUniqueId(), _ -> new ConcurrentHashMap<>())
                .merge(checkKey, 1, Integer::sum);
    }

    private @Nullable ProgressiveEntry findProgressive(List<ProgressiveEntry> progressive, int violationNumber) {
        if (progressive.isEmpty()) return null;
        String count = Integer.toString(violationNumber);
        for (ProgressiveEntry entry : progressive) {
            if (entry.pattern.matcher(count).matches()) {
                return entry;
            }
        }
        return null;
    }

    private CapsConfig resolveCaps(CapsConfig base, @Nullable ProgressiveEntry entry) {
        if (entry == null) return base;
        return new CapsConfig(
                booleanValue(entry, "enabled", base.enabled),
                booleanValue(entry, "block-message", base.block),
                intValue(entry, "max-capital-letters", base.max),
                resolveAction(base.action, entry),
                base.progressive
        );
    }

    private FloodConfig resolveFlood(FloodConfig base, @Nullable ProgressiveEntry entry) {
        if (entry == null) return base;
        return new FloodConfig(
                booleanValue(entry, "enabled", base.enabled),
                intValue(entry, "max-repeated-characters", base.max),
                resolveAction(base.action, entry),
                base.progressive
        );
    }

    private LengthConfig resolveLength(LengthConfig base, @Nullable ProgressiveEntry entry) {
        if (entry == null) return base;
        return new LengthConfig(
                intValue(entry, "length", base.length),
                resolveAction(base.action, entry),
                base.progressive
        );
    }

    private SpamConfig resolveSpam(SpamConfig base, @Nullable ProgressiveEntry entry) {
        if (entry == null) return base;
        return new SpamConfig(
                intValue(entry, "time-between-message", base.timeBetween),
                intValue(entry, "how-many-same-characters-to-flag", base.sameThreshold),
                intValue(entry, "clear-message-cache-after", base.clearAfter),
                resolveAction(base.action, entry),
                base.progressive
        );
    }

    private @Nullable ActionConfig resolveAction(@Nullable ActionConfig base, @Nullable ProgressiveEntry entry) {
        if (entry == null || entry.action == null) return base;
        ActionPatch patch = entry.action;
        if (base == null) {
            return new ActionConfig(
                    patch.type != null ? patch.type : PunishType.NONE,
                    patch.reason,
                    patch.duration != null ? patch.duration : 0,
                    patch.block != null ? patch.block : true,
                    patch.message,
                    patch.tooQuickMessage,
                    patch.tooSimilarMessage
            );
        }
        return new ActionConfig(
                patch.type != null ? patch.type : base.type,
                patch.reason != null ? patch.reason : base.reason,
                patch.duration != null ? patch.duration : base.duration,
                patch.block != null ? patch.block : base.block,
                patch.message != null ? patch.message : base.message,
                patch.tooQuickMessage != null ? patch.tooQuickMessage : base.tooQuickMessage,
                patch.tooSimilarMessage != null ? patch.tooSimilarMessage : base.tooSimilarMessage
        );
    }

    private static int intValue(ProgressiveEntry entry, String key, int fallback) {
        Object value = entry.values.get(key);
        if (value instanceof Number number) return number.intValue();
        if (value instanceof String string) {
            try {
                return Integer.parseInt(string.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    private static boolean booleanValue(ProgressiveEntry entry, String key, boolean fallback) {
        Object value = entry.values.get(key);
        if (value instanceof Boolean bool) return bool;
        if (value instanceof String string && !string.isBlank()) return Boolean.parseBoolean(string.trim());
        return fallback;
    }

    /**
     * Clears the per-player spam state on quit.
     */
    public void cleanup(UUID uuid) {
        oldMessageTime.remove(uuid);
        messageMap.remove(uuid);
    }

    public void reload() {
        FileConfiguration config = ConfigUtil.loadDataFile(plugin, "moderation.yml");
        ConfigurationSection moderationSection = config.getConfigurationSection("moderation");
        Settings defaults = parseSettings(moderationSection);

        this.settings = defaults;
        this.messagePrefix = defaults.messagePrefix();
        this.privateMessaging = parsePrivateMessaging(config.getConfigurationSection("moderation.private-messaging"));
        this.channelSettings = parseChannelSettings(moderationSection);
    }

    private Settings parseSettings(@Nullable ConfigurationSection section) {
        if (section == null) return Settings.disabled();

        return new Settings(
                section.getBoolean("enabled", false),
                section.getBoolean("progressive.enabled", false),
                section.getRichMessage("messages-prefix", Component.empty()),
                parseChecks(section.getConfigurationSection("checks")),
                parseWordFilters(section.getConfigurationSection("word-filter")),
                section.getBoolean("censor.enabled", false),
                section.getBoolean("censor.match-censored-length", false),
                section.getInt("censor.censor-char-length", 4),
                section.getString("censor.censor-char", "*")
        );
    }

    private Map<String, Settings> parseChannelSettings(@Nullable ConfigurationSection moderationSection) {
        if (moderationSection == null) return Map.of();

        FileConfiguration channelsConfig;
        try {
            channelsConfig = ConfigUtil.loadDataFile(plugin, "channels.yml");
        } catch (RuntimeException exception) {
            return Map.of();
        }

        Map<String, Settings> overrides = new HashMap<>();
        ConfigurationSection local = channelsConfig.getConfigurationSection("local");
        if (local != null) {
            applyChannelOverride("local", local, moderationSection, overrides);
        }

        ConfigurationSection customChannels = channelsConfig.getConfigurationSection("custom-channels");
        if (customChannels != null) {
            for (String key : customChannels.getKeys(false)) {
                ConfigurationSection channelSection = customChannels.getConfigurationSection(key);
                if (channelSection != null) {
                    applyChannelOverride(key, channelSection, moderationSection, overrides);
                }
            }
        }
        return Map.copyOf(overrides);
    }

    private void applyChannelOverride(String key, ConfigurationSection channelSection,
                                      ConfigurationSection moderationSection, Map<String, Settings> overrides) {
        ConfigurationSection overrideSection = channelSection.getConfigurationSection("moderation");
        if (overrideSection == null) return;

        Settings resolved = parseSettings(mergeSections(moderationSection, overrideSection));
        overrides.put(key, resolved);
        overrides.put(channelSection.getString("name", key), resolved);
        overrides.put(channelSection.getString("set-command", key), resolved);
    }

    private ConfigurationSection mergeSections(@Nullable ConfigurationSection base, ConfigurationSection override) {
        YamlConfiguration merged = new YamlConfiguration();
        if (base != null) {
            copySection(base, merged);
        }
        overlaySection(override, merged);
        return merged;
    }

    private void copySection(ConfigurationSection source, ConfigurationSection target) {
        for (String key : source.getKeys(false)) {
            if (source.isConfigurationSection(key)) {
                ConfigurationSection sourceChild = source.getConfigurationSection(key);
                if (sourceChild != null) {
                    copySection(sourceChild, target.createSection(key));
                }
            } else {
                target.set(key, source.get(key));
            }
        }
    }

    private void overlaySection(ConfigurationSection override, ConfigurationSection target) {
        for (String key : override.getKeys(false)) {
            if (override.isConfigurationSection(key)) {
                ConfigurationSection overrideChild = override.getConfigurationSection(key);
                if (overrideChild == null) continue;
                if (target.contains(key) && !target.isConfigurationSection(key)) {
                    target.set(key, null);
                }
                ConfigurationSection targetChild = target.isConfigurationSection(key)
                        ? target.getConfigurationSection(key)
                        : target.createSection(key);
                if (targetChild == null) targetChild = target.createSection(key);
                overlaySection(overrideChild, targetChild);
            } else {
                if (target.isConfigurationSection(key)) {
                    target.set(key, null);
                }
                target.set(key, override.get(key));
            }
        }
    }

    private PrivateMessagingConfig parsePrivateMessaging(@Nullable ConfigurationSection section) {
        if (section == null) {
            return PrivateMessagingConfig.disabled();
        }

        boolean enabled = section.getBoolean("enabled", false);
        java.util.Set<String> selected = new java.util.HashSet<>();

        ConfigurationSection checksSection = section.getConfigurationSection("checks");
        boolean hasCheckConfiguration = checksSection != null || section.isList("checks");
        if (checksSection != null) {
            for (String key : checksSection.getKeys(false)) {
                if (checksSection.isBoolean(key)) {
                    if (checksSection.getBoolean(key)) {
                        selected.add(key.toLowerCase(Locale.ROOT));
                    }
                    continue;
                }
                ConfigurationSection nested = checksSection.getConfigurationSection(key);
                if (nested != null) {
                    String normalizedKey = key.toLowerCase(Locale.ROOT);
                    if (normalizedKey.equals("word-filter") || normalizedKey.equals("word-filters")
                            || normalizedKey.equals("filters")) {
                        for (String filterKey : nested.getKeys(false)) {
                            if (nested.isBoolean(filterKey)) {
                                if (nested.getBoolean(filterKey)) {
                                    selected.add("word-filter:" + filterKey.toLowerCase(Locale.ROOT));
                                }
                            } else if (nested.isConfigurationSection(filterKey)
                                    && nested.getBoolean(filterKey + ".enabled", true)) {
                                selected.add("word-filter:" + filterKey.toLowerCase(Locale.ROOT));
                            }
                        }
                    }
                }
            }
        }
        if (section.isList("checks")) {
            for (String value : section.getStringList("checks")) {
                if (value != null && !value.isBlank()) {
                    selected.add(value.toLowerCase(Locale.ROOT));
                }
            }
        }
        for (String key : section.getKeys(false)) {
            if (key.equalsIgnoreCase("enabled") || key.equalsIgnoreCase("checks")) continue;
            if (section.isBoolean(key) && section.getBoolean(key)) {
                selected.add(key.toLowerCase(Locale.ROOT));
            }
        }

        // When no checks have been configured at all, the default is to only moderate links.
        if (!hasCheckConfiguration && selected.isEmpty()) {
            selected.add("links");
        }

        boolean antiCaps = selected.contains("anti-caps") || selected.contains("anti_caps") || selected.contains("caps");
        boolean antiFlood = selected.contains("anti-flood") || selected.contains("anti_flood") || selected.contains("flood");
        boolean limitedLength = selected.contains("limited-length") || selected.contains("limited_length")
                || selected.contains("length");
        boolean allWordFilters = selected.contains("word-filter") || selected.contains("word-filters")
                || selected.contains("wordfilter");
        java.util.Set<String> selectedFilters = new java.util.HashSet<>();
        for (String check : selected) {
            if (check.startsWith("word-filter:") || check.startsWith("word-filter.")
                    || check.startsWith("filters:")) {
                int separator = check.indexOf(':');
                if (separator < 0) separator = check.indexOf('.');
                if (separator >= 0 && separator + 1 < check.length()) {
                    selectedFilters.add(check.substring(separator + 1));
                }
            } else if (!check.equals("anti-caps") && !check.equals("anti_caps") && !check.equals("caps")
                    && !check.equals("anti-flood") && !check.equals("anti_flood") && !check.equals("flood")
                    && !check.equals("limited-length") && !check.equals("limited_length") && !check.equals("length")
                    && !check.equals("word-filter") && !check.equals("word-filters") && !check.equals("wordfilter")
                    && !check.equals("spam")) {
                // Any other selected check is treated as a word-filter key (e.g. "links").
                selectedFilters.add(check);
            }
        }

        return new PrivateMessagingConfig(
                enabled,
                antiCaps,
                antiFlood,
                limitedLength,
                allWordFilters,
                java.util.Set.copyOf(selectedFilters)
        );
    }

    private Checks parseChecks(@Nullable ConfigurationSection checkSection) {
        if (checkSection == null) {
            return Checks.disabled();
        }

        ConfigurationSection antiCaps = checkSection.getConfigurationSection("anti-caps");
        CapsConfig caps = antiCaps == null
                ? new CapsConfig(false, false, -1, null, List.of())
                : new CapsConfig(
                antiCaps.getBoolean("enabled", false),
                antiCaps.getBoolean("block-message", false),
                antiCaps.getInt("max-capital-letters", -1),
                parseAction(antiCaps.getConfigurationSection("action")),
                parseProgressive(antiCaps.getConfigurationSection("progressive"))
        );

        ConfigurationSection antiFlood = checkSection.getConfigurationSection("anti-flood");
        FloodConfig flood = antiFlood == null
                ? new FloodConfig(false, -1, null, List.of())
                : new FloodConfig(
                antiFlood.getBoolean("enabled", false),
                antiFlood.getInt("max-repeated-characters", -1),
                parseAction(antiFlood.getConfigurationSection("action")),
                parseProgressive(antiFlood.getConfigurationSection("progressive"))
        );

        ConfigurationSection limitedLength = checkSection.getConfigurationSection("limited-length");
        LengthConfig length = limitedLength == null
                ? new LengthConfig(-1, null, List.of())
                : new LengthConfig(
                limitedLength.getInt("length", -1),
                parseAction(limitedLength.getConfigurationSection("action")),
                parseProgressive(limitedLength.getConfigurationSection("progressive"))
        );

        ConfigurationSection spam = checkSection.getConfigurationSection("spam");
        SpamConfig spamConfig = spam == null
                ? new SpamConfig(-1, -1, 3, null, List.of())
                : new SpamConfig(
                spam.getInt("time-between-message", -1),
                spam.getInt("how-many-same-characters-to-flag", -1),
                spam.getInt("clear-message-cache-after", 3),
                parseAction(spam.getConfigurationSection("action")),
                parseProgressive(spam.getConfigurationSection("progressive"))
        );

        return new Checks(caps, flood, length, spamConfig);
    }

    private List<ProgressiveEntry> parseProgressive(@Nullable ConfigurationSection section) {
        if (section == null) return List.of();

        List<ProgressiveEntry> entries = new ArrayList<>();
        for (String key : section.getKeys(false)) {
            ConfigurationSection entrySection = section.getConfigurationSection(key);
            if (entrySection == null) continue;

            Pattern pattern;
            try {
                pattern = Pattern.compile(key);
            } catch (PatternSyntaxException exception) {
                plugin.getLogger().warning("Invalid progressive moderation regex '" + key + "': " + exception.getDescription());
                continue;
            }

            ActionPatch actionPatch = parseActionPatch(entrySection);
            Map<String, Object> values = new HashMap<>();
            for (String valueKey : entrySection.getKeys(false)) {
                if (valueKey.equals("action")) continue;
                values.put(valueKey, entrySection.get(valueKey));
            }
            entries.add(new ProgressiveEntry(pattern, actionPatch, Map.copyOf(values)));
        }
        return List.copyOf(entries);
    }

    private @Nullable ActionPatch parseActionPatch(ConfigurationSection entrySection) {
        PunishType type = null;
        String reason = null;
        Integer duration = null;
        Boolean block = null;
        String message = null;
        String tooQuickMessage = null;
        String tooSimilarMessage = null;
        boolean hasActionOverride = false;

        ConfigurationSection actionSection = entrySection.getConfigurationSection("action");
        if (actionSection != null) {
            if (actionSection.contains("action")) {
                type = PunishType.of(actionSection.getString("action"));
                hasActionOverride = true;
            }
            if (actionSection.contains("reason")) {
                reason = actionSection.getString("reason");
                hasActionOverride = true;
            }
            if (actionSection.contains("duration")) {
                duration = actionSection.getInt("duration");
                hasActionOverride = true;
            }
            if (actionSection.contains("block-message")) {
                block = actionSection.getBoolean("block-message");
                hasActionOverride = true;
            }
            if (actionSection.contains("message")) {
                message = actionSection.getString("message");
                hasActionOverride = true;
            }
            if (actionSection.contains("too-quick-message")) {
                tooQuickMessage = actionSection.getString("too-quick-message");
                hasActionOverride = true;
            }
            if (actionSection.contains("too-similiar-message")) {
                tooSimilarMessage = actionSection.getString("too-similiar-message");
                hasActionOverride = true;
            }
        } else if (entrySection.contains("action")) {
            type = PunishType.of(entrySection.getString("action"));
            hasActionOverride = true;
            if (entrySection.contains("reason")) {
                reason = entrySection.getString("reason");
            }
            if (entrySection.contains("duration")) {
                duration = entrySection.getInt("duration");
            }
            if (entrySection.contains("message")) {
                message = entrySection.getString("message");
            }
            if (entrySection.contains("too-quick-message")) {
                tooQuickMessage = entrySection.getString("too-quick-message");
            }
            if (entrySection.contains("too-similiar-message")) {
                tooSimilarMessage = entrySection.getString("too-similiar-message");
            }
        }

        if (!hasActionOverride) return null;
        return new ActionPatch(type, reason, duration, block, message, tooQuickMessage, tooSimilarMessage);
    }

    private @Nullable ActionConfig parseAction(@Nullable ConfigurationSection section) {
        if (section == null) return null;
        return new ActionConfig(
                PunishType.of(section.getString("action")),
                section.getString("reason"),
                section.getInt("duration"),
                section.getBoolean("block-message", true),
                section.getString("message"),
                section.getString("too-quick-message"),
                section.getString("too-similiar-message")
        );
    }

    private List<WordFilter> parseWordFilters(@Nullable ConfigurationSection wordFilterSection) {
        if (wordFilterSection == null) return List.of();

        List<WordFilter> filters = new ArrayList<>();
        for (String key : wordFilterSection.getKeys(false)) {
            ConfigurationSection filterSection = wordFilterSection.getConfigurationSection(key);
            if (filterSection == null) continue;
            if (!filterSection.getBoolean("enabled", true)) continue;

            ActionConfig action = parseAction(filterSection.getConfigurationSection("action"));
            List<Pattern> exclusions = compileAll(filterSection.getStringList("exclusions"));
            List<ProgressiveEntry> progressive = parseProgressive(filterSection.getConfigurationSection("progressive"));
            for (Pattern pattern : compileAll(filterSection.getStringList("patterns"))) {
                filters.add(new WordFilter(key, pattern, exclusions, action, progressive));
            }
        }
        return List.copyOf(filters);
    }

    private List<Pattern> compileAll(@Nullable List<String> rawPatterns) {
        if (rawPatterns == null || rawPatterns.isEmpty()) return List.of();

        List<Pattern> patterns = new ArrayList<>(rawPatterns.size());
        for (String rawPattern : rawPatterns) {
            try {
                patterns.add(Pattern.compile(rawPattern));
            } catch (PatternSyntaxException exception) {
                plugin.getLogger().warning("Invalid moderation pattern '" + rawPattern + "': " + exception.getDescription());
            }
        }
        return List.copyOf(patterns);
    }

    private record ActionConfig(
            PunishType type,
            @Nullable String reason,
            int duration,
            boolean block,
            @Nullable String message,
            @Nullable String tooQuickMessage,
            @Nullable String tooSimilarMessage
    ) {
    }

    private record ActionPatch(
            @Nullable PunishType type,
            @Nullable String reason,
            @Nullable Integer duration,
            @Nullable Boolean block,
            @Nullable String message,
            @Nullable String tooQuickMessage,
            @Nullable String tooSimilarMessage
    ) {
    }

    private record ProgressiveEntry(Pattern pattern, @Nullable ActionPatch action, Map<String, Object> values) {
    }

    private record CapsConfig(boolean enabled, boolean block, int max, @Nullable ActionConfig action,
                              List<ProgressiveEntry> progressive) {
    }

    private record FloodConfig(boolean enabled, int max, @Nullable ActionConfig action,
                               List<ProgressiveEntry> progressive) {
    }

    private record LengthConfig(int length, @Nullable ActionConfig action, List<ProgressiveEntry> progressive) {
    }

    private record SpamConfig(int timeBetween, int sameThreshold, int clearAfter, @Nullable ActionConfig action,
                              List<ProgressiveEntry> progressive) {
    }

    private record Checks(CapsConfig caps, FloodConfig flood, LengthConfig length, SpamConfig spam) {
        static Checks disabled() {
            return new Checks(
                    new CapsConfig(false, false, -1, null, List.of()),
                    new FloodConfig(false, -1, null, List.of()),
                    new LengthConfig(-1, null, List.of()),
                    new SpamConfig(-1, -1, 3, null, List.of())
            );
        }
    }

    private record WordFilter(String key, Pattern pattern, List<Pattern> exclusions, @Nullable ActionConfig action,
                              List<ProgressiveEntry> progressive) {
    }

    private record PrivateMessagingConfig(boolean enabled, boolean antiCaps, boolean antiFlood,
                                          boolean limitedLength, boolean allWordFilters,
                                          java.util.Set<String> wordFilters) {
        static PrivateMessagingConfig disabled() {
            return new PrivateMessagingConfig(false, false, false, false, false, java.util.Set.of());
        }
    }

    private record Settings(boolean enabled, boolean progressiveEnabled, Component messagePrefix, Checks checks,
                            List<WordFilter> wordFilters, boolean censorEnabled, boolean censorMatchLength,
                            int censorCharLength, String censorChar) {
        static Settings disabled() {
            return new Settings(false, false, Component.empty(), Checks.disabled(), List.of(), false, false, 4, "*");
        }
    }
}
