package com.gathin.tvhome;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.view.View;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.interfaces.IMedia;
import org.videolan.libvlc.util.VLCVideoLayout;

/**
 * One playback session on libvlc, VLC's own engine. The rest of the app, and its tests, use {@link VideoPlayback}
 * and {@link Health} and never touch libvlc types, so the engine can be swapped or faked.
 */
final class VideoEngine implements VideoPlayback {
    /** A track the person can choose. {@code id} is libvlc's; -1 is "Disable". */
    record Track(int id, String name) { }

    /** What libvlc reports about how the file is behaving so far. */
    record Health(int corrupted, int discontinuities, int decodedVideo, int displayed, int lost,
                  int decodedAudio, int playedAudio, int lostAudio) {
        static final Health NONE = new Health(0, 0, 0, 0, 0, 0, 0, 0);
        /** Corrupt or jumping data was seen. Not used to warn the person: on Cast1 these counters did not separate
         *  damaged from clean files (docs/testing/2026-12-10-video-player.md). */
        boolean damaged() { return corrupted > 0 || discontinuities > 0; }
        /** More than a quarter of the pictures were dropped after at least 24 were decoded. Calibrated on Cast1:
         *  1080p60 drops 45 %, a clean 320x180 FLV 21 % at start-up. */
        boolean heavy() { return decodedVideo >= 24 && lost * 4 > decodedVideo; }
    }

    private static LibVLC shared;

    /** Diagnostic switches, set per launch by the player and the coverage runner from intent extras ("software", "sub",
     *  "opts"). The subtitle overlay surface is OFF by default: on Cast1 hardware decoding together with that surface showed
     *  a mostly flat gray picture (docs/testing/2026-12-10-video-player.md, section 5). */
    static volatile boolean hardwareDecoding = true, subtitleSurface = false;
    /** Diagnostics: draw the video on a TextureView instead of a SurfaceView (VLC-Android reports subtitles only show that way). */
    static volatile boolean textureView = false;
    /** Extra libvlc media options for an experiment, for example ":no-mediacodec-dr". */
    static volatile List<String> extraOptions = List.of();

    /**
     * Demuxers to force, in order, when a file opens and ends at once with nothing played. libvlc picks a
     * demuxer by probing the start of the file, so junk in front (a TS with 4,000 stray bytes) defeats the
     * probe even though the rest is a valid stream; forcing the demuxer makes it search for the data instead.
     */
    static final List<String> RETRY_DEMUXERS = List.of("ts", "ps", "avi", "mkv", "mp4");

    /** Options for the shared libvlc instance. A missing AVI index is rebuilt without a prompt. */
    static List<String> options() {
        List<String> options = new ArrayList<>();
        options.add("--avi-index=3"); // 0 ask, 1 always fix, 2 never fix, 3 fix when necessary
        return options;
    }

    /** For diagnostics only: replaces the shared libvlc instance, for example to turn on verbose logging. Call before any engine exists. */
    static synchronized void recreateLibVlc(Context context, List<String> options) {
        if (shared != null) shared.release();
        shared = new LibVLC(context.getApplicationContext(), new java.util.ArrayList<>(options));
    }

    static synchronized LibVLC libVlc(Context context) {
        if (shared == null) {
            try {
                shared = new LibVLC(context.getApplicationContext(), options());
            } catch (IllegalStateException badOption) {
                // An option this libvlc build does not know must not stop playback.
                shared = new LibVLC(context.getApplicationContext());
            }
        }
        return shared;
    }

    private final Context context;
    private MediaPlayer player;
    private VideoPlayback.Listener listener;
    private VLCVideoLayout hosted;     // the layout view() handed out, attached to libvlc once it is in a window
    private boolean attached;
    private Runnable pendingOpen;      // an open() that arrived before the layout was attached
    private ParcelFileDescriptor descriptor;   // a content: file stays open while libvlc reads it

    VideoEngine(Context context) {
        this.context = context.getApplicationContext();
        player = new MediaPlayer(libVlc(this.context));
    }

    // ---- the debug coverage runner's view of the engine ----------------------------------------------------

    void attach(VLCVideoLayout layout, boolean subtitles) { player.attachViews(layout, null, subtitles, textureView); }

    void setListener(MediaPlayer.EventListener raw) { player.setEventListener(raw); }

    void open(Uri uri, long startMs) { open(uri, startMs, null); }

    // ---- VideoPlayback ------------------------------------------------------------------------------------

    /**
     * The video surface. libvlc is attached to it only once it is in a window: libvlc asks for the subtitle surface as soon
     * as views are attached, and logged "can't get Subtitles Surface" (no subtitles, and a gray picture with hardware
     * decoding on Cast1) when they were attached before the layout had one. An open() made earlier waits for that.
     */
    @Override public View view(Context host) {
        VLCVideoLayout layout = new VLCVideoLayout(host);
        hosted = layout;
        layout.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.post(() -> {
                    if (attached || player == null) return;
                    attached = true;
                    attach(layout, subtitleSurface);
                    Runnable go = pendingOpen;
                    pendingOpen = null;
                    if (go != null) go.run();
                });
            }
            @Override public void onViewDetachedFromWindow(View v) { }
        });
        return layout;
    }

    @Override public void setListener(VideoPlayback.Listener events) {
        listener = events;
        player.setEventListener(this::dispatch);
    }

    private void dispatch(MediaPlayer.Event e) {
        VideoPlayback.Listener l = listener;
        if (l == null) return;
        switch (e.type) {
            case MediaPlayer.Event.Playing -> l.onPlaying();
            case MediaPlayer.Event.Paused -> l.onPaused();
            case MediaPlayer.Event.EndReached -> l.onEnded();
            case MediaPlayer.Event.EncounteredError -> l.onError();
            case MediaPlayer.Event.TimeChanged -> l.onTime(e.getTimeChanged());
            case MediaPlayer.Event.LengthChanged -> l.onLength(e.getLengthChanged());
            case MediaPlayer.Event.Vout -> { if (e.getVoutCount() > 0) l.onVideo(); }
            case MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted -> l.onTracksChanged();
            default -> { }
        }
    }

    /** Opens and starts a file or URL. The format is detected from the content, not the name. */
    @Override public void open(Uri uri, long startMs, String demux) {
        if (hosted != null && !attached) { pendingOpen = () -> open(uri, startMs, demux); return; }
        closeDescriptor();
        Media media = null;
        if ("content".equals(uri.getScheme())) {
            // libvlc cannot open a content: URI itself; hand it the file descriptor the provider gives us.
            try {
                descriptor = context.getContentResolver().openFileDescriptor(uri, "r");
                if (descriptor != null) media = new Media(libVlc(context), descriptor.getFileDescriptor());
            } catch (IOException | RuntimeException unreadable) {
                closeDescriptor();
            }
        }
        if (media == null) media = new Media(libVlc(context), uri);
        media.setHWDecoderEnabled(hardwareDecoding, false);
        if (startMs > 0) media.addOption(":start-time=" + startMs / 1000.0);
        if (demux != null) media.addOption(":demux=" + demux);
        for (String option : extraOptions) media.addOption(option);
        player.setMedia(media);
        media.release();
        player.play();
    }

    @Override public void play() { player.play(); }
    @Override public void pause() { player.pause(); }
    @Override public int volume() { return player.getVolume(); }
    @Override public boolean setVolume(int level) { return player.setVolume(level) == 0; }
    @Override public boolean isPlaying() { return player.isPlaying(); }
    @Override public boolean seekable() { return player.isSeekable(); }
    @Override public long timeMs() { return player.getTime(); }
    @Override public long lengthMs() { return player.getLength(); }
    @Override public void seekTo(long ms) { player.setTime(Math.max(0, ms)); }

    @Override public List<Track> audioTracks() { return tracks(player.getAudioTracks()); }
    @Override public List<Track> subtitleTracks() { return tracks(player.getSpuTracks()); }
    @Override public int audioTrack() { return player.getAudioTrack(); }
    @Override public int subtitleTrack() { return player.getSpuTrack(); }
    @Override public void setAudioTrack(int id) { player.setAudioTrack(id); }
    @Override public void setSubtitleTrack(int id) { player.setSpuTrack(id); }
    /** Attaches a subtitle file; {@code select} shows it at once. */
    /** libvlc draws subtitles on a separate overlay surface; without it (off by default, see subtitleSurface) none can be shown. */
    @Override public boolean subtitlesAvailable() { return subtitleSurface; }
    @Override public boolean addSubtitle(Uri uri, boolean select) { return player.addSlave(IMedia.Slave.Type.Subtitle, uri, select); }

    private static List<Track> tracks(MediaPlayer.TrackDescription[] raw) {
        List<Track> out = new ArrayList<>();
        if (raw != null) for (MediaPlayer.TrackDescription t : raw) out.add(new Track(t.id, t.name));
        return out;
    }

    /** Video and audio codec and size of the opened file, for display and for the coverage log. */
    String describe() {
        IMedia media = player.getMedia();
        if (media == null) return "";
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < media.getTrackCount(); i++) {
            IMedia.Track track = media.getTrack(i);
            if (text.length() > 0) text.append(' ');
            if (track instanceof IMedia.VideoTrack video) text.append("video:").append(track.codec).append(' ').append(video.width).append('x').append(video.height);
            else if (track instanceof IMedia.AudioTrack audio) text.append("audio:").append(track.codec).append(' ').append(audio.channels).append("ch");
            else if (track.type == IMedia.Track.Type.Text) text.append("text:").append(track.codec);
        }
        media.release();
        return text.toString();
    }

    /** Sampled every 2 s by the player. getMedia() retains the Media (its bytecode calls retain()), so each call releases
     *  it again; before this, every sample leaked a reference and kept each file's native Media alive after the next one. */
    @Override public Health health() {
        IMedia media = player.getMedia();
        if (media == null) return Health.NONE;
        IMedia.Stats stats = media.getStats();
        media.release();
        if (stats == null) return Health.NONE;
        return new Health(stats.demuxCorrupted, stats.demuxDiscontinuity, stats.decodedVideo, stats.displayedPictures,
                stats.lostPictures, stats.decodedAudio, stats.playedAbuffers, stats.lostAbuffers);
    }

    // ---- More panel and audio-only screen (docs/plans/2026-12-11-video-vlc-parity-extras.md) -------------------

    @Override public void setRate(float rate) { player.setRate(rate); }

    @Override public void setPicture(VideoPicture picture) { player.setVideoScale(scaleType(picture)); }

    /** libvlc's scale type for a preset. Fill screen crops to fill and Stretch distorts, as VLC for Android names them
     *  (plan assumption A2, checked on Cast1 with a circle test card). */
    static MediaPlayer.ScaleType scaleType(VideoPicture picture) {
        return switch (picture) {
            case FIT -> MediaPlayer.ScaleType.SURFACE_BEST_FIT;
            case FILL -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN;
            case STRETCH -> MediaPlayer.ScaleType.SURFACE_FILL;
            case RATIO_16_9 -> MediaPlayer.ScaleType.SURFACE_16_9;
            case RATIO_4_3 -> MediaPlayer.ScaleType.SURFACE_4_3;
            case RATIO_235_1 -> MediaPlayer.ScaleType.SURFACE_235_1;
            case ORIGINAL -> MediaPlayer.ScaleType.SURFACE_ORIGINAL;
        };
    }

    /** libvlc takes the delay in microseconds (plan assumption A3: libvlc_audio_set_delay); the Java wrapper passes the
     *  value through unchanged. */
    @Override public void setAudioDelayMs(long ms) { player.setAudioDelay(ms * 1000); }

    /** The current title's chapters (-1 asks for the current title, plan assumption A4). */
    @Override public List<Chapter> chapters() {
        List<Chapter> out = new ArrayList<>();
        MediaPlayer.Chapter[] raw = player.getChapters(-1);
        if (raw != null) for (MediaPlayer.Chapter c : raw) out.add(new Chapter(c.timeOffset, c.duration, c.name == null ? "" : c.name));
        return out;
    }

    @Override public void setChapter(int index) { player.setChapter(index); }

    @Override public boolean hasVideo() { return player.getVideoTracksCount() > 0; }

    @Override public Meta meta() {
        IMedia media = player.getMedia();
        if (media == null) return Meta.NONE;
        String codec = null;
        int rate = 0, channels = 0;
        for (int i = 0; i < media.getTrackCount(); i++) {
            if (media.getTrack(i) instanceof IMedia.AudioTrack audio) { codec = audio.codec; rate = audio.rate; channels = audio.channels; break; }
        }
        Meta meta = new Meta(media.getMeta(IMedia.Meta.Title), media.getMeta(IMedia.Meta.Artist), media.getMeta(IMedia.Meta.Album),
                media.getMeta(IMedia.Meta.TrackNumber), media.getMeta(IMedia.Meta.TrackTotal), codec, rate, channels);
        media.release();
        return meta;
    }

    void stop() { if (player != null) player.stop(); }

    @Override public void release() {
        if (player == null) return;
        player.setEventListener(null);
        player.stop();
        player.detachViews();
        player.release();
        player = null;
        closeDescriptor();
    }

    private void closeDescriptor() {
        if (descriptor == null) return;
        try { descriptor.close(); } catch (IOException ignored) { /* nothing more to do */ }
        descriptor = null;
    }
}
