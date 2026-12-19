package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Homeboard's keypad and one-line hints over Android's own Settings screens, drawn by the Home button helper as an
 * accessibility overlay (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, "How is the code entered with only a remote?").
 * The overlay never takes focus or touches, so the pairing screen below stays resumed and its code stays valid; the
 * helper hands it the remote's keys while the keypad shows ({@link #onKey}).
 */
final class PairingKeypadOverlay {
    interface Listener {
        void entered(String value);
        void cancelled();
    }

    private static final int PANEL = Color.rgb(0x10, 0x1c, 0x22), EDGE = Color.rgb(0x7f, 0xd8, 0xc4),
            SLOT = Color.rgb(0x1c, 0x2a, 0x31), FOCUS = Color.WHITE, TYPING = Color.rgb(0xf4, 0xc4, 0x30);

    private final AccessibilityService service;
    private final WindowManager windows;
    private View shown;
    private PairingKeypad keypad;
    private Listener listener;
    private String prompt = "", status = "";
    /** While a hint shows: what the remote's Menu button does (type the port when mDNS shows nothing), or null. */
    private Runnable hintAction;

    /** Told whether the overlay needs the remote's keys: the helper filters keys only then, or for its own features. */
    interface KeyNeed { void keysNeeded(boolean needed); }
    private final KeyNeed keyNeed;

    PairingKeypadOverlay(AccessibilityService service) { this(service, needed -> { }); }

    PairingKeypadOverlay(AccessibilityService service, KeyNeed keyNeed) {
        this.service = service;
        this.windows = service.getSystemService(WindowManager.class);
        this.keyNeed = keyNeed;
    }

    boolean keypadShowing() { return keypad != null; }

    /** Shows the keypad for field; listener hears the entry or Back. Replaces any hint. */
    void showKeypad(PairingKeypad.Field field, String prompt, Listener listener) {
        this.keypad = new PairingKeypad(field);
        this.hintAction = null;
        this.listener = listener;
        this.prompt = prompt;
        this.status = "";
        draw();
        keyNeed.keysNeeded(true);
    }

    /** One line of guidance; the remote's keys go on to the screen below, except Menu when onMenu is given. */
    void showHint(String text, Runnable onMenu) {
        keypad = null; listener = null; prompt = text; status = ""; hintAction = onMenu;
        draw();
        keyNeed.keysNeeded(onMenu != null);
    }

    /** A line under the keypad: pairing, a wrong code. clearEntry starts the digits again. */
    void status(String text, boolean clearEntry) {
        status = text == null ? "" : text;
        if (clearEntry && keypad != null) keypad.clear();
        if (shown != null) draw();
    }

    void hide() {
        keypad = null; listener = null; prompt = ""; status = ""; hintAction = null;
        if (shown != null) { try { windows.removeView(shown); } catch (RuntimeException gone) { /* window already gone */ } }
        shown = null;
        keyNeed.keysNeeded(false);
    }

    /** The helper's key filter: true when the keypad took the key. */
    boolean onKey(KeyEvent event) {
        PairingKeypad k = keypad;
        if (k == null) {
            Runnable action = hintAction;
            if (action == null || shown == null || event.getKeyCode() != KeyEvent.KEYCODE_MENU) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) action.run();
            return true;
        }
        PairingKeypad.Result r = k.key(event.getKeyCode(), event.getAction());
        if (r == PairingKeypad.Result.PASS) return false;
        Listener l = listener;
        if (r == PairingKeypad.Result.CANCEL) {
            hide();
            if (l != null) l.cancelled();
        } else if (r == PairingKeypad.Result.COMPLETE) {
            String value = k.complete();
            status = service.getString(R.string.hb_pair_pairing);
            draw();
            if (l != null && value != null) l.entered(value);
        } else {
            draw();
        }
        return true;
    }

    private int dp(float v) { return Math.round(v * service.getResources().getDisplayMetrics().density); }

    private TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        return t;
    }

    private static GradientDrawable box(int fill, int edge, int width, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill); d.setCornerRadius(radius);
        if (width > 0) d.setStroke(width, edge);
        return d;
    }

    /**
     * The keypad's window takes focus from the pairing screen below, which stays resumed with the same code (Cast1,
     * 2026-12-19), so the remote's keys arrive here as they would in any window. The helper's key filter alone missed
     * keys sent with `input keyevent`, which skip accessibility key filtering; the filter still catches Menu under a
     * hint, whose window must not take focus from Settings.
     */
    private void draw() {
        boolean focusable = keypad != null;
        Context c = service;
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(12), dp(18), dp(12));
        panel.setBackground(box(PANEL, EDGE, dp(2), dp(12)));
        TextView title = text(c, prompt, 15, Color.WHITE);
        panel.addView(title);
        PairingKeypad k = keypad;
        if (k != null) {
            LinearLayout slots = new LinearLayout(c);
            slots.setPadding(0, dp(8), 0, dp(8));
            for (int i = 0; i < k.field.max; i++) {
                TextView slot = text(c, i < k.length() ? String.valueOf(k.typed().charAt(i)) : "", 22, Color.WHITE);
                slot.setGravity(Gravity.CENTER);
                slot.setBackground(box(SLOT, i == k.length() ? TYPING : Color.rgb(0x3a, 0x4a, 0x52), dp(2), dp(6)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(44));
                lp.rightMargin = dp(6);
                slots.addView(slot, lp);
            }
            panel.addView(slots);
            LinearLayout row = new LinearLayout(c);
            char[] keys = k.keys();
            for (int i = 0; i < keys.length; i++) {
                TextView key = text(c, String.valueOf(keys[i]), 16, Color.WHITE);
                key.setGravity(Gravity.CENTER);
                key.setTypeface(null, i == k.focus() ? Typeface.BOLD : Typeface.NORMAL);
                key.setBackground(box(i == k.focus() ? Color.rgb(0x2c, 0x3c, 0x44) : SLOT,
                        i == k.focus() ? FOCUS : Color.rgb(0x3a, 0x4a, 0x52), dp(i == k.focus() ? 3 : 1), dp(6)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(keys[i] == PairingKeypad.DELETE || keys[i] == PairingKeypad.DONE ? 52 : 32), dp(32));
                lp.rightMargin = dp(5);
                row.addView(key, lp);
            }
            panel.addView(row);
            panel.addView(text(c, service.getString(R.string.hb_pair_keypad_help), 12, Color.rgb(0xb8, 0xc6, 0xcc)));
        }
        if (!status.isEmpty()) {
            TextView s = text(c, status, 14, TYPING);
            s.setPadding(0, dp(6), 0, 0);
            panel.addView(s);
        }
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                (focusable ? 0 : WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM;
        lp.horizontalMargin = 0.02f;
        lp.verticalMargin = 0.03f;
        lp.setTitle("Homeboard keypad");
        if (shown != null) { try { windows.removeView(shown); } catch (RuntimeException gone) { /* replaced below */ } }
        if (focusable) {
            // The window takes focus from the screen below, so the keys arrive here without the helper's key filter.
            panel.setFocusable(true);
            panel.setOnKeyListener((v, code, event) -> onKey(event));
        }
        windows.addView(panel, lp);
        if (focusable) panel.requestFocus();
        shown = panel;
    }
}
