package com.sqdstudios.irene.api.moderation;

public enum ModerationResult {
    PASS(false),
    FAIL(true),
    CENSOR(false),
    UNKNOWN(false);

    private final boolean shouldBlockMessage;

    ModerationResult(boolean shouldBlockMessage) {
        this.shouldBlockMessage = shouldBlockMessage;
    }

    public boolean shouldBlockMessage() {
        return this.shouldBlockMessage;
    }
}
