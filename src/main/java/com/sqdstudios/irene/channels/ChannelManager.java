package com.sqdstudios.irene.channels;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.api.channel.ChannelService;
import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.channels.generic.CustomChatChannel;
import com.sqdstudios.irene.channels.generic.GenericChatChannel;
import com.sqdstudios.irene.channels.generic.LocalChatChannel;
import com.sqdstudios.sqdlib.paper.config.ConfigReloadable;
import com.sqdstudios.sqdlib.paper.util.ConfigUtil;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class ChannelManager implements ChannelService, ConfigReloadable {

    public final boolean isEnabled;
    private final ConcurrentHashMap<Class<? extends ChatChannel>, Collection<ChatChannel>> channels = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ChatChannel> channelNames = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> setCommandToClass = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, ChatChannel> players = new ConcurrentHashMap<>();
    private final IrenePlugin plugin;
    public ConfigurationSection config;
    private String defaultChannelName;
    private volatile @Nullable ChatChannel defaultChannel;

    public ChannelManager(IrenePlugin plugin) {
        this.plugin = plugin;

        this.config = ConfigUtil.loadOrAdapt(plugin, "channels.yml", List.of("custom-channels."));
        this.isEnabled = config.getBoolean("enabled");
        this.defaultChannelName = config.getString("default-channel", "global");

        if (isEnabled) {
            if (config.isConfigurationSection("local")) {
                registerChannelUnsafe(new LocalChatChannel(config));
            }

            ConfigurationSection customChannels = config.getConfigurationSection("custom-channels");
            if (customChannels != null) {
                customChannels.getKeys(false).forEach(key ->
                        registerChannelUnsafe(new CustomChatChannel(key, config))
                );
            }
        }
        refreshDefaultChannel();
    }

    public @Nullable ChatChannel fromSetCommand(String name) {
        return fromName(setCommandToClass.get(name));
    }


    @Override
    public @Nullable ChatChannel fromName(@NonNull String name) {
        return channelNames.get(name);
    }

    public @Nullable ChatChannel getDefaultChannel() {
        return defaultChannel;
    }

    private void refreshDefaultChannel() {
        ChatChannel channel = fromName(defaultChannelName);
        this.defaultChannel = channel != null && channel.isEnabled() ? channel : null;
    }

    @Override
    public boolean isInChatChannel(@NonNull Player player) {
        return getChannel(player) != null;
    }

    @Override
    public boolean isInChatChannel(@NonNull Player player, @NonNull ChatChannel channel) {
        ChatChannel chatChannel = getChannel(player);
        return channel.equals(chatChannel);
    }

    @Override
    public @Nullable ChatChannel getChannel(@NonNull Player player) {
        ChatChannel channel = players.get(player.getUniqueId());
        return channel != null ? channel : getDefaultChannel();
    }

    /**
     * @return whether every audience can see messages sent to this channel, so the per-viewer
     * channel predicate can be skipped entirely.
     */
    public boolean canSkipAudienceFiltering(@Nullable ChatChannel channel) {
        if (channel == null) {
            return true;
        }
        if (!(channel instanceof GenericChatChannel generic) || !generic.hasUnrestrictedVisibility()) {
            return false;
        }
        ChatChannel defaultChannel = getDefaultChannel();
        if (defaultChannel == null || !channel.equals(defaultChannel)) {
            return false;
        }
        // Players without an explicit channel use the default channel.
        for (ChatChannel assigned : players.values()) {
            if (!channel.equals(assigned)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void addToChatChannel(@NonNull Player player, @NonNull ChatChannel channel) {
        players.put(player.getUniqueId(), channel);
    }

    @Override
    public void removeFromChatChannels(@NonNull Player player) {
        players.remove(player.getUniqueId());
    }

    @Override
    public @NonNull ConcurrentHashMap<Class<? extends ChatChannel>, Collection<ChatChannel>> channels() {
        return channels;
    }

    @Override
    public void registerChannel(@NonNull ChatChannel channel) {
        if (channel.isEnabled())
            registerChannelUnsafe(channel);
    }

    @Override
    public void unregisterChannel(@NonNull ChatChannel channel) {
        if (!channel.isEnabled())
            unregisterChannelUnsafe(channel);
    }

    @Override
    public boolean isChannelRegistered(@NonNull ChatChannel channel) {
        return isChannelRegistered(channel.getClass());
    }

    @Override
    public boolean isChannelRegistered(@NonNull Class<? extends ChatChannel> channel) {
        return channels.containsKey(channel);
    }

    public void reload() {
        this.config = ConfigUtil.loadDataFile(plugin, "channels.yml");
        channels.values().forEach(channelCollection ->
                channelCollection.forEach(channel -> {
                    if (channel instanceof GenericChatChannel genericChannel) {
                        genericChannel.reload(config);
                    }
                })
        );
        this.defaultChannelName = config.getString("default-channel", "global");
        players.values().removeIf(channel -> !isChannelRegistered(channel) || !channel.isEnabled());
        refreshDefaultChannel();
    }

    @Override
    public void registerChannelUnsafe(@NonNull ChatChannel channel) {
        Collection<ChatChannel> classChannels = channels.computeIfAbsent(channel.getClass(), _ -> new CopyOnWriteArrayList<>());
        if (!classChannels.contains(channel)) {
            classChannels.add(channel);
        }
        setCommandToClass.put(channel.setCommand(), channel.name());
        channelNames.put(channel.name(), channel);
        refreshDefaultChannel();
    }

    @Override
    public void unregisterChannelUnsafe(@NonNull ChatChannel channel) {
        Collection<ChatChannel> classChannels = channels.get(channel.getClass());
        if (classChannels == null) return;
        classChannels.remove(channel);
        if (classChannels.isEmpty()) {
            channels.remove(channel.getClass());
            channelNames.remove(channel.name());
            setCommandToClass.remove(channel.setCommand());
        }
        players.values().removeIf(c -> c.equals(channel));
        refreshDefaultChannel();
    }
}
