package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Stable comparison axes; reported modes and exact rates remain intact. */
final class DisplayModeMatrix {
    static final float[] RATES = {23.976f, 24f, 25f, 29.97f, 30f, 50f,
            59.94f, 60f, 90f, 100f, 119.88f, 120f, 144f, 165f, 240f};
    static final String[] RATE_LABELS = {"23.976", "24", "25", "29.97", "30", "50",
            "59.94", "60", "90", "100", "119.88", "120", "144", "165", "240"};
    private static final int[][] RESOLUTIONS = {{7680, 4320}, {4096, 2160}, {3840, 2160},
            {2560, 1440}, {1920, 1080}, {1280, 720}};

    static final class Mode {
        final int id, width, height;
        final float rate;
        Mode(int id, int width, int height, float rate) {
            this.id = id; this.width = width; this.height = height; this.rate = rate;
        }
    }
    static final class Row {
        final int width, height;
        final List<Mode> modes = new ArrayList<>();
        Row(int width, int height) { this.width = width; this.height = height; }
        String tag() {
            String tag = "";
            if (width == 7680 && height == 4320) tag = "8K";
            else if (width == 4096 && height == 2160) tag = "DCI 4K";
            else if (width == 3840 && height == 2160) tag = "4K";
            else if (width == 2560 && height == 1440) tag = "QHD";
            else if (width == 1920 && height == 1080) tag = "FullHD";
            else if (width == 1280 && height == 720) tag = "HD";
            return tag;
        }
        List<Mode> cell(int column) {
            List<Mode> result = new ArrayList<>();
            for (Mode mode : modes) if (column(mode.rate) == column) result.add(mode);
            return result;
        }
        String otherRates(int activeId) {
            List<Float> rates = new ArrayList<>();
            for (Mode mode : cell(-1)) if (!rates.contains(mode.rate)) rates.add(mode.rate);
            rates.sort(Float::compare);
            StringBuilder result = new StringBuilder();
            for (float rate : rates) {
                if (result.length() > 0) result.append("\n");
                boolean active = false;
                for (Mode mode : cell(-1)) if (mode.rate == rate && mode.id == activeId) active = true;
                result.append(active ? "● " : "").append(Float.toString(rate));
            }
            return result.length() == 0 ? "—" : result.toString();
        }
    }
    /** Published video-spec context; this never overrides an API-reported mode. */
    static int publishedVideoLimitFps(String manufacturer, String model) {
        if (!"Google".equalsIgnoreCase(manufacturer)) return 0;
        return "Chromecast".equalsIgnoreCase(model) || "Chromecast HD".equalsIgnoreCase(model) ? 60 : 0;
    }
    static boolean dimColumn(String manufacturer, String model, float rate, boolean reported) {
        int limit = publishedVideoLimitFps(manufacturer, model);
        return limit > 0 && rate > limit && !reported;
    }
    static int column(float rate) {
        for (int i = 0; i < RATES.length; i++) if (Math.abs(rate - RATES[i]) <= 0.0005f) return i;
        return -1;
    }
    static List<Row> rows(List<Mode> modes) {
        List<Row> rows = new ArrayList<>();
        for (int[] size : RESOLUTIONS) rows.add(new Row(size[0], size[1]));
        List<Row> extra = new ArrayList<>();
        for (Mode mode : modes) {
            Row target = null;
            for (Row row : rows) if (row.width == mode.width && row.height == mode.height) target = row;
            if (target == null) {
                for (Row row : extra) if (row.width == mode.width && row.height == mode.height) target = row;
                if (target == null) { target = new Row(mode.width, mode.height); extra.add(target); }
            }
            target.modes.add(mode);
        }
        extra.sort(Comparator.<Row>comparingLong(row -> (long) row.width * row.height).reversed()
                .thenComparingInt(row -> row.width).thenComparingInt(row -> row.height));
        rows.addAll(extra);
        return rows;
    }
}
