package com.sqdstudios.irene.util;

import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import net.kyori.adventure.chat.ChatType;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Random;

public class FakeSignedMessage implements SignedMessage, ChatType.Bound {

    private static final Random RANDOM = new Random();
    private final Instant timestamp;
    private final long salt;
    private final byte[] signature;
    private final Player player;
    private Component message;
    private String stringMessage;

    public FakeSignedMessage(Component message, String stringMessage, Player player) {
        this(message, stringMessage, player, Instant.now(), RANDOM.nextLong(), randomBytes());
    }

    /**
     * Creates a copy that shares the signature, timestamp and salt but displays a different
     * component. Used so the sender can get an extra delete button without changing what other
     * viewers receive, while still deleting the same signed message.
     */
    public FakeSignedMessage(FakeSignedMessage original, Component message) {
        this(message, original.stringMessage, original.player, original.timestamp, original.salt, original.signature);
    }

    private FakeSignedMessage(Component message, String stringMessage, Player player,
                              Instant timestamp, long salt, byte[] signature) {
        this.message = message;
        this.stringMessage = stringMessage;
        this.player = player;
        this.timestamp = timestamp;
        this.salt = salt;
        this.signature = signature;
    }

    private static byte[] randomBytes() {
        byte[] bytes = new byte[256];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    public void setMessage(Component message) {
        this.message = message;
        this.stringMessage = ColorUtil.deParse(message);
    }

    @Override
    public @NonNull Instant timestamp() {
        return timestamp;
    }

    @Override
    public long salt() {
        return salt;
    }

    @Override
    public @Nullable Signature signature() {
        return SignedMessage.signature(signature);
    }

    @Override
    public @Nullable Component unsignedContent() {
        return message;
    }

    @Override
    public @NonNull String message() {
        return stringMessage;
    }

    @Override
    public @NonNull Identity identity() {
        return Identity.identity(player.getUniqueId());
    }

    @Override
    public boolean isSystem() {
        return false;
    }

    @Override
    public boolean canDelete() {
        return true;
    }

    @Override
    public @NonNull ChatType type() {
        return ChatType.CHAT;
    }

    @Override
    public @NonNull Component name() {
        return player.name();
    }

    @Override
    public @Nullable Component target() {
        return null;
    }
}
