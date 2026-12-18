package net.chamosmp.irene.channels;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.sqdstudios.irene.api.channel.ChatChannel;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.chamosmp.irene.channels.generic.GenericChatChannel;
import net.chamosmp.irene.commands.requirements.ChannelRequirementImpl;
import org.bukkit.entity.Player;

import java.util.ArrayList;

public class CommandChannelManager {

    private final ChannelManager channelManager;

    public final ArrayList<LiteralCommandNode<CommandSourceStack>> commandsToBeRegistered = new ArrayList<>();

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
                    try {
                        return ChannelRequirementImpl.mayRun(css.getPlayerOrThrow(), chatChannel);
                    } catch (CommandSyntaxException _) {
                    }
                    return true;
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
        if (!chatChannel.isEnabled() && !chatChannel.canPlayerSend().test(sender))
            return;

        if (channelManager.isInChatChannel(sender, chatChannel)) {
            channelManager.removeFromChatChannels(sender);
        } else {
            channelManager.addToChatChannel(sender, chatChannel);
        }
    }
}
