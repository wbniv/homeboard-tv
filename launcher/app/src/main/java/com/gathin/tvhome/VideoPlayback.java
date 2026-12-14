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
        /** A track was added or removed (libvlc's ESAdded and ESDeleted), so whether there is a picture may have changed. */
        default void onTracksChanged() { }
    }

    /** A chapter of the open file: where it starts, how long it runs, and its name (may be empty). */
    record Chapter(long startMs, long durationMs, String name) { }

    /** Tags and audio format of the open file, for the audio-only screen. Any text may be null; numbers are 0 when unknown. */
    record Meta(String title, String artist, String album, String trackNumber, String trackTotal,
                String audioCodec, int sampleRate, int channels) {
        static final Meta NONE = new Meta(null, null, null, null, null, null, 0, 0);
    }

    /** The surface to add to the screen. Call once. */
    View view(Context context);
    void setListener(Listener listener);
    /** Opens and starts {@code uri}, at {@code startMs}, forcing the named demuxer when {@code demux} is not null. */
    void open(Uri uri, long startMs, String demux);
    void play();
    void pause();
    /** Software playback volume, or -1 when unavailable. */
    default int volume() { return -1; }
    default boolean setVolume(int level) { return false; }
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
    /** Playback speed, 1 for normal. Applies to the open file; the screen sets it again after each open. */
    void setRate(float rate);
    void setPicture(VideoPicture picture);
    /** Positive delays the sound, negative brings it earlier. */
    void setAudioDelayMs(long ms);
    /** The open file's chapters in order; empty when it has none. */
    List<Chapter> chapters();
    void setChapter(int index);
    /** True when the open file has a video track. */
    boolean hasVideo();
    Meta meta();
    void release();
}
