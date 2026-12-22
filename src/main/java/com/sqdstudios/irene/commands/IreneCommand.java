package com.sqdstudios.irene.commands;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.channels.ChannelManager;
import com.sqdstudios.irene.commands.suggestions.LuckpermsGroups;
import com.sqdstudios.irene.listeners.ChatMessageListener;
import com.sqdstudios.irene.messaging.MessageMessaging;
import com.sqdstudios.irene.renderer.PreviewRenderer;
import com.sqdstudios.irene.util.*;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.strokkur.commands.Command;
import net.strokkur.commands.Executes;
import net.strokkur.commands.permission.Permission;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

@Command("irene")
@Permission("irene.admin")
public class IreneCommand {

    private final IrenePlugin plugin;
    private final ModerationUtil moderationUtil;
    private final @Nullable MessageMessaging messageMessaging;
    private final LuckPermsUtil luckPermsUtil;
    private final CommandManager messageStorage;
    private final ChatUtil chatUtil;
    private final ChatLoggerUtil logger;
    private final ChannelManager channelManager;

    public IreneCommand(IrenePlugin plugin, ModerationUtil moderationUtil, @Nullable MessageMessaging messageMessaging, LuckPermsUtil luckPermsUtil, CommandManager messageStorage, ChatUtil chatUtil, ChatLoggerUtil logger, ChannelManager channelManager) {
        this.plugin = plugin;
        this.moderationUtil = moderationUtil;
        this.messageMessaging = messageMessaging;
        this.luckPermsUtil = luckPermsUtil;
        this.messageStorage = messageStorage;
        this.chatUtil = chatUtil;
        this.logger = logger;
        this.channelManager = channelManager;
    }

    @Executes("reload")
    @Permission("irene.admin.reload")
    public void onReload(CommandSourceStack commandStack) {
        CommandSender commandSender = commandStack.getSender();

        plugin.reloadConfig();
        AsyncChatEvent.getHandlerList().unregister(plugin);
        new ChatMessageListener(plugin, moderationUtil, messageMessaging, luckPermsUtil, chatUtil, messageStorage, logger, channelManager);
        commandSender.sendMessage(
                Component.text("Irene reloaded").color(NamedTextColor.GREEN)
        );
    }

    @Executes("spy")
    @Permission("irene.admin.spy")
    public void onSpy(CommandSourceStack commandStack) {
        CommandSender commandSender = commandStack.getSender();

        if (messageStorage.spies.contains(commandSender)) {
            messageStorage.spies.remove(commandSender);
            commandSender.sendMessage(
                    Component.text("You are no longer spying").color(NamedTextColor.GREEN)
            );
        } else {
            messageStorage.spies.add(commandSender);
            commandSender.sendMessage(
                    Component.text("You are now spying").color(NamedTextColor.GREEN)
            );
        }
    }

    @Executes("clear")
    @Permission("irene.admin.clear")
    public void onClear(CommandSourceStack commandStack) {
        CommandSender commandSender = commandStack.getSender();

        DeleteMessageUtil.deleteAllChat();
        commandSender.sendMessage(
                Component.text("The chat has been cleared").color(NamedTextColor.GREEN)
        );
    }

    @Executes("regex")
    @Permission("irene.admin.regex")
    public void regex(CommandSourceStack commandStack, String input) {
        commandStack.getSender().sendMessage(
                Component.text("The generated regex: ").color(NamedTextColor.WHITE).append(
                        Component.text("[Copy]").color(NamedTextColor.YELLOW).clickEvent(
                                ClickEvent.copyToClipboard(RegexGenerator.create(input))
                        )
                )
        );
    }

    @Executes("preview")
    @Permission("irene.admin.preview")
    public void preview(CommandSourceStack commandStack, @LuckpermsGroups String group, String message) {
        CommandSender commandSender = commandStack.getSender();

        Player p;
        if (commandSender instanceof Player p1) {
            p = p1;
        } else {
            p = null;
        }

        commandSender.sendMessage(
                Component.text("Irene Preview| ").color(NamedTextColor.RED).append(
                        new PreviewRenderer(plugin, luckPermsUtil, chatUtil, moderationUtil).preview(p, Component.text(message), group)
                )
        );
    }
}