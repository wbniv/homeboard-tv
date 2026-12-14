package com.gathin.tvhome;

/** Tracks only the media instance returned by this probe's own correlated load. */
final class CastProbeOwnership {
    private static final long FRESH_MS = 5_000;
    private final String contentId;
    private final long loadRequest;
    private long ownedId = -1, currentId = -1, lastStatus = -1;
    private boolean connected = true, invalidated;

    CastProbeOwnership(String contentId, long loadRequest) {
        this.contentId = contentId; this.loadRequest = loadRequest;
    }

    void status(long requestId, long mediaId, String observedContent, long nowMs) {
        if (!connected) return;
        currentId = mediaId; lastStatus = nowMs;
        if (ownedId < 0 && requestId == loadRequest && mediaId >= 0 && contentId.equals(observedContent)) ownedId = mediaId;
        if (ownedId >= 0 && (mediaId != ownedId || (observedContent != null && !contentId.equals(observedContent)))) invalidated = true;
        if (observedContent != null && !contentId.equals(observedContent)) currentId = -1;
    }

    void absent(long nowMs) { if (ownedId >= 0) invalidated = true; currentId = -1; lastStatus = nowMs; }
    void disconnected() { connected = false; currentId = -1; }
    long controllableId(long nowMs) {
        return connected && !invalidated && ownedId >= 0 && currentId == ownedId && lastStatus >= 0 && nowMs >= lastStatus && nowMs - lastStatus <= FRESH_MS ? ownedId : -1;
    }
}
