package com.gathin.tvhome;

import android.app.Notification;
import android.content.Intent;
import android.media.session.PlaybackState;
import android.os.Looper;
import android.os.SystemClock;
import java.net.InetAddress;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import static org.junit.Assert.*;

/** The service around a stream: its notification and lock screen card, and when it ends. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamServiceTest {
    /** A pretend screen that does what it is told. */
    static final class Pretend implements StreamScreens.Receiver {
        final Runnable release; final StreamSession.Release whole; final List<String> commands = new CopyOnWriteArrayList<>(); volatile StreamScreens.Observer observer; boolean holdStop; int level = 50;
        Pretend(StreamSession.Release release) { this.release = release; whole = release; }
        public void start(StreamScreens.Observer o) { observer = o; o.update(StreamScreens.State.PLAYING, ""); o.position(20_000, 90_000); o.volume(true, level, false, 0, false, true); }
        public void control(String action, long position) { commands.add(action + ":" + position); if (!action.equals("seek")) observer.update(action.equals("pause") ? StreamScreens.State.PAUSED : StreamScreens.State.PLAYING, ""); }
        public void volume(String action, int to, long generation) { commands.add(action + "=" + to); if (action.equals("set")) level = to; observer.volume(true, level, action.equals("mute"), generation, false, true); }
        public void stop() { commands.add("stop"); if (!holdStop) release.run(); }
    }
    static final class Screens implements StreamSession.Receivers {
        final Map<String, Pretend> made = new ConcurrentHashMap<>();
        public StreamScreens.Receiver create(StreamSession.Target target, String url, StreamSession.Release release) { Pretend p = new Pretend(release); made.put(target.id, p); return p; }
        Pretend get(String id) { return made.get(id); }
    }
    static StreamSource video(String name) {
        return new StreamSource(name, () -> new StreamFileServer.Source() {
            public long size() { return 1; } public String mime() { return "video/mp4"; } public int read(long p, byte[] b, int o, int l) { return -1; } public void close() { }
        }, null, "");
    }
    static StreamSession.Target target(String id, String name) throws Exception { return new StreamSession.Target(id, id, name, InetAddress.getByName("127.0.0.1"), 1, "approval", false); }
    /** Puts a running stream into a service the way its own start does. */
    static StreamSession running(StreamService service, Screens screens, String... names) throws Exception {
        StreamSession session = new StreamSession(video("Survivor.S51E12.mkv"), InetAddress.getByName("127.0.0.1"), SystemClock::elapsedRealtime, screens);
        ReflectionHelpers.callInstanceMethod(service, "startControls");
        ReflectionHelpers.callInstanceMethod(service, "begin", ClassParameter.from(StreamSession.class, session));
        for (String name : names) session.add(target(name, name));
        long end = System.nanoTime() + 5_000_000_000L;
        while (session.statuses().stream().anyMatch(s -> !s.volumeAvailable)) { assertTrue(System.nanoTime() < end); Thread.onSpinWait(); }
        look(service); return session;
    }
    static void look(StreamService service) { ReflectionHelpers.callInstanceMethod(service, "look"); }

    private final Screens screens = new Screens();
    private StreamService service;
    @Before public void open() { service = Robolectric.buildService(StreamService.class).create().get(); }
    @After public void close() { service.onDestroy(); ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE); }
    private Notification notification() { return ReflectionHelpers.callInstanceMethod(service, "notification"); }
    private void key(String action) { service.onStartCommand(new Intent(service, StreamService.class).setAction(action), 0, 1); }
    private void pass(long ms) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }

    @Test public void theNotificationIsARemoteForOneScreenOrSeveral() throws Exception {
        for (String[] names : new String[][]{{"Project Room"}, {"Project Room", "Kitchen"}}) {
            running(service, screens, names);
            Notification n = notification();
            assertEquals("android.app.Notification$MediaStyle", n.extras.getString(Notification.EXTRA_TEMPLATE));
            assertNotNull("tied to a media session, for the lock screen and the seek bar", n.extras.get(Notification.EXTRA_MEDIA_SESSION));
            assertEquals(4, n.actions.length);
            assertEquals("Back 10 seconds", n.actions[0].title.toString()); assertEquals("Pause", n.actions[1].title.toString());
            assertEquals("Forward 30 seconds", n.actions[2].title.toString()); assertEquals("Stop", n.actions[3].title.toString());
            assertEquals(names.length == 1 ? "Streaming to Project Room" : "Streaming to Project Room and 1 more", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString());
            PlaybackState card = service.playbackState(StreamService.state());
            assertEquals("back, forward and stop on the card", 3, card.getCustomActions().size());
            service.onDestroy(); open();
        }
    }
    @Test public void theFileNameIsNotOnALockScreenThatHidesContent() throws Exception {
        running(service, screens, "Project Room"); Notification n = notification();
        assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility); assertNotNull(n.publicVersion);
        String shown = String.valueOf(n.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE)) + n.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT);
        assertFalse("the public version names no file: " + shown, shown.contains("Survivor"));
        assertEquals("Survivor.S51E12.mkv", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
    }
    @Test public void theNotificationsKeysReachEveryScreen() throws Exception {
        running(service, screens, "a", "b");
        key(StreamService.ACTION_PLAY_PAUSE); key(StreamService.ACTION_FORWARD); key(StreamService.ACTION_FORWARD);
        for (String id : new String[]{"a", "b"}) assertEquals(List.of("pause:0", "seek:50000", "seek:80000"), screens.get(id).commands);
    }
    /** Will, 2026-12-13: the card's bar jumped back after a drag. */
    @Test public void theCardShowsTheTargetAsBufferingUntilTheScreenArrives() throws Exception {
        running(service, screens, "a");
        PlaybackState card = service.playbackState(StreamService.state());
        assertEquals(PlaybackState.STATE_PLAYING, card.getState()); assertEquals(20_000, card.getPosition());
        ReflectionHelpers.callInstanceMethod(service, "control", ClassParameter.from(String.class, "seek"), ClassParameter.from(long.class, 70_000L));
        card = service.playbackState(StreamService.state());   // at once, not at the next look
        assertEquals("the bar stays at the target", 70_000, card.getPosition()); assertEquals(PlaybackState.STATE_BUFFERING, card.getState()); assertEquals(0f, card.getPlaybackSpeed(), 0);
    }
    @Test public void theVolumeKeysTurnOnlyScreensThatHaveTheirSoundOn() throws Exception {
        StreamSession session = running(service, screens, "a", "b"); session.volume("b", "mute", 0); look(service);
        ReflectionHelpers.callInstanceMethod(service, "changeVolume", ClassParameter.from(int.class, 5), ClassParameter.from(int.class, -1));
        assertEquals(List.of("set=55"), screens.get("a").commands); assertEquals(List.of("mute=0"), screens.get("b").commands);
    }
    @Test public void theStreamEndsByItselfWhenEveryScreenIsDone() throws Exception {
        running(service, screens, "a", "b");
        screens.get("a").observer.update(StreamScreens.State.ENDED, ""); pass(1_500); assertEquals(StreamState.Phase.LIVE, StreamService.state().phase);
        screens.get("b").observer.update(StreamScreens.State.ENDED, ""); pass(1_500); assertEquals(StreamState.Phase.ENDED, StreamService.state().phase);
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
    }
    @Test public void aFailedStreamStaysForARetryButNotForEver() throws Exception {
        running(service, screens, "a"); screens.get("a").observer.update(StreamScreens.State.BUSY, ""); pass(1_500);
        assertTrue("the row offers Replace", StreamService.state().running()); assertEquals(StreamScreens.State.BUSY, StreamService.state().main().state);
        pass(StreamIdle.IDLE_STOP_MS + 1_000); assertEquals(StreamState.Phase.FAILED, StreamService.state().phase);
    }
    @Test public void stopWaitsForTheScreensAndSaysWhenOneMayStillPlay() throws Exception {
        running(service, screens, "a"); screens.get("a").holdStop = true;
        key(StreamService.ACTION_STOP); assertEquals(StreamState.Phase.STOPPING, StreamService.state().phase);
        pass(31_000); assertEquals(StreamState.Phase.FAILED, StreamService.state().phase); assertEquals(service.getString(R.string.hb_stream_stop_unconfirmed), StreamService.state().detail);
        screens.get("a").release.run(); pass(100); assertEquals("a late answer changes nothing", StreamState.Phase.FAILED, StreamService.state().phase);
    }
    @Test public void aConfirmedStopEndsAtOnceAndAnUnconfirmedOneIsReported() throws Exception {
        running(service, screens, "a"); key(StreamService.ACTION_STOP); pass(100); assertEquals(StreamState.Phase.ENDED, StreamService.state().phase);
        open(); running(service, screens, "a"); Pretend a = screens.get("a"); a.holdStop = true; key(StreamService.ACTION_STOP);
        a.whole.unconfirmed(); a.release.run(); pass(100); assertEquals(StreamState.Phase.FAILED, StreamService.state().phase);
    }
    @Test public void aDestroyedServiceStopsItsScreensAndDoesNotClaimSuccess() throws Exception {
        running(service, screens, "a"); service.onDestroy();
        assertEquals(List.of("stop:".replace(":", "")), screens.get("a").commands); assertEquals(StreamState.Phase.FAILED, StreamService.state().phase);
    }
    // ---- where the video stopped (Will, 2026-12-18: "i want to resume playback when i reconnect/return and play the same video") ----
    private static final String SHOW = StreamResume.key("Survivor.S51E12.mkv", 1_400_000_000L);
    private long wall = 1_000_000;
    private StreamResume store() { return new StreamResume(service, () -> wall); }
    private long resumeFrom(String video, boolean fromStart) {
        if (ReflectionHelpers.getField(service, "resume") == null) ReflectionHelpers.setField(service, "resume", store());
        return ReflectionHelpers.callInstanceMethod(service, "resumeFrom", ClassParameter.from(String.class, video), ClassParameter.from(boolean.class, fromStart));
    }
    private void at(String screen, long position) { wall += 10_000; screens.get(screen).observer.position(position, 7_200_000); pass(1_500); }

    @Test public void whereTheVideoIsStaysOnThePhoneWhenTheAppIsClosedWithNoWarning() throws Exception {
        assertEquals(0, resumeFrom(SHOW, false)); running(service, screens, "a");
        at("a", 3_000_000);
        assertEquals("written while it plays", 3_000_000, store().at(SHOW), 3_000);
        wall += 1_000; screens.get("a").observer.position(3_300_000, 7_200_000); pass(1_500);   // a second after the last write
        assertEquals("not every second", 3_000_000, store().at(SHOW), 3_000);
        service.onDestroy();
        assertEquals("the app was closed: the last place known is kept", 3_300_000, store().at(SHOW), 3_000);
    }
    @Test public void stopKeepsThePlaceAndTheSameVideoStartsThere() throws Exception {
        resumeFrom(SHOW, false); running(service, screens, "a"); at("a", 3_000_000);
        wall += 1_000; screens.get("a").observer.position(3_300_000, 7_200_000); pass(1_500);   // a second after the last write
        key(StreamService.ACTION_STOP); pass(100);
        assertEquals(StreamState.Phase.ENDED, StreamService.state().phase);
        long stopped = store().at(SHOW);
        assertEquals(3_300_000, stopped, 3_000);
        assertEquals("the same video again", stopped, resumeFrom(SHOW, false));
        assertEquals("another video", 0, resumeFrom(StreamResume.key("Survivor.S51E11.mkv", 1_400_000_000L), false));
        assertEquals("the same video, to start over", 0, resumeFrom(SHOW, true));
        assertEquals("and that is forgotten for good", 0, store().at(SHOW));
    }
    @Test public void aScreenThatCouldNotStartThereDoesNotWipeThePlaceOut() throws Exception {
        store().note(SHOW, 3_000_000, 7_200_000, true);
        assertEquals(3_000_000, resumeFrom(SHOW, false)); running(service, screens, "a");   // the pretend screen says 0:20: it has not got there
        at("a", 40_000);
        assertEquals("an older TV that began at the start", 3_000_000, store().at(SHOW));
        at("a", 2_995_000); at("a", 3_100_000);
        assertEquals("once it is there, the place moves on", 3_100_000, store().at(SHOW), 3_000);
    }
    @Test public void aVideoWatchedToTheEndStartsOverNextTime() throws Exception {
        resumeFrom(SHOW, false); running(service, screens, "a"); at("a", 3_000_000); at("a", 7_190_000);
        screens.get("a").observer.update(StreamScreens.State.ENDED, ""); pass(1_500);
        assertEquals(StreamState.Phase.ENDED, StreamService.state().phase); assertEquals(0, store().at(SHOW));
    }
    @Test public void screensAreStagedInMemoryAndOnlyOnce() throws Exception {
        StreamService.Remote remote = (StreamService.Remote) service.onBind(new Intent()); StreamSession.Target one = target("one", "One");
        assertTrue(remote.canStart()); assertThrows(IllegalArgumentException.class, () -> remote.stage(List.of(one, one)));
        remote.stage(List.of(one)); assertFalse(remote.canStart()); assertThrows(IllegalStateException.class, () -> remote.stage(List.of(one)));
        remote.unstage(); assertTrue(remote.canStart());
    }
}
