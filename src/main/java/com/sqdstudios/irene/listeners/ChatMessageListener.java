package com.sqdstudios.irene.listeners;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.api.event.IreneChatEvent;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import com.sqdstudios.irene.channels.ChannelManager;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.messaging.MessageMessaging;
import com.sqdstudios.irene.renderer.IreneChatRenderer;
import com.sqdstudios.irene.util.ChatLoggerUtil;
import com.sqdstudios.irene.util.ChatUtil;
import com.sqdstudios.irene.util.LuckPermsUtil;
import com.sqdstudios.irene.util.ModerationUtil;
import com.sqdstudios.sqdlib.paper.util.DebugLogger;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import io.papermc.paper.event.player.AsyncChatDecorateEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.ChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerChatEvent;
import org.bukkit.plugin.RegisteredListener;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

/**
 * Listeners for handling incoming chat messages, replacing the renderer as needed.
 */
public class ChatMessageListener implements Listener {

    private final IrenePlugin plugin;
    private final ModerationUtil moderationUtil;
    private final @Nullable MessageMessaging messageMessaging;
    private final LuckPermsUtil luckPermsUtil;
    private final ChatUtil chatUtil;
    private final CommandManager commandManager;
    private final ChatLoggerUtil logger;
    private final ChannelManager channelManager;

    public ChatMessageListener(IrenePlugin plugin, ModerationUtil moderationUtil, @Nullable MessageMessaging messageMessaging, LuckPermsUtil luckPermsUtil, ChatUtil chatUtil, CommandManager commandManager, ChatLoggerUtil logger, ChannelManager channelManager) {
        this.plugin = plugin;
        this.moderationUtil = moderationUtil;
        this.messageMessaging = messageMessaging;
        this.luckPermsUtil = luckPermsUtil;
        this.chatUtil = chatUtil;
        this.commandManager = commandManager;
        this.logger = logger;
        this.channelManager = channelManager;

        if (DebugLogger.isDebugEnabled()) {
            DebugLogger.log(LogType.INFO, "Debug mode enabled, printing registered listeners for chat events and chat decoration events.");
            printListeners(AsyncChatEvent.class, AsyncChatEvent.getHandlerList());
            // noinspection deprecation
            printListeners(ChatEvent.class, ChatEvent.getHandlerList());
            // noinspection deprecation
            printListeners(PlayerChatEvent.class, PlayerChatEvent.getHandlerList());
            // noinspection deprecation
            printListeners(AsyncPlayerChatEvent.class, AsyncPlayerChatEvent.getHandlerList());
            // noinspection UnstableApiUsage
            printListeners(AsyncChatDecorateEvent.class, AsyncChatDecorateEvent.getHandlerList());
        }

        // Allow people to change the event priority via config - so they can fix overriding issues themselves (if necessary)
        final EventPriority priority = switch (plugin.getConfig().getString("priority", "NORMAL").toUpperCase()) {
            case "LOWEST" -> EventPriority.LOWEST;
            case "LOW" -> EventPriority.LOW;
            case "HIGH" -> EventPriority.HIGH;
            case "HIGHEST" -> EventPriority.HIGHEST;
            case "MONITOR" -> EventPriority.MONITOR;
            default -> EventPriority.NORMAL;
        };
        plugin.getServer().getPluginManager()
                .registerEvent(
                        AsyncChatEvent.class,
                        this,
                        priority,
                        (_, event) -> onPlayerChat((AsyncChatEvent) event),
                        plugin
                );

        LoggerUtil.log(LogType.INFO, "Registered chat message listener with priority: " + priority.name());
    }

    // No @EventHandler annotation here since we use an EventExecutor to handle the event
    public void onPlayerChat(AsyncChatEvent event) {
        if (!event.isAsynchronous()) {
            LoggerUtil.log(LogType.INFO, "Failed to format chat message, event is not asynchronous.");
            return;
        }
        Player player = event.getPlayer();
        Component originalMessage = event.originalMessage();
        Component message = event.message();

        ChatChannel channel = channelManager.getChannel(player);
        ModerationResult moderationResult = moderationUtil.moderateMessage(player, originalMessage, channel);
        IreneChatEvent ireneChatEvent = new IreneChatEvent(originalMessage, player, moderationResult);
        ireneChatEvent.callEvent();

        if (ireneChatEvent.isCancelled()) {
            event.setCancelled(true);
            return;
        }

        if (!ireneChatEvent.originalModerationResult().shouldBlockMessage() && ireneChatEvent.moderationResult().shouldBlockMessage()) {
            event.setCancelled(true); // Cancels the event if the moderation check fails.
            Component moderationMessage = ireneChatEvent.moderationMessage();
            if (moderationMessage != null) {
                if (ireneChatEvent.shouldAddPrefixToModerationMessage)
                    moderationMessage = moderationUtil.messagePrefix.append(moderationMessage);
                player.sendMessage(moderationMessage);
            }
            return;
        } else if (ireneChatEvent.originalModerationResult().shouldBlockMessage()) {
            event.setCancelled(true);
            return;
        }

        Set<UUID> ignorers = commandManager.getIgnorers(player.getUniqueId());
        if (channelManager.canSkipAudienceFiltering(channel)) {
            // Every viewer can see this channel; only viewers ignoring the sender need removing.
            if (!ignorers.isEmpty()) {
                for (UUID ignorerUuid : ignorers) {
                    Player viewer = Bukkit.getPlayer(ignorerUuid);
                    if (viewer != null) {
                        event.viewers().remove(viewer);
                    }
                }
            }
        } else {
            boolean hasIgnorers = !ignorers.isEmpty();
            event.viewers().removeIf(viewer -> {
                if (!(viewer instanceof Player viewerPlayer)) {
                    return false;
                }
                if (hasIgnorers && ignorers.contains(viewerPlayer.getUniqueId())) {
                    return true;
                }
                return !channel.canAudienceSee(player, viewer, channelManager.getChannel(viewerPlayer));
            });
        }

        IreneChatRenderer renderer = new IreneChatRenderer(plugin, luckPermsUtil, chatUtil, event.signedMessage(), moderationUtil, true, channel);
        Component renderedNoViewer = renderer.render(player, originalMessage);
        event.message(renderedNoViewer);
        if (chatUtil.isEnabled)
            event.renderer(renderer);

        if (messageMessaging != null) {
            messageMessaging.sendMessage(renderedNoViewer, player.getUniqueId(), channel != null ? channel.name() : null);
        }
        logger.normal(message);
    }

    private void printListeners(Class<? extends Event> eventClass, HandlerList handlerList) {
        if (handlerList.getRegisteredListeners().length == 0) {
            DebugLogger.log(LogType.INFO, "No listeners registered for event: " + eventClass.getSimpleName());
            return;
        }

        for (RegisteredListener registered : handlerList.getRegisteredListeners()) {
            Object listenerInstance = registered.getListener();
            Class<?> listenerClass = listenerInstance.getClass();
            String pluginName = registered.getPlugin().getName();
            EventPriority priority = registered.getPriority();
            DebugLogger.log(LogType.INFO, "Listener: " + listenerClass.getName() + ", Plugin: " + pluginName + ", Priority: " + priority.name());
        }
    }
}
