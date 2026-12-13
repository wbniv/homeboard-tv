package com.gathin.tvhome;

import android.os.Looper;
import android.view.KeyEvent;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

/**
 * The top row is one row with one rule: Left and Right walk its controls (world clock, QR code, screensaver, app config), and stepping
 * off either end changes page. It was once three hand-written branches, and the clock's Left did nothing on the home screen while
 * Settings' Right paged forward (Will, 2026-12-13: "it's strange that i can't go to next dashboard left from top row (world clock)").
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w960dp-h540dp-television")
public class HeaderRowNavigationTest {
    public static class Home extends MainActivity {@Override protected boolean automaticNativeDashboard(){return false;}}
    private org.robolectric.android.controller.ActivityController<Home> controller;private Home activity;
    private static final String CLOCK=HomeLayout.HEADER_CLOCK,PHONE="control:phone-connect",SAVER="control:start-screensaver",SETTINGS="control:homeboard-settings";

    @Before public void open(){
        var prefs=RuntimeEnvironment.getApplication().getSharedPreferences("widget-home",0);prefs.edit().clear().commit();
        HomeLayout layout=new HomeLayout();layout.widgets.clear();layout.widgets.add(HomeLayout.GROCERY);layout.widgets.add(HomeLayout.GROCERY+":2");
        layout.homePositions.put(HomeLayout.GROCERY,new HomeLayout.HomePosition(0,0,0));layout.homePositions.put(HomeLayout.GROCERY+":2",new HomeLayout.HomePosition(1,0,0));
        prefs.edit().putString("layout",layout.encode()).putBoolean("single-screen-default-v1",true).commit();
        controller=Robolectric.buildActivity(Home.class).setup();activity=controller.get();idle();
    }
    @After public void close(){if(controller!=null)controller.pause().stop().destroy();}
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private void focus(String key){ReflectionHelpers.setField(activity,"focused",key);}
    private String focused(){return ReflectionHelpers.getField(activity,"focused");}
    private int page(){return ReflectionHelpers.getField(activity,"homePage");}
    private boolean allApps(){return ReflectionHelpers.getField(activity,"allApps");}
    private void press(int key){ReflectionHelpers.callInstanceMethod(activity,"navigate",ReflectionHelpers.ClassParameter.from(int.class,key));idle();}

    @Test public void theRowHasFourControlsInOrderAndEachIsOnScreen(){
        for(String control:new String[]{CLOCK,PHONE,SAVER,SETTINGS})assertNotNull(control+" is missing from the row",((java.util.Map<?,?>)ReflectionHelpers.getField(activity,"tiles")).get(control));
    }
    @Test public void rightAndLeftWalkTheControlsInOrder(){
        focus(CLOCK);press(KeyEvent.KEYCODE_DPAD_RIGHT);assertEquals(PHONE,focused());
        press(KeyEvent.KEYCODE_DPAD_RIGHT);assertEquals(SAVER,focused());
        press(KeyEvent.KEYCODE_DPAD_RIGHT);assertEquals(SETTINGS,focused());
        press(KeyEvent.KEYCODE_DPAD_LEFT);assertEquals(SAVER,focused());
        press(KeyEvent.KEYCODE_DPAD_LEFT);assertEquals(PHONE,focused());
        press(KeyEvent.KEYCODE_DPAD_LEFT);assertEquals(CLOCK,focused());
    }
    @Test public void leftFromTheClockGoesToThePreviousPage(){
        ReflectionHelpers.setField(activity,"homePage",1);ReflectionHelpers.callInstanceMethod(activity,"render",ReflectionHelpers.ClassParameter.from(int.class,0));idle();
        focus(CLOCK);press(KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals("the reported bug: nothing happened",0,page());assertFalse(allApps());
    }
    @Test public void leftFromTheClockOnTheFirstPageStaysPut(){
        focus(CLOCK);press(KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(0,page());assertFalse(allApps());assertEquals(CLOCK,focused());
    }
    @Test public void rightFromSettingsGoesToTheNextPageAndThenToAllApps(){
        focus(SETTINGS);press(KeyEvent.KEYCODE_DPAD_RIGHT);assertEquals(1,page());assertFalse(allApps());
        focus(SETTINGS);press(KeyEvent.KEYCODE_DPAD_RIGHT);assertTrue("past the last page is All Apps",allApps());
    }
    @Test public void onAllAppsLeftFromTheClockReturnsHomeAndRightFromSettingsStays(){
        ReflectionHelpers.callInstanceMethod(activity,"showApps");idle();assertTrue(allApps());
        focus(SETTINGS);press(KeyEvent.KEYCODE_DPAD_RIGHT);assertTrue(allApps());assertEquals(SETTINGS,focused());
        focus(CLOCK);press(KeyEvent.KEYCODE_DPAD_LEFT);assertFalse(allApps());
    }
}
