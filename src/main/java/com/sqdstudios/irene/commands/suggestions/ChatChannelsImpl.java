package com.sqdstudios.irene.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.sqdstudios.irene.api.IreneApi;
import com.sqdstudios.irene.api.channel.ChannelService;
import io.papermc.paper.command.brigadier.CommandSourceStack;

import java.util.concurrent.CompletableFuture;

public class ChatChannelsImpl {
    private static final ChannelService channelManager = IreneApi.get().channelService();

    @ChatChannels
    public static CompletableFuture<Suggestions> getSuggestions(CommandContext<CommandSourceStack> commandContext, SuggestionsBuilder suggestionsBuilder) {
        channelManager.channels().values().forEach(channelCollection -> {
            channelCollection.stream()
                    .filter(chatChannel -> {
                        try {
                            return chatChannel.isEnabled() && !chatChannel.isSeparateCommand() && chatChannel.canPlayerSend().test(commandContext.getSource().getPlayerOrThrow());
                        } catch (CommandSyntaxException _) {
                        }
                        return false;
                    })
                    .forEach(
                            chatChannel -> suggestionsBuilder.suggest(chatChannel.setCommand())
                    );
        });
        return suggestionsBuilder.buildFuture();
    }
}