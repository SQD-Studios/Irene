package net.chamosmp.irene.channels;

import com.sqdstudios.irene.api.channel.ChannelService;
import com.sqdstudios.irene.api.channel.ChatChannel;
import net.chamosmp.irene.IrenePlugin;
import net.chamosmp.irene.channels.generic.GenericChatChannel;
import net.chamosmp.irene.channels.generic.LocalChatChannel;
import net.chamosmp.sqdlib.paper.util.ConfigUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.*;

public class ChannelManager implements ChannelService {

    private final HashMap<Class<? extends ChatChannel>, Collection<ChatChannel>> channels = new HashMap<>();

    private final HashMap<UUID, ChatChannel> players = new HashMap<>();

    private final IrenePlugin plugin;

    public final boolean isEnabled;

    public ConfigurationSection config;

    public ChannelManager(IrenePlugin plugin) {
        this.plugin = plugin;

        this.config = ConfigUtil.loadOrAdapt(plugin, "channels.yml");
        this.isEnabled = config.getBoolean("enabled");

        if (isEnabled) {
            registerChannelUnsafe(new LocalChatChannel(config));
        }

        ConfigurationSection customChannels = config.getConfigurationSection("custom-channels");
        if (customChannels != null) {
            customChannels.getKeys(false).forEach(key -> {
                GenericChatChannel genericChatChannel = new GenericChatChannel() {
                    @Override
                    public void reload(ConfigurationSection section) {

                    }

                    @Override
                    public String permission() {
                        return customChannels.getString(key + ".permission", "");
                    }

                    @Override
                    public @NonNull String name() {
                        return customChannels.getString(key + ".name", "");
                    }

                    @Override
                    public boolean isSeparateCommand() {
                        return customChannels.getBoolean(key + ".is-separate-command");
                    }

                    @Override
                    public @NonNull String setCommand() {
                        return customChannels.getString(key + ".set-command", "");
                    }

                    @Override
                    public @Nullable Component trulySetDisplayName() {
                        return customChannels.getRichMessage(key + ".display-name");
                    }

                    @Override
                    public boolean isEnabled() {
                        return customChannels.getBoolean(key + ".enabled");
                    }
                };
                Collection<ChatChannel> classChannels = channels.get(genericChatChannel.getClass());
                if (classChannels == null) {
                    channels.put(genericChatChannel.getClass(), new ArrayList<>(List.of(genericChatChannel)));
                } else {
                    classChannels.add(genericChatChannel);
                    channels.put(genericChatChannel.getClass(), classChannels);
                }
            });
        }
    }

    public @Nullable ChatChannel fromName(String string) {
        for (Collection<ChatChannel> collection : channels.values()) {
            for (ChatChannel c : collection) {
                if (c.name().equalsIgnoreCase(string)) {
                    return c;
                }
            }
        }
        return null;
    }

    @Override
    public boolean isInChatChannel(@NonNull Player player) {
        return players.containsKey(player.getUniqueId());
    }

    @Override
    public boolean isInChatChannel(@NonNull Player player, @NonNull ChatChannel channel) {
        ChatChannel chatChannel = getChannel(player);
        return channel.equals(chatChannel);
    }

    @Override
    public @Nullable ChatChannel getChannel(@NonNull Player player) {
        return players.get(player.getUniqueId());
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
    public @NonNull HashMap<Class<? extends ChatChannel>, Collection<ChatChannel>> channels() {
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
    public void unregisterChannel(@NonNull Class<? extends ChatChannel> channel) {
        channels.remove(channel);
    }

    @Override
    public boolean isChannelRegistered(@NonNull ChatChannel channel) {
        return channels.containsValue(List.of(channel));
    }

    @Override
    public boolean isChannelRegistered(@NonNull Class<? extends ChatChannel> channel) {
        return channels.containsKey(channel);
    }

    public void reloadConfig() {
        this.config = ConfigUtil.loadOrAdapt(plugin, "channels.yml");
        channels.values().forEach(channel -> {
            if (channel instanceof GenericChatChannel e) {
                e.reload(config);
            }
        });
    }

    @Override
    public void registerChannelUnsafe(@NonNull ChatChannel channel) {
        channels.put(channel.getClass(), List.of(channel));
    }

    @Override
    public void unregisterChannelUnsafe(@NonNull ChatChannel channel) {
        channels.remove(channel.getClass());
    }
}
