package net.chamosmp.irene.util;

import net.chamosmp.sqdlib.paper.util.ColorUtil;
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

    private final Random random = new Random();

    private Component message;
    private String stringMessage;

    private final Instant timestamp = Instant.now();
    private final long salt = random.nextLong();
    private final byte[] signature;

    private final Player player;

    public FakeSignedMessage(Component message, String stringMessage, Player player) {
        this.message = message;
        this.stringMessage = stringMessage;

        this.player = player;

        byte[] bytes = new byte[256];
        random.nextBytes(bytes);
        this.signature = bytes;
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