package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * What the scrubber really draws, as pixels (Will, on his Pixel: "after i release my finger from the new point, the line from current to point
 * goes black"). The line between the dot and the target must stay mint from the finger going down, through the release, until the TV arrives.
 */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScrubberViewTest {
    private static final int W = 360, H = 64;
    private ScrubberView view;
    private long target = -1;

    @Before public void setUp() {
        view = new ScrubberView(RuntimeEnvironment.getApplication());
        view.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, W, H);
        view.setPlayback(20_000, 100_000, true);   // the dot at 20 %
        view.listener = new ScrubberView.Listener() {
            public void onScrub(long ms) { }
            public void onSeek(long ms) { target = ms; }
            public void onCancel() { }
        };
    }

    private Bitmap draw() {
        Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFF101A23);
        view.draw(new Canvas(bitmap));
        return bitmap;
    }

    private boolean mint(int pixel) { int r = (pixel >> 16) & 255, g = (pixel >> 8) & 255, b = pixel & 255; return g > 180 && r < 190 && b > 150 && g > r + 40; }
    private boolean black(int pixel) { return (pixel & 0xFFFFFF) < 0x080808; }

    /** Mint and black pixels in the stretch between the dot (20 %) and a ring at {@code toFraction}, along the track's row. */
    private int[] between(Bitmap bitmap, float toFraction) {
        int row = (int) (H * 0.62f), from = (int) (14 + 0.2f * (W - 28)) + 14, to = (int) (14 + toFraction * (W - 28)) - 14, mint = 0, black = 0;
        for (int x = from; x < to; x++) for (int y = row - 1; y <= row + 1; y++) { int p = bitmap.getPixel(x, y); if (mint(p)) mint++; if (black(p)) black++; }
        return new int[]{mint, black};
    }

    private void touch(int action, float x) {
        MotionEvent event = MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), action, x, H * 0.62f, 0);
        view.dispatchTouchEvent(event); event.recycle();
    }

    @Test public void theLineIsMintWhileTheFingerIsDown() {
        touch(MotionEvent.ACTION_DOWN, 14 + 0.6f * (W - 28));
        int[] pixels = between(draw(), 0.6f);
        assertTrue("a mint line from the dot to the finger: " + pixels[0], pixels[0] > 20);
        assertEquals("nothing black on it", 0, pixels[1]);
    }

    @Test public void theLineStaysMintTheMomentTheFingerLifts() {
        touch(MotionEvent.ACTION_DOWN, 14 + 0.6f * (W - 28));
        touch(MotionEvent.ACTION_UP, 14 + 0.6f * (W - 28));
        assertEquals("one seek, on release", 60_000, target, 800);
        // No refresh from the screen has happened yet: the view itself must hold the ring and the line.
        int[] pixels = between(draw(), 0.6f);
        assertTrue("the dashed line is still there after the release: " + pixels[0], pixels[0] > 10);
        assertEquals("and never goes black", 0, pixels[1]);
    }

    @Test public void thePendingLineStaysMintUntilTheTvArrives() {
        view.setPending(60_000);
        for (int frame = 0; frame < 5; frame++) {   // the dashes flow, so the pixels differ frame to frame: every frame must have a line
            int[] pixels = between(draw(), 0.6f);
            assertTrue("frame " + frame + " has a mint line: " + pixels[0], pixels[0] > 10);
            assertEquals(0, pixels[1]);
            SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 90);
        }
    }

    @Test public void noTargetMeansNoLineBetweenTheDotAndNothing() {
        int[] pixels = between(draw(), 0.6f);
        assertEquals("only the dark track there", 0, pixels[0]);
    }
}
