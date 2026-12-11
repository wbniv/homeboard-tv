package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** The phone listener's lifetime rule: alive while any Homeboard screen is in front (Decision 2 reversed). */
public class HomeboardScreensTest {
    @Test public void thePlayerTakingTheScreenFromHomeKeepsThePhoneUntilHomeboardLeaves() {
        HomeboardScreens screens = new HomeboardScreens();
        AtomicInteger ended = new AtomicInteger();
        screens.whenHidden(ended::incrementAndGet);
        screens.started();               // Home
        screens.started();               // the phone starts a video: the player starts before Home stops
        screens.stopped();               // Home stops
        assertTrue(screens.visible());
        assertEquals("a fake player launch must not end the session", 0, ended.get());
        screens.started();               // Back from the player: Home starts again before the player stops
        screens.stopped();
        assertEquals(0, ended.get());
        screens.started();               // and the phone plays another
        screens.stopped();
        screens.stopped();               // Home key from the player: another app takes the screen
        assertFalse(screens.visible());
        assertEquals(1, ended.get());
    }

    @Test public void forgottenListenersAndExtraStopsAreHarmless() {
        HomeboardScreens screens = new HomeboardScreens();
        AtomicInteger ended = new AtomicInteger();
        Runnable listener = ended::incrementAndGet;
        screens.whenHidden(listener);
        screens.forget(listener);
        screens.started();
        screens.stopped();
        screens.stopped();
        assertFalse(screens.visible());
        assertEquals(0, ended.get());
    }
}
