package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** The Devices panel's longer labels were cut on Cast1 (2026-12-19) when four equal buttons shared a row. */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w960dp-h540dp-television-xhdpi")
public class PanelButtonsTest {
    private static final int WIDTH = 2 * 692, HEIGHT = 2 * 48;

    private static LinearLayout panel(Context c, String... labels) {
        LinearLayout panel = new LinearLayout(c); panel.setOrientation(LinearLayout.VERTICAL);
        List<View> buttons = new ArrayList<>();
        for (String label : labels) { TextView b = new TextView(c); b.setText(label); b.setTextSize(17); b.setGravity(Gravity.CENTER); buttons.add(b); }
        PanelButtons.add(panel, buttons, WIDTH, HEIGHT, 28, 12);
        panel.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        panel.layout(0, 0, WIDTH, panel.getMeasuredHeight());
        return panel;
    }
    private static int check(String what, LinearLayout panel) {
        int seen = 0;
        for (int r = 0; r < panel.getChildCount(); r++) {
            LinearLayout row = (LinearLayout) panel.getChildAt(r);
            for (int i = 0; i < row.getChildCount(); i++, seen++) {
                TextView b = (TextView) row.getChildAt(i);
                assertEquals(what + ": one line: " + b.getText(), 1, b.getLineCount());
                assertTrue(what + ": inside the panel: " + b.getText(), b.getRight() <= WIDTH);
                assertTrue(what + ": not cut: " + b.getText(), b.getLayout().getHeight() <= b.getHeight());
            }
        }
        return seen;
    }

    @Test public void everyLabelOfThePhonePanelsShowsWholeInBothLanguages() {
        for (String language : new String[]{"en", "th"}) {
            RuntimeEnvironment.setQualifiers("+" + language);
            Context c = RuntimeEnvironment.getApplication();
            List<String> most = new ArrayList<>();   // eight paired phones and five connected devices: the longest the panel gets
            for (int i = 1; i <= 8; i++) most.add(c.getString(R.string.hb_phone_remove, i));
            for (int i = 1; i <= 5; i++) most.add(c.getString(R.string.hb_phone_disconnect, i));
            List<String> one = new ArrayList<>(List.of(most.get(0), most.get(8)));
            for (List<String> labels : List.of(one, most)) {
                labels.add(c.getString(R.string.hb_phone_remove_all)); labels.add(c.getString(R.string.hb_phone_stop)); labels.add(c.getString(R.string.hb_phone_devices_back));
                assertEquals(labels.size(), check(language + " " + labels.size(), panel(c, labels.toArray(new String[0]))));
            }
            assertEquals(3, check(language + " code panel", panel(c, c.getString(R.string.hb_phone_dashboard), c.getString(R.string.hb_phone_devices_button, 1), c.getString(R.string.hb_phone_stop))));
        }
        RuntimeEnvironment.setQualifiers("+en");
    }

    @Test public void aFewShortButtonsShareOneRowEqually() {
        LinearLayout panel = panel(RuntimeEnvironment.getApplication(), "Remove", "Cancel");
        assertEquals(1, panel.getChildCount());
        LinearLayout row = (LinearLayout) panel.getChildAt(0);
        assertEquals(WIDTH / 2, row.getChildAt(0).getWidth()); assertEquals(WIDTH / 2, row.getChildAt(1).getWidth());
    }
}
