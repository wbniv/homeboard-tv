package com.gathin.tvhome;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Debug only, for {@link CleanupRehearsalActivity}: Homeboard with Home settings → TV cleanup opened, the real screens. */
public class CleanupReopenActivity extends MainActivity {
    private boolean opened;

    /** Never the household's widget host, so nothing a test does here can delete a real widget. */
    @Override int androidWidgetHostId() { return 8729; }

    private void call(String name) throws Exception { Method m = MainActivity.class.getDeclaredMethod(name); m.setAccessible(true); m.invoke(this); }

    @Override protected void onResume() {
        super.onResume();
        if (opened) return;
        opened = true;
        getWindow().getDecorView().post(() -> {
            try {
                call("homeSettings");
                Field invoking = MainActivity.class.getDeclaredField("invokingMenuAction"); invoking.setAccessible(true);
                invoking.setBoolean(this, true);
                try { call("cleanupInstructions"); } finally { invoking.setBoolean(this, false); }
            } catch (Exception e) { throw new IllegalStateException(e); }
        });
    }
}
