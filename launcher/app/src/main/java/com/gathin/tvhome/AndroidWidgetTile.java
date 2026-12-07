package com.gathin.tvhome;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.LinearLayout;

/** Host selection is keyboard-owned; live RemoteViews retain Android touch dispatch. */
final class AndroidWidgetTile extends LinearLayout {
    boolean providerLive;
    AndroidWidgetTile(Context context) { super(context); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }

    @Override public boolean onTouchEvent(MotionEvent event) {
        // An unhandled provider gesture is inert, not a click on the host's expand action.
        // Keyboard and accessibility performClick on the host still use its normal listener.
        return providerLive || super.onTouchEvent(event);
    }
}
