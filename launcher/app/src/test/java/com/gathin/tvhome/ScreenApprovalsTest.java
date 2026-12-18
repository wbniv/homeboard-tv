package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class ScreenApprovalsTest {
    private static LocalHttp.Answer status(String id, String state, long remaining) throws Exception {
        return new LocalHttp.Answer(200, new JSONObject().put("tvId", id).put("status", state).put("remaining", remaining).toString());
    }

    @Test public void separateVerifiedScreensKeepTheirOwnCredentialsAndExpire() {
        AtomicLong clock = new AtomicLong(100);
        ScreenApprovals approvals = new ScreenApprovals(clock::get, Runnable::run,
            (address, port, id, token) -> status(token.equals("secret-a") ? "a" : "b", clock.get() >= 1_100 ? "expired" : "approved", clock.get() >= 1_100 ? 0 : 1_000));
        approvals.offer("a", "Kitchen", "http://192.168.1.2:8080", "secret-a");
        approvals.offer("b", "Bedroom", "http://192.168.1.3:8081", "secret-b");
        assertEquals(ScreenApprovals.State.READY, approvals.screens().get(0).state);
        assertEquals("secret-a", approvals.target("a", false).token);
        assertEquals("secret-b", approvals.target("b", true).token);
        assertEquals("homeboard:b", approvals.target("b", true).id);
        assertTrue(approvals.target("b", true).replaceApproved);
        clock.addAndGet(1_000);
        assertEquals(ScreenApprovals.State.EXPIRED, approvals.screens().get(0).state);
        assertThrows(IllegalStateException.class, () -> approvals.target("a", false));
        approvals.remove("a"); assertEquals(1, approvals.screens().size());
    }

    @Test public void changedIdentityAndExpiredApprovalAreNotSelectable() {
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, Runnable::run,
            (address, port, id, token) -> token.equals("wrong") ? status("different", "approved", 1_000) : status("expired", "expired", 0));
        approvals.offer("a", "Kitchen", "http://192.168.1.2:8080", "wrong");
        approvals.offer("expired", "Bedroom", "http://192.168.1.3:8081", "expired");
        assertEquals(ScreenApprovals.State.IDENTITY_CHANGED, approvals.screens().get(0).state);
        assertEquals(ScreenApprovals.State.EXPIRED, approvals.screens().get(1).state);
        assertThrows(IllegalStateException.class, () -> approvals.target("a", false));
        assertThrows(IllegalStateException.class, () -> approvals.target("expired", false));
    }

    @Test public void rechecksAnExtendedSessionWithoutExtendingItself() {
        AtomicLong clock = new AtomicLong(0);
        java.util.concurrent.atomic.AtomicInteger checks = new java.util.concurrent.atomic.AtomicInteger();
        ScreenApprovals approvals = new ScreenApprovals(clock::get, Runnable::run, (address, port, id, token) -> {
            checks.incrementAndGet();
            return status("a", clock.get() >= 2_000 ? "expired" : "approved", clock.get() >= 2_000 ? 0 : 1_000);
        });
        approvals.offer("a", "TV", "http://192.168.1.2:8080", "secret");
        clock.set(1_000);
        assertEquals(ScreenApprovals.State.READY, approvals.screens().get(0).state);
        assertEquals(2, checks.get());
        clock.set(2_000);
        assertEquals(ScreenApprovals.State.EXPIRED, approvals.screens().get(0).state);
        assertThrows(IllegalStateException.class, () -> approvals.target("a", false));
    }

    @Test public void staleVerificationCannotReplaceANewerApproval() {
        List<Runnable> tasks = new ArrayList<>();
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, tasks::add,
            (address, port, id, token) -> token.equals("old") ? status("other", "approved", 1_000) : status("a", "approved", 1_000));
        approvals.offer("a", "Old", "http://192.168.1.2:8080", "old");
        approvals.offer("a", "New", "http://192.168.1.3:8080", "new");
        tasks.get(1).run(); tasks.get(0).run();
        assertEquals(ScreenApprovals.State.READY, approvals.screens().get(0).state);
        assertEquals("New", approvals.screens().get(0).name);
        assertEquals("new", approvals.target("a", false).token);
    }

    @Test public void rejectsNonlocalAddressesAndHeaderInjection() {
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, Runnable::run, (address, port, id, token) -> status("a", "approved", 1_000));
        assertThrows(IllegalArgumentException.class, () -> approvals.offer("a", "TV", "http://8.8.8.8:8080", "ok"));
        assertThrows(IllegalArgumentException.class, () -> approvals.offer("a", "TV", "http://example.org:8080", "ok"));
        assertThrows(IllegalArgumentException.class, () -> approvals.offer("a", "TV", "http://192.168.1.2:8080", "bad\r\nheader"));
        assertTrue(approvals.screens().isEmpty());
    }

    // ---- remembered TVs (docs/plans/2026-12-18-stream-screens-remembered.md, verification steps 1 and 2) ----

    private static final class Saved implements ScreenApprovals.Store {
        final AtomicReference<String> json = new AtomicReference<>("");
        @Override public String load() { return json.get(); }
        @Override public void save(String value) { json.set(value); }
    }
    private static ScreenApprovals restarted(Saved saved, AtomicLong wall) {
        ScreenApprovals approvals = new ScreenApprovals(() -> 0, wall::get, Runnable::run, (address, port, id, token) -> status(id, "approved", 60_000));
        approvals.remember(saved); return approvals;
    }
    private static String ids(ScreenApprovals approvals) {
        StringBuilder ids = new StringBuilder(); for (ScreenApprovals.Screen s : approvals.screens()) ids.append(ids.length() == 0 ? "" : " ").append(s.id); return ids.toString();
    }

    @Test public void anApprovedTvOutlivesTheProcessAsExpiredWithoutItsToken() throws Exception {
        Saved saved = new Saved(); AtomicLong wall = new AtomicLong(1_700_000_000_000L);
        ScreenApprovals before = restarted(saved, wall);
        before.offer("cast2", "Cast2", "http://192.168.4.27:8080", "secret-token-2");
        assertEquals(ScreenApprovals.State.READY, before.screens().get(0).state);
        assertFalse("no token is saved", saved.json.get().contains("secret-token-2"));
        org.json.JSONObject kept = new org.json.JSONArray(saved.json.get()).getJSONObject(0);
        assertEquals("cast2", kept.getString("id")); assertEquals("Cast2", kept.getString("name"));
        assertEquals("192.168.4.27", kept.getString("address")); assertEquals(1_700_000_000_000L, kept.getLong("approved"));
        assertFalse(kept.has("token"));

        ScreenApprovals after = restarted(saved, wall);   // a new process
        ScreenApprovals.Screen tv = after.screens().get(0);
        assertEquals("cast2", tv.id); assertEquals("Cast2", tv.name); assertEquals("192.168.4.27", tv.address.getHostAddress());
        assertEquals(ScreenApprovals.State.EXPIRED, tv.state);
        assertThrows("an expired TV cannot be streamed to", IllegalStateException.class, () -> after.target("cast2", false));
        after.offer("cast2", "Cast2", "http://192.168.4.27:8080", "fresh");
        assertEquals("scanning it again makes it ready", "fresh", after.target("cast2", false).token);
    }

    @Test public void unreadableRecordsAreSkippedAndTheRestRestored() {
        Saved saved = new Saved();
        saved.json.set("[{\"id\":\"far\",\"name\":\"Far\",\"address\":\"8.8.8.8\",\"port\":8080,\"approved\":5},{\"id\":\"ok\",\"name\":\"OK\",\"address\":\"192.168.1.9\",\"port\":8080,\"approved\":5},7]");
        assertEquals("ok", ids(restarted(saved, new AtomicLong(10))));
        saved.json.set("not json"); assertEquals("", ids(restarted(saved, new AtomicLong(10))));
    }

    @Test public void atMostEightAreRememberedAndANewApprovalReplacesTheOldest() {
        Saved saved = new Saved(); AtomicLong wall = new AtomicLong(1_000);
        ScreenApprovals first = restarted(saved, wall);
        for (int i = 0; i < StreamScreens.MAX_SCREENS; i++) { wall.incrementAndGet(); first.offer("tv" + i, "TV " + i, "http://192.168.1." + (10 + i) + ":8080", "t" + i); }
        ScreenApprovals later = restarted(saved, wall);
        assertEquals("tv0 tv1 tv2 tv3 tv4 tv5 tv6 tv7", ids(later));
        wall.incrementAndGet(); later.offer("tv3", "TV 3", "http://192.168.1.13:8080", "again");   // approved again, so it is no longer among the oldest
        ScreenApprovals third = restarted(saved, wall);
        for (int i = 8; i < 12; i++) { wall.incrementAndGet(); third.offer("tv" + i, "TV " + i, "http://192.168.1." + (10 + i) + ":8080", "t" + i); }
        assertEquals("each new approval replaced the one approved longest ago", "tv3 tv5 tv6 tv7 tv8 tv9 tv10 tv11", ids(third));
        assertEquals("tv3 tv5 tv6 tv7 tv8 tv9 tv10 tv11", ids(restarted(saved, wall)));
    }

    @Test public void aDifferentTvAtAnOldAddressReplacesIt() {
        Saved saved = new Saved(); AtomicLong wall = new AtomicLong(1_000);
        ScreenApprovals approvals = restarted(saved, wall);
        approvals.offer("old", "Bedroom TV", "http://192.168.4.61:8080", "a");
        approvals.offer("other", "Kitchen", "http://192.168.4.39:8080", "b");
        approvals.offer("new", "Cast1", "http://192.168.4.61:8080", "c");   // the TV at .61 was reset and has a new identity
        assertEquals("other new", ids(approvals));
        assertEquals("other new", ids(restarted(saved, wall)));
    }

    @Test public void forgettingATvForgetsItAfterARestart() {
        Saved saved = new Saved(); AtomicLong wall = new AtomicLong(1_000);
        ScreenApprovals approvals = restarted(saved, wall);
        approvals.offer("a", "A", "http://192.168.1.2:8080", "x"); approvals.offer("b", "B", "http://192.168.1.3:8080", "y");
        approvals.remove("a");
        assertEquals("b", ids(restarted(saved, wall)));
    }
}
