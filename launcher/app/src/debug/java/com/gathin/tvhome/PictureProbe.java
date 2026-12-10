package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Debug only: looks at the pixels the screen is actually showing, because "pictures displayed" counted by libvlc does not say
 * whether they are right (a mostly flat gray picture passed every coverage run). Copies the window, including video surfaces,
 * and reports how flat it is and whether bright text-like pixels sit in its lower part.
 */
final class PictureProbe {
    /** flat: share of pixels in the most common colour (quantised), brightLow: bright pixels in the lowest third. */
    record Stats(float flat, int brightLow, float meanLuma, int width, int height, boolean ok) {
        @Override public String toString() {
            return String.format(java.util.Locale.ROOT, "flat=%.2f brightLow=%d luma=%.0f size=%dx%d%s", flat, brightLow, meanLuma, width, height, ok ? "" : " COPY-FAILED");
        }
    }

    private PictureProbe() { }

    /** Copies the window region {@code area} (null: all of it) and calls {@code done} on the main thread. */
    static void capture(Activity activity, Rect area, Consumer<Stats> done) {
        Handler main = new Handler(Looper.getMainLooper());
        Rect rect = area != null ? area : new Rect(0, 0, activity.getWindow().getDecorView().getWidth(), activity.getWindow().getDecorView().getHeight());
        if (rect.width() <= 0 || rect.height() <= 0) { done.accept(new Stats(0, 0, 0, 0, 0, false)); return; }
        Bitmap bitmap = Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(activity.getWindow(), rect, bitmap, result -> {
                if (result != PixelCopy.SUCCESS) { done.accept(new Stats(0, 0, 0, rect.width(), rect.height(), false)); return; }
                done.accept(analyse(bitmap));
            }, main);
        } catch (IllegalArgumentException e) {
            done.accept(new Stats(0, 0, 0, rect.width(), rect.height(), false));
        }
    }

    static Stats analyse(Bitmap source) {
        Bitmap small = Bitmap.createScaledBitmap(source, Math.min(240, source.getWidth()), Math.min(135, source.getHeight()), true);
        int w = small.getWidth(), h = small.getHeight();
        Map<Integer, Integer> counts = new HashMap<>();
        double luma = 0;
        int bright = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = small.getPixel(x, y);
                int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                counts.merge(((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4), 1, Integer::sum);
                double l = 0.299 * r + 0.587 * g + 0.114 * b;
                luma += l;
                if (y >= h * 2 / 3 && l > 200) bright++;
            }
        }
        int top = 0;
        for (int n : counts.values()) top = Math.max(top, n);
        return new Stats(top / (float) (w * h), bright, (float) (luma / (w * h)), source.getWidth(), source.getHeight(), true);
    }
}
