package com.gathin.tvhome;

/**
 * Debug only, read-only: opens TV cleanup on a paired test TV; its inspection also logs memory, processes, services and
 * storage (CleanupRehearsalApp.MEASURE), for the review of a TV's own apps. Changes nothing.
 */
public class CleanupMeasureActivity extends CleanupInfoProbeActivity {
    @Override protected void onCreate(android.os.Bundle state) {
        CleanupRehearsalApp.measure = true;
        super.onCreate(state);
    }
}
