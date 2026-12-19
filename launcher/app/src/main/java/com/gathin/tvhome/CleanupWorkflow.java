package com.gathin.tvhome;

import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import org.json.JSONObject;

/**
 * Review, apply, check and restore, ported from cleanup/workflow.py (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md,
 * step 6). The TV cleanup screens call this; it calls the journal and the policy. One pending review at a time: an old
 * one can never be replayed.
 */
final class CleanupWorkflow {
    final File primary, mirror;
    final List<JSONObject> profiles;
    private final CleanupJournal.Tv tv;
    private final LongSupplier clock;
    final AtomicBoolean stop = new AtomicBoolean();
    /** The last complete inspection, for {@link #where}. */
    private JSONObject snapshot;
    private String pendingToken;
    private JSONObject pendingPlan;
    private String pendingSession;

    CleanupWorkflow(File primary, File mirror, List<JSONObject> profiles, CleanupJournal.Tv tv, LongSupplier clock) {
        this.primary = primary;
        this.mirror = mirror;
        this.profiles = profiles;
        this.tv = tv;
        this.clock = clock;
    }

    JSONObject inspect() throws Exception {
        snapshot = tv.inspect();
        JSONObject result = CleanupPolicy.review(snapshot, profiles, clock.getAsLong());
        return result.put("package_count", snapshot.getJSONObject("packages").length()).put("apply_available", false);
    }

    JSONObject prepare(List<String> chosen) throws Exception {
        if (chosen == null) throw new CleanupPolicy.Refused("Choose reviewed package names");
        JSONObject snapshot = tv.inspect();
        long now = clock.getAsLong();
        JSONObject plan = CleanupPolicy.selection(snapshot, profiles, chosen, now);
        CleanupJournal session = new CleanupJournal(primary, mirror, null);
        session.prepare(snapshot, plan, now);
        pendingToken = UUID.randomUUID().toString();
        pendingPlan = plan;
        pendingSession = session.id;
        return new JSONObject().put("status", "confirm").put("token", pendingToken).put("device", plan.get("device"))
                .put("selected", plan.get("selected")).put("confirmation", plan.getString("confirmation"))
                .put("expires_in_ms", CleanupPolicy.CONFIRM_MS).put("session", session.id).put("recovery_verified", true);
    }

    JSONObject apply(String token, String confirmation) throws Exception {
        if (token == null || !token.equals(pendingToken)) throw new CleanupPolicy.Refused("Review and confirm the selected changes again");
        JSONObject plan = pendingPlan;
        String sessionId = pendingSession;
        pendingToken = null; pendingPlan = null; pendingSession = null;
        if (!plan.getString("confirmation").equals(confirmation)) throw new CleanupPolicy.Refused("Confirmation does not match this review");
        CleanupJournal session = new CleanupJournal(primary, mirror, sessionId);
        JSONObject record = session.apply(tv, profiles, plan, confirmation, clock, stop::get);
        return new JSONObject().put("status", "results").put("session", session.id).put("record", record);
    }

    /** The last inspection, for the debug builds' log; never changed there. */
    JSONObject lastInspection() { return snapshot; }

    /** Every saved session, newest last; one that will not load is listed as needing attention, never hidden. */
    List<JSONObject> sessions() throws Exception {
        List<JSONObject> found = new ArrayList<>();
        for (String id : CleanupJournal.sessions(primary)) {
            try {
                CleanupJournal s = new CleanupJournal(primary, mirror, id);
                JSONObject r = s.load();
                found.add(new JSONObject().put("session", s.id).put("status", r.getString("status"))
                        .put("device", r.getJSONObject("baseline").getJSONObject("device")).put("items", r.getJSONObject("items")));
            } catch (Exception unreadable) {
                found.add(new JSONObject().put("session", id).put("status", "recovery-needs-attention"));
            }
        }
        return found;
    }

    JSONObject restore(String sessionId, List<String> chosen) throws Exception {
        CleanupJournal s = new CleanupJournal(primary, mirror, sessionId);
        return new JSONObject().put("status", "results").put("session", s.id).put("record", s.restore(tv, chosen, clock));
    }

    JSONObject check(String sessionId) throws Exception {
        return new CleanupJournal(primary, mirror, sessionId).check(tv);
    }

    /** Where a session's apps were at the last inspection: original, disabled or unresolved. */
    JSONObject where(String sessionId) throws Exception {
        return new CleanupJournal(primary, mirror, sessionId).check(snapshot).getJSONObject("items");
    }

    void settle(String sessionId, JSONObject where) throws Exception { new CleanupJournal(primary, mirror, sessionId).settle(where); }

    /** A change was sent and its result never seen, so only a check can say what happened. */
    boolean unanswered(String sessionId) throws Exception {
        JSONObject items = new CleanupJournal(primary, mirror, sessionId).load().getJSONObject("items");
        for (Iterator<String> i = items.keys(); i.hasNext(); ) if (CleanupJournal.unanswered(items.optJSONObject(i.next()))) return true;
        return false;
    }

    JSONObject export(String sessionId) throws Exception {
        return new CleanupJournal(primary, mirror, sessionId).load();
    }
}
