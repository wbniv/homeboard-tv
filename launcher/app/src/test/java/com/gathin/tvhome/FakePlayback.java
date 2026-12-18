package com.gathin.tvhome;

import android.content.Context;
import android.net.Uri;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** An engine that does nothing but record what the player screen asked of it. */
final class FakePlayback implements VideoPlayback {
    Listener listener;
    final List<String> opens = new ArrayList<>();   // "start@demux" per open
    Uri opened;
    int openedAtVolume = -1;
    boolean playing, released, seekable = true, subtitlesAvailable = true;
    long time, length = 600_000;
    int audio = 0, subtitle = -1;
    VideoEngine.Health health = VideoEngine.Health.NONE;
    List<VideoEngine.Track> audioTracks = List.of(new VideoEngine.Track(-1, "Disable"), new VideoEngine.Track(0, "English"), new VideoEngine.Track(1, "Commentary"));
    List<VideoEngine.Track> subtitleTracks = List.of(new VideoEngine.Track(-1, "Disable"), new VideoEngine.Track(2, "English"));

    @Override public View view(Context context) { return new View(context); }
    @Override public void setListener(Listener l) { listener = l; }
    @Override public void open(Uri uri, long startMs, String demux) { opened = uri; opens.add(startMs + "@" + demux); openedAtVolume = volume; playing = true; time = startMs; }
    @Override public void play() { playing = true; listener.onPlaying(); }
    @Override public void pause() { playing = false; listener.onPaused(); }
    @Override public boolean isPlaying() { return playing; }
    @Override public boolean seekable() { return seekable; }
    @Override public long timeMs() { return time; }
    @Override public long lengthMs() { return length; }
    @Override public void seekTo(long ms) { time = ms; }
    @Override public List<VideoEngine.Track> audioTracks() { return audioTracks; }
    @Override public List<VideoEngine.Track> subtitleTracks() { return subtitleTracks; }
    @Override public int audioTrack() { return audio; }
    @Override public int subtitleTrack() { return subtitle; }
    @Override public void setAudioTrack(int id) { audio = id; }
    @Override public void setSubtitleTrack(int id) { subtitle = id; }
    @Override public boolean addSubtitle(Uri uri, boolean select) { return true; }
    @Override public boolean subtitlesAvailable() { return subtitlesAvailable; }
    @Override public VideoEngine.Health health() { return health; }

    int volume = 100; final List<Integer> volumes = new ArrayList<>();
    @Override public int volume() { return volume; }
    @Override public boolean setVolume(int level) { volume = level; volumes.add(level); return true; }

    float rate = 1f;
    final List<Float> rates = new ArrayList<>();
    VideoPicture picture = VideoPicture.FIT;
    long audioDelayMs;
    List<Chapter> chapters = List.of();
    int chapterSet = -1;
    boolean hasVideo = true;
    Meta meta = Meta.NONE;
    @Override public void setRate(float r) { rate = r; rates.add(r); }
    @Override public void setPicture(VideoPicture p) { picture = p; }
    @Override public void setAudioDelayMs(long ms) { audioDelayMs = ms; }
    @Override public List<Chapter> chapters() { return chapters; }
    @Override public void setChapter(int index) { chapterSet = index; }
    @Override public boolean hasVideo() { return hasVideo; }
    @Override public Meta meta() { return meta; }
    @Override public void release() { released = true; }
}
