package com.sqdstudios.irene.renderer;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.model.ChatSettings;
import com.sqdstudios.irene.util.ChatUtil;
import com.sqdstudios.irene.util.LuckPermsUtil;
import com.sqdstudios.irene.util.ModerationUtil;
import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import io.papermc.paper.chat.ChatRenderer;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.luckperms.api.cacheddata.CachedMetaData;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.node.NodeType;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

public class PreviewRenderer {
    private static final boolean IS_PAPI_ENABLED = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    private final Plugin plugin;
    private final LuckPermsUtil luckPermsUtil;
    private final ChatUtil chatUtil;
    private final ModerationUtil moderationUtil;

    public PreviewRenderer(Plugin plugin, LuckPermsUtil luckPermsUtil, ChatUtil chatUtil, ModerationUtil moderationUtil) {
        this.plugin = plugin;
        this.luckPermsUtil = luckPermsUtil;
        this.chatUtil = chatUtil;
        this.moderationUtil = moderationUtil;
    }

    public @NonNull Component preview(@Nullable Player source, Component message, String group) {
        if (!(plugin instanceof IrenePlugin irenePlugin)) {
            return message;
        }

        final ChatSettings settings = irenePlugin.chatSettings();
        final ChatFormatRegistry formats = irenePlugin.chatFormats();

        message = ChatMessageProcessor.process(message, source, settings, chatUtil, moderationUtil);

        String stringFormat = formats.deparsed(group);
        if (stringFormat == null) {
            LoggerUtil.log(LogType.WARNING, "Could not find format for group, sending the processed message for preview");
            if (source != null) {
                return ChatRenderer.defaultRenderer().render(source, source.displayName(), message, Bukkit.getConsoleSender());
            }
            return message;
        }

        if (IS_PAPI_ENABLED && source != null) {
            String replacement = PlaceholderAPI.setPlaceholders(source, stringFormat);
            replacement = PlaceholderAPI.setRelationalPlaceholders(source, source, replacement);
            stringFormat = replacement;
        }

        final Map<String, String> placeholders = new HashMap<>();
        Group groupLp = luckPermsUtil.luckPerms().getGroupManager().getGroup(group);

        AtomicReference<String> prefix = new AtomicReference<>("");
        AtomicReference<String> suffix = new AtomicReference<>("");

        if (groupLp != null) {
            groupLp.getNodes().forEach(node -> {
                if (node.getType() == NodeType.PREFIX) {
                    prefix.set(node.getKey());
                } else if (node.getType() == NodeType.SUFFIX) {
                    suffix.set(node.getKey());
                }
            });
        } else if (source != null) {
            source.sendMessage(ColorUtil.parse("<red>Could not find Luckperms group with that name. Continuing with empty Prefix and Suffix"));
        }

        placeholders.put("prefix", prefix.get());
        placeholders.put("suffix", suffix.get());
        if (source != null) {
            placeholders.put("name", source.getName());
        }
        placeholders.put("group", group);

        // Find meta tag references %meta-key% and replace them with their values
        if (source != null) {
            CachedMetaData metaData = luckPermsUtil.getCachedMetaData(source);
            for (Map.Entry<String, List<String>> meta : metaData.getMeta().entrySet()) {
                List<String> values = meta.getValue();
                if (values.isEmpty()) {
                    continue;
                }
                placeholders.put("%" + meta.getKey() + "%", values.getFirst());
            }
        }

        Component finalMessage = message;
        if (formats.enabled()) {
            return ColorUtil.parse(source, stringFormat, placeholders).replaceText(builder -> {
                builder.matchLiteral("%message%");
                builder.replacement(finalMessage);
            });
        }

        if (source != null) {
            return ChatRenderer.defaultRenderer().render(source, source.displayName(), message, Bukkit.getConsoleSender());
        }
        return message;
    }
}
