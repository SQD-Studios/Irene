package com.sqdstudios.irene.api.moderation;

/**
 * All results that could come out from the Moderation
 */
public enum ModerationResult {
    /**
     * The message passes with no violations
     */
    PASS(false),
    /**
     * The message failed at least 1 enabled check
     */
    FAIL(true),
    /**
     * The message was censored, and it doesn't block
     */
    CENSOR(false),
    /**
     * Unknown reason (When coming from remote)
     */
    UNKNOWN(false);

    private final boolean shouldBlockMessage;

    ModerationResult(boolean shouldBlockMessage) {
        this.shouldBlockMessage = shouldBlockMessage;
    }

    /**
     * Should it block this message?
     *
     * @return the status
     */
    public boolean shouldBlockMessage() {
        return this.shouldBlockMessage;
    }
}
