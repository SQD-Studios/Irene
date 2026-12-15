package net.chamosmp.irene.listeners;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import net.chamosmp.irene.commands.CommandManager;
import net.chamosmp.irene.messaging.MessageMessaging;
import net.chamosmp.irene.util.ChatLoggerUtil;
import net.chamosmp.irene.renderer.IreneChatRenderer;
import net.chamosmp.irene.util.ModerationUtil;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.geysermc.floodgate.api.FloodgateApi;
import org.jetbrains.annotations.Nullable;

public class GeyserChatListener extends ChatReportListener {
    public GeyserChatListener(Plugin plugin, ChatLoggerUtil logger, IreneChatRenderer ireneChatRenderer, CommandManager commandManager, @Nullable MessageMessaging messageMessaging, ModerationUtil moderationUtil) {
        super(plugin, logger, ireneChatRenderer, true, commandManager, messageMessaging, moderationUtil);

        if (Bukkit.getServer().isEnforcingSecureProfiles()) {
            PacketEvents.getAPI().getEventManager().registerListener(this, PacketListenerPriority.LOW);
        }
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (!FloodgateApi.getInstance().isFloodgatePlayer(event.getUser().getUUID())) return;
        super.onPacketReceive(event);
    }
}