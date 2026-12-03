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
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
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
                if (presentation != null) restorePage = page;
                release();
                testSurface.getHolder().setFixedSize(width, height);
            }
            updateStats();
        }
    };
    private int width, height, density, logicalWidth, logicalHeight, surfaceWidth, surfaceHeight;
    private enum Page { TESTER, DETAILS, EXACT }
    private Page page = Page.TESTER, restorePage = Page.TESTER;
    private ScrollView modeScroll;
    private TextView stats;
    private TextView details, detailDump, detailsHeader;
    private ScrollView dumpScroll;
    private Button detailsBack;
    private boolean dumpColumn;
    private Button primaryAction;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) restorePage = Page.valueOf(state.getString("tester.page", Page.TESTER.name()));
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

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("tester.page", (presentation == null ? restorePage : page).name());
        super.onSaveInstanceState(state);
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
            if (restorePage == Page.EXACT) showExactOutput();
            else if (restorePage == Page.DETAILS) showDisplayDetails();
            else showMain();
            presentation.show();
            restorePage = Page.TESTER;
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
        page = Page.TESTER;
        details = null; detailDump = null; detailsHeader = null; detailsBack = null;
        modeScroll = null; dumpScroll = null;
        LinearLayout layout = panel();
        layout.addView(text("Homeboard 4K Tester", 21));
        stats = text(compactSummary(), 11);
        stats.setMaxLines(2);
        stats.setEllipsize(android.text.TextUtils.TruncateAt.END);
        layout.addView(stats);
        layout.addView(matrixHeader());
        modeScroll = apiColumn(matrixBody());
        layout.addView(modeScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        String legend = "✓ API-listed    ● Current    — Not reported";
        if (DisplayModeMatrix.publishedVideoLimitFps(Build.MANUFACTURER, Build.MODEL) > 0)
            legend += " · Dim columns: above Chromecast’s published 60 fps video spec";
        else legend += " · Hz · This source and connection";
        layout.addView(text(legend, 11));
        primaryAction = new Button(presentation.getContext());
        primaryAction.setText("Display details");
        primaryAction.setOnClickListener(v -> showDisplayDetails());
        layout.addView(primaryAction);
        // Preserve the original stripe-view size and buffer-pixel drawing.
        layout.addView(new PixelLines(presentation.getContext()), new LinearLayout.LayoutParams(-1, dp(225)));
        layout.addView(text("Content: 1920 × 1080 · Background: resolution sizes · Back exits · Buffer pixels may be scaled or filtered by the TV", 11));
        setContentWithResolutionBackground(layout);
        primaryAction.requestFocus();
        ScrollView matrix = modeScroll;
        layout.post(() -> {
            if (page != Page.TESTER || modeScroll != matrix) return;
            Log.i(TAG, "matrix and stripes=" + layout.getWidth() + "x" + layout.getHeight()
                    + " matrixOverflow=" + matrix.canScrollVertically(1)
                    + " density=" + layout.getResources().getDisplayMetrics().densityDpi
                    + " hardware=" + layout.isHardwareAccelerated());
        });
    }
    private String modeInfo(Display.Mode mode) {
        if (mode == null) return "unavailable";
        return String.format(Locale.US, "id=%d · %d × %d · %.2f Hz",
                mode.getModeId(), mode.getPhysicalWidth(), mode.getPhysicalHeight(), mode.getRefreshRate());
    }
    private String compactSummary() {
        return productName() + " · " + Build.MANUFACTURER + " " + Build.MODEL
                + "\nCurrent: " + modeInfo(physicalDisplay.getMode())
                + "    Requested: " + modeInfo(requestedMode)
                + "    Surface: " + surfaceWidth + " × " + surfaceHeight;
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
        if (presentation == null) return;
        if (page == Page.EXACT) {
            if (details != null) {
                detailsHeader.setText("Display.getName() = " + physicalDisplay.getName());
                details.setText(apiFields()); detailDump.setText(apiDump());
            }
            return;
        }
        Page previousPage = page;
        int scrollY = modeScroll == null ? 0 : modeScroll.getScrollY();
        boolean wasScrolling = modeScroll != null && modeScroll.hasFocus();
        boolean wasBack = detailsBack != null && detailsBack.hasFocus();
        if (page == Page.TESTER) showMain(); else showDisplayDetails();
        ScrollView refreshed = modeScroll;
        refreshed.post(() -> {
            if (page != previousPage || modeScroll != refreshed) return;
            refreshed.scrollTo(0, scrollY);
            if (wasScrolling) refreshed.requestFocus();
            else if (wasBack && detailsBack != null) detailsBack.requestFocus();
        });
    }
    private ScrollView apiColumn(View content) {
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
    private LinearLayout vertical() {
        LinearLayout result = new LinearLayout(presentation.getContext());
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }
    private LinearLayout informationPage(String title, Page target) {
        page = target; stats = null;
        details = null; detailDump = null; dumpScroll = null; dumpColumn = false;
        LinearLayout layout = panel();
        layout.setBackgroundColor(Color.rgb(16, 28, 41));
        layout.addView(text(title, 21));
        layout.addView(text(productName() + " · " + Build.MANUFACTURER + " " + Build.MODEL, 12));
        return layout;
    }
    private void actions(LinearLayout layout, String primary, Runnable open, String back, Runnable close) {
        LinearLayout bar = new LinearLayout(presentation.getContext());
        primaryAction = new Button(presentation.getContext()); primaryAction.setText(primary);
        primaryAction.setOnClickListener(v -> open.run());
        detailsBack = new Button(presentation.getContext()); detailsBack.setText(back);
        detailsBack.setOnClickListener(v -> close.run());
        bar.addView(primaryAction, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(detailsBack, new LinearLayout.LayoutParams(0, -2, 1));
        layout.addView(bar);
        setContentWithResolutionBackground(layout, true);
        primaryAction.requestFocus();
        ScrollView pageScroll = modeScroll;
        Page target = page;
        layout.post(() -> {
            if (page != target || modeScroll != pageScroll) return;
            Log.i(TAG, "information page=" + target + " size="
                    + layout.getWidth() + "x" + layout.getHeight()
                    + " overflow=" + pageScroll.canScrollVertically(1));
        });
    }
    private TextView cell(String value, float size, boolean accent) {
        TextView view = text(value, size);
        view.setGravity(Gravity.CENTER_VERTICAL | Gravity.CENTER_HORIZONTAL);
        view.setPadding(dp(3), dp(5), dp(3), dp(5));
        if (accent) view.setTextColor(Color.rgb(139, 228, 198));
        return view;
    }
    private LinearLayout matrixRow(String label) {
        LinearLayout row = new LinearLayout(presentation.getContext());
        TextView title = cell(label, 10, false); title.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        title.setPadding(dp(3), 0, dp(3), 0);
        row.addView(title, new LinearLayout.LayoutParams(dp(160), -1));
        row.setMinimumHeight(dp(18));
        return row;
    }
    private LinearLayout matrixRow(DisplayModeMatrix.Row data) {
        LinearLayout row = new LinearLayout(presentation.getContext());
        row.setMinimumHeight(dp(15));
        LinearLayout identity = new LinearLayout(presentation.getContext());
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.setPadding(dp(3), dp(1), dp(3), dp(1));
        FrameLayout badgeSlot = new FrameLayout(presentation.getContext());
        LinearLayout.LayoutParams slotSize = new LinearLayout.LayoutParams(dp(52), -1);
        slotSize.setMarginEnd(dp(5));
        identity.addView(badgeSlot, slotSize);
        String tag = data.tag();
        if (!tag.isEmpty()) {
            TextView badge = text(tag, 9);
            badge.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            badge.setTextColor(0xffdce7f0);
            badge.setPadding(dp(7), dp(1), dp(7), dp(1));
            android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
            shape.setColor(0xff28394b); shape.setCornerRadius(dp(9));
            shape.setStroke(dp(1), 0xff506579); badge.setBackground(shape);
            badgeSlot.addView(badge, new FrameLayout.LayoutParams(-2, -2,
                    Gravity.CENTER_VERTICAL | Gravity.END));
        }
        identity.addView(text(data.width + " × " + data.height, 11));
        row.addView(identity, new LinearLayout.LayoutParams(dp(160), -1));
        return row;
    }
    private boolean[] dimModeColumns() {
        boolean[] reported = new boolean[DisplayModeMatrix.RATES.length];
        for (Display.Mode mode : physicalDisplay.getSupportedModes()) {
            int column = DisplayModeMatrix.column(mode.getRefreshRate());
            if (column >= 0) reported[column] = true;
        }
        boolean[] dimmed = new boolean[reported.length];
        for (int i = 0; i < dimmed.length; i++)
            dimmed[i] = DisplayModeMatrix.dimColumn(Build.MANUFACTURER, Build.MODEL,
                    DisplayModeMatrix.RATES[i], reported[i]);
        return dimmed;
    }
    private LinearLayout matrixHeader() {
        LinearLayout header = matrixRow("Resolution / Hz");
        boolean[] dimmed = dimModeColumns();
        for (int i = 0; i < DisplayModeMatrix.RATE_LABELS.length; i++) {
            TextView rate = cell(DisplayModeMatrix.RATE_LABELS[i], 10, false);
            rate.setPadding(dp(1), 0, dp(1), 0);
            if (dimmed[i]) rate.setTextColor(0xff8194a3);
            header.addView(rate, new LinearLayout.LayoutParams(0, -1, 1));
        }
        TextView other = cell("Other Hz", 10, false); other.setPadding(dp(1), 0, dp(1), 0);
        header.addView(other, new LinearLayout.LayoutParams(0, -1, 1));
        return header;
    }
    private LinearLayout matrixBody() {
        LinearLayout body = vertical();
        List<DisplayModeMatrix.Mode> modes = new ArrayList<>();
        for (Display.Mode mode : physicalDisplay.getSupportedModes())
            modes.add(new DisplayModeMatrix.Mode(mode.getModeId(), mode.getPhysicalWidth(),
                    mode.getPhysicalHeight(), mode.getRefreshRate()));
        int activeId = physicalDisplay.getMode().getModeId();
        boolean[] dimmed = dimModeColumns();
        int index = 0;
        for (DisplayModeMatrix.Row data : DisplayModeMatrix.rows(modes)) {
            LinearLayout row = matrixRow(data);
            row.setBackgroundColor(index++ % 2 == 0 ? 0xff192b3b : 0xff142433);
            for (int column = 0; column < DisplayModeMatrix.RATES.length; column++) {
                List<DisplayModeMatrix.Mode> entries = data.cell(column);
                boolean current = false;
                for (DisplayModeMatrix.Mode mode : entries) if (mode.id == activeId) current = true;
                String value = entries.isEmpty() ? "—" : current ? "●" : "✓";
                TextView entry = cell(value, 12, !entries.isEmpty());
                entry.setPadding(dp(1), 0, dp(1), 0);
                if (entries.isEmpty() && dimmed[column]) entry.setTextColor(0xff697c8b);
                entry.setContentDescription(data.width + " by " + data.height + ", "
                        + DisplayModeMatrix.RATE_LABELS[column] + " Hz, "
                        + (current ? "current listed mode" : entries.isEmpty() ? "not reported" : "API listed"));
                row.addView(entry, new LinearLayout.LayoutParams(0, -1, 1));
            }
            TextView other = cell(data.otherRates(activeId), 10, !data.cell(-1).isEmpty());
            other.setPadding(dp(1), 0, dp(1), 0);
            row.addView(other, new LinearLayout.LayoutParams(0, -1, 1));
            body.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        return body;
    }
    private void section(LinearLayout parent, String title) {
        TextView heading = text(title, 13);
        heading.setTextColor(Color.rgb(139, 228, 198));
        heading.setPadding(0, dp(8), 0, dp(3));
        parent.addView(heading);
    }
    private void field(LinearLayout parent, String label, Object value) {
        LinearLayout row = new LinearLayout(presentation.getContext());
        TextView name = text(label, 12); name.setTextColor(Color.rgb(168, 193, 212));
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 0.44f));
        row.addView(text(String.valueOf(value), 12), new LinearLayout.LayoutParams(0, -2, 0.56f));
        parent.addView(row);
    }
    private void showDisplayDetails() {
        LinearLayout layout = informationPage("Display details", Page.DETAILS);
        LinearLayout content = vertical();
        LinearLayout columns = new LinearLayout(presentation.getContext());
        LinearLayout left = vertical(), right = vertical();
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1);
        half.setMarginEnd(dp(18)); columns.addView(left, half);
        columns.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        section(left, "ANDROID DEVICE");
        field(left, "Manufacturer / model", Build.MANUFACTURER + " / " + Build.MODEL);
        field(left, "Brand / device", Build.BRAND + " / " + Build.DEVICE);
        field(left, "Product", Build.PRODUCT);
        field(left, "Android release / API", Build.VERSION.RELEASE + " / " + Build.VERSION.SDK_INT);
        section(left, "OUTPUT AND RENDERING");
        field(left, "Current mode", modeInfo(physicalDisplay.getMode()));
        field(left, "Requested mode", modeInfo(requestedMode));
        field(left, "Surface / presentation", surfaceWidth + " × " + surfaceHeight + " / "
                + presentationWidth + " × " + presentationHeight);
        DisplayMetrics metrics = new DisplayMetrics(); physicalDisplay.getRealMetrics(metrics);
        field(left, "Metrics width × height", metrics.widthPixels + " × " + metrics.heightPixels);
        field(left, "Density / DPI / scaled", metrics.density + " / " + metrics.densityDpi + " / " + metrics.scaledDensity);
        field(left, "Physical X / Y DPI", metrics.xdpi + " / " + metrics.ydpi);
        section(right, "DISPLAY");
        field(right, "Name / ID", physicalDisplay.getName() + " / " + physicalDisplay.getDisplayId());
        field(right, "State / rotation / flags", physicalDisplay.getState() + " / " + physicalDisplay.getRotation()
                + " / " + physicalDisplay.getFlags());
        section(right, "PRODUCT INFORMATION");
        if (Build.VERSION.SDK_INT >= 31) {
            DeviceProductInfo product = physicalDisplay.getDeviceProductInfo();
            if (product == null) field(right, "getDeviceProductInfo()", "null");
            else {
                field(right, "Name", product.getName());
                field(right, "Manufacturer PnP ID", product.getManufacturerPnpId());
                field(right, "Product ID", product.getProductId());
                field(right, "Model year", product.getModelYear());
                field(right, "Manufacture year / week", product.getManufactureYear() + " / " + product.getManufactureWeek());
                field(right, "Connection to sink type", product.getConnectionToSinkType());
            }
        } else field(right, "Product information", "unavailable (API 31+)");
        section(right, "HDR CAPABILITIES");
        Display.HdrCapabilities hdr = physicalDisplay.getHdrCapabilities();
        if (hdr == null) field(right, "getHdrCapabilities()", "unavailable");
        else {
            field(right, "HDR type values", Arrays.toString(hdr.getSupportedHdrTypes()));
            field(right, "Max / average luminance", hdr.getDesiredMaxLuminance() + " / " + hdr.getDesiredMaxAverageLuminance());
            field(right, "Minimum luminance", hdr.getDesiredMinLuminance());
        }
        content.addView(columns);
        section(content, "SUPPORTED MODES · EXACT API VALUES");
        LinearLayout table = vertical();
        String[] headings = {"ID", "Resolution", "Exact Hz", "Alternative Hz", "HDR type values"};
        float[] weights = {0.6f, 1.4f, 1, 1.6f, 1};
        modeTableRow(table, headings, weights, true);
        Display.Mode[] modes = physicalDisplay.getSupportedModes().clone();
        Arrays.sort(modes, Comparator.comparingInt(Display.Mode::getPhysicalWidth).reversed()
                .thenComparing(Comparator.comparingInt(Display.Mode::getPhysicalHeight).reversed())
                .thenComparingDouble(Display.Mode::getRefreshRate).thenComparingInt(Display.Mode::getModeId));
        if (modes.length == 0) field(table, "getSupportedModes()", "[]");
        for (Display.Mode mode : modes) modeTableRow(table, new String[]{String.valueOf(mode.getModeId()),
                mode.getPhysicalWidth() + " × " + mode.getPhysicalHeight(), Float.toString(mode.getRefreshRate()),
                Build.VERSION.SDK_INT >= 31 ? Arrays.toString(mode.getAlternativeRefreshRates()) : "unavailable (API 31+)",
                Build.VERSION.SDK_INT >= 34 ? Arrays.toString(mode.getSupportedHdrTypes()) : "unavailable (API 34+)"}, weights, false);
        content.addView(table);
        modeScroll = apiColumn(content);
        layout.addView(modeScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        layout.addView(text("↑ ↓ Scroll when needed · Exact API output keeps the original object strings", 11));
        actions(layout, "Exact API output", this::showExactOutput, "Back to tester", this::showMain);
    }
    private void modeTableRow(LinearLayout table, String[] values, float[] weights, boolean heading) {
        LinearLayout row = new LinearLayout(presentation.getContext());
        row.setBackgroundColor(table.getChildCount() % 2 == 0 ? 0xff192b3b : 0xff142433);
        for (int i = 0; i < values.length; i++) {
            TextView value = cell(values[i], 11, heading);
            value.setPadding(dp(3), dp(1), dp(3), dp(1));
            value.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
            row.addView(value, new LinearLayout.LayoutParams(0, -2, weights[i]));
        }
        table.addView(row);
    }

    private void showExactOutput() {
        page = Page.EXACT; stats = null; dumpColumn = false; primaryAction = null;
        LinearLayout layout = panel();
        layout.setBackgroundColor(Color.rgb(16, 28, 41));
        layout.addView(text("Exact API output", 21));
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
        detailsBack = new Button(presentation.getContext()); detailsBack.setText("Back to display details");
        detailsBack.setOnClickListener(v -> showDisplayDetails());
        layout.addView(detailsBack);
        layout.addView(text("← → Column · ↑ ↓ Scroll when needed · Back returns to display details", 11));
        // Details use all available pixels; the diagnostic pattern screen keeps its fixed size.
        setContentWithResolutionBackground(layout, true);
        detailsBack.requestFocus();
        layout.post(() -> {
            if (page != Page.EXACT || modeScroll == null || dumpScroll == null) return;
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
            if (page != Page.TESTER) {
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    if (page == Page.EXACT) showDisplayDetails(); else showMain();
                }
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (presentation == null) return super.dispatchKeyEvent(event);
        View focused = presentation.getWindow().getDecorView().findFocus();
        boolean direction = key == KeyEvent.KEYCODE_DPAD_DOWN || key == KeyEvent.KEYCODE_DPAD_UP
                || key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (page != Page.EXACT && modeScroll != null && primaryAction != null
                && (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                int sign = key == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1;
                if (modeScroll.hasFocus()) {
                    if (modeScroll.canScrollVertically(sign)) modeScroll.smoothScrollBy(0, sign * dp(80));
                    else if (sign > 0) primaryAction.requestFocus();
                } else if (sign < 0) modeScroll.requestFocus();
            }
            return true;
        }
        if (page == Page.EXACT && modeScroll != null && direction) {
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
            if (presentation != null) restorePage = page;
            release();
            createPresentation(holder, w, h);
        }
        updateStats(); Log.i(TAG, "surface=" + w + "x" + h);
    }
    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        if (presentation != null) restorePage = page;
        release();
    }
    @Override protected void onDestroy() { if (displayManager != null) displayManager.unregisterDisplayListener(displayListener); release(); super.onDestroy(); }
    private void release() {
        stats = null; details = null; detailDump = null; detailsHeader = null; detailsBack = null;
        page = Page.TESTER; primaryAction = null; modeScroll = null; dumpScroll = null; presentationWidth = 0; presentationHeight = 0;
        if (presentation != null) { presentation.dismiss(); presentation = null; }
        if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
    }
}
