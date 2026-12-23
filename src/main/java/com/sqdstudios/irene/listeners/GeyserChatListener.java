package com.sqdstudios.irene.listeners;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.channels.ChannelManager;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.messaging.MessageMessaging;
import com.sqdstudios.irene.util.ChatLoggerUtil;
import com.sqdstudios.irene.util.ChatUtil;
import com.sqdstudios.irene.util.LuckPermsUtil;
import com.sqdstudios.irene.util.ModerationUtil;
import org.bukkit.Bukkit;
import org.geysermc.floodgate.api.FloodgateApi;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import java.util.UUID;

@NullMarked
public class GeyserChatListener extends ChatReportListener {

    private static final FloodgateApi api = FloodgateApi.getInstance();

    public GeyserChatListener(IrenePlugin plugin, ChatLoggerUtil logger, LuckPermsUtil luckPermsUtil, ChatUtil chatUtil,
                              CommandManager commandManager, @Nullable MessageMessaging messageMessaging,
                              ModerationUtil moderationUtil, @Nullable ChannelManager channelManager) {
        super(plugin, logger, luckPermsUtil, chatUtil, true, commandManager, messageMessaging, moderationUtil, channelManager);

        if (Bukkit.getServer().isEnforcingSecureProfiles()) {
            PacketEvents.getAPI().getEventManager().registerListener(this, PacketListenerPriority.LOW);
        }
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        UUID uuid = event.getUser().getUUID();
        if (uuid == null) return;
        if (!api.isFloodgatePlayer(uuid)) return;
        super.onPacketReceive(event);
    }
}
