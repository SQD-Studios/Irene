package com.sqdstudios.irene.commands;

import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.channels.ChannelManager;
import com.sqdstudios.irene.channels.CommandChannelManager;
import com.sqdstudios.irene.commands.suggestions.ChatChannels;
import net.strokkur.commands.Command;
import net.strokkur.commands.Executes;
import net.strokkur.commands.paper.Executor;
import org.bukkit.entity.Player;

@Command("channel")
public class ChannelCommand {

    private final ChannelManager manager;
    private final CommandChannelManager commandChannelManager;

    public ChannelCommand(ChannelManager manager, CommandChannelManager commandChannelManager) {
        this.manager = manager;
        this.commandChannelManager = commandChannelManager;
    }

    @Executes
    public void onExecute(@Executor Player sender, @ChatChannels String chatChannel) {
        ChatChannel channel = manager.fromSetCommand(chatChannel);
        if (channel == null) return;
        if (!channel.isSeparateCommand()) {
            commandChannelManager.onChatChannel(channel, sender);
        }
    }
}
