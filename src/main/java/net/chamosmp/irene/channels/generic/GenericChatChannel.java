package net.chamosmp.irene.channels.generic;

import com.sqdstudios.irene.api.channel.ChatChannel;
import org.bukkit.configuration.ConfigurationSection;

public interface GenericChatChannel extends ChatChannel {
    void reload(ConfigurationSection section);
}
