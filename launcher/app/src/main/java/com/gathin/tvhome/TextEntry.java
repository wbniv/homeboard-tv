package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Layout;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.FocusFinder;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The one place Homeboard makes a text field, so a person with only a TV remote can type in every one of them
 * (docs/plans/2026-12-19-tv-text-entry.md). TextEntryGuardTest fails the build on a field made any other way.
 *
 * Android opens its keyboard only for a field in a window that has focus. A 4K dashboard is drawn in an embedded surface
 * that never gets it, so there OK opens a small ordinary window with the real field and Android's keyboard, and hands the
 * text back. Everywhere else the keyboard opens on the field itself, as Android does it. Touch devices get a plain EditText.
 */
final class TextEntry {
    private TextEntry() { }

    /** @param label names the field in the typing window and to a screen reader when the field has no hint or description. */
    static EditText field(Activity activity, PaletteColors palette, String label) {
        return field(activity, activity, palette, label);
    }
    /** @param context where the field is drawn, when that is not the activity itself: {@link DashboardDialogs#window} for Android's own dialogs. */
    static EditText field(Context context, Activity activity, PaletteColors palette, String label) {
        return TouchUi.television(activity) ? new Field(context, activity, palette, label) : new EditText(context);
    }

    // A plain EditText, as every field was: Homeboard has no AppCompat theme for the tinted one.
    @SuppressLint({"ViewConstructor", "AppCompatCustomView"})
    static final class Field extends EditText {
        private final Activity activity;
        private final PaletteColors palette;
        private final String label;
        private OnEditorActionListener action;
        private TypingWindow typing;
        private boolean okDown;

        private Field(Context context, Activity activity, PaletteColors palette, String label) {
            super(context); this.activity = activity; this.palette = palette; this.label = label;
        }
        private boolean embedded() {
            return activity instanceof NativeDashboardActivity && ((NativeDashboardActivity)activity).embeds(this);
        }
        /** Some remotes send Enter for OK. Enter from a keyboard with letters keeps its own meaning. */
        private boolean ok(int key, KeyEvent event) {
            if (!isEnabled()) return false;
            if (key == KeyEvent.KEYCODE_DPAD_CENTER) return embedded();
            return (key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_NUMPAD_ENTER) && !keyboard(event);
        }
        private boolean keyboard(KeyEvent event) {
            InputDevice device = event.getDevice();
            return device != null && device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC;
        }
        /**
         * Up and Down go to the next control from the text's first or last line, instead of first to the start or end of the text: in a one-line
         * field, at once. From a remote and from a keyboard alike, as some remotes present themselves as one. Left and Right stay with the text.
         */
        private boolean leaves(int key, KeyEvent event) {
            if (key != KeyEvent.KEYCODE_DPAD_UP && key != KeyEvent.KEYCODE_DPAD_DOWN || !event.hasNoModifiers()) return false;
            Layout lines = getLayout();
            if (!multiline() || lines == null) return true;
            int line = lines.getLineForOffset(Math.max(0, getSelectionEnd()));
            return key == KeyEvent.KEYCODE_DPAD_UP ? line == 0 : line == lines.getLineCount() - 1;
        }
        /**
         * Android looks for the next control by the cursor alone, a sliver at the left, so Down from a control on the right passed this field by.
         * It also prefers the control whose centre is nearest, so this field answers with the part of it above or below the focused control:
         * otherwise a field across the whole screen loses to a small button beyond it.
         */
        @Override public void getFocusedRect(Rect bounds) {
            getDrawingRect(bounds);
            View from = isFocused() ? null : getRootView().findFocus();
            if (from == null) return;
            int[] here = new int[2], there = new int[2]; getLocationInWindow(here); from.getLocationInWindow(there);
            Rect source = new Rect(); from.getFocusedRect(source); source.offset(bounds.left + there[0] - here[0], 0);
            int left = Math.max(bounds.left, source.left), right = Math.min(bounds.right, source.right);
            if (left < right) { bounds.left = left; bounds.right = right; }
        }
        @Override public boolean onKeyDown(int key, KeyEvent event) {
            if (leaves(key, event)) return false;
            if (!ok(key, event)) return super.onKeyDown(key, event);
            if (event.getRepeatCount() == 0) okDown = true;
            return true;
        }
        @Override public boolean onKeyUp(int key, KeyEvent event) {
            if (!ok(key, event)) return super.onKeyUp(key, event);
            boolean press = okDown && !event.isCanceled(); okDown = false;
            if (press) performClick();
            return true;
        }
        /** OK, a pointer and a screen reader's click all arrive here. */
        @Override public boolean performClick() {
            if (!isEnabled()) return super.performClick();
            if (embedded()) { open(); return true; }
            boolean handled = super.performClick();
            InputMethodManager keyboard = activity.getSystemService(InputMethodManager.class);
            return keyboard != null && keyboard.showSoftInput(this, 0) || handled;
        }
        private void open() {
            if (typing != null) return;
            requestFocus(); typing = new TypingWindow(this); typing.show();
        }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            setShowSoftInputOnFocus(!embedded());   // the embedded surface would be refused
        }
        @Override protected void onDetachedFromWindow() {
            if (typing != null) typing.dismiss();   // the screen this field was on is gone
            super.onDetachedFromWindow();
        }
        @Override protected void onFocusChanged(boolean focused, int direction, Rect previous) {
            super.onFocusChanged(focused, direction, previous); okDown = false;
        }
        @Override public void setOnEditorActionListener(OnEditorActionListener listener) {
            super.setOnEditorActionListener(listener); action = listener;
        }
        /** Android shows a field's error in a popup, which needs a real window to hang from. */
        @Override public void setError(CharSequence error, Drawable icon) {
            if (error == null || !embedded()) super.setError(error, icon);
            else Toast.makeText(activity, error, Toast.LENGTH_LONG).show();
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            if (info.getHintText() == null) info.setHintText(name());
            if (isEnabled()) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, activity.getString(R.string.hb_text_type)));
        }
        private CharSequence name() {
            return getContentDescription() != null ? getContentDescription() : getHint() != null ? getHint() : label;
        }
        private boolean multiline() { return (getInputType() & EditorInfo.TYPE_MASK_CLASS) == EditorInfo.TYPE_CLASS_TEXT && (getInputType() & EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0; }
        /** What the keyboard's action key does; a one-line field without its own action says Done. */
        private int keyboardAction() {
            int own = getImeOptions() & EditorInfo.IME_MASK_ACTION;
            if (own == EditorInfo.IME_ACTION_SEARCH || own == EditorInfo.IME_ACTION_GO || own == EditorInfo.IME_ACTION_SEND || own == EditorInfo.IME_ACTION_DONE) return own;
            return multiline() ? EditorInfo.IME_ACTION_NONE : EditorInfo.IME_ACTION_DONE;
        }
        /** The text comes back once, so watchers run once; then the field's own action, or the next control as Android does after Done. */
        private void accept(String text) {
            if (!text.contentEquals(getText())) { setText(text); setSelection(length()); }
            requestFocus();
            if (action != null) { action.onEditorAction(this, keyboardAction(), null); return; }
            if (multiline() || keyboardAction() != EditorInfo.IME_ACTION_DONE || (getImeOptions() & EditorInfo.IME_MASK_ACTION) == EditorInfo.IME_ACTION_DONE) return;
            View screen = this;   // the dialog this field is on, never the dashboard behind it
            while (screen.getParent() instanceof View && screen.getParent() != getRootView()) screen = (View)screen.getParent();
            if (!(screen instanceof ViewGroup)) return;
            View next = FocusFinder.getInstance().findNextFocus((ViewGroup)screen, this, FOCUS_FORWARD);
            if (next != null) next.requestFocus(FOCUS_FORWARD);
        }
    }

    /** An ordinary window of the activity: the field at the top, clear of the keyboard, with Cancel and Done (or Search). */
    private static final class TypingWindow extends Dialog {
        private final Field source;
        private final PaletteColors palette;
        private final EditText input;
        private final Button done;
        private boolean keyboardSeen;

        TypingWindow(Field source) {
            super(((NativeDashboardActivity)source.activity).windowContext());
            this.source = source; palette = source.palette;
            Context context = getContext();
            requestWindowFeature(Window.FEATURE_NO_TITLE); setTitle(source.name());
            setCanceledOnTouchOutside(false);
            LinearLayout panel = new LinearLayout(context); panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(dp(24), dp(14), dp(24), dp(14)); panel.setBackground(shape(false));
            TextView caption = new TextView(context); caption.setText(source.name()); caption.setTextColor(palette.muted);
            caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15); panel.addView(caption);

            input = new EditText(context); input.setId(View.generateViewId()); caption.setLabelFor(input.getId());
            input.setTextColor(palette.text); input.setHintTextColor(palette.muted); input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            input.setInputType(source.getInputType());
            if (source.getTransformationMethod() instanceof PasswordTransformationMethod) input.setTransformationMethod(PasswordTransformationMethod.getInstance());
            input.setFilters(source.getFilters()); input.setHint(source.getHint());
            if (source.multiline()) { input.setMinLines(2); input.setMaxLines(4); input.setGravity(Gravity.TOP | Gravity.START); }
            // Some keyboards cover a landscape screen with their own copy of the field; this window already shows it.
            input.setImeOptions(source.keyboardAction() | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
            input.setText(source.getText().toString());
            input.setOnEditorActionListener((v, id, event) -> {
                if (source.multiline()) return false;
                if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) accept();
                return true;
            });
            panel.addView(input, new LinearLayout.LayoutParams(-1, -2));

            LinearLayout buttons = new LinearLayout(context); buttons.setGravity(Gravity.END);
            buttons.addView(button(R.string.hb_cancel, this::cancel));
            done = button(source.keyboardAction() == EditorInfo.IME_ACTION_SEARCH ? R.string.hb_pc_search : R.string.hb_wc_done, this::accept);
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2); gap.setMarginStart(dp(12)); buttons.addView(done, gap);
            panel.addView(buttons, new LinearLayout.LayoutParams(-1, -2));
            setContentView(panel);

            Window window = getWindow();
            window.setBackgroundDrawableResource(android.R.color.transparent); window.setDimAmount(.6f); window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            WindowManager.LayoutParams place = window.getAttributes(); place.y = dp(27); window.setAttributes(place);   // inside a TV's overscan edge
            window.setLayout(Math.min(dp(720), context.getResources().getDisplayMetrics().widthPixels - dp(96)), WindowManager.LayoutParams.WRAP_CONTENT);
            // The panel is above any keyboard already, so Android need not move it.
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED);
            if (Build.VERSION.SDK_INT >= 30) window.getDecorView().setOnApplyWindowInsetsListener((v, insets) -> { keyboard(insets.isVisible(WindowInsets.Type.ime())); return v.onApplyWindowInsets(insets); });
            setOnDismissListener(d -> {
                source.typing = null;
                // The keyboard took the keys, so the dashboard's idle timer saw none: typing for a while must not start the screensaver.
                if (source.isAttachedToWindow()) source.activity.onUserInteraction();
            });
            input.requestFocus();
            // After the focus, which moves the cursor. A field selects its text so that typing replaces it; a cursor at the start was never placed.
            int from = Math.min(Math.max(0, source.getSelectionStart()), input.length()), to = Math.min(Math.max(0, source.getSelectionEnd()), input.length());
            input.setSelection(from == to && from == 0 ? input.length() : from, from == to && from == 0 ? input.length() : to);
        }
        /** Window focus is the moment Android will accept the request; asked earlier, it is ignored. */
        @Override public void onWindowFocusChanged(boolean focused) {
            super.onWindowFocusChanged(focused);
            if (focused && input.isFocused()) input.post(() -> {
                InputMethodManager keyboard = getContext().getSystemService(InputMethodManager.class);
                if (keyboard != null && isShowing()) keyboard.showSoftInput(input, 0);
            });
        }
        /** Back closed the keyboard: the next OK accepts, the next Back cancels. */
        private void keyboard(boolean visible) {
            if (keyboardSeen && !visible && isShowing() && input.isFocused()) done.requestFocus();
            keyboardSeen = visible;
        }
        private void accept() { String text = input.getText().toString(); dismiss(); source.accept(text); }
        private int dp(float value) { return Math.round(value * getContext().getResources().getDisplayMetrics().density); }
        private GradientDrawable shape(boolean focused) {
            GradientDrawable fill = new GradientDrawable(); fill.setColor(palette.raised); fill.setCornerRadius(dp(6));
            fill.setStroke(dp(focused ? 2 : 1), focused ? palette.text : palette.edge); return fill;
        }
        private Button button(int text, Runnable run) {
            Button button = new Button(getContext()); button.setText(text); button.setAllCaps(false); button.setTextColor(palette.text);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15); button.setPadding(dp(18), 0, dp(18), 0); button.setBackground(shape(false));
            button.setOnFocusChangeListener((v, focused) -> button.setBackground(shape(focused))); button.setOnClickListener(v -> run.run());
            return button;
        }
    }
}
