package com.sqdstudios.irene.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.sqdstudios.irene.util.LuckPermsUtil;
import io.papermc.paper.command.brigadier.CommandSourceStack;

import java.util.concurrent.CompletableFuture;

public class LuckpermsGroupsImpl {

    private static LuckPermsUtil util;

    public LuckpermsGroupsImpl(LuckPermsUtil util) {
        LuckpermsGroupsImpl.util = util;
    }

    @LuckpermsGroups
    public static CompletableFuture<Suggestions> getSuggestions(CommandContext<CommandSourceStack> commandContext, SuggestionsBuilder suggestionsBuilder) {
        util.luckPerms().getGroupManager().getLoadedGroups()
                .forEach(
                        group -> suggestionsBuilder.suggest(group.getName())
                );
        return suggestionsBuilder.buildFuture();
    }
}