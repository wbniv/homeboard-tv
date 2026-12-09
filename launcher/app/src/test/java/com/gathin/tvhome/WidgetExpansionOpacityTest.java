package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

/** 9 Dec 2026: a widget set to low background opacity let the dashboard show through its expanded view and overlap the text; 90% still ghosted on the tablet. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w1000dp-h800dp")
public class WidgetExpansionOpacityTest {
    private ActivityController<Activity> activity;
    private WidgetExpansion expansion(int opacity){
        activity=Robolectric.buildActivity(Activity.class).create();
        var a=activity.get();a.setTheme(android.R.style.Theme_DeviceDefault_NoActionBar);
        return new WidgetExpansion(a,HomeLayout.PODCAST,"Podcasts",PaletteColors.from(0xff101a23),opacity,0,null,(h,b)->null,()->{},()->{});
    }
    private int rootAlpha(WidgetExpansion host){
        View root=ReflectionHelpers.getField(host,"root");
        return ((GradientDrawable)root.getBackground()).getColor().getDefaultColor()>>>24;
    }
    @After public void close(){if(activity!=null)activity.destroy();}
    @Test public void lowWidgetOpacityIsRaisedToTheFloor(){
        var host=expansion(20);
        assertEquals(WidgetExpansion.MIN_OPACITY,host.opacity);
        assertTrue("root fill alpha "+rootAlpha(host),rootAlpha(host)>=Math.round(255*WidgetExpansion.MIN_OPACITY/100f));
    }
    @Test public void fullOpacityStaysFullyOpaque(){
        var host=expansion(100);
        assertEquals(100,host.opacity);
        assertEquals(255,rootAlpha(host));
    }
}
