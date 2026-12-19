package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The TV cleanup screens of docs/plans/2026-12-19-tv-cleanup-on-the-tv.md (step 5, mockups setup, cleanup and states),
 * remote-only, on the settings panel MainActivity already draws. This class lays out the panel's contents for the
 * session's state; MainActivity supplies its text and button styles through {@link Ui}.
 */
final class TvCleanupScreens {
    interface Ui {
        TextView text(String value, float size);
        TextView button(String label, Runnable action);
        int dp(int value);
        void back();
    }

    static final int OK = Color.rgb(0x7f, 0xd8, 0xc4), WARN = Color.rgb(0xf4, 0xc4, 0x30), MUTED = Color.rgb(0xb8, 0xc6, 0xcc), BAD = Color.rgb(0xf2, 0x8b, 0x82);

    /** Fills panel for the session's state; returns the view that should take focus. */
    static View fill(Context c, LinearLayout panel, TvCleanupSession s, Ui ui) {
        TvCleanupFlow.State state = s.flow.state();
        TextView heading = ui.text(c.getString(R.string.hb_cleanup_title), 25);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        panel.addView(heading);
        List<View> buttons = new ArrayList<>(), rows = new ArrayList<>();
        if (state == null) state = TvCleanupFlow.State.PAIRED;
        // A list or confirmation only makes sense while connected; a lost connection returns to the status page.
        if (state != TvCleanupFlow.State.CONNECTED && state != TvCleanupFlow.State.APPLYING) s.page = TvCleanupSession.Page.STATUS;
        switch (state) {
            case UNSUPPORTED:
                line(panel, ui, c.getString(R.string.hb_cleanup_unsupported_title), 19, Color.WHITE);
                line(panel, ui, c.getString(R.string.hb_cleanup_unsupported_body), 17, Color.WHITE);
                line(panel, ui, c.getString(R.string.hb_cleanup_by_hand), 15, MUTED);
                break;
            case NOT_PAIRED: case SETTING_UP: case KEYPAD:
                line(panel, ui, c.getString(R.string.hb_cleanup_setup_intro), 17, Color.WHITE);
                boolean dev = s.device.developerOptions(), helper = s.device.helperRunning();
                check(panel, ui, dev, c.getString(R.string.hb_cleanup_step_developer), dev ? c.getString(R.string.hb_cleanup_on) : c.getString(R.string.hb_cleanup_not_yet));
                check(panel, ui, helper, c.getString(R.string.hb_cleanup_step_helper), helper ? c.getString(R.string.hb_cleanup_on) : c.getString(R.string.hb_cleanup_helper_off_after));
                check(panel, ui, false, c.getString(R.string.hb_cleanup_step_pairing), c.getString(R.string.hb_cleanup_not_yet));
                // Before Set up too: Android's own screens cover this one as soon as it is pressed.
                line(panel, ui, c.getString(guidance(s, dev, helper), c.getString(R.string.home_key_name)), 16, WARN);
                buttons.add(ui.button(c.getString(R.string.hb_cleanup_set_up), s.flow::setUp));
                line(panel, ui, c.getString(R.string.hb_cleanup_nothing_changes), 15, MUTED);
                break;
            case PAIRED: case DEBUGGING_OFF:
                line(panel, ui, c.getString(R.string.hb_cleanup_connecting), 17, Color.WHITE);
                break;
            case ASK_PERSON:
                if (s.device.wirelessDebugging()) {
                    line(panel, ui, c.getString(R.string.hb_cleanup_cannot_connect), 19, WARN);
                    buttons.add(ui.button(c.getString(R.string.hb_cleanup_check_again), s::checkAgain));
                    byHand(c, panel, s, ui, rows);
                    break;
                }
                line(panel, ui, c.getString(R.string.hb_cleanup_off_title), 19, WARN);
                line(panel, ui, c.getString(s.device.developerOptions() ? R.string.hb_cleanup_off_new_network : R.string.hb_cleanup_off_developer), 17, Color.WHITE);
                buttons.add(ui.button(c.getString(R.string.hb_cleanup_open_wireless), s.device::openDeveloperOptions));
                line(panel, ui, c.getString(R.string.hb_cleanup_off_hint), 15, MUTED);
                byHand(c, panel, s, ui, rows);
                break;
            case UNKNOWN:
                line(panel, ui, c.getString(R.string.hb_cleanup_lost_title), 19, BAD);
                line(panel, ui, c.getString(R.string.hb_cleanup_lost_body), 17, Color.WHITE);
                buttons.add(ui.button(c.getString(R.string.hb_cleanup_check), s::checkWhatHappened));
                break;
            case CONNECTED: case APPLYING:
                connected(c, panel, s, ui, buttons, rows);
                break;
        }
        if (s.failed && state == TvCleanupFlow.State.CONNECTED) {
            line(panel, ui, c.getString(R.string.hb_cleanup_stopped), 15, BAD);
            buttons.add(0, ui.button(c.getString(R.string.hb_cleanup_check_again), s::checkAgain));
        }
        LinearLayout row = new LinearLayout(c);
        row.setPadding(0, ui.dp(10), 0, ui.dp(6));
        boolean subPage = s.page != TvCleanupSession.Page.STATUS && s.page != TvCleanupSession.Page.PROGRESS;
        if (s.page != TvCleanupSession.Page.PROGRESS)
            buttons.add(ui.button(c.getString(R.string.hb_hint_back), subPage ? () -> { s.page = TvCleanupSession.Page.STATUS; s.changed(); } : ui::back));
        for (View b : buttons) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, ui.dp(48));
            lp.rightMargin = ui.dp(10);
            b.setPadding(ui.dp(18), 0, ui.dp(18), 0);
            row.addView(b, lp);
        }
        panel.addView(row, panel.getChildCount() - (lastIsFootnote(panel) ? 1 : 0));
        // Down from the last app goes to what the list is for, not to the nearest button: a wide row's middle is above Back.
        for (View one : rows) {
            android.view.ViewGroup list = (android.view.ViewGroup) one.getParent();
            if (buttons.isEmpty() || list.indexOfChild(one) != list.getChildCount() - 1) continue;
            if (buttons.get(0).getId() == View.NO_ID) buttons.get(0).setId(View.generateViewId());
            one.setNextFocusDownId(buttons.get(0).getId());
        }
        // The person's own list comes first; on the way back by hand, the button that fixes the connection does.
        if (!rows.isEmpty() && state != TvCleanupFlow.State.ASK_PERSON) return rows.get(0);
        return buttons.isEmpty() ? null : buttons.get(0);
    }

    /** No connection, so no switching here: each app Homeboard switched off has its own page in Settings with Enable. */
    private static void byHand(Context c, LinearLayout panel, TvCleanupSession s, Ui ui, List<View> rows) {
        if (s.off.isEmpty()) return;
        line(panel, ui, c.getString(R.string.hb_cleanup_by_hand_list), 15, Color.WHITE);
        LinearLayout list = list(panel, ui, s.off.size(), 2);
        for (TvCleanupSession.Off one : s.off)
            row(list, ui, ui.button(c.getString(R.string.hb_cleanup_open_in_settings, s.label(one.pkg)), () -> s.openInSettings(one.pkg)), rows);
    }

    /** Rows of apps: as many as fit, then the list scrolls with the focus. */
    private static LinearLayout list(LinearLayout panel, Ui ui, int count, int fit) {
        LinearLayout list = new LinearLayout(panel.getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        if (count <= fit) { panel.addView(list, new LinearLayout.LayoutParams(-1, -2)); return list; }
        android.widget.ScrollView scroll = new android.widget.ScrollView(panel.getContext());
        scroll.setFocusable(false);
        scroll.addView(list, new android.widget.FrameLayout.LayoutParams(-1, -2));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, ui.dp(52) * fit));
        return list;
    }

    /** What the Android screen in front is for: one wait at a time, in the plan's order. */
    private static int guidance(TvCleanupSession s, boolean developer, boolean helper) {
        if (!developer) return TvCleanupFlow.ABOUT.equals(s.flow.detail()) ? R.string.hb_cleanup_about_build : R.string.hb_cleanup_turn_developer_on;
        // Pairing again: Homeboard still holds its permission and turns the helper on itself.
        return helper || s.device.mayWriteSecureSettings() ? R.string.hb_cleanup_setting_up : R.string.hb_cleanup_turn_helper_on;
    }

    private static boolean lastIsFootnote(LinearLayout panel) {
        View last = panel.getChildAt(panel.getChildCount() - 1);
        return last instanceof TextView && Boolean.TRUE.equals(last.getTag());
    }

    private static void connected(Context c, LinearLayout panel, TvCleanupSession s, Ui ui, List<View> buttons, List<View> rows) {
        JSONObject r = s.review;
        JSONObject device = r == null ? null : r.optJSONObject("device");
        if (device != null) {
            line(panel, ui, c.getString(R.string.hb_cleanup_device_line, device.optString("manufacturer") + " " + device.optString("model"), android.os.Build.VERSION.RELEASE), 18, Color.WHITE);
            line(panel, ui, c.getString(R.string.hb_cleanup_build_line, build(device.optString("fingerprint"))), 14, MUTED);
        } else if (!s.failed) {
            line(panel, ui, c.getString(R.string.hb_cleanup_checking), 17, Color.WHITE);
        }
        List<JSONObject> candidates = s.candidates();
        switch (s.page) {
            case CHOOSE:
                line(panel, ui, c.getString(R.string.hb_cleanup_choose_title), 19, Color.WHITE);
                LinearLayout choices = list(panel, ui, candidates.size(), 5);
                for (JSONObject item : candidates) {
                    String pkg = item.optString("package");
                    boolean on = s.ticked.contains(pkg);
                    View line = row(choices, ui, ui.button((on ? "☑  " : "☐  ") + item.optString("label") + " · " + item.optString("reason"), () -> s.toggle(pkg)), rows);
                    if (pkg.equals(s.focusKey)) rows.add(0, line);
                }
                line(panel, ui, c.getString(R.string.hb_cleanup_always_kept), 15, MUTED);
                if (!s.ticked.isEmpty()) buttons.add(ui.button(s.ticked.size() == 1 ? c.getString(R.string.hb_cleanup_review_one)
                        : c.getString(R.string.hb_cleanup_review_many, s.ticked.size()), s::prepare));
                return;
            case CONFIRM:
                int n = s.ticked.size();
                line(panel, ui, n == 1 ? c.getString(R.string.hb_cleanup_confirm_one) : c.getString(R.string.hb_cleanup_confirm_many, n), 19, Color.WHITE);
                List<String> names = new ArrayList<>();
                for (JSONObject item : candidates) if (s.ticked.contains(item.optString("package"))) names.add(item.optString("label"));
                if (n <= 5) for (String name : names) line(panel, ui, "• " + name, 16, Color.WHITE);
                else line(panel, ui, String.join(" · ", names), 16, Color.WHITE);
                line(panel, ui, c.getString(R.string.hb_cleanup_confirm_body), 15, MUTED);
                buttons.add(ui.button(n == 1 ? c.getString(R.string.hb_cleanup_switch_off_one) : c.getString(R.string.hb_cleanup_switch_off_many, n), s::apply));
                return;
            case PROGRESS:
                line(panel, ui, c.getString(s.restoring ? R.string.hb_cleanup_turning_on : R.string.hb_cleanup_switching), 19, Color.WHITE);
                if (s.progress.size() <= 6) for (java.util.Map.Entry<String, String> e : s.progress.entrySet())
                    line(panel, ui, s.label(e.getKey()) + " · " + phase(c, e.getValue()), 16, Color.WHITE);
                else {
                    List<String> lines = new ArrayList<>();
                    for (java.util.Map.Entry<String, String> e : s.progress.entrySet()) lines.add(s.label(e.getKey()) + " " + phase(c, e.getValue()));
                    line(panel, ui, String.join(" · ", lines), 16, Color.WHITE);
                }
                if (!s.restoring) line(panel, ui, c.getString(R.string.hb_cleanup_confirm_body), 15, MUTED);
                buttons.add(ui.button(c.getString(R.string.hb_cleanup_stop_after), () -> s.workflow.stop.set(true)));
                return;
            case RESTORE:
                line(panel, ui, c.getString(R.string.hb_cleanup_turn_back_on), 19, Color.WHITE);
                LinearLayout apps = list(panel, ui, s.off.size(), 5);
                for (TvCleanupSession.Off one : s.off)
                    row(apps, ui, ui.button(c.getString(R.string.hb_cleanup_turn_on) + " · " + s.label(one.pkg) + " · "
                            + c.getString(one.before == 0 ? R.string.hb_cleanup_was_default : R.string.hb_cleanup_was_on),
                            () -> s.restore(java.util.Collections.singletonList(one))), rows);
                buttons.add(ui.button(c.getString(R.string.hb_cleanup_turn_all_on), () -> s.restore(s.off)));
                line(panel, ui, c.getString(R.string.hb_cleanup_already_off_stay), 15, MUTED);
                return;
            default:
                break;
        }
        for (java.util.Map.Entry<String, String> e : s.outcomes.entrySet())
            line(panel, ui, c.getString("disabled".equals(e.getValue()) ? R.string.hb_cleanup_outcome_off : "original".equals(e.getValue()) ? R.string.hb_cleanup_outcome_on
                    : R.string.hb_cleanup_outcome_unclear, s.label(e.getKey())), 17, OK);
        if (s.unreadable) line(panel, ui, c.getString(R.string.hb_cleanup_unreadable), 15, WARN);
        if (r != null) {
            String status = r.optString("status");
            if (!s.off.isEmpty()) line(panel, ui, s.off.size() == 1 ? c.getString(R.string.hb_cleanup_now_off_one) : c.getString(R.string.hb_cleanup_now_off_many, s.off.size()), 17, Color.WHITE);
            if ("scan-only".equals(status)) line(panel, ui, c.getString(R.string.hb_cleanup_no_profile), 17, Color.WHITE);
            else if (candidates.isEmpty()) {
                if (s.off.isEmpty()) line(panel, ui, c.getString(R.string.hb_cleanup_nothing_recommended), 17, Color.WHITE);
            } else {
                line(panel, ui, candidates.size() == 1 ? c.getString(R.string.hb_cleanup_reviewed_one) : c.getString(R.string.hb_cleanup_reviewed_many, candidates.size()), 17, Color.WHITE);
                buttons.add(ui.button(c.getString(R.string.hb_cleanup_choose), () -> { s.ticked.clear(); s.page = TvCleanupSession.Page.CHOOSE; s.changed(); }));
            }
            List<String> alone = noWayBack(r);
            if (!alone.isEmpty()) line(panel, ui, c.getString(alone.size() == 1 ? R.string.hb_cleanup_no_way_back_one : R.string.hb_cleanup_no_way_back_many, String.join(" · ", alone)), 15, MUTED);
            if (!s.off.isEmpty()) buttons.add(ui.button(c.getString(R.string.hb_cleanup_turn_back_on), () -> { s.page = TvCleanupSession.Page.RESTORE; s.changed(); }));
        }
        TextView foot = line(panel, ui, c.getString(s.flow.leavesDebuggingOff() ? R.string.hb_cleanup_left_off : R.string.hb_cleanup_left_on), 15, MUTED);
        foot.setTag(Boolean.TRUE);
    }

    /** Reviewed apps left alone because Android's own Settings could not switch them back on. */
    private static List<String> noWayBack(JSONObject review) {
        List<String> out = new ArrayList<>();
        JSONArray kept = review.optJSONArray("kept");
        for (int i = 0; kept != null && i < kept.length(); i++) {
            if (CleanupPolicy.saysNoWayBack(kept.optJSONObject(i).optString("reason")))
                out.add(kept.optJSONObject(i).optString("label"));
        }
        return out;
    }

    /** "UTTA.260813.002" of "google/boreal/boreal:14/UTTA.260813.002/16086604:user/release-keys": what Settings → About shows. */
    static String build(String fingerprint) {
        String[] parts = fingerprint.split("/");
        return parts.length == 6 ? parts[3] : fingerprint;
    }

    private static String phase(Context c, String phase) {
        switch (phase) {
            case "restored": return c.getString(R.string.hb_cleanup_phase_on);
            case "changed": return c.getString(R.string.hb_cleanup_phase_off);
            case "intent": return c.getString(R.string.hb_cleanup_phase_switching);
            case "waiting": case "pending": return c.getString(R.string.hb_cleanup_phase_waiting);
            default: return c.getString(R.string.hb_cleanup_phase_unknown);
        }
    }

    private static View row(LinearLayout panel, Ui ui, TextView button, List<View> rows) {
        button.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
        button.setPadding(ui.dp(18), 0, ui.dp(18), 0);
        button.setSingleLine(true);
        button.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(46));
        lp.bottomMargin = ui.dp(6);
        panel.addView(button, lp);
        rows.add(button);
        return button;
    }

    private static TextView line(LinearLayout panel, Ui ui, String text, float size, int color) {
        TextView t = ui.text(text, size);
        t.setTextColor(color);
        t.setPadding(0, ui.dp(6), 0, ui.dp(4));
        panel.addView(t);
        return t;
    }

    private static void check(LinearLayout panel, Ui ui, boolean done, String what, String state) {
        line(panel, ui, (done ? "✓  " : "○  ") + what + " · " + state, 17, done ? OK : Color.WHITE);
    }
}
