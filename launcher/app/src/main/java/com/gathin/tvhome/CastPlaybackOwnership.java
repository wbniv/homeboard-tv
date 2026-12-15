package com.gathin.tvhome;

/** Grants controls only for the media instance correlated with this receiver's own load. */
final class CastPlaybackOwnership {
    private static final long FRESH_MS = 5_000;
    private final String contentId;
    private final long loadRequestId;
    private long ownedSessionId = -1, currentSessionId = -1, lastStatusAt = -1;
    private boolean connected = true, invalidated;

    CastPlaybackOwnership(String contentId, long loadRequestId) {
        if (contentId == null || contentId.isEmpty() || loadRequestId < 0) throw new IllegalArgumentException("Invalid Cast load identity");
        this.contentId = contentId; this.loadRequestId = loadRequestId;
    }

    void status(long responseTo, long sessionId, String observedContentId, long nowMs) {
        if (!connected) return;
        currentSessionId = sessionId; lastStatusAt = nowMs;
        if (ownedSessionId < 0 && responseTo == loadRequestId && sessionId > 0 && contentId.equals(observedContentId))
            ownedSessionId = sessionId;
        if (ownedSessionId >= 0 && (sessionId != ownedSessionId
                || (observedContentId != null && !contentId.equals(observedContentId)))) invalidated = true;
        if (observedContentId != null && !contentId.equals(observedContentId)) currentSessionId = -1;
    }

    void absent(long nowMs) {
        if (ownedSessionId >= 0) invalidated = true;
        currentSessionId = -1; lastStatusAt = nowMs;
    }

    void disconnected() { connected = false; currentSessionId = -1; }

    long controllableId(long nowMs) {
        return connected && !invalidated && ownedSessionId > 0 && currentSessionId == ownedSessionId
            && lastStatusAt >= 0 && nowMs >= lastStatusAt && nowMs - lastStatusAt <= FRESH_MS ? ownedSessionId : -1;
    }
}
