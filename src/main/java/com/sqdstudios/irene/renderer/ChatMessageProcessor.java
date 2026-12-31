package com.sqdstudios.irene.renderer;

import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.model.ChatSettings;
import com.sqdstudios.irene.util.ChatUtil;
import com.sqdstudios.irene.util.ModerationUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

final class ChatMessageProcessor {

    private static final MiniMessage MM_DEFAULT = MiniMessage.miniMessage(MiniMessage.Preset.DEFAULT);
    private static final MiniMessage MM_FORMATTED_TEXT = MiniMessage.miniMessage(MiniMessage.Preset.FORMATTED_TEXT);
    private static final MiniMessage MM_NON_INTERACTABLE = MiniMessage.miniMessage(MiniMessage.Preset.NON_INTERACTABLE);
    private static final PlainTextComponentSerializer PLAIN_TEXT_COMPONENT_SERIALIZER = PlainTextComponentSerializer.plainText();
    private static final Map<String, Pattern> NAME_PATTERNS = new ConcurrentHashMap<>();

    private ChatMessageProcessor() {
    }

    static Component process(Component message, @Nullable Player source, ChatSettings settings,
                             ChatUtil chatUtil, ModerationUtil moderationUtil) {
        return process(message, source, settings, chatUtil, moderationUtil, null);
    }

    static Component process(Component message, @Nullable Player source, ChatSettings settings,
                             ChatUtil chatUtil, ModerationUtil moderationUtil, @Nullable ChatChannel channel) {
        final String miniMessageMode = miniMessageMode(settings, source);
        String moderationStringMessage;
        if (miniMessageMode != null) {
            String stringMessage = PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(message);
            if (stringMessage.indexOf('<') < 0) {
                // Without a tag opener MiniMessage cannot produce anything other than plain text,
                // so skip the parser (the common case for ordinary player messages).
                message = stringMessage.isEmpty() ? Component.empty() : Component.text(stringMessage);
                moderationStringMessage = stringMessage;
            } else {
                message = switch (miniMessageMode) {
                    case "NON_INTERACTABLE" -> MM_NON_INTERACTABLE.deserialize(stringMessage);
                    case "FORMATTED_TEXT" -> MM_FORMATTED_TEXT.deserialize(stringMessage);
                    default -> MM_DEFAULT.deserialize(stringMessage);
                };
                moderationStringMessage = PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(message);
            }
        } else {
            moderationStringMessage = PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(message);
        }
        Component moderated = moderationUtil.antiCapsLowercase(message, moderationStringMessage, source, channel);
        if (moderated != message) {
            message = moderated;
            moderationStringMessage = PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(message);
        }
        moderated = moderationUtil.censorWordFilter(message, moderationStringMessage, channel);
        if (moderated != message) {
            message = moderated;
            moderationStringMessage = PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(message);
        }

        // Emojis must run before chat-head name substitution. The substitution splits a
        // placeholder such as :Name: into separate components, and the emoji matcher cannot
        // span those component boundaries afterwards.
        if (settings.emojisEnabled() && moderationStringMessage.contains(settings.emojiCharacter())) {
            message = ChatUtil.emojiPlaceholder(
                    message,
                    settings.emojiCharacter(),
                    settings.emojiItems(),
                    settings.emojiPlayerHeads()
            );
        }

        if (settings.chatHeadsEnabled() && source != null) {
            String type = settings.chatHeadsType();
            if ("message".equals(type)) {
                message = Component.object(ObjectContents.playerHead(source.getName())).append(message);
            } else if ("name".equals(type)) {
                String playerName = source.getName();
                if (containsIgnoreCase(moderationStringMessage, playerName)) {
                    Component head = Component.object(ObjectContents.playerHead(playerName));
                    String pingChar = settings.pingsEnabled() ? settings.pingCharacter() : "";
                    Pattern namePattern = namePattern(playerName, pingChar);
                    message = message.replaceText(builder -> {
                        builder.match(namePattern);
                        builder.replacement(head.append(Component.text(playerName)));
                    });
                }
            }
        }

        if (settings.emojiCurrentItem() && source != null && moderationStringMessage.contains("[item]")) {
            ItemStack hand = source.getInventory().getItemInMainHand();
            if (hand.getType() != Material.AIR) {
                message = message.replaceText(i -> {
                    i.matchLiteral("[item]");
                    i.replacement((_, _) -> hand.displayName().hoverEvent(hand));
                });
            }
        }

        if (settings.pingsEnabled() && moderationStringMessage.contains(settings.pingCharacter())) {
            message = chatUtil.pingCheck(message, settings.pingCharacter());
        }

        return message;
    }

    private static Pattern namePattern(String playerName, String pingChar) {
        String key = (pingChar.isEmpty() ? "" : pingChar) + '\u0000' + playerName;
        Pattern pattern = NAME_PATTERNS.get(key);
        if (pattern != null) {
            return pattern;
        }
        if (pingChar.isEmpty()) {
            pattern = Pattern.compile(Pattern.quote(playerName));
        } else {
            pattern = Pattern.compile("(?<!" + Pattern.quote(pingChar) + ")" + Pattern.quote(playerName));
        }
        if (NAME_PATTERNS.size() > 4096) {
            NAME_PATTERNS.clear();
        }
        NAME_PATTERNS.put(key, pattern);
        return pattern;
    }

    private static boolean containsIgnoreCase(String text, String needle) {
        int needleLength = needle.length();
        if (needleLength == 0) {
            return true;
        }
        int limit = text.length() - needleLength;
        if (limit < 0) {
            return false;
        }
        for (int i = 0; i <= limit; i++) {
            if (text.regionMatches(true, i, needle, 0, needleLength)) {
                return true;
            }
        }
        return false;
    }

    static @Nullable String miniMessageMode(ChatSettings settings, @Nullable Player source) {
        String mode = settings.miniMessageFormatting();
        String normalized = mode.toUpperCase(Locale.ROOT);
        boolean supported = switch (normalized) {
            case "NON_INTERACTABLE", "FORMATTED_TEXT", "DEFAULT" -> true;
            default -> false;
        };
        // DEFAULT is the most permissive mode, so a bypass permission cannot change the result.
        if (supported && normalized.equals("DEFAULT")) {
            return "DEFAULT";
        }
        if (source == null) {
            return supported ? normalized : null;
        }
        if (source.hasPermission("irene.minimessage.bypass.default")) {
            return "DEFAULT";
        }
        if (source.hasPermission("irene.minimessage.bypass.formattedtext")) {
            return "FORMATTED_TEXT";
        }
        if (!normalized.equals("NON_INTERACTABLE")
                && source.hasPermission("irene.minimessage.bypass.noninteractable")) {
            return "NON_INTERACTABLE";
        }
        return supported ? normalized : null;
    }
}
