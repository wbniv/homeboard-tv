package com.gathin.tvhome;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class SkipMarkTest {
    @Test public void signedDistanceIsVisualAndSpokenDirectionRemainsClear() {
        SkipMark mark=new SkipMark(RuntimeEnvironment.getApplication());
        mark.jump(1_243_000,760_000,4_000_000,true);
        assertTrue(mark.description(false).contains("-8:03"));
        assertTrue(mark.getContentDescription().toString().contains("Back 8:03"));
        mark.position(760_000,false);
        assertTrue(mark.description(false).contains("12:40"));
        mark.jump(760_000,1_243_000,4_000_000,true);
        assertTrue(mark.description(false).contains("+8:03"));
        assertTrue(mark.getContentDescription().toString().contains("Forward 8:03"));
    }
    @Test public void destinationLabelStaysInsideBothEndsOfTimeline() {
        assertEquals(62f,SkipMark.labelX(400,100,12,0),0.01f);
        assertEquals(338f,SkipMark.labelX(400,100,12,400),0.01f);
        assertEquals(200f,SkipMark.labelX(400,100,12,200),0.01f);
    }
}
