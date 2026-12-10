package com.gathin.tvhome;

import android.content.Context;
import android.net.Uri;
import android.view.View;
import java.util.List;

/** What the player screen needs from an engine. libvlc implements it ({@link VideoEngine}); tests use a fake. */
interface VideoPlayback {
    /** Events from the engine, delivered on the main thread. Every method is optional. */
    interface Listener {
        default void onPlaying() { }
        default void onPaused() { }
        default void onEnded() { }
        default void onError() { }
        default void onTime(long ms) { }
        default void onLength(long ms) { }
        default void onVideo() { }
    }

    /** The surface to add to the screen. Call once. */
    View view(Context context);
    void setListener(Listener listener);
    /** Opens and starts {@code uri}, at {@code startMs}, forcing the named demuxer when {@code demux} is not null. */
    void open(Uri uri, long startMs, String demux);
    void play();
    void pause();
    boolean isPlaying();
    boolean seekable();
    long timeMs();
    long lengthMs();
    void seekTo(long ms);
    List<VideoEngine.Track> audioTracks();
    List<VideoEngine.Track> subtitleTracks();
    int audioTrack();
    int subtitleTrack();
    void setAudioTrack(int id);
    void setSubtitleTrack(int id);
    boolean addSubtitle(Uri uri, boolean select);
    /** False when this engine cannot draw subtitles on this device, so the screen must not offer them. */
    boolean subtitlesAvailable();
    VideoEngine.Health health();
    void release();
}
