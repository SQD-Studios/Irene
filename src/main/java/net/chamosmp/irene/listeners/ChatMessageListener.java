package net.chamosmp.irene.listeners;

import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.api.event.IreneChatEvent;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.ChatEvent;
import net.chamosmp.irene.IrenePlugin;
import net.chamosmp.irene.channels.ChannelManager;
import net.chamosmp.irene.commands.CommandManager;
import net.chamosmp.irene.messaging.MessageMessaging;
import net.chamosmp.irene.renderer.IreneChatRenderer;
import net.chamosmp.irene.util.ChatLoggerUtil;
import net.chamosmp.irene.util.ChatUtil;
import net.chamosmp.irene.util.LuckPermsUtil;
import net.chamosmp.irene.util.ModerationUtil;
import net.chamosmp.sqdlib.paper.util.LoggerUtil;
import net.chamosmp.sqdlib.util.LogType;
import net.kyori.adventure.text.Component;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerChatEvent;
import org.bukkit.plugin.RegisteredListener;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.List;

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

    @SuppressWarnings("deprecation") // Checks the plugins for debugging purposes
    public ChatMessageListener(IrenePlugin plugin, ModerationUtil moderationUtil, @Nullable MessageMessaging messageMessaging, LuckPermsUtil luckPermsUtil, ChatUtil chatUtil, CommandManager commandManager, ChatLoggerUtil logger, ChannelManager channelManager) {
        this.plugin = plugin;
        this.moderationUtil = moderationUtil;
        this.messageMessaging = messageMessaging;
        this.luckPermsUtil = luckPermsUtil;
        this.chatUtil = chatUtil;
        this.commandManager = commandManager;
        this.logger = logger;
        this.channelManager = channelManager;

        if (plugin.debug) {
            LoggerUtil.log(LogType.INFO, "Debug mode enabled, printing registered listeners for chat events.");
            printListeners(AsyncChatEvent.class);
            printListeners(ChatEvent.class);
            printListeners(PlayerChatEvent.class);
            printListeners(AsyncPlayerChatEvent.class);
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

        ModerationResult moderationResult = moderationUtil.moderateMessage(player, originalMessage);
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

        event.viewers().removeIf(viewer -> {
            if ((viewer instanceof Player viewerPlayer)) {
                List<OfflinePlayer> players = commandManager.getIgnoredPlayers(viewerPlayer);
                return players != null && players.contains(player);
            }
            ChatChannel chatChannel = channelManager.getChannel(player);
            if (chatChannel != null) {
                return chatChannel.canAudienceSee().test(player, viewer);
            }
            return false;
        });

        IreneChatRenderer renderer = new IreneChatRenderer(plugin, luckPermsUtil, chatUtil, event.signedMessage(), moderationUtil, true);
        Component renderedNoViewer = renderer.render(player, originalMessage);
        event.message(renderedNoViewer);
        if (chatUtil.isEnabled)
            event.renderer(renderer);

        if (messageMessaging != null) {
            messageMessaging.sendMessage(renderedNoViewer, player.getUniqueId());
        }
        logger.normal(message);
    }

    private void printListeners(Class<? extends Event> eventClass) {
        try {
            // Every Event has a public static HandlerList getHandlerList()
            Method getHandlerListMethod = eventClass.getMethod("getHandlerList");
            HandlerList handlerList = (HandlerList) getHandlerListMethod.invoke(null);

            if (handlerList.getRegisteredListeners().length == 0) {
                LoggerUtil.log(LogType.INFO, "No listeners registered for event: " + eventClass.getSimpleName());
                return;
            }

            for (RegisteredListener registered : handlerList.getRegisteredListeners()) {
                Object listenerInstance = registered.getListener();
                Class<?> listenerClass = listenerInstance.getClass();
                String pluginName = registered.getPlugin().getName();
                EventPriority priority = registered.getPriority();
                LoggerUtil.log(LogType.INFO, "Listener: " + listenerClass.getName() + ", Plugin: " + pluginName + ", Priority: " + priority.name());
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
