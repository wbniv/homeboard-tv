package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.view.KeyEvent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * Regression, Cast1 2026-12-19: with no remote-button feature configured the Home button helper drops
 * FLAG_REQUEST_FILTER_KEY_EVENTS, so onKeyEvent never ran and the remote's keys went to the pairing screen below,
 * which closed and showed a new code. The keypad now asks for keys while it shows and gives them back when it hides
 * (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, step 4).
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class PairingKeypadKeysTest {
    private static KeyEvent down(int code) { return new KeyEvent(KeyEvent.ACTION_DOWN, code); }

    @Test public void theKeypadFiltersKeysOnlyWhileItShows() {
        HomeKeyService service = Robolectric.buildService(HomeKeyService.class).get();
        service.setServiceInfo(new AccessibilityServiceInfo());   // no remote-button feature: keys are not filtered
        assertFalse(service.filtersKeys());
        PairingKeypadOverlay overlay = new PairingKeypadOverlay(service, service::pairingKeysNeeded);
        String[] typed = new String[1];
        overlay.showKeypad(PairingKeypad.Field.CODE, "Type the code", new PairingKeypadOverlay.Listener() {
            @Override public void entered(String value) { typed[0] = value; }
            @Override public void cancelled() { }
        });
        assertTrue("the keypad needs the remote's keys", service.filtersKeys());
        assertTrue("Right moves on the keypad, not on Settings", overlay.onKey(down(KeyEvent.KEYCODE_DPAD_RIGHT)));
        overlay.hide();
        assertFalse("hidden, the helper filters nothing again", service.filtersKeys());
        assertFalse(overlay.onKey(down(KeyEvent.KEYCODE_DPAD_RIGHT)));
    }

    @Test public void aHintWithAMenuActionFiltersAndAPlainHintDoesNot() {
        HomeKeyService service = Robolectric.buildService(HomeKeyService.class).get();
        service.setServiceInfo(new AccessibilityServiceInfo());
        PairingKeypadOverlay overlay = new PairingKeypadOverlay(service, service::pairingKeysNeeded);
        overlay.showHint("Choose Pair device with pairing code", () -> { });
        assertTrue(service.filtersKeys());
        overlay.showHint("Pairing…", null);
        assertFalse(service.filtersKeys());
        overlay.hide();
    }
}
