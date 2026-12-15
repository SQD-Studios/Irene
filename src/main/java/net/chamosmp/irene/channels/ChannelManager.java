package net.chamosmp.irene.channels;

import com.sqdstudios.irene.api.channel.ChannelService;
import com.sqdstudios.irene.api.channel.ChatChannel;
import net.chamosmp.irene.IrenePlugin;
import net.chamosmp.irene.channels.generic.GenericChatChannel;
import net.chamosmp.irene.channels.generic.LocalChatChannel;
import net.chamosmp.sqdlib.paper.util.ConfigUtil;
import org.bukkit.configuration.ConfigurationSection;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;

public class ChannelManager implements ChannelService {
    private final List<ChatChannel> channels = new ArrayList<>();

    private final IrenePlugin plugin;

    public final boolean isEnabled;

    private ConfigurationSection config;

    public ChannelManager(IrenePlugin plugin) {
        this.plugin = plugin;

        this.config = ConfigUtil.loadOrAdapt(plugin, "channels.yml");
        this.isEnabled = config.getBoolean("enabled");

        registerChannel(new LocalChatChannel(config));
    }

    @Override
    public List<ChatChannel> channels() {
        return channels;
    }

    @Override
    public void registerChannel(@NonNull ChatChannel channel) {
        if (channel.isEnabled())
            channels.add(channel);
    }

    @Override
    public void unregisterChannel(@NonNull ChatChannel channel) {
        if (!channel.isEnabled())
            channels.remove(channel);
    }

    @Override
    public boolean isChannelRegistered(@NonNull ChatChannel channel) {
        return channels.contains(channel);
    }

    public void reloadConfig() {
        this.config = ConfigUtil.loadOrAdapt(plugin, "channels.yml");
        channels.forEach(channel -> {
            if (channel instanceof GenericChatChannel e) {
                e.reload(config);
            }
        });
    }


    @Override
    public void registerChannelUnsafe(@NonNull ChatChannel channel) {
        channels.add(channel);
    }

    @Override
    public void unregisterChannelUnsafe(@NonNull ChatChannel channel) {
        channels.remove(channel);
    }
}
