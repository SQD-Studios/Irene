package com.sqdstudios.irene.listeners;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.sqdlib.paper.util.DebugLogger;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class DebugListener implements Listener {

    public DebugListener(IrenePlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void checkCancelled(AsyncChatEvent event) {
        if (event.isCancelled()) {
            DebugLogger.log(LogType.INFO, "AsyncChatEvent was cancelled!");
        } else {
            DebugLogger.log(LogType.INFO, "AsyncChatEvent was not cancelled.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void checkCancelledMonitor(AsyncChatEvent event) {
        if (event.isCancelled()) {
            DebugLogger.log(LogType.INFO, "AsyncChatEvent was cancelled in MONITOR phase!");
        } else {
            DebugLogger.log(LogType.INFO, "AsyncChatEvent was not cancelled in MONITOR phase.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void detectRenderer(AsyncChatEvent event) {
        DebugLogger.log(LogType.INFO, "LOWEST priority renderer: " + event.renderer().getClass().getName());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void detectRendererAfter(AsyncChatEvent event) {
        DebugLogger.log(LogType.INFO, "AFTER event renderer: " + event.renderer().getClass().getName());
    }
}
