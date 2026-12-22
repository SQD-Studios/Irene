package com.sqdstudios.irene.channels;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.channels.generic.GenericChatChannel;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.entity.Player;

import java.util.ArrayList;

public class CommandChannelManager {

    public final ArrayList<LiteralCommandNode<CommandSourceStack>> commandsToBeRegistered = new ArrayList<>();
    private final ChannelManager channelManager;

    public CommandChannelManager(ChannelManager channelManager) {
        this.channelManager = channelManager;

        channelManager.channels().values().forEach(channelCollection -> {
            channelCollection.stream()
                    .filter(c -> (c instanceof GenericChatChannel))
                    .filter(ChatChannel::isSeparateCommand)
                    .forEach(c -> commandsToBeRegistered.add(createChatChannelCommand((GenericChatChannel) c)));
        });
    }

    public LiteralCommandNode<CommandSourceStack> createChatChannelCommand(GenericChatChannel chatChannel) {
        return Commands.literal(chatChannel.setCommand())
                .requires(css -> {
                    if (!(css.getSender() instanceof Player player)) return false;
                    return chatChannel.isEnabled() && chatChannel.canPlayerSend().test(player);
                })
                .executes(ctx -> {
                    if (!(ctx.getSource().getExecutor() instanceof Player executor)) {
                        throw new SimpleCommandExceptionType(
                                new LiteralMessage("This command requires a Player executor!")
                        ).create();
                    }
                    onChatChannel(chatChannel, executor);
                    return Command.SINGLE_SUCCESS;
                })
                .build();
    }

    public void onChatChannel(ChatChannel chatChannel, Player sender) {
        if (!chatChannel.isEnabled() || !chatChannel.canPlayerSend().test(sender))
            return;

        if (channelManager.isInChatChannel(sender, chatChannel)) {
            channelManager.removeFromChatChannels(sender);
            ChatChannel defaultChannel = channelManager.getDefaultChannel();
            if (defaultChannel != null && !defaultChannel.equals(chatChannel)) {
                sender.sendMessage(defaultChannel.enterMessage());
            }
        } else {
            channelManager.addToChatChannel(sender, chatChannel);
            sender.sendMessage(chatChannel.enterMessage());
        }
    }
}
