package com.sqdstudios.irene.renderer;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.model.ChatSettings;
import com.sqdstudios.irene.util.ChatUtil;
import com.sqdstudios.irene.util.LuckPermsUtil;
import com.sqdstudios.irene.util.ModerationUtil;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import io.papermc.paper.chat.ChatRenderer;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import net.luckperms.api.cacheddata.CachedMetaData;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class IreneChatRenderer implements ChatRenderer {

    private final IrenePlugin plugin;
    private final LuckPermsUtil luckPermsUtil;
    private final ChatUtil chatUtil;
    private final ModerationUtil moderationUtil;
    private final boolean shouldAddDeleteButton;
    private final @Nullable ChatChannel channel;
    private @Nullable SignedMessage signature;

    public IreneChatRenderer(IrenePlugin plugin, LuckPermsUtil luckPermsUtil, ChatUtil chatUtil,
                             @Nullable SignedMessage signature, ModerationUtil moderationUtil,
                             boolean shouldAddDeleteButton) {
        this(plugin, luckPermsUtil, chatUtil, signature, moderationUtil, shouldAddDeleteButton, null);
    }

    public IreneChatRenderer(IrenePlugin plugin, LuckPermsUtil luckPermsUtil, ChatUtil chatUtil,
                             @Nullable SignedMessage signature, ModerationUtil moderationUtil,
                             boolean shouldAddDeleteButton, @Nullable ChatChannel channel) {
        this.plugin = plugin;
        this.luckPermsUtil = luckPermsUtil;
        this.chatUtil = chatUtil;
        this.signature = signature;
        this.moderationUtil = moderationUtil;
        this.shouldAddDeleteButton = shouldAddDeleteButton;
        this.channel = channel;
    }

    public void setSignature(@Nullable SignedMessage signature) {
        this.signature = signature;
    }

    /**
     * This renders the message once, when a message is sent so it isn't rendering the message on every player which views it which may slow the message if the server has a lot of players
     * (Which is rare with my plugins). For certain features like chat reporting and relational placeholders it will still render a part of it for every player (which uses less
     * resources than the whole message)
     */
    public @NonNull Component render(@NonNull Player source, @NonNull Component message) {
        final ChatSettings settings = plugin.chatSettings();
        final ChatFormatRegistry formats = plugin.chatFormats();

        message = ChatMessageProcessor.process(message, source, settings, chatUtil, moderationUtil, channel);

        final CachedMetaData metaData = luckPermsUtil.getCachedMetaData(source);
        final String primaryGroup = metaData.getPrimaryGroup();
        if (primaryGroup == null || primaryGroup.isEmpty()) {
            LoggerUtil.log(LogType.WARNING, "Player " + source.getName() + " has no primary group set.");
            return ChatRenderer.defaultRenderer().render(source, source.displayName(), message, Bukkit.getConsoleSender());
        }

        String stringFormat = formats.deparsed(primaryGroup);
        if (stringFormat == null) {
            LoggerUtil.log(LogType.WARNING, "Could not find format for player, sending the processed message for " + source.getName());
            return ChatRenderer.defaultRenderer().render(source, source.displayName(), message, Bukkit.getConsoleSender());
        }

        final Map<String, String> placeholders = new LinkedHashMap<>(8);
        placeholders.put("prefix", Objects.requireNonNullElse(metaData.getPrefix(), ""));
        placeholders.put("suffix", Objects.requireNonNullElse(metaData.getSuffix(), ""));
        placeholders.put("name", source.getName());
        placeholders.put("group", primaryGroup);

        // Find meta tag references %meta-key% and replace them with their values
        if (stringFormat.indexOf('%') >= 0) {
            for (Map.Entry<String, List<String>> meta : metaData.getMeta().entrySet()) {
                List<String> values = meta.getValue();
                if (values.isEmpty()) {
                    continue;
                }
                String key = meta.getKey();
                if (stringFormat.indexOf('%' + key + '%') < 0 && stringFormat.indexOf("%%" + key + "%%") < 0) {
                    continue;
                }
                // We only map the first value for each meta key
                placeholders.put("%" + key + "%", values.getFirst());
            }
        }

        Component finalMessage = message;
        if (formats.enabled()) {
            return ChatFormatParser.parse(source, stringFormat, placeholders).replaceText(builder -> {
                builder.matchLiteral("%message%");
                builder.replacement(finalMessage);
            });
        }

        return ChatRenderer.defaultRenderer().render(source, source.displayName(), message, Bukkit.getConsoleSender());
    }

    @Override
    public @NonNull Component render(@NonNull Player source, @NonNull Component sourceDisplayName, @NonNull Component message, @NonNull Audience viewer) {
        if (signature != null && shouldAddDeleteButton && chatUtil.isEnabled && source.equals(viewer)) {
            message = message.append(chatUtil.createDeleteButton(signature, source, viewer));
        }

        return message;
    }
}
