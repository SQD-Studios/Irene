package com.sqdstudios.irene.api.channel;

import com.sqdstudios.irene.api.IreneApi;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Map;

/**
 * The service for managing the channels
 *
 * @see ChatChannel Implement a chat channel
 * @see IreneApi#channelService() Get the ChannelService
 */
public interface ChannelService {

    /**
     * The map which contains the class to the collection of chat channels
     *
     * @return the channels
     */
    @NonNull Map<Class<? extends ChatChannel>, Collection<ChatChannel>> channels();

    /**
     * Registers this {@link ChatChannel} only if it is enabled ({@link ChatChannel#isEnabled()}).
     * You may not register more than one {@link ChatChannel} from the same class
     * <p>
     * We recommend not trying to register multiple {@link ChatChannel}s from the same class, or then it will be unstable for a lot of the api
     *
     * @param channel the channel
     * @see ChannelService#registerChannelUnsafe(ChatChannel) If you would like it to be registered without being enabled
     * @see ChannelService#unregisterChannel(ChatChannel)
     */
    void registerChannel(@NonNull ChatChannel channel);

    /**
     * Unregisters this {@link ChatChannel} only if it is disabled ({@link ChatChannel#isEnabled()})
     *
     * @param channel the channel
     * @see ChannelService#unregisterChannelUnsafe(ChatChannel) If you would like it to be unregistered without being disabled
     * @see ChannelService#registerChannel(ChatChannel) (
     */
    void unregisterChannel(@NonNull ChatChannel channel);

    /**
     * Is this channel registered?
     *
     * @param channel the channel. Does {@link #isChannelRegistered(Class)} with the channel's class
     * @return the value
     */
    boolean isChannelRegistered(@NonNull ChatChannel channel);

    /**
     * Is this channel registered?
     *
     * @param channel the channel.
     * @return the value
     */
    boolean isChannelRegistered(@NonNull Class<? extends ChatChannel> channel);

    /**
     * Registers this {@link ChatChannel} without needing to be enabled ({@link ChatChannel#isEnabled()}).
     * You may not register more than one {@link ChatChannel} from the same class
     * <p>
     * We recommend not trying to register multiple {@link ChatChannel}s from the same class, or then it will be unstable for a lot of the api
     *
     * @param channel the channel
     * @see ChannelService#registerChannel(ChatChannel)
     */
    void registerChannelUnsafe(@NonNull ChatChannel channel);

    /**
     * Unregisters this {@link ChatChannel} without needing to be disabled ({@link ChatChannel#isEnabled()})
     *
     * @param channel the channel
     * @see ChannelService#unregisterChannel(ChatChannel)
     */
    void unregisterChannelUnsafe(@NonNull ChatChannel channel);

    /**
     * Is this player in a chat channel?
     *
     * @param player the players
     * @return the status
     */
    boolean isInChatChannel(@NonNull Player player);

    /**
     * Is this player in this specified chat channel
     *
     * @param player  the player
     * @param channel the channel
     * @return the status
     */
    boolean isInChatChannel(@NonNull Player player, @NonNull ChatChannel channel);

    /**
     * Get the current channel the player is in
     *
     * @param player the player
     * @return the channel
     */
    @Nullable ChatChannel getChannel(@NonNull Player player);

    /**
     * Gets the {@link ChatChannel} from it's name
     *
     * @param name the channel's name to get
     * @return the channel, null if it doesn't exist
     */
    @Nullable ChatChannel fromName(String name);

    /**
     * Gets the default chat channel set by the user
     *
     * @return the default chat channel
     */
    @Nullable ChatChannel getDefaultChannel();

    /**
     * Add the player to a chat channel
     *
     * @param player  the player
     * @param channel the channel
     */
    void addToChatChannel(@NonNull Player player, @NonNull ChatChannel channel);

    /**
     * Remove the player from all chat channels
     *
     * @param player the player
     */
    void removeFromChatChannels(@NonNull Player player);
}
