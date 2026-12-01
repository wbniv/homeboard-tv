package com.gathin.tvhome;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.hardware.display.DisplayManager;
import android.hardware.display.DeviceProductInfo;
import android.hardware.display.VirtualDisplay;
import android.os.Bundle;
import android.os.Build;
import android.util.DisplayMetrics;
import java.util.Arrays;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** Debug-only proof of normal Android views on a private display-backed surface. */
public final class Native4kViewProbeActivity extends Activity implements SurfaceHolder.Callback {
    private static final String TAG = "Homeboard4kViews";
    private VirtualDisplay virtualDisplay;
    private Presentation presentation;
    private Display physicalDisplay;
    private DisplayManager displayManager;
    private Display.Mode requestedMode;
    private SurfaceView testSurface;
    private int presentationWidth, presentationHeight;
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { }
        @Override public void onDisplayRemoved(int id) { }
        @Override public void onDisplayChanged(int id) {
            if (physicalDisplay == null || id != physicalDisplay.getDisplayId()) return;
            if (updateOutputSize() && testSurface != null) {
                restoreDetails = showingModes;
                release();
                testSurface.getHolder().setFixedSize(width, height);
            }
            updateStats();
        }
    };
    private int width, height, density, logicalWidth, logicalHeight, surfaceWidth, surfaceHeight;
    private boolean showingModes;
    private ScrollView modeScroll;
    private TextView stats;
    private TextView details, detailDump, detailsHeader;
    private ScrollView dumpScroll;
    private Button detailsBack;
    private boolean dumpColumn;
    private boolean restoreDetails;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(5894 | 512 | 1024);
        physicalDisplay = ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay();
        displayManager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        logicalWidth = Math.max(1, getResources().getDisplayMetrics().widthPixels);
        logicalHeight = Math.max(1, getResources().getDisplayMetrics().heightPixels);
        // Keep the 1920 × 1080 content layout stable across TV and phone densities.
        density = 320;
        requestedMode = chooseHighestMode();
        if (requestedMode != null) {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.preferredDisplayModeId = requestedMode.getModeId();
            getWindow().setAttributes(params);
        }
        updateOutputSize();
        testSurface = new SurfaceView(this);
        setContentView(testSurface);
        testSurface.getHolder().addCallback(this);
        testSurface.getHolder().setFixedSize(width, height);
        displayManager.registerDisplayListener(displayListener, null);
        Log.i(TAG, "logical=" + logicalWidth + "x" + logicalHeight
                + " target=" + width + "x" + height + " density=" + density
                + " requestedMode=" + (requestedMode == null ? "none" : requestedMode.getModeId()));
    }

    private Display.Mode chooseHighestMode() {
        Display.Mode[] available = physicalDisplay.getSupportedModes();
        Display.Mode current = physicalDisplay.getMode();
        int[] widths = new int[available.length], heights = new int[available.length];
        float[] rates = new float[available.length];
        int currentIndex = -1;
        for (int i = 0; i < available.length; i++) {
            widths[i] = available[i].getPhysicalWidth(); heights[i] = available[i].getPhysicalHeight();
            rates[i] = available[i].getRefreshRate();
            if (available[i].getModeId() == current.getModeId()) currentIndex = i;
        }
        int best = ResolutionModeChooser.bestIndex(widths, heights, rates, currentIndex);
        return best < 0 ? null : available[best];
    }

    private boolean updateOutputSize() {
        Display.Mode mode = physicalDisplay.getMode();
        int rotation = physicalDisplay.getRotation();
        int newWidth = ResolutionModeChooser.orientedWidth(mode.getPhysicalWidth(), mode.getPhysicalHeight(), rotation);
        int newHeight = ResolutionModeChooser.orientedHeight(mode.getPhysicalWidth(), mode.getPhysicalHeight(), rotation);
        boolean changed = width != newWidth || height != newHeight;
        width = Math.max(1, newWidth); height = Math.max(1, newHeight);
        return changed;
    }

    @Override public void surfaceCreated(SurfaceHolder holder) { }

    private void createPresentation(SurfaceHolder holder, int surfaceWidth, int surfaceHeight) {
        try {
            virtualDisplay = displayManager.createVirtualDisplay("Homeboard 4K views probe", surfaceWidth, surfaceHeight, density,
                    holder.getSurface(), DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
                            | DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY);
            if (virtualDisplay == null) throw new IllegalStateException("Virtual display unavailable");
            presentationWidth = surfaceWidth; presentationHeight = surfaceHeight;
            presentation = new Presentation(this, virtualDisplay.getDisplay());
            if (restoreDetails) showModes(); else showMain();
            restoreDetails = false;
            presentation.show();
        } catch (RuntimeException | OutOfMemoryError error) {
            Log.e(TAG, "virtual display or presentation failed", error);
            release();
            TextView failure = new TextView(this);
            failure.setTextColor(Color.WHITE); failure.setBackgroundColor(Color.BLACK);
            failure.setText("Could not create the full-resolution test surface. Try a lower display mode.");
            setContentView(failure);
        }
    }

    private LinearLayout panel() {
        LinearLayout layout = new LinearLayout(presentation.getContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(28), dp(20), dp(28), dp(20));
        layout.setBackgroundColor(Color.argb(80, 16, 28, 41));
        return layout;
    }
    /** Fill the surface with size references and anchor the actual UI to 1920 × 1080 pixels. */
    private void setContentWithResolutionBackground(View content) {
        setContentWithResolutionBackground(content, false);
    }
    private void setContentWithResolutionBackground(View content, boolean fillSurface) {
        FrameLayout root = new FrameLayout(presentation.getContext());
        root.addView(new ResolutionBackground(presentation.getContext()),
                new FrameLayout.LayoutParams(-1, -1));
        root.addView(content, new FrameLayout.LayoutParams(fillSurface ? -1 : 1920, fillSurface ? -1 : 1080, Gravity.TOP | Gravity.LEFT));
        presentation.setContentView(root);
        root.post(() -> Log.i(TAG, "resolution background=" + root.getWidth() + "x" + root.getHeight()
                + " content=" + content.getWidth() + "x" + content.getHeight()));
    }
    private TextView text(String value, float size) {
        TextView view = new TextView(presentation.getContext());
        view.setText(value); view.setTextColor(Color.WHITE); view.setTextSize(size);
        return view;
    }
    private void showMain() {
        showingModes = false;
        details = null; detailDump = null; detailsHeader = null; detailsBack = null;
        modeScroll = null; dumpScroll = null;
        LinearLayout layout = panel();
        layout.addView(text("Homeboard 4K Tester", 21));
        stats = text("Reading display information…", 13);
        stats.setMaxLines(10);
        stats.setEllipsize(android.text.TextUtils.TruncateAt.END);
        layout.addView(stats, new LinearLayout.LayoutParams(-1, 0, 1));
        Button button = new Button(presentation.getContext());
        button.setText("Display details / supported modes");
        button.setOnClickListener(v -> showModes());
        layout.addView(button);
        layout.addView(new PixelLines(presentation.getContext()), new LinearLayout.LayoutParams(-1, dp(225)));
        layout.addView(text("Content: 1920 × 1080 pixels · Background: resolution sizes", 12));
        layout.addView(text("Back exits · Buffer pixels may be scaled or filtered by the TV", 12));
        setContentWithResolutionBackground(layout);
        button.requestFocus(); updateStats();
        layout.post(() -> {
            updateStats();
            Log.i(TAG, "presentation view=" + layout.getWidth() + "x" + layout.getHeight()
                    + " density=" + layout.getResources().getDisplayMetrics().densityDpi
                    + " hardware=" + layout.isHardwareAccelerated());
        });
    }
    private String modeInfo(Display.Mode mode) {
        if (mode == null) return "unavailable";
        return String.format(Locale.US, "id=%d · %d × %d · %.2f Hz",
                mode.getModeId(), mode.getPhysicalWidth(), mode.getPhysicalHeight(), mode.getRefreshRate());
    }
    private String apiSummary() {
        // Query the physical display, never the private presentation's display metrics.
        DisplayMetrics metrics = new DisplayMetrics();
        physicalDisplay.getRealMetrics(metrics);
        logicalWidth = metrics.widthPixels; logicalHeight = metrics.heightPixels;
        return "Display.getName() = " + physicalDisplay.getName()
                + "\n" + productName()
                + "\nBuild.MANUFACTURER = " + Build.MANUFACTURER + " · MODEL = " + Build.MODEL
                + "\nBRAND = " + Build.BRAND + " · DEVICE = " + Build.DEVICE + " · PRODUCT = " + Build.PRODUCT
                + "\nVERSION.RELEASE = " + Build.VERSION.RELEASE + " · SDK_INT = " + Build.VERSION.SDK_INT
                + "\ngetMode(): " + modeInfo(physicalDisplay.getMode())
                + "\nRequested mode: " + modeInfo(requestedMode)
                + "\nSurface: " + (surfaceWidth > 0 ? surfaceWidth + " × " + surfaceHeight : "waiting")
                + " px · Presentation: " + presentationWidth + " × " + presentationHeight + " px"
                + "\nDisplayMetrics: " + metrics.widthPixels + " × " + metrics.heightPixels
                + " px · densityDpi=" + metrics.densityDpi + " · density=" + metrics.density;
    }
    private String productName() {
        if (Build.VERSION.SDK_INT < 31) return "getDeviceProductInfo() = unavailable (API 31+)";
        DeviceProductInfo product = physicalDisplay.getDeviceProductInfo();
        return product == null ? "getDeviceProductInfo() = null"
                : "getDeviceProductInfo().getName() = " + product.getName();
    }
    private String apiFields() {
        StringBuilder result = new StringBuilder();
        result.append("Build.MANUFACTURER = ").append(Build.MANUFACTURER).append(" · MODEL = ").append(Build.MODEL)
                .append("\nBRAND = ").append(Build.BRAND).append(" · DEVICE = ").append(Build.DEVICE)
                .append(" · PRODUCT = ").append(Build.PRODUCT)
                .append("\nVERSION.RELEASE = ").append(Build.VERSION.RELEASE).append(" · SDK_INT = ").append(Build.VERSION.SDK_INT)
                .append("\ngetMode(): ").append(modeInfo(physicalDisplay.getMode()))
                .append("\nRequested: ").append(modeInfo(requestedMode))
                .append("\nSurface: ").append(surfaceWidth).append(" × ").append(surfaceHeight)
                .append(" · Presentation: ").append(presentationWidth).append(" × ").append(presentationHeight)
                .append("\ngetDisplayId() = ").append(physicalDisplay.getDisplayId())
                .append(" · getRotation() = ").append(physicalDisplay.getRotation())
                .append("\ngetState() = ").append(physicalDisplay.getState())
                .append(" · getFlags() = ").append(physicalDisplay.getFlags())
                .append("\ngetSupportedModes()\n");
        Display.Mode[] available = physicalDisplay.getSupportedModes();
        if (available.length == 0) result.append("[]\n");
        for (Display.Mode mode : available) result.append(mode.toString()).append('\n');
        Display.HdrCapabilities hdr = physicalDisplay.getHdrCapabilities();
        result.append("getHdrCapabilities()\n");
        if (hdr == null) {
            result.append("unavailable");
        } else {
            result.append("supportedHdrTypes = ").append(Arrays.toString(hdr.getSupportedHdrTypes()))
                    .append("\ndesiredMaxLuminance = ").append(hdr.getDesiredMaxLuminance())
                    .append("\ndesiredMaxAverageLuminance = ").append(hdr.getDesiredMaxAverageLuminance())
                    .append("\ndesiredMinLuminance = ").append(hdr.getDesiredMinLuminance());
        }
        return result.toString();
    }
    private String apiDump() {
        StringBuilder result = new StringBuilder("getDeviceProductInfo()\n");
        if (Build.VERSION.SDK_INT >= 31) result.append(physicalDisplay.getDeviceProductInfo());
        else result.append("unavailable (API 31+)");
        DisplayMetrics metrics = new DisplayMetrics();
        physicalDisplay.getRealMetrics(metrics);
        result.append("\nDisplayMetrics.toString()\n").append(metrics.toString())
                .append("\nDisplay.toString()\n").append(physicalDisplay.toString());
        return result.toString();
    }
    private void updateStats() {
        if (stats != null && !showingModes) stats.setText(apiSummary());
        if (details != null && showingModes) {
            detailsHeader.setText("Display.getName() = " + physicalDisplay.getName());
            details.setText(apiFields());
            detailDump.setText(apiDump());
        }
    }
    private ScrollView apiColumn(TextView content) {
        ScrollView scroll = new ScrollView(presentation.getContext());
        scroll.setFillViewport(true);
        scroll.setFocusable(true);
        scroll.setId(View.generateViewId());
        android.graphics.drawable.GradientDrawable focused = new android.graphics.drawable.GradientDrawable();
        focused.setColor(Color.TRANSPARENT); focused.setStroke(dp(1), Color.rgb(188, 232, 255));
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        scroll.setBackground(states);
        scroll.addView(content);
        return scroll;
    }
    private void showModes() {
        showingModes = true; stats = null; dumpColumn = false;
        LinearLayout layout = panel();
        layout.setBackgroundColor(Color.rgb(16, 28, 41));
        layout.addView(text("Display API details / supported modes", 21));
        detailsHeader = text("Display.getName() = " + physicalDisplay.getName(), 13);
        layout.addView(detailsHeader);
        LinearLayout columns = new LinearLayout(presentation.getContext());
        columns.setOrientation(LinearLayout.HORIZONTAL);
        details = text(apiFields(), 12);
        detailDump = text(apiDump(), 12);
        modeScroll = apiColumn(details);
        dumpScroll = apiColumn(detailDump);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -1, 1);
        left.setMarginEnd(dp(12));
        columns.addView(modeScroll, left);
        columns.addView(dumpScroll, new LinearLayout.LayoutParams(0, -1, 1));
        layout.addView(columns, new LinearLayout.LayoutParams(-1, 0, 1));
        detailsBack = new Button(presentation.getContext()); detailsBack.setText("Back to tester");
        detailsBack.setOnClickListener(v -> showMain());
        layout.addView(detailsBack);
        layout.addView(text("← → Column · ↑ ↓ Scroll when needed · Back restores patterns", 11));
        // Details use all available pixels; the diagnostic pattern screen keeps its fixed size.
        setContentWithResolutionBackground(layout, true);
        detailsBack.requestFocus();
        layout.post(() -> {
            if (!showingModes || modeScroll == null || dumpScroll == null) return;
            Log.i(TAG, "details size=" + layout.getWidth() + "x" + layout.getHeight()
                    + " leftOverflow=" + modeScroll.canScrollVertically(1)
                    + " rightOverflow=" + dumpScroll.canScrollVertically(1));
        });
        Log.i(TAG, "display API details=" + apiFields() + "\n" + apiDump());
    }

    /** Rectangles share a top-left origin and use actual rendering-buffer pixels. */
    private static final class ResolutionBackground extends View {
        private static final int[] WIDTHS = {7680, 3840, 2560, 1920, 1280, 960};
        private static final int[] HEIGHTS = {4320, 2160, 1440, 1080, 720, 540};
        private static final int[] COLORS = {0xff573b42, 0xff263752, 0xff424260, 0xff365448, 0xff6a5639, 0xff52606b};
        private static final String[] LABELS = {"8K 7680 × 4320", "UHD 3840 × 2160", "QHD 2560 × 1440",
                "Full HD 1920 × 1080", "HD 1280 × 720", "960 × 540"};
        private final Paint paint = new Paint();
        ResolutionBackground(Context context) { super(context); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            for (int i = 0; i < WIDTHS.length; i++) {
                paint.setColor(COLORS[i]);
                canvas.drawRect(0, 0, WIDTHS[i], HEIGHTS[i], paint);
            }
            paint.setColor(Color.WHITE);
            paint.setAntiAlias(true);
            paint.setTextSize(14 * getResources().getDisplayMetrics().scaledDensity);
            for (int i = 0; i < WIDTHS.length; i++) {
                if (WIDTHS[i] <= getWidth() && HEIGHTS[i] <= getHeight()) {
                    float x = Math.max(8, WIDTHS[i] - paint.measureText(LABELS[i]) - 12);
                    canvas.drawText(LABELS[i], x, HEIGHTS[i] - 12, paint);
                }
            }
        }
    }

    /** A pixel here is one pixel of the virtual display's rendering buffer. */
    private static final class PixelLines extends View {
        private final Paint paint = new Paint();
        PixelLines(Context context) { super(context); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int density = getResources().getDisplayMetrics().densityDpi;
            int pad = Math.round(5 * density / 160f), textSize = Math.round(13 * density / 160f);
            int panel = (getWidth() - pad * 4) / 3;
            int labelHeight = textSize + pad, available = (getHeight() - 2 * labelHeight - 3 * pad) / 2;
            if (panel <= 0 || available <= 0) return;
            paint.setTextSize(textSize);
            for (int row = 0; row < 2; row++) {
                int labelTop = pad + row * (labelHeight + available + pad);
                int top = labelTop + labelHeight, bottom = top + available;
                for (int i = 0; i < 3; i++) {
                    int line = 1 << i, left = pad + i * (panel + pad), right = left + panel;
                    paint.setAntiAlias(true); paint.setColor(Color.WHITE);
                    canvas.drawText((row == 0 ? "Vertical " : "Horizontal ") + line + " px", left, labelTop + textSize, paint);
                    paint.setAntiAlias(false); paint.setColor(Color.BLACK); canvas.drawRect(left, top, right, bottom, paint);
                    paint.setColor(Color.WHITE);
                    if (row == 0) for (int x = left; x < right; x += line * 2)
                        canvas.drawRect(x, top, Math.min(x + line, right), bottom, paint);
                    else for (int y = top; y < bottom; y += line * 2)
                        canvas.drawRect(left, y, right, Math.min(y + line, bottom), paint);
                }
            }
        }
    }
    private int dp(float n) { return Math.round(n * density / 160f); }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (presentation == null || presentation.getWindow() == null) return super.dispatchTouchEvent(event);
        View decor = presentation.getWindow().getDecorView();
        View host = getWindow().getDecorView();
        if (host.getWidth() == 0 || host.getHeight() == 0) return super.dispatchTouchEvent(event);
        MotionEvent mapped = MotionEvent.obtain(event);
        Matrix transform = new Matrix();
        transform.setScale((float) decor.getWidth() / host.getWidth(), (float) decor.getHeight() / host.getHeight());
        mapped.transform(transform);
        boolean handled = decor.dispatchTouchEvent(mapped);
        mapped.recycle();
        return handled || super.dispatchTouchEvent(event);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (key == KeyEvent.KEYCODE_BACK) {
            if (showingModes) { if (event.getAction() == KeyEvent.ACTION_UP) showMain(); return true; }
            return super.dispatchKeyEvent(event);
        }
        if (presentation == null) return super.dispatchKeyEvent(event);
        View focused = presentation.getWindow().getDecorView().findFocus();
        boolean direction = key == KeyEvent.KEYCODE_DPAD_DOWN || key == KeyEvent.KEYCODE_DPAD_UP
                || key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (showingModes && modeScroll != null && direction) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    dumpColumn = key == KeyEvent.KEYCODE_DPAD_RIGHT;
                    (dumpColumn ? dumpScroll : modeScroll).requestFocus();
                } else {
                    ScrollView column = dumpColumn ? dumpScroll : modeScroll;
                    int sign = key == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1;
                    if (detailsBack.hasFocus()) {
                        if (sign < 0) column.requestFocus();
                    } else if (column.canScrollVertically(sign)) {
                        column.smoothScrollBy(0, sign * dp(80));
                    } else if (sign > 0) {
                        detailsBack.requestFocus();
                    }
                }
            }
            return true;
        }
        if (direction) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && focused != null) {
                View next;
                switch (key) {
                    case KeyEvent.KEYCODE_DPAD_DOWN: next = focused.focusSearch(View.FOCUS_DOWN); break;
                    case KeyEvent.KEYCODE_DPAD_UP: next = focused.focusSearch(View.FOCUS_UP); break;
                    case KeyEvent.KEYCODE_DPAD_LEFT: next = focused.focusSearch(View.FOCUS_LEFT); break;
                    default: next = focused.focusSearch(View.FOCUS_RIGHT); break;
                }
                boolean moved = next != null && next.requestFocus();
                Log.i(TAG, "focus key=" + key + " moved=" + moved);
            }
            return true;
        }
        if ((key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) && focused != null) {
            focused.dispatchKeyEvent(event); return true;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
        surfaceWidth = w; surfaceHeight = h;
        if (virtualDisplay == null || presentationWidth != w || presentationHeight != h) {
            restoreDetails = restoreDetails || showingModes;
            release();
            createPresentation(holder, w, h);
        }
        updateStats(); Log.i(TAG, "surface=" + w + "x" + h);
    }
    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        restoreDetails = restoreDetails || showingModes;
        release();
    }
    @Override protected void onDestroy() { if (displayManager != null) displayManager.unregisterDisplayListener(displayListener); release(); super.onDestroy(); }
    private void release() {
        stats = null; details = null; detailDump = null; detailsHeader = null; detailsBack = null;
        showingModes = false; modeScroll = null; dumpScroll = null; presentationWidth = 0; presentationHeight = 0;
        if (presentation != null) { presentation.dismiss(); presentation = null; }
        if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
    }
}
