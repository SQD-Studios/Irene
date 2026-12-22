package com.sqdstudios.irene.renderer;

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
import java.util.regex.Pattern;

/**
 * Shared message processing pipeline used by both {@link IreneChatRenderer} and
 * {@link PreviewRenderer} so the two render paths cannot drift apart.
 */
final class ChatMessageProcessor {

    private static final MiniMessage MM_DEFAULT = MiniMessage.miniMessage(MiniMessage.Preset.DEFAULT);
    private static final MiniMessage MM_FORMATTED_TEXT = MiniMessage.miniMessage(MiniMessage.Preset.FORMATTED_TEXT);
    private static final MiniMessage MM_NON_INTERACTABLE = MiniMessage.miniMessage(MiniMessage.Preset.NON_INTERACTABLE);
    private static final PlainTextComponentSerializer PLAIN_TEXT_COMPONENT_SERIALIZER = PlainTextComponentSerializer.plainText();

    private ChatMessageProcessor() {
    }

    static Component process(Component message, @Nullable Player source, ChatSettings settings,
                             ChatUtil chatUtil, ModerationUtil moderationUtil) {
        final String miniMessageMode = miniMessageMode(settings, source);
        if (miniMessageMode != null) {
            String stringMessage = PLAIN_TEXT_COMPONENT_SERIALIZER.serialize(message);
            message = switch (miniMessageMode) {
                case "NON_INTERACTABLE" -> MM_NON_INTERACTABLE.deserialize(stringMessage);
                case "FORMATTED_TEXT" -> MM_FORMATTED_TEXT.deserialize(stringMessage);
                default -> MM_DEFAULT.deserialize(stringMessage);
            };
        }

        message = moderationUtil.antiCapsLowercase(message);

        // Emojis must run before chat-head name substitution. The substitution splits a
        // placeholder such as :Name: into separate components, and the emoji matcher cannot
        // span those component boundaries afterwards.
        if (settings.emojisEnabled()) {
            message = ChatUtil.emojiPlaceholder(
                    message,
                    settings.emojiCharacter(),
                    settings.emojiItems(),
                    settings.emojiPlayerHeads()
            );
        }

        if (settings.chatHeadsEnabled() && source != null) {
            String type = settings.chatHeadsType();
            Component head = Component.object(ObjectContents.playerHead(source.getName()));
            if ("message".equals(type)) {
                message = head.append(message);
            } else if ("name".equals(type)) {
                String playerName = source.getName();
                String pingChar = settings.pingsEnabled() ? settings.pingCharacter() : "";
                Pattern namePattern;
                if (pingChar.isEmpty()) {
                    namePattern = Pattern.compile(Pattern.quote(playerName));
                } else {
                    namePattern = Pattern.compile("(?<!" + Pattern.quote(pingChar) + ")" + Pattern.quote(playerName));
                }
                message = message.replaceText(builder -> {
                    builder.match(namePattern);
                    builder.replacement(head.append(Component.text(playerName)));
                });
            }
        }

        if (settings.emojiCurrentItem() && source != null) {
            ItemStack hand = source.getInventory().getItemInMainHand();
            if (hand.getType() != Material.AIR) {
                message = message.replaceText(i -> {
                    i.matchLiteral("[item]");
                    i.replacement(hand.displayName().hoverEvent(hand));
                });
            }
        }

        if (settings.pingsEnabled()) {
            message = chatUtil.pingCheck(message, settings.pingCharacter());
        }

        message = moderationUtil.censorWordFilter(message);

        return message;
    }

    static @Nullable String miniMessageMode(ChatSettings settings, @Nullable Player source) {
        String mode = settings.miniMessageFormatting();
        if (source != null) {
            if (source.hasPermission("irene.minimessage.bypass.default")) {
                mode = "DEFAULT";
            } else if (source.hasPermission("irene.minimessage.bypass.formattedtext")) {
                mode = "FORMATTED_TEXT";
            } else if (source.hasPermission("irene.minimessage.bypass.noninteractable")) {
                mode = "NON_INTERACTABLE";
            }
        }

        return switch (mode.toUpperCase(Locale.ROOT)) {
            case "NON_INTERACTABLE", "FORMATTED_TEXT", "DEFAULT" -> mode.toUpperCase(Locale.ROOT);
            default -> null;
        };
    }
}
