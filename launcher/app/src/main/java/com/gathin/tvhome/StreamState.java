package com.gathin.tvhome;

import java.util.Collections;
import java.util.List;

/**
 * The stream as it is at one moment: what the phone page, the notification and the lock screen all show, so they cannot disagree. Immutable;
 * the service makes a new one each time it looks.
 */
final class StreamState {
    enum Phase { NONE, STARTING, LIVE, STOPPING, ENDED, FAILED }
    static final StreamState NONE = new StreamState(Phase.NONE, "", "", 0, 0, Collections.emptyList(), 0, 0, -1, 0, 0);

    final Phase phase;
    /** The video's name, and for an ended stream why it ended (localized, may be empty). */
    final String name, detail;
    final long size, sent;
    final List<StreamScreens.Status> screens;
    /** Where the video is, or was when a screen last said; the length is 0 until a screen has told it. */
    final long positionMs, lengthMs;
    /** Where a jump is going until the screens are there, or -1. */
    final long targetMs;
    final int seekArrivals, seekFailures;
    /** The MKV's preparation for Cast screens while it runs, or null (docs/plans/2026-12-19-mkv-dolby-audio.md). */
    final StreamSource.Preparing preparing;

    StreamState(Phase phase, String name, String detail, long size, long sent, List<StreamScreens.Status> screens, long positionMs, long lengthMs,
                long targetMs, int seekArrivals, int seekFailures) {
        this(phase, name, detail, size, sent, screens, positionMs, lengthMs, targetMs, seekArrivals, seekFailures, null);
    }
    StreamState(Phase phase, String name, String detail, long size, long sent, List<StreamScreens.Status> screens, long positionMs, long lengthMs,
                long targetMs, int seekArrivals, int seekFailures, StreamSource.Preparing preparing) {
        this.preparing = preparing;
        this.phase = phase; this.name = name; this.detail = detail == null ? "" : detail; this.size = size; this.sent = sent;
        this.screens = Collections.unmodifiableList(screens); this.positionMs = positionMs; this.lengthMs = lengthMs;
        this.targetMs = targetMs; this.seekArrivals = seekArrivals; this.seekFailures = seekFailures;
    }

    /** A session's state now. With no fresh position, for example during a jump, the last one known stays. */
    static StreamState of(StreamSession session, boolean stopping, StreamState before) {
        StreamScreens.Reference reference = session.reference();
        boolean same = before.running() && before.name.equals(session.name());
        long position = reference != null ? reference.positionMs : same ? before.positionMs : 0, length = reference != null ? reference.lengthMs : same ? before.lengthMs : 0;
        List<StreamScreens.Status> screens = session.statuses();
        boolean shown = same && before.phase == Phase.LIVE;
        for (StreamScreens.Status status : screens) shown |= status.state.ready();
        return new StreamState(stopping ? Phase.STOPPING : shown ? Phase.LIVE : Phase.STARTING, session.name(), "", session.size(), session.bytesSent(), screens,
            position, length, session.target(), session.seekArrivals(), session.seekFailures(), stopping ? null : session.preparing());
    }
    StreamState over(Phase how, String why) { return new StreamState(how, name, why, size, sent, Collections.emptyList(), 0, 0, -1, seekArrivals, seekFailures); }

    boolean running() { return phase == Phase.STARTING || phase == Phase.LIVE || phase == Phase.STOPPING; }
    /** At least one screen shows the video and takes commands. */
    boolean showing() { for (StreamScreens.Status s : screens) if (s.state.ready()) return true; return false; }
    boolean playing() { for (StreamScreens.Status s : screens) if (s.state == StreamScreens.State.PLAYING) return true; return false; }
    boolean seekable() { return showing() && lengthMs > 0; }
    /** The screen a page with room for one names: the first that is still with us, else the first. */
    StreamScreens.Status main() {
        for (StreamScreens.Status s : screens) if (!s.state.over()) return s;
        return screens.isEmpty() ? null : screens.get(0);
    }
    /** Screens that are still with the stream. */
    int live() { int n = 0; for (StreamScreens.Status s : screens) if (!s.state.over()) n++; return n; }
}
