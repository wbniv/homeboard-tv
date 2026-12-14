package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class BroadcastApprovalsTest {
    private static LocalHttp.Answer status(String id, String state, long remaining) throws Exception {
        return new LocalHttp.Answer(200, new JSONObject().put("tvId", id).put("status", state).put("remaining", remaining).toString());
    }

    @Test public void separateVerifiedScreensKeepTheirOwnCredentialsAndExpire() {
        AtomicLong clock = new AtomicLong(100);
        BroadcastApprovals approvals = new BroadcastApprovals(clock::get, Runnable::run,
            (address, port, id, token) -> status(token.equals("secret-a") ? "a" : "b", clock.get() >= 1_100 ? "expired" : "approved", clock.get() >= 1_100 ? 0 : 1_000));
        approvals.offer("a", "Kitchen", "http://192.168.1.2:8080", "secret-a");
        approvals.offer("b", "Bedroom", "http://192.168.1.3:8081", "secret-b");
        assertEquals(BroadcastApprovals.State.READY, approvals.screens().get(0).state);
        assertEquals("secret-a", approvals.target("a", false).token);
        assertEquals("secret-b", approvals.target("b", true).token);
        assertEquals("homeboard:b", approvals.target("b", true).id);
        assertTrue(approvals.target("b", true).replaceApproved);
        clock.addAndGet(1_000);
        assertEquals(BroadcastApprovals.State.EXPIRED, approvals.screens().get(0).state);
        assertThrows(IllegalStateException.class, () -> approvals.target("a", false));
        approvals.remove("a"); assertEquals(1, approvals.screens().size());
    }

    @Test public void changedIdentityAndExpiredApprovalAreNotSelectable() {
        BroadcastApprovals approvals = new BroadcastApprovals(() -> 0, Runnable::run,
            (address, port, id, token) -> token.equals("wrong") ? status("different", "approved", 1_000) : status("expired", "expired", 0));
        approvals.offer("a", "Kitchen", "http://192.168.1.2:8080", "wrong");
        approvals.offer("expired", "Bedroom", "http://192.168.1.3:8081", "expired");
        assertEquals(BroadcastApprovals.State.IDENTITY_CHANGED, approvals.screens().get(0).state);
        assertEquals(BroadcastApprovals.State.EXPIRED, approvals.screens().get(1).state);
        assertThrows(IllegalStateException.class, () -> approvals.target("a", false));
        assertThrows(IllegalStateException.class, () -> approvals.target("expired", false));
    }

    @Test public void rechecksAnExtendedSessionWithoutExtendingItself() {
        AtomicLong clock = new AtomicLong(0);
        java.util.concurrent.atomic.AtomicInteger checks = new java.util.concurrent.atomic.AtomicInteger();
        BroadcastApprovals approvals = new BroadcastApprovals(clock::get, Runnable::run, (address, port, id, token) -> {
            checks.incrementAndGet();
            return status("a", clock.get() >= 2_000 ? "expired" : "approved", clock.get() >= 2_000 ? 0 : 1_000);
        });
        approvals.offer("a", "TV", "http://192.168.1.2:8080", "secret");
        clock.set(1_000);
        assertEquals(BroadcastApprovals.State.READY, approvals.screens().get(0).state);
        assertEquals(2, checks.get());
        clock.set(2_000);
        assertEquals(BroadcastApprovals.State.EXPIRED, approvals.screens().get(0).state);
        assertThrows(IllegalStateException.class, () -> approvals.target("a", false));
    }

    @Test public void staleVerificationCannotReplaceANewerApproval() {
        List<Runnable> tasks = new ArrayList<>();
        BroadcastApprovals approvals = new BroadcastApprovals(() -> 0, tasks::add,
            (address, port, id, token) -> token.equals("old") ? status("other", "approved", 1_000) : status("a", "approved", 1_000));
        approvals.offer("a", "Old", "http://192.168.1.2:8080", "old");
        approvals.offer("a", "New", "http://192.168.1.3:8080", "new");
        tasks.get(1).run(); tasks.get(0).run();
        assertEquals(BroadcastApprovals.State.READY, approvals.screens().get(0).state);
        assertEquals("New", approvals.screens().get(0).name);
        assertEquals("new", approvals.target("a", false).token);
    }

    @Test public void rejectsNonlocalAddressesAndHeaderInjection() {
        BroadcastApprovals approvals = new BroadcastApprovals(() -> 0, Runnable::run, (address, port, id, token) -> status("a", "approved", 1_000));
        assertThrows(IllegalArgumentException.class, () -> approvals.offer("a", "TV", "http://8.8.8.8:8080", "ok"));
        assertThrows(IllegalArgumentException.class, () -> approvals.offer("a", "TV", "http://example.org:8080", "ok"));
        assertThrows(IllegalArgumentException.class, () -> approvals.offer("a", "TV", "http://192.168.1.2:8080", "bad\r\nheader"));
        assertTrue(approvals.screens().isEmpty());
    }
}
