package com.sqdstudios.irene.api;

import com.sqdstudios.irene.api.channel.ChannelService;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.jetbrains.annotations.UnknownNullability;
import org.jspecify.annotations.NullMarked;

/**
 * The IreneApi instance
 */
@NullMarked
public interface IreneApi {
    /**
     * Get the api singleton
     *
     * @return the api
     */
    static @UnknownNullability IreneApi get() {
        RegisteredServiceProvider<IreneApi> registration = Bukkit.getServicesManager().getRegistration(IreneApi.class);
        if (registration != null) {
            return registration.getProvider();
        } else {
            return null;
        }
    }

    /**
     * Get the {@link ChannelService}
     *
     * @return the channel service
     */
    ChannelService channelService();
}