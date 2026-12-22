package com.sqdstudios.irene.util;

import com.google.common.base.Strings;
import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import com.sqdstudios.irene.api.moderation.PunishType;
import com.sqdstudios.sqdlib.paper.config.ConfigReloadable;
import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import com.sqdstudios.sqdlib.paper.util.ConfigUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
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
    /**
     * The prefix for all messages
     */
    public volatile Component messagePrefix = Component.empty();
    private volatile boolean isEnabled;
    private volatile Checks checks = Checks.disabled();
    private volatile PrivateMessagingConfig privateMessaging = PrivateMessagingConfig.disabled();
    private volatile List<WordFilter> wordFilters = List.of();
    private volatile boolean censorEnabled;
    private volatile boolean censorMatchLength;
    private volatile int censorCharLength = 4;
    private volatile String censorChar = "*";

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
        if (!isEnabled) {
            return ModerationResult.PASS;
        }

        PrivateMessagingConfig privateConfig = privateMessaging;
        if (!privateConfig.enabled) {
            return ModerationResult.PASS;
        }

        Checks current = checks;
        if (privateConfig.antiCaps && antiCapsBlock(player, message, current.caps)) {
            return ModerationResult.FAIL;
        }
        if (privateConfig.antiFlood && antiFlood(player, message, current.flood)) {
            return ModerationResult.FAIL;
        }
        if (privateConfig.limitedLength && limitedLength(player, message, current.length)) {
            return ModerationResult.FAIL;
        }
        if (privateConfig.allWordFilters && worldFilter(player, message)) {
            return ModerationResult.FAIL;
        }
        if (!privateConfig.wordFilters.isEmpty()
                && worldFilter(player, message, filter -> privateConfig.wordFilters.contains(filter.key.toLowerCase(Locale.ROOT)))) {
            return ModerationResult.FAIL;
        }
        return ModerationResult.PASS;
    }

    public ModerationResult moderateMessage(Player player, Component message) {
        if (!isEnabled) {
            return ModerationResult.PASS;
        }
        return moderateMessage(player, PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(message));
    }

    public ModerationResult moderateMessage(Player player, String message) {
        if (!isEnabled) {
            return ModerationResult.PASS;
        }

        Checks current = checks;
        boolean blocked = limitedLength(player, message, current.length)
                || antiFlood(player, message, current.flood)
                || antiCapsBlock(player, message, current.caps)
                || spam(player, message, current.spam)
                || worldFilter(player, message);

        return blocked ? ModerationResult.FAIL : ModerationResult.PASS;
    }

    private boolean antiCapsBlock(Player player, String message, CapsConfig caps) {
        if (!caps.enabled || !caps.block || caps.max < 0) return false;

        int capitalLetters = countCapitalLetters(message);
        if (capitalLetters <= caps.max) return false;

        ActionConfig action = caps.action;
        if (action == null) return false;

        action.type.punish(player, plugin, action.reason, action.duration);
        if (action.message != null) {
            player.sendMessage(ColorUtil.parse(null, messagePrefix + action.message, Map.of("a_size", caps.max, "p_size", capitalLetters)));
        }
        return true;
    }

    public Component antiCapsLowercase(Component message, String stringMessage) {
        if (!isEnabled) return message;
        CapsConfig caps = checks.caps;
        if (!caps.enabled || caps.block || caps.max < 0) return message;

        if (countCapitalLetters(stringMessage) <= caps.max) return message;

        return message.replaceText(builder -> builder
                .match(UPPERCASE_PATTERN)
                .replacement((matchResult, componentBuilder) ->
                        componentBuilder.content(matchResult.group().toLowerCase(Locale.ROOT)).build()));
    }

    private boolean antiFlood(Player player, String message, FloodConfig flood) {
        if (!flood.enabled || flood.max <= 0) return false;
        ActionConfig action = flood.action;
        if (action == null) return false;
        if (!hasRepeatedCharacters(message, flood.max)) return false;

        action.type.punish(player, plugin, action.reason, action.duration);
        messagePlayer(player, action.message);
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

    private boolean limitedLength(Player player, String message, LengthConfig limitedLength) {
        if (limitedLength.length < 0) return false;
        if (message.length() <= limitedLength.length) return false;

        ActionConfig action = limitedLength.action;
        if (action == null) return false;

        action.type.punish(player, plugin, action.reason, action.duration);
        if (action.message != null) {
            player.sendMessage(ColorUtil.parse(null, messagePrefix + action.message, Map.of("a_size", limitedLength.length, "p_size", message.length())));
        }
        return action.block;
    }

    private boolean spam(Player player, String message, SpamConfig spamSection) {
        ActionConfig action = spamSection.action;
        if (action == null) return false;
        if (spamSection.timeBetween <= 0 && spamSection.sameThreshold <= 0) return false;

        final UUID uuid = player.getUniqueId();
        final long nowMillis = System.currentTimeMillis();

        boolean spam = false;

        Long oldMessageMillis = spamSection.timeBetween > 0 ? oldMessageTime.put(uuid, nowMillis) : null;
        if (oldMessageMillis != null
                && spamSection.timeBetween > 0
                && nowMillis - oldMessageMillis < spamSection.timeBetween * 1000L) {
            action.type.punish(player, plugin, action.reason, action.duration);
            messagePlayer(player, action.tooQuickMessage);
            spam = action.block;
        }

        boolean tooSimilar = false;
        if (spamSection.sameThreshold > 0) {
            List<String> messageList = messageMap.computeIfAbsent(
                    uuid, _ -> Collections.synchronizedList(new ArrayList<>())
            );

            synchronized (messageList) {
                for (String previous : messageList) {
                    if (previous.equalsIgnoreCase(message)
                            || countCommonCharacters(previous, message) >= spamSection.sameThreshold) {
                        tooSimilar = action.block;
                        action.type.punish(player, plugin, action.reason, action.duration);
                        messagePlayer(player, action.tooSimilarMessage);
                        break;
                    }
                }

                if (messageList.size() >= spamSection.clearAfter) {
                    messageList.clear();
                }
                messageList.add(message);
            }
        }

        return spam || tooSimilar;
    }

    @SuppressWarnings("all")
    public boolean worldFilter(Player player, String message) {
        return worldFilter(player, message, null);
    }

    private boolean worldFilter(Player player, String message, @Nullable Predicate<WordFilter> selector) {
        if (!isEnabled) return false;

        for (WordFilter filter : wordFilters) {
            if (selector != null && !selector.test(filter)) continue;
            ActionConfig action = filter.action;
            if (action == null) continue;
            if (!filter.pattern.matcher(message).find()) continue;
            if (isExcluded(filter, message)) continue;

            messagePlayer(player, action.message);
            action.type.punish(player, plugin, action.reason, action.duration);
            return action.block;
        }
        return false;
    }

    public Component censorWordFilter(Component message, String stringMessage) {
        if (!isEnabled) return message;
        if (!censorEnabled) return message;

        List<WordFilter> filters = wordFilters;
        if (filters.isEmpty()) return message;

        Component result = message;
        String censorCharacter = censorChar;

        for (WordFilter filter : filters) {
            Matcher matcher = filter.pattern.matcher(stringMessage);
            if (!matcher.find()) continue;
            if (isExcluded(filter, stringMessage)) continue;

            String matched = matcher.group();
            if (matched.isEmpty()) continue;

            int length = censorMatchLength ? matched.length() : censorCharLength;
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

    private void messagePlayer(Player player, @Nullable String message) {
        if (message == null || message.isEmpty()) return;
        player.sendMessage(messagePrefix.append(ColorUtil.parse(message)));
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

        this.isEnabled = config.getBoolean("moderation.enabled", false);
        this.messagePrefix = config.getRichMessage("moderation.messages-prefix", Component.empty());
        this.checks = parseChecks(config.getConfigurationSection("moderation.checks"));

        this.censorEnabled = config.getBoolean("moderation.censor.enabled", false);
        this.censorMatchLength = config.getBoolean("moderation.censor.match-censored-length", false);
        this.censorCharLength = config.getInt("moderation.censor.censor-char-length", 4);
        this.censorChar = config.getString("moderation.censor.censor-char", "*");

        this.wordFilters = parseWordFilters(config.getConfigurationSection("moderation.word-filter"));
        this.privateMessaging = parsePrivateMessaging(config.getConfigurationSection("moderation.private-messaging"));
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
                ? new CapsConfig(false, false, -1, null)
                : new CapsConfig(
                antiCaps.getBoolean("enabled", false),
                antiCaps.getBoolean("block-message", false),
                antiCaps.getInt("max-capital-letters", -1),
                parseAction(antiCaps.getConfigurationSection("action"))
        );

        ConfigurationSection antiFlood = checkSection.getConfigurationSection("anti-flood");
        FloodConfig flood = antiFlood == null
                ? new FloodConfig(false, -1, null)
                : new FloodConfig(
                antiFlood.getBoolean("enabled", false),
                antiFlood.getInt("max-repeated-characters", -1),
                parseAction(antiFlood.getConfigurationSection("action"))
        );

        ConfigurationSection limitedLength = checkSection.getConfigurationSection("limited-length");
        LengthConfig length = limitedLength == null
                ? new LengthConfig(-1, null)
                : new LengthConfig(
                limitedLength.getInt("length", -1),
                parseAction(limitedLength.getConfigurationSection("action"))
        );

        ConfigurationSection spam = checkSection.getConfigurationSection("spam");
        SpamConfig spamConfig = spam == null
                ? new SpamConfig(-1, -1, 3, null)
                : new SpamConfig(
                spam.getInt("time-between-message", -1),
                spam.getInt("how-many-same-characters-to-flag", -1),
                spam.getInt("clear-message-cache-after", 3),
                parseAction(spam.getConfigurationSection("action"))
        );

        return new Checks(caps, flood, length, spamConfig);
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

            ActionConfig action = parseAction(filterSection.getConfigurationSection("action"));
            List<Pattern> exclusions = compileAll(filterSection.getStringList("exclusions"));
            for (Pattern pattern : compileAll(filterSection.getStringList("patterns"))) {
                filters.add(new WordFilter(key, pattern, exclusions, action));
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

    private record CapsConfig(boolean enabled, boolean block, int max, @Nullable ActionConfig action) {
    }

    private record FloodConfig(boolean enabled, int max, @Nullable ActionConfig action) {
    }

    private record LengthConfig(int length, @Nullable ActionConfig action) {
    }

    private record SpamConfig(int timeBetween, int sameThreshold, int clearAfter, @Nullable ActionConfig action) {
    }

    private record Checks(CapsConfig caps, FloodConfig flood, LengthConfig length, SpamConfig spam) {
        static Checks disabled() {
            return new Checks(
                    new CapsConfig(false, false, -1, null),
                    new FloodConfig(false, -1, null),
                    new LengthConfig(-1, null),
                    new SpamConfig(-1, -1, 3, null)
            );
        }
    }

    private record WordFilter(String key, Pattern pattern, List<Pattern> exclusions, @Nullable ActionConfig action) {
    }

    private record PrivateMessagingConfig(boolean enabled, boolean antiCaps, boolean antiFlood,
                                          boolean limitedLength, boolean allWordFilters,
                                          java.util.Set<String> wordFilters) {
        static PrivateMessagingConfig disabled() {
            return new PrivateMessagingConfig(false, false, false, false, false, java.util.Set.of());
        }
    }
}
