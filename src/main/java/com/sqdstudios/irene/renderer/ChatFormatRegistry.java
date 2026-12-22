package com.sqdstudios.irene.renderer;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.model.FormatConfig;
import com.sqdstudios.irene.model.HoverConfig;
import com.sqdstudios.sqdlib.paper.config.ConfigReloadable;
import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Pre-parses the configured chat formats once instead of on every message.
 * <p>
 * The old renderer rebuilt a {@link FormatConfig}, parsed the MiniMessage format and serialized it
 * back to a string for every single chat message. Formats only change on reload, so they can be
 * cached here.
 */
@NullMarked
public final class ChatFormatRegistry implements ConfigReloadable {

    private final IrenePlugin plugin;

    private volatile Map<String, FormatConfig> formats = Map.of();
    private volatile Map<String, String> deparsedFormats = Map.of();
    private volatile boolean enabled = true;
    private volatile @Nullable FormatConfig defaultFormat;
    private volatile @Nullable String defaultDeparsedFormat;

    public ChatFormatRegistry(IrenePlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration config = plugin.getConfig();

        final Map<String, FormatConfig> newFormats = new HashMap<>();
        final Map<String, String> newDeparsed = new HashMap<>();

        ConfigurationSection section = config.getConfigurationSection("chat-formats.formats");
        if (section != null) {
            for (String group : section.getKeys(false)) {
                String formatString = section.getString(group);
                if (formatString == null) {
                    continue;
                }

                FormatConfig formatConfig = new FormatConfig(
                        ColorUtil.parse(formatString),
                        new HoverConfig(
                                config.getString("chat-formats.hover." + group + ".click-command", null),
                                config.getString("chat-formats.hover." + group + ".message", null)
                        )
                );

                newFormats.put(group, formatConfig);
                newDeparsed.put(group, ColorUtil.deParse(formatConfig.getFormat()));
            }
        }

        this.enabled = config.getBoolean("chat-formats.enabled", true);
        this.formats = Map.copyOf(newFormats);
        this.deparsedFormats = Map.copyOf(newDeparsed);
        this.defaultFormat = newFormats.get("default");
        this.defaultDeparsedFormat = newDeparsed.get("default");

        if (defaultFormat == null) {
            LoggerUtil.log(LogType.WARNING, "No default chat format found in config! Please define at least a 'default' format.");
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public @Nullable FormatConfig format(@Nullable String group) {
        if (group != null) {
            FormatConfig format = formats.get(group);
            if (format != null) {
                return format;
            }
        }
        return defaultFormat;
    }

    /**
     * @return the pre-serialized format for the group, or {@code null} if no format is configured.
     */
    public @Nullable String deparsed(@Nullable String group) {
        if (group != null) {
            String format = deparsedFormats.get(group);
            if (format != null) {
                return format;
            }
        }
        return defaultDeparsedFormat;
    }
}
