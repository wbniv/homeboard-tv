package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.appwidget.AppWidgetHost;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Draws the real dashboard through the embedded 4K path on a 1080p TV, to type on it with the remote
 * (docs/plans/2026-12-19-tv-text-entry.md). It shows an ordinary EditText beside a TextEntry field and opens the real screens that
 * have text fields; the last two buttons switch to the ordinary 1080p path and to Thai.
 * The dashboard layout and the Android widget host are its own. Podcasts, timers and everything else are the TV's real data:
 * type, but do not subscribe, start or save.
 */
public final class TextEntryProbeActivity extends MainActivity {
    private static final String OWN = "text-entry-probe-";
    private static boolean ordinary, thai;
    private static int[] widgetsBefore;
    private TextView report;
    private EditText plain;
    private boolean shown;
    private String days = "", selected = "";
    @Override protected void attachBaseContext(Context base) {
        if (!thai) { super.attachBaseContext(base); return; }
        Configuration configuration = new Configuration(base.getResources().getConfiguration()); configuration.setLocale(new Locale("th"));
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }
    @Override protected boolean embedDashboard(boolean chosen) { return !ordinary; }
    @Override public SharedPreferences getSharedPreferences(String name, int mode) {
        return super.getSharedPreferences(name.equals("widget-home") ? OWN + name : name, mode);
    }
    /** Home deletes the widgets its layout does not mention; with the shared host this empty layout would delete the household's. */
    @Override int androidWidgetHostId() { return 8728; }
    private int[] householdWidgets() { return new AppWidgetHost(this, AndroidWidgetHostController.HOST_ID).getAppWidgetIds(); }
    @Override protected void onCreate(Bundle state) {
        if (state == null) widgetsBefore = householdWidgets();   // before any of Home's own code runs
        super.onCreate(state);
        View root = dashboardOverlayRoot() != null ? dashboardOverlayRoot() : getWindow().getDecorView();
        if (root.isAttachedToWindow()) { root.post(this::fields); return; }   // recreate() keeps the old window's root
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { v.post(TextEntryProbeActivity.this::fields); }
            @Override public void onViewDetachedFromWindow(View v) { }
        });
    }
    private void fields() {
        if (shown || isFinishing()) return;
        shown = true;
        PaletteColors palette = PaletteColors.from(0xff101824);
        DashboardDialog dialog = new DashboardDialog(this);
        LinearLayout column = new LinearLayout(this); column.setOrientation(LinearLayout.VERTICAL); column.setPadding(60, 30, 60, 30); column.setBackgroundColor(palette.surface);
        report = line(column, "", palette);
        line(column, "Before: EditText", palette); plain = new Before(); plain.setSingleLine(); plain.setTextColor(palette.text);
        plain.setText("before"); plain.setSelection(plain.length()); column.addView(plain);   // at the end, so Down leaves the field
        line(column, "After: TextEntry", palette); EditText after = TextEntry.field(this, palette, "After: TextEntry"); after.setSingleLine(); after.setTextColor(palette.text); after.setText("after"); column.addView(after);
        LinearLayout screens = new LinearLayout(this), checks = new LinearLayout(this); column.addView(screens); column.addView(checks);
        button(screens, "Podcasts", v -> call("expandWidget", new Class<?>[]{String.class, Bundle.class}, HomeLayout.PODCAST, null));
        button(screens, "Timers", v -> call("expandWidget", new Class<?>[]{String.class, Bundle.class}, HomeLayout.TIMER, null));
        button(screens, "Notices", v -> call("configureNotice", new Class<?>[]{String.class, Bundle.class, String.class}, HomeLayout.NOTICE, null, null));
        button(screens, "Calendar days", v -> { dialog.dismiss(); Consumer<Integer> accepted = n -> days = " · calendar days accepted " + n; call("calendarDayEditor", new Class<?>[]{int.class, Consumer.class}, 7, accepted); });
        button(screens, "Coordinates", v -> coordinates());
        button(checks, "Popup", this::popup);
        button(checks, "Error", v -> { after.setError("Example error"); after.requestFocus(); });
        button(checks, ordinary ? "Use 4K path" : "Use 1080p path", v -> { ordinary = !ordinary; dialog.dismiss(); recreate(); });
        button(checks, thai ? "Use TV language" : "Use Thai", v -> { thai = !thai; dialog.dismiss(); recreate(); });
        button(checks, "Show state", v -> state("state"));
        button(checks, "Select all", v -> { plain.requestFocus(); plain.selectAll(); });
        dialog.setContentView(column);
        dialog.setDashboardLayout(-1, -2); dialog.show();
        column.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> state("focus"));
        plain.setOnKeyListener((v, key, event) -> { v.post(() -> state("key " + key)); return false; });
        plain.requestFocus(); state("opened");
    }
    /** Says who moves the selection: a keyboard does it through the field's input connection. */
    @SuppressLint({"ViewConstructor", "AppCompatCustomView"})
    private final class Before extends EditText {
        Before() { super(TextEntryProbeActivity.this); }
        @Override protected void onSelectionChanged(int from, int to) {
            super.onSelectionChanged(from, to);
            boolean keyboard = Arrays.stream(Thread.currentThread().getStackTrace()).anyMatch(frame -> frame.getClassName().contains("InputConnection"));
            selected = " · selection " + from + "–" + to + " by the " + (keyboard ? "keyboard" : "app");
            if (shown) post(() -> state("selection"));
        }
    }
    private void call(String name, Class<?>[] types, Object... values) {
        try { Method method = MainActivity.class.getDeclaredMethod(name, types); method.setAccessible(true); method.invoke(this, values); }
        catch (ReflectiveOperationException failed) { state(name + " failed: " + failed); }
    }
    /** The rain card's prompt is one of Android's own dialogs, an ordinary window even when the dashboard is embedded. */
    private void coordinates() {
        try {
            java.lang.reflect.Field field = MainActivity.class.getDeclaredField("rainWidgets"); field.setAccessible(true);
            Object rain = ((java.util.Map<?, ?>)field.get(this)).values().iterator().next();
            Method method = rain.getClass().getDeclaredMethod("coordinates"); method.setAccessible(true); method.invoke(rain);
        } catch (ReflectiveOperationException | RuntimeException failed) { state("coordinates failed: " + failed); }
    }
    /** A popup hangs from its anchor's window; this says whether the embedded one can carry it. */
    private void popup(View anchor) {
        TextView text = new TextView(this); text.setText("popup"); text.setTextSize(24);
        PopupWindow popup = new PopupWindow(text, 600, 200, true); popup.setBackgroundDrawable(new ColorDrawable(0xff336699));
        try { popup.showAsDropDown(anchor); state("popup shown"); }
        catch (RuntimeException refused) { state("popup refused: " + refused.getClass().getSimpleName()); }
    }
    private void state(String event) {
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        report.setText(event + " · " + (dashboardRenderingSurface() == null ? "ordinary window" : "surface " + Arrays.toString(dashboardRenderingSurface())) + " · field window focus " + plain.hasWindowFocus()
                + " · keyboard serves the Before field " + keyboard.isActive(plain) + selected + days
                + "\nTV's Android widgets before " + Arrays.toString(widgetsBefore) + " now " + Arrays.toString(householdWidgets()));
    }
    private TextView line(LinearLayout column, String text, PaletteColors palette) {
        TextView view = new TextView(this); view.setText(text); view.setTextSize(15); view.setTextColor(palette.text); column.addView(view); return view;
    }
    private void button(LinearLayout row, String text, View.OnClickListener run) {
        Button button = new Button(this); button.setText(text); button.setAllCaps(false); button.setOnClickListener(run); row.addView(button);
    }
}
