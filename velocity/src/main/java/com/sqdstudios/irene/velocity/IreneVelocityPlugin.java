package com.sqdstudios.irene.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.ChannelIdentifier;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import dev.faststats.ErrorTracker;
import dev.faststats.FastStatsContext;
import dev.faststats.Metrics;
import dev.faststats.velocity.FastStatsVelocity;
import org.slf4j.Logger;

public class IreneVelocityPlugin {

    private static final String CHANNEL_NAME = "irene:message";
    private static final ChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from(CHANNEL_NAME);

    private final ProxyServer proxy;
    private final Logger logger;

    public static final ErrorTracker ERROR_TRACKER = ErrorTracker.contextAware();

    private final FastStatsContext context;

    @Inject
    public IreneVelocityPlugin(ProxyServer proxy, Logger logger, FastStatsVelocity fastStats) {
        this.proxy = proxy;
        this.logger = logger;

        this.context = fastStats.builder()
                .token("7150a98192fc4b7f9d6803ad86766574")
                .errorTrackerService(ERROR_TRACKER)
                .metrics(Metrics.Factory::create)
                .build();
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        context.ready();

        proxy.getChannelRegistrar().register(CHANNEL);
        logger.info("Registered Irene relay channel {}", CHANNEL_NAME);
    }

    @Subscribe
    public void onProxyStop(final ProxyShutdownEvent event) {
        context.shutdown();
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!CHANNEL.equals(event.getIdentifier())) {
            return;
        }

        // Do not let clients inject or read Irene network messages.
        event.setResult(PluginMessageEvent.ForwardResult.handled());

        if (!(event.getSource() instanceof ServerConnection source)) {
            return;
        }

        byte[] data = event.getData();
        RegisteredServer sourceServer = source.getServer();
        for (RegisteredServer server : proxy.getAllServers()) {
            if (server.equals(sourceServer)) {
                continue;
            }
            server.sendPluginMessage(CHANNEL, data);
        }
    }
}
