package com.sqdstudios.irene.api.channel;

import com.sqdstudios.irene.api.IreneApi;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * The service for managing the channels
 *
 * @see ChatChannel Implement a chat channel
 * @see IreneApi#channelService() Get the {@link ChannelService}
 */
public interface ChannelService {

    /**
     * @return the channels
     */
    List<ChatChannel> channels();

    /**
     * Registers (aka adds to the channel list) this {@link ChatChannel} only if it is enabled ({@link ChatChannel#isEnabled()})
     *
     * @param channel the channel
     * @see ChannelService#registerChannelUnsafe(ChatChannel) If you would like it to be registered without being enabled
     * @see ChannelService#unregisterChannel(ChatChannel)
     */
    void registerChannel(@NonNull ChatChannel channel);

    /**
     * Unregisters (aka removes from the channel list) this {@link ChatChannel} only if it is disabled ({@link ChatChannel#isEnabled()})
     *
     * @param channel the channel
     * @see ChannelService#unregisterChannelUnsafe(ChatChannel) If you would like it to be unregistered without being disabled
     * @see ChannelService#registerChannel(ChatChannel) (
     */
    void unregisterChannel(@NonNull ChatChannel channel);

    /**
     * Is this channel registered?
     *
     * @param channel the channel. Returns if {@link List#contains(Object)} with {@link Object} being the channel
     */
    boolean isChannelRegistered(@NonNull ChatChannel channel);

    /**
     * Registers (aka adds to the channel list) this {@link ChatChannel} without needing to be enabled ({@link ChatChannel#isEnabled()})
     *
     * @param channel the channel
     * @see ChannelService#registerChannel(ChatChannel)
     */
    void registerChannelUnsafe(@NonNull ChatChannel channel);

    /**
     * Unregisters (aka removes from the channel list) this {@link ChatChannel} without needing to be disabled ({@link ChatChannel#isEnabled()})
     *
     * @param channel the channel
     * @see ChannelService#unregisterChannel(ChatChannel)
     */
    void unregisterChannelUnsafe(@NonNull ChatChannel channel);
}
