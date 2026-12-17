package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * The pairing QR code on Home's top row: the real code to scan, drawn from its matrix with whole-pixel modules so it stays crisp at
 * a small size, on a white card that doubles as the quiet zone. It shows the same link as the big dialog; pressing it opens that dialog.
 * With no link it is a dim card that says why ("No network"), never the word "QR" in place of a code.
 */
final class PhoneQrTileView extends View {
    /** Empty modules kept around the code, inside the white card. Readers want four; a card on a bright tile works with two. */
    static final int QUIET_MODULES = 2;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int focusColor;
    private BitMatrix modules;
    private String link, reason = "";

    PhoneQrTileView(Context context, int focusColor) {
        super(context);
        this.focusColor = focusColor;
        setFocusable(true); setClickable(true);
    }

    /** The link the code stands for, or null for none, with the few words that say why (empty while it has not tried yet). */
    void setLink(String value, String why) {
        if (Objects.equals(value, link) && Objects.equals(why, reason)) return;
        link = value; reason = why;
        modules = null;
        if (value != null) {
            try {
                Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
                hints.put(EncodeHintType.MARGIN, 0);
                hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.L);
                modules = new MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 0, 0, hints);
            } catch (Exception cannotEncode) { modules = null; }
        }
        invalidate();
    }

    /** The edge length, in whole pixels per module, that a tile of this size can draw the current code at (0 with no code). */
    int pixelsPerModule() {
        return modules == null ? 0 : Math.max(1, Math.min(getWidth(), getHeight()) / (modules.getWidth() + 2 * QUIET_MODULES));
    }

    @Override protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(modules == null ? 0xff3a4552 : 0xffffffff);
        canvas.drawRoundRect(0, 0, w, h, 6 * d, 6 * d, paint);
        if (modules != null) {
            int n = modules.getWidth(), cell = pixelsPerModule(), size = cell * n;
            float left = (w - size) / 2f, top = (h - size) / 2f;
            paint.setColor(0xff101820);
            paint.setAntiAlias(false);
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++)
                    if (modules.get(x, y)) canvas.drawRect(left + x * cell, top + y * cell, left + (x + 1) * cell, top + (y + 1) * cell, paint);
            paint.setAntiAlias(true);
        } else {
            TextPaint words = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            words.setColor(0xffffffff); words.setTextSize(12 * d);
            StaticLayout lines = StaticLayout.Builder.obtain(reason, 0, reason.length(), words, Math.max(1, w - Math.round(6 * d)))
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
            canvas.save(); canvas.translate(3 * d, (h - lines.getHeight()) / 2f); lines.draw(canvas); canvas.restore();
        }
        if (isFocused()) {
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(3 * d); paint.setColor(focusColor);
            canvas.drawRoundRect(1.5f * d, 1.5f * d, w - 1.5f * d, h - 1.5f * d, 6 * d, 6 * d, paint);
        }
    }

    @Override protected void onFocusChanged(boolean gain, int direction, android.graphics.Rect previously) {
        super.onFocusChanged(gain, direction, previously);
        invalidate();
    }
}
