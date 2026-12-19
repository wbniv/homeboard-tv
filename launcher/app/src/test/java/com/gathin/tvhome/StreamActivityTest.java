package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;
import java.util.List;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import static org.junit.Assert.*;

/** The one phone page: choosing screens, and a row with its own controls for each screen a video plays on. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class StreamActivityTest {
    private final StreamServiceTest.Screens screens = new StreamServiceTest.Screens();
    private StreamService service; private StreamActivity page;
    private ScreenApprovals approvals;
    @Before public void open() {
        service = Robolectric.buildService(StreamService.class).create().get();
        page = Robolectric.buildActivity(StreamActivity.class, new Intent()).create().get();
        approvals = new ScreenApprovals(SystemClock::elapsedRealtime, Runnable::run,
            (address, port, id, token) -> new LocalHttp.Answer(200, new JSONObject().put("tvId", id).put("status", "approved").put("remaining", 60_000).toString()));
        approvals.offer("a", "Kitchen", "http://192.168.1.2:8080", "secret-a"); approvals.offer("b", "Bedroom", "http://192.168.1.3:8080", "secret-b");
        ReflectionHelpers.setField(page, "finder", new ScreenFinder(page, approvals, () -> { }));
        ReflectionHelpers.setField(page, "remote", service.onBind(new Intent())); show();
    }
    @After public void close() { service.onDestroy(); ReflectionHelpers.setStaticField(StreamService.class, "state", StreamState.NONE); }
    private void show() { ReflectionHelpers.callInstanceMethod(page, "show"); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ZERO); }
    private void run(String... names) throws Exception { StreamServiceTest.running(service, screens, names); show(); }
    private static View find(View root, String value, boolean description) {
        if (root.getVisibility() != View.VISIBLE) return null;
        CharSequence words = description ? root.getContentDescription() : root instanceof TextView t ? t.getText() : null;
        if (words != null && words.toString().contains(value)) return root;
        if (root instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { View found = find(g.getChildAt(i), value, description); if (found != null) return found; }
        return null;
    }
    private View named(String description) { return find(page.getWindow().getDecorView(), description, true); }
    private View words(String text) { return find(page.getWindow().getDecorView(), text, false); }

    private static StreamScreens.Status status(String id, String name, StreamScreens.State state) {
        return new StreamScreens.Status(id, name, state, "", StreamScreens.SeekState.NONE, -1, "", 0, 0, 0, false, -1, false, false, false, false, "", -1);
    }
    /** Plan step 2: the conversion's progress reaches the preparing card and the Cast screen's row, while a Homeboard TV already plays. */
    @Test public void aConversionShowsHowFarItHasGotOnTheCardAndTheScreensRow() {
        List<StreamScreens.Status> both = List.of(status("homeboard:b", "Bedroom", StreamScreens.State.PLAYING), status("cast:k", "kitchen", StreamScreens.State.PREPARING));
        ReflectionHelpers.setStaticField(StreamService.class, "state", new StreamState(StreamState.Phase.LIVE, "Night Train (2019) 1080p.mkv", "", 4_600_000_000L, 0,
            both, 0, 0, -1, 0, 0, new StreamSource.Preparing(true, 37, 180_000)));
        show();
        assertNotNull(words("Converting the Dolby audio to stereo · 37\u00a0% · about 3\u00a0min left"));
        assertNotNull(words("Preparing video · 37\u00a0%"));
        android.widget.ProgressBar bar = (android.widget.ProgressBar) ReflectionHelpers.getField(page, "prepareBar");
        assertEquals(View.VISIBLE, bar.getVisibility()); assertEquals(37, bar.getProgress());
        ReflectionHelpers.setStaticField(StreamService.class, "state", new StreamState(StreamState.Phase.LIVE, "Night Train (2019) 1080p.mkv", "", 4_600_000_000L, 0,
            List.of(status("homeboard:b", "Bedroom", StreamScreens.State.PLAYING), status("cast:k", "kitchen", StreamScreens.State.PLAYING)), 0, 0, -1, 0, 0));
        show();
        assertEquals("gone once prepared", View.GONE, bar.getVisibility()); assertNull(words("Converting the Dolby audio"));
    }
    @Test public void theTimeLeftIsInWholeMinutesAndHours() {
        assertEquals("under a minute", StreamService.duration(page, 59_000));
        assertEquals("3\u00a0min", StreamService.duration(page, 150_000));
        assertEquals("1\u00a0h 05\u00a0min", StreamService.duration(page, 65 * 60_000));
        assertEquals("Preparing the video · 4\u00a0%", StreamService.preparing(page, new StreamSource.Preparing(false, 4, -1)));
    }
    @Test @Config(qualifiers = "th") public void theProgressIsInThaiToo() {
        assertEquals("กำลังแปลงเสียง Dolby เป็นสเตอริโอ · 37% · เหลืออีกราว 3\u00a0นาที", StreamService.preparing(page, new StreamSource.Preparing(true, 37, 180_000)));
    }

    @Test public void screensAndAVideoAreChosenInEitherOrderAndNoCredentialIsSaved() {
        named("Choose a screen").performClick();
        AlertDialog list = ShadowAlertDialog.getLatestAlertDialog(); View root = list.getWindow().getDecorView();
        assertFalse("nothing is ticked yet", list.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        ((CheckBox) find(root, "Kitchen", false)).performClick(); ((CheckBox) find(root, "Bedroom", false)).performClick();
        list.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(words("Ready to stream to 2 screens")); assertNull("a video is still needed", named("Stream to 2 screens"));
        ReflectionHelpers.setField(page, "video", Uri.parse("content://fixture/video")); ReflectionHelpers.setField(page, "videoName", "film.mp4"); show();
        assertTrue(named("Stream to 2 screens").isEnabled());
        Bundle saved = new Bundle(); ReflectionHelpers.callInstanceMethod(page, "onSaveInstanceState", ClassParameter.from(Bundle.class, saved));
        assertEquals(List.of("homeboard:a", "homeboard:b"), saved.getStringArrayList("selected")); assertFalse(saved.toString().contains("secret"));
    }
    @Test public void eachScreenHasItsOwnVolumeAndTheTransportReachesAll() throws Exception {
        run("Kitchen", "Bedroom");
        named("Mute Kitchen").performClick(); assertEquals(List.of("mute=0"), screens.get("Kitchen").commands); assertEquals(List.of(), screens.get("Bedroom").commands);
        assertNotNull(named("Unmute Kitchen")); assertNotNull(words("Playing · Muted"));
        named("Pause").performClick(); assertTrue(screens.get("Kitchen").commands.contains("pause:0")); assertTrue(screens.get("Bedroom").commands.contains("pause:0"));
    }
    @Test public void removeStopsThatScreenOnlyAndOneScreenAloneHasNoRemove() throws Exception {
        run("Kitchen", "Bedroom"); assertNull("not while there are two", named("Change screen"));
        named("Remove Bedroom").performClick(); show();
        assertEquals(List.of("stop"), screens.get("Bedroom").commands); assertEquals(List.of(), screens.get("Kitchen").commands);
        assertNull("its row is gone", named("Mute Bedroom")); assertNull("Stop does that job", named("Remove Kitchen")); assertNotNull(named("Change screen")); assertNotNull(named("Add a screen"));
    }
    @Test public void aScreenJoinsFromTheListAndThoseAlreadyPlayingCannotBeTicked() throws Exception {
        StreamSession session = StreamServiceTest.running(service, screens, "homeboard:a"); show();
        named("Add a screen").performClick(); AlertDialog list = ShadowAlertDialog.getLatestAlertDialog(); View root = list.getWindow().getDecorView();
        assertFalse(find(root, "Kitchen", false).isEnabled()); assertNotNull(find(root, "Already playing this video", false));
        assertNotNull(find(root, "muted. homeboard:a keeps playing", false));
        ((CheckBox) find(root, "Bedroom", false)).performClick(); list.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, session.statuses().size()); assertEquals("homeboard:b", session.statuses().get(1).id);
        assertEquals("the first screen is sent nothing", List.of(), screens.get("homeboard:a").commands);
    }
    @Test public void aBusyScreenOffersReplaceAndAFailedOneRetry() throws Exception {
        run("Kitchen", "Bedroom"); screens.get("Kitchen").observer.update(StreamScreens.State.BUSY, ""); screens.get("Bedroom").observer.update(StreamScreens.State.FAILED, "This screen couldn’t play this video");
        StreamServiceTest.look(service); show();
        assertNotNull(words("Already playing something else")); assertEquals("Replace", ((Button) named("Replace what Kitchen")).getText().toString());
        assertNotNull(words("couldn’t play this video")); assertEquals("Retry", ((Button) named("Retry Bedroom")).getText().toString());
    }
    @Test public void aVideoThatStoppedPartWayOffersToContinueOrToStartOver() throws Exception {
        new StreamResume(page).note(StreamResume.key("film.mp4", 700), 5_147_000, 7_703_000, true);
        named("Choose a screen").performClick(); tick("Kitchen");
        ReflectionHelpers.setField(page, "video", Uri.parse("content://fixture/video")); ReflectionHelpers.setField(page, "videoName", "other.mp4"); ReflectionHelpers.setField(page, "videoSize", 700L); show();
        assertNull("another video has no place to continue from", words("Continues from"));
        ReflectionHelpers.setField(page, "videoName", "film.mp4"); show();
        assertNotNull(words("Continues from 1:25:47"));
        ((Button) words("Start over")).performClick(); show();
        assertNotNull(words("Starts from the beginning")); assertNull(words("Continues from"));
        ((Button) words("Continue from 1:25:47")).performClick(); show();
        assertNotNull(words("Continues from 1:25:47")); ((Button) words("Start over")).performClick(); show();
        android.app.Application app = org.robolectric.RuntimeEnvironment.getApplication(); while (Shadows.shadowOf(app).getNextStartedService() != null) { }
        named("Stream to Kitchen").performClick();
        Intent started = Shadows.shadowOf(app).getNextStartedService();
        assertEquals(StreamService.ACTION_PLAY, started.getAction()); assertEquals(700L, started.getLongExtra(StreamService.EXTRA_SIZE, -1));
        assertTrue("to start over", started.getBooleanExtra(StreamService.EXTRA_FROM_START, false));
    }
    @Test public void afterAStreamThePageSaysHowItEndedAndCanStartAgain() throws Exception {
        run("Kitchen"); named("Stop").performClick(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)); show();
        assertNotNull(words("The stream ended")); assertNull(named("Remove Kitchen")); assertNotNull(named("Choose a screen"));
    }

    private void tick(String... names) {
        AlertDialog list = ShadowAlertDialog.getLatestAlertDialog(); View root = list.getWindow().getDecorView();
        for (String name : names) ((CheckBox) find(root, name, false)).performClick();
        list.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void aRemovedScreenCanBePutBackForTenSeconds() throws Exception {
        run("Kitchen", "Bedroom"); named("Remove Bedroom").performClick(); show(); assertNotNull(words("Bedroom stopped"));
        words("Put it back").performClick(); show(); assertNull(words("Put it back")); assertNotNull(named("Remove Bedroom"));
        named("Remove Bedroom").performClick(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(11)); assertNull("gone after ten seconds", words("Put it back"));
    }
    @Test public void changeTakesOneScreenAndMovesTheVideoThere() throws Exception {
        StreamSession session = StreamServiceTest.running(service, screens, "elsewhere"); show();
        named("Change screen").performClick(); AlertDialog list = ShadowAlertDialog.getLatestAlertDialog(); View root = list.getWindow().getDecorView();
        ((CheckBox) find(root, "Kitchen", false)).performClick(); ((CheckBox) find(root, "Bedroom", false)).performClick();
        assertFalse("one at a time", ((CheckBox) find(root, "Kitchen", false)).isChecked());
        list.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); Shadows.shadowOf(Looper.getMainLooper()).idle();
        long end = System.nanoTime() + 5_000_000_000L;
        while (session.statuses().size() != 1 || !session.statuses().get(0).id.equals("homeboard:b")) { assertTrue(System.nanoTime() < end); StreamServiceTest.look(service); Thread.onSpinWait(); }
        assertEquals(List.of("stop"), screens.get("elsewhere").commands);
    }
    @Test public void aTvScannedDuringAStreamIsOfferedAndTheStreamIsUntouchedUntilThen() throws Exception {
        StreamSession session = StreamServiceTest.running(service, screens, "Kitchen"); show();
        ReflectionHelpers.callInstanceMethod(page, "linked", ClassParameter.from(String.class, "homeboard:b"), ClassParameter.from(String.class, "Bedroom"));
        AlertDialog ask = ShadowAlertDialog.getLatestAlertDialog(); assertNotNull(find(ask.getWindow().getDecorView(), "Add Bedroom to this video?", false));
        assertEquals(1, session.statuses().size()); assertEquals(List.of(), screens.get("Kitchen").commands);
        ask.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals("homeboard:b", session.statuses().get(1).id); assertEquals(List.of(), screens.get("Kitchen").commands);
    }
    @Test public void aScreenThatCannotBeMutedOffersToPlayWithSound() throws Exception {
        run("Kitchen", "Bedroom"); screens.get("Bedroom").observer.update(StreamScreens.State.CANNOT_MUTE, ""); StreamServiceTest.look(service); show();
        assertNotNull(words("mute this screen")); assertNotNull(words("Play with sound"));
    }
    /** Verification step 4: the time under the scrubber opens Go to a time; typed digits become the position, a time past the end is refused, Go moves every screen. */
    @Test public void goToATimeMovesEveryScreenAndRefusesATimePastTheEnd() throws Exception {
        run("Kitchen", "Bedroom");   // the pretend screens are at 0:20 of a 1:30 video
        named("Go to a time").performClick(); android.app.Dialog sheet = ShadowDialog.getLatestDialog(); View root = sheet.getWindow().getDecorView();
        assertTrue(sheet.isShowing()); assertNotNull(find(root, "Kitchen and Bedroom · 1:30 long", false));
        Button go = (Button) key(root, "Go"); assertFalse("nothing typed yet", go.isEnabled());
        for (String digit : new String[]{"2", "0", "0"}) ((Button) key(root, digit)).performClick();
        assertEquals("0:02:00", ((TextView) find(root, "0:02:00", false)).getText().toString());
        assertNotNull("says how long the video is", find(root, "This video is only 1:30 long", false)); assertFalse(go.isEnabled());
        go.performClick(); assertTrue(sheet.isShowing()); assertFalse(screens.get("Kitchen").commands.stream().anyMatch(c -> c.startsWith("seek")));
        for (int i = 0; i < 3; i++) find(root, "Delete the last digit", true).performClick();
        for (String digit : new String[]{"1", "0", "7"}) ((Button) key(root, digit)).performClick();
        assertNotNull(find(root, "0:01:07", false)); assertTrue(go.isEnabled());
        go.performClick(); show();
        assertFalse(sheet.isShowing());
        assertEquals(List.of("seek:67000"), screens.get("Kitchen").commands); assertEquals(List.of("seek:67000"), screens.get("Bedroom").commands);
        named("Go to a time").performClick(); android.app.Dialog again = ShadowDialog.getLatestDialog(); assertNotSame("a fresh sheet starts empty", sheet, again);
        assertNotNull(find(again.getWindow().getDecorView(), "0:00:00", false));
        find(again.getWindow().getDecorView(), "Cancel", false).performClick(); assertFalse(again.isShowing());
        assertEquals("Cancel sends nothing", List.of("seek:67000"), screens.get("Kitchen").commands);
    }
    @Test public void oneScreenIsNamedInGoToATime() throws Exception {
        run("Kitchen"); named("Go to a time").performClick();
        assertNotNull(find(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Kitchen · 1:30 long", false));
    }
    /** A keypad key: a button whose words are exactly the digit. */
    private static View key(View root, String digit) {
        if (root instanceof Button b && b.getText().toString().equals(digit)) return b;
        if (root instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { View found = key(g.getChildAt(i), digit); if (found != null) return found; }
        return null;
    }
}
