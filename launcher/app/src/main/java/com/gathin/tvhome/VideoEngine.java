package com.gathin.tvhome;

import android.content.Context;
import android.net.Uri;
import java.util.ArrayList;
import java.util.List;
import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.interfaces.IMedia;
import org.videolan.libvlc.util.VLCVideoLayout;

/**
 * One playback session on libvlc, VLC's own engine. The rest of the app, and its tests, use this class
 * and {@link Health} and never touch libvlc types, so the engine can be swapped or faked.
 */
final class VideoEngine {
    /** A track the person can choose. {@code id} is libvlc's; -1 is "Disable". */
    record Track(int id, String name) { }

    /** What libvlc reports about how the file is behaving so far. */
    record Health(int corrupted, int discontinuities, int decodedVideo, int displayed, int lost,
                  int decodedAudio, int playedAudio, int lostAudio) {
        static final Health NONE = new Health(0, 0, 0, 0, 0, 0, 0, 0);
        /** Corrupt or jumping data was seen: the file is damaged, even if it still plays. */
        boolean damaged() { return corrupted > 0 || discontinuities > 0; }
        /** More than a quarter of the pictures were dropped after at least 24 were decoded. Calibrated on Cast1
         *  (docs/testing/2026-12-10-video-player.md): 1080p60 drops 45 %, a clean 320x180 FLV 21 % at start-up. */
        boolean heavy() { return decodedVideo >= 24 && lost * 4 > decodedVideo; }
    }

    private static LibVLC shared;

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

    VideoEngine(Context context) {
        this.context = context.getApplicationContext();
        player = new MediaPlayer(libVlc(this.context));
    }

    void attach(VLCVideoLayout layout, boolean subtitles) { player.attachViews(layout, null, subtitles, false); }

    void setListener(MediaPlayer.EventListener listener) { player.setEventListener(listener); }

    /** Opens and starts a file or URL. The format is detected from the content, not the name. */
    void open(Uri uri, long startMs) { open(uri, startMs, null); }

    /** As {@link #open(Uri, long)}, forcing the named demuxer when {@code demux} is not null. */
    void open(Uri uri, long startMs, String demux) {
        Media media = new Media(libVlc(context), uri);
        media.setHWDecoderEnabled(true, false);
        if (startMs > 0) media.addOption(":start-time=" + startMs / 1000.0);
        if (demux != null) media.addOption(":demux=" + demux);
        player.setMedia(media);
        media.release();
        player.play();
    }

    void play() { player.play(); }
    void pause() { player.pause(); }
    boolean isPlaying() { return player.isPlaying(); }
    boolean seekable() { return player.isSeekable(); }
    long timeMs() { return player.getTime(); }
    long lengthMs() { return player.getLength(); }
    void seekTo(long ms) { player.setTime(Math.max(0, ms)); }
    void seekBy(long deltaMs) { seekTo(player.getTime() + deltaMs); }

    List<Track> audioTracks() { return tracks(player.getAudioTracks()); }
    List<Track> subtitleTracks() { return tracks(player.getSpuTracks()); }
    int audioTrack() { return player.getAudioTrack(); }
    int subtitleTrack() { return player.getSpuTrack(); }
    void setAudioTrack(int id) { player.setAudioTrack(id); }
    void setSubtitleTrack(int id) { player.setSpuTrack(id); }
    /** Attaches a subtitle file; {@code select} shows it at once. */
    boolean addSubtitle(Uri uri, boolean select) { return player.addSlave(IMedia.Slave.Type.Subtitle, uri, select); }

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
        return text.toString();
    }

    Health health() {
        IMedia media = player.getMedia();
        IMedia.Stats stats = media == null ? null : media.getStats();
        if (stats == null) return Health.NONE;
        return new Health(stats.demuxCorrupted, stats.demuxDiscontinuity, stats.decodedVideo, stats.displayedPictures,
                stats.lostPictures, stats.decodedAudio, stats.playedAbuffers, stats.lostAbuffers);
    }

    void stop() { if (player != null) player.stop(); }

    void release() {
        if (player == null) return;
        player.setEventListener(null);
        player.stop();
        player.detachViews();
        player.release();
        player = null;
    }
}
