package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.net.InetAddress;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** A TV that is both a Homeboard TV and a Cast screen is one row, not two. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class ScreenFinderTest {
    private static InetAddress at(int host) { try { return InetAddress.getByAddress(new byte[]{(byte) 192, (byte) 168, 4, (byte) host}); } catch (Exception e) { throw new AssertionError(e); } }
    private static String merged(ScreenApprovals.State state, int homeboardAt, int castAt) {
        Map<String, InetAddress> cast = new LinkedHashMap<>(); cast.put("cast:nest", at(39)); cast.put("cast:tv", at(castAt));
        List<ScreenFinder.Found> found = ScreenFinder.merge(List.of(new ScreenApprovals.Screen("tv", "Bedroom TV", state, at(homeboardAt))), cast, Map.of("cast:nest", "Kitchen", "cast:tv", "Bedroom Cast"));
        return found.stream().map(f -> f.id + (f.ready() ? "" : "?")).collect(Collectors.joining(" "));
    }
    @Test public void anApprovedHomeboardTvHidesItsOwnCastScreen() { assertEquals("homeboard:tv cast:nest", merged(ScreenApprovals.State.READY, 27, 27)); }
    @Test public void withoutApprovalTheCastScreenStands() { assertEquals("cast:nest cast:tv", merged(ScreenApprovals.State.EXPIRED, 27, 27)); }
    @Test public void twoDifferentTvsBothStay() {
        assertEquals("homeboard:tv cast:nest cast:tv", merged(ScreenApprovals.State.READY, 27, 61));
        assertEquals("its row says why it cannot be used", "homeboard:tv? cast:nest cast:tv", merged(ScreenApprovals.State.EXPIRED, 27, 61));
    }

    /** docs/plans/2026-12-18-stream-screens-remembered.md, verification step 3. */
    @Test public void aCastRowIsNamedAfterTheHomeboardTvAtItsAddress() {
        Map<String, InetAddress> cast = new LinkedHashMap<>(); cast.put("cast:pr", at(27)); cast.put("cast:nest", at(39));
        List<ScreenFinder.Found> found = ScreenFinder.merge(List.of(
                new ScreenApprovals.Screen("c1", "Cast1", ScreenApprovals.State.EXPIRED, at(61)),
                new ScreenApprovals.Screen("c2", "Cast2", ScreenApprovals.State.EXPIRED, at(27))),
            cast, Map.of("cast:pr", "Project Room", "cast:nest", "kitchen"));
        assertEquals("homeboard:c1? cast:pr cast:nest", found.stream().map(f -> f.id + (f.ready() ? "" : "?")).collect(Collectors.joining(" ")));
        assertEquals("Cast1", found.get(0).name); assertNull(found.get(0).castName);
        assertEquals("one name per screen", "Cast2", found.get(1).name); assertEquals("its Cast name is kept", "Project Room", found.get(1).castName);
        assertTrue(found.get(1).cast()); assertTrue(found.get(1).ready());
        assertEquals("a lone Cast screen keeps its name", "kitchen", found.get(2).name); assertNull(found.get(2).castName);
    }
    @Test public void aCastNameLikeTheTvsIsNotRepeated() {
        List<ScreenFinder.Found> found = ScreenFinder.merge(List.of(new ScreenApprovals.Screen("tv", "Bedroom TV", ScreenApprovals.State.EXPIRED, at(27))),
            Map.of("cast:tv", at(27)), Map.of("cast:tv", "Bedroom TV"));
        assertEquals("Bedroom TV", found.get(0).name); assertNull(found.get(0).castName);
    }

    // ---- paired TVs (docs/plans/2026-12-19-prefer-homeboard-pairing.md, verification steps 4 and 5) ----

    /**
     * Will's report, 2026-12-18: a TV he had used before played through Cast because its approval had lapsed. A paired TV whose session
     * lapsed, with a Cast screen at its address, ends as a Homeboard row once the renewal answers. On the code before pairing it stays Cast.
     */
    @Test public void aPairedTvWhoseSessionLapsedEndsAsAHomeboardRowOnceRenewalAnswers() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("cast2")) {
            PairingKeys.Software keys = new PairingKeys.Software();
            java.util.concurrent.atomic.AtomicReference<String> saved = new java.util.concurrent.atomic.AtomicReference<>("");
            ScreenApprovals.Store store = new ScreenApprovals.Store() { @Override public String load() { return saved.get(); } @Override public void save(String json) { saved.set(json); } };
            ScreenApprovals.Net net = tv.net(at(27));
            ScreenApprovals.Check check = (address, port, id, token) -> net.post(address, port, "/api/status", token, "{}");
            ScreenApprovals first = new ScreenApprovals(tv.clock::get, tv.wall::get, Runnable::run, check, net, keys);
            first.remember(store);
            first.offer("cast2", "Cast2", "http://192.168.4.27:" + tv.port(), tv.scan("Pixel 8"));
            tv.session.dropPaired(tv.phones.phones().get(0).pairId);   // the session lapsed, as after 15 minutes idle or a restarted link

            java.util.List<Runnable> work = new java.util.ArrayList<>();
            ScreenApprovals later = new ScreenApprovals(tv.clock::get, tv.wall::get, work::add, check, net, keys);
            later.remember(store);   // the app was closed and opened again
            Map<String, InetAddress> cast = Map.of("cast:pr", at(27));
            Map<String, String> names = Map.of("cast:pr", "Project Room");
            List<ScreenFinder.Found> checking = ScreenFinder.merge(later.screens(), cast, names);
            assertEquals("homeboard:cast2", checking.get(0).id);
            assertEquals("while checking it can be chosen, with its Cast screen behind it", "cast:pr", checking.get(0).fallback);
            while (!work.isEmpty()) work.remove(0).run();
            List<ScreenFinder.Found> found = ScreenFinder.merge(later.screens(), cast, names);
            assertEquals(1, found.size());
            assertEquals("plays in Homeboard, not the Default Media Receiver", "homeboard:cast2", found.get(0).id);
            assertEquals(ScreenApprovals.State.READY, found.get(0).approval);
            assertEquals("Cast2", found.get(0).name);
        }
    }

    /** Step 14 of the pairing plan: a paired TV that announces no Cast, with Homeboard not in front. No TV here does that any more. */
    @Test public void aPairedTvWithNoCastCannotBeChosenWhileHomeboardIsNotOpenAndForgetRemovesItFromTheTv() throws Exception {
        try (PairingTestTv tv = new PairingTestTv("cast1")) {
            PairingKeys.Software keys = new PairingKeys.Software();
            java.util.concurrent.atomic.AtomicReference<String> saved = new java.util.concurrent.atomic.AtomicReference<>("");
            ScreenApprovals.Store store = new ScreenApprovals.Store() { @Override public String load() { return saved.get(); } @Override public void save(String json) { saved.set(json); } };
            java.util.concurrent.atomic.AtomicBoolean open = new java.util.concurrent.atomic.AtomicBoolean(true);
            ScreenApprovals.Net net = (address, port, path, token, json) -> {
                if (!open.get()) throw new java.net.ConnectException("refused");
                return tv.net(at(61)).post(address, port, path, token, json);
            };
            ScreenApprovals.Check check = (address, port, id, token) -> net.post(address, port, "/api/status", token, "{}");
            ScreenApprovals first = new ScreenApprovals(tv.clock::get, tv.wall::get, Runnable::run, check, net, keys);
            first.remember(store);
            first.offer("cast1", "Cast1", "http://192.168.4.61:" + tv.port(), tv.scan("Pixel 8"));
            assertEquals(1, tv.phones.count());

            open.set(false);   // Google TV's home is in front: the phone link does not listen
            ScreenApprovals later = new ScreenApprovals(tv.clock::get, tv.wall::get, Runnable::run, check, net, keys);
            later.remember(store);
            List<ScreenFinder.Found> found = ScreenFinder.merge(later.screens(), Map.of(), Map.of());
            assertEquals(1, found.size());
            assertEquals(ScreenApprovals.State.NOT_OPEN, found.get(0).approval);
            assertFalse("cannot be chosen", found.get(0).ready());
            assertNull("nothing to fall back to", found.get(0).fallback);
            assertEquals("Homeboard isn\u2019t open on this TV. Open it, or turn the TV on.", StreamActivity.detail(RuntimeEnvironment.getApplication(), found.get(0)));

            open.set(true);
            later.remove("cast1");
            assertEquals("the TV no longer lists the phone", 0, tv.phones.count());
            assertTrue(ScreenFinder.merge(later.screens(), Map.of(), Map.of()).isEmpty());
        }
    }

    private static final String[][] TABLE = {
        // state, paired, cast there, id, English, Thai, choosable
        {"READY", "y", "y", "homeboard:tv", "Homeboard · Connected", "Homeboard · เชื่อมต่อแล้ว", "y"},
        {"READY", "y", "n", "homeboard:tv", "Homeboard · Connected", "Homeboard · เชื่อมต่อแล้ว", "y"},
        {"CHECKING", "y", "y", "homeboard:tv", "Homeboard · Checking…", "Homeboard · กำลังตรวจสอบ…", "y"},
        {"NOT_OPEN", "y", "y", "cast:tv", "Cast · Homeboard isn’t open on this TV", "Cast · Homeboard ไม่ได้เปิดอยู่บนทีวีเครื่องนี้", "y"},
        {"NOT_OPEN", "y", "n", "homeboard:tv", "Homeboard isn’t open on this TV. Open it, or turn the TV on.", "Homeboard ไม่ได้เปิดอยู่บนทีวีเครื่องนี้ เปิด Homeboard หรือเปิดทีวี", "n"},
        {"REMOVED", "n", "y", "cast:tv", "Cast · Removed on the TV. Scan its code to pair again.", "Cast · ถูกลบออกที่ทีวีแล้ว สแกนโค้ดเพื่อจับคู่อีกครั้ง", "y"},
        {"REMOVED", "n", "n", "homeboard:tv", "Removed on the TV. Scan the QR code on its top row to pair again.", "ถูกลบออกที่ทีวีแล้ว สแกนคิวอาร์โค้ดที่แถวบนสุดเพื่อจับคู่อีกครั้ง", "n"},
        {"EXPIRED", "n", "y", "cast:tv", "Cast · Scan its code to use Homeboard", "Cast · สแกนโค้ดบนทีวีเครื่องนี้เพื่อใช้ Homeboard", "y"},
        {"IDENTITY_CHANGED", "y", "y", "cast:tv", "Cast · This is a different TV now. Scan the code on the one you want.", "Cast · ทีวีเครื่องนี้เปลี่ยนไปแล้ว สแกนโค้ดบนเครื่องที่ต้องการ", "y"},
        {"IDENTITY_CHANGED", "y", "n", "homeboard:tv", "This is a different TV now. Scan the code on the one you want.", "ทีวีเครื่องนี้เปลี่ยนไปแล้ว สแกนโค้ดบนเครื่องที่ต้องการ", "n"},
    };

    /** Every row of the table in part 5, with its words in English and Thai. */
    @Test public void everyRowOfThePlansTableInBothLanguages() {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            android.content.Context c = RuntimeEnvironment.getApplication();
            for (String[] row : TABLE) {
                ScreenApprovals.Screen tv = new ScreenApprovals.Screen("tv", "Cast2", ScreenApprovals.State.valueOf(row[0]), at(27), row[1].equals("y"));
                Map<String, InetAddress> cast = row[2].equals("y") ? Map.of("cast:tv", at(27)) : Map.of();
                List<ScreenFinder.Found> found = ScreenFinder.merge(List.of(tv), cast, Map.of("cast:tv", "Project Room"));
                String what = language + " " + String.join("/", row[0], row[1], row[2]);
                assertEquals(what, 1, found.size());
                assertEquals(what, row[3], found.get(0).id);
                assertEquals(what + ": named after the TV", "Cast2", found.get(0).name);
                assertEquals(what, language.equals("en") ? row[4] : row[5], StreamActivity.detail(c, found.get(0)));
                assertEquals(what, row[6].equals("y"), found.get(0).ready());
            }
        }
        RuntimeEnvironment.setQualifiers("+en");
    }

    // ---- one screen, one sound (docs/plans/2026-12-19-stream-volume-checks.md) ----

    /** A finder with this Cast screen at .27 and a Homeboard TV there that answers its check like this. */
    private static ScreenFinder finder(ScreenSound sound, String cast, String tv, int status) {
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, () -> 1L, Runnable::run, (address, port, id, token) ->
            new LocalHttp.Answer(status, "{\"tvId\":\"" + id + "\",\"status\":\"approved\",\"remaining\":60000}"));
        approvals.offer(tv, "Cast2", "http://192.168.4.27:8080", "secret");
        ScreenFinder finder = new ScreenFinder(RuntimeEnvironment.getApplication(), approvals, () -> { }, sound);
        Map<String, InetAddress> addresses = org.robolectric.util.ReflectionHelpers.getField(finder, "addresses"); addresses.put(cast, at(27)); addresses.put("cast:nest", at(39));
        return finder;
    }
    @Test public void aConnectedTvAndItsCastScreenShareOneSound() {
        ScreenSound sound = ScreenSound.inMemory(); sound.put("cast:pr", new ScreenSound.Level(30, true)); sound.put("cast:nest", new ScreenSound.Level(7, false));
        assertEquals("homeboard:c2", finder(sound, "cast:pr", "c2", 200).screens().get(0).id);
        assertEquals(30, sound.get("homeboard:c2").level); assertTrue(sound.get("homeboard:c2").muted);
        sound.put("homeboard:c2", new ScreenSound.Level(60, false)); assertEquals("and back through Cast", 60, sound.get("cast:pr").level);
        assertEquals("another screen keeps its own", 7, sound.get("cast:nest").level);
    }
    @Test public void aTvThatIsNotConnectedSharesNoSound() {
        ScreenSound sound = ScreenSound.inMemory(); sound.put("cast:pr", new ScreenSound.Level(30, false));
        assertTrue("it plays through Cast", finder(sound, "cast:pr", "c2", 403).screens().stream().anyMatch(f -> f.id.equals("cast:pr")));
        assertNull("the address alone proves nothing", sound.get("homeboard:c2"));
    }
    @Test public void aTvsOwnSoundStandsAndAResetTvTakesTheSoundWithIt() {
        ScreenSound sound = ScreenSound.inMemory(); sound.put("cast:pr", new ScreenSound.Level(30, false)); sound.put("homeboard:c2", new ScreenSound.Level(50, false));
        finder(sound, "cast:pr", "c2", 200).screens(); assertEquals(50, sound.get("cast:pr").level);
        finder(sound, "cast:pr", "c2-after-reset", 200).screens(); assertEquals(50, sound.get("homeboard:c2-after-reset").level); assertEquals(50, sound.get("cast:pr").level);
    }
}
