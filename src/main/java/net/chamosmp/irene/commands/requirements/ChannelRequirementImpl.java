package net.chamosmp.irene.commands.requirements;

import com.sqdstudios.irene.api.channel.ChatChannel;
import org.bukkit.entity.Player;

public class ChannelRequirementImpl {
    public static boolean mayRun(Player source, ChatChannel chatChannel) {
        return chatChannel.canPlayerSend().test(source);
    }
}
