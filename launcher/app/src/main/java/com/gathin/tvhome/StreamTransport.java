package com.gathin.tvhome;

import android.media.session.PlaybackState;

/**
 * How the TV's player looks to Android's media controls (the stream notification, the lock screen, a headset button): which state to show and
 * which keys to offer (docs/plans/2026-12-13-stream-from-phone.md, "The stream notification as a remote"). No Android objects are built here.
 */
final class StreamTransport {
    /** Every key, once the TV is playing this file and its length is known (a seek needs a length). */
    static final long ALL_KEYS = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP
        | PlaybackState.ACTION_REWIND | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_SEEK_TO;

    private StreamTransport() { }

    /** Buffering until the TV's player shows this file, and while a seek is on its way (the ring is out); then playing or paused. */
    static int state(boolean tvShowsFile, boolean playing, boolean seekPending) {
        if (!tvShowsFile || seekPending) return PlaybackState.STATE_BUFFERING;
        return playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
    }

    /** Position advances only while playing. */
    static float speed(int state) { return state == PlaybackState.STATE_PLAYING ? 1f : 0f; }

    /** Only Stop is on offer until the TV has the file and its length, because the others would act on nothing. */
    static long keys(boolean tvShowsFile, long lengthMs) { return tvShowsFile && lengthMs > 0 ? ALL_KEYS : PlaybackState.ACTION_STOP; }
}
