package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import static org.junit.Assert.*;

/** The tile on the top row must be a code a phone can read: draw it the size it has on a 1080p TV and decode the pixels back. */
@RunWith(RobolectricTestRunner.class) @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)   // real pixels: the legacy mode draws nothing
public class PhoneQrTileViewTest {
    private static final String LINK = "http://192.168.4.61:8765/#HkvM4HsXK2-UCNAbTFsys8glyq6G2QbL";

    private String decode(PhoneQrTileView tile, int edge) throws Exception {
        tile.measure(android.view.View.MeasureSpec.makeMeasureSpec(edge, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(edge, android.view.View.MeasureSpec.EXACTLY));
        tile.layout(0, 0, edge, edge);
        Bitmap bitmap = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xff101a23);   // the dark Home background around the white card
        tile.draw(new Canvas(bitmap));
        int[] pixels = new int[edge * edge];
        bitmap.getPixels(pixels, 0, edge, 0, 0, edge, edge);
        return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(edge, edge, pixels)))).getText();
    }

    @Test public void theDrawnTileDecodesToTheLinkAtTheSizeItHasOnTheTv() throws Exception {
        PhoneQrTileView tile = new PhoneQrTileView(RuntimeEnvironment.getApplication(), 0xffffffff);
        tile.setLink(LINK, "");
        assertEquals(LINK, decode(tile, 120));   // 60 dp at 2x
        assertTrue("modules of at least 3 px", tile.pixelsPerModule() >= 3);
    }

    @Test public void aSmallerScreenStillDecodes() throws Exception {
        PhoneQrTileView tile = new PhoneQrTileView(RuntimeEnvironment.getApplication(), 0xffffffff);
        tile.setLink(LINK, "");
        assertEquals(LINK, decode(tile, 90));
    }

    @Test public void noLinkDrawsAPlaceholderNotACode() throws Exception {
        PhoneQrTileView tile = new PhoneQrTileView(RuntimeEnvironment.getApplication(), 0xffffffff);
        tile.setLink(null, "No network");
        assertEquals(0, tile.pixelsPerModule());
        try { decode(tile, 120); fail("a placeholder must not decode"); } catch (com.google.zxing.NotFoundException expected) { }
    }

    @Test public void aNewLinkReplacesTheOldCode() throws Exception {
        PhoneQrTileView tile = new PhoneQrTileView(RuntimeEnvironment.getApplication(), 0xffffffff);
        tile.setLink(LINK, "");
        String other = "http://192.168.4.61:8765/#ZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZ";
        tile.setLink(other, "");
        assertEquals(other, decode(tile, 120));
    }

    /** Writes the two cards to the build folder for a person to look at, and checks the words stay inside the 60 dp card. */
    @Test @org.robolectric.annotation.Config(qualifiers = "xhdpi") public void theReasonFitsInsideTheCard() throws Exception {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            for (int text : new int[]{R.string.hb_phone_tile_no_network, R.string.hb_phone_tile_off}) {
                PhoneQrTileView tile = new PhoneQrTileView(RuntimeEnvironment.getApplication(), 0xffffffff);
                tile.setLink(null, RuntimeEnvironment.getApplication().getString(text));
                tile.layout(0, 0, 120, 120);
                Bitmap bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888);
                tile.draw(new Canvas(bitmap));
                int bright = 0;
                for (int y = 0; y < 120; y++) for (int x = 0; x < 120; x++) if ((bitmap.getPixel(x, y) & 0xff) > 0xc0) {
                    bright++;
                    assertTrue(language + " words touch the card's edge at " + x + "," + y, x >= 4 && x < 116 && y >= 4 && y < 116);
                }
                assertTrue("the words are drawn", bright > 60);
                java.io.File out = new java.io.File("build/reports/phone-tile"); out.mkdirs();
                try (java.io.FileOutputStream png = new java.io.FileOutputStream(new java.io.File(out, language + "-" + RuntimeEnvironment.getApplication().getResources().getResourceEntryName(text) + ".png"))) { bitmap.compress(Bitmap.CompressFormat.PNG, 100, png); }
            }
        }
    }
}
