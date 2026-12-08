package com.gathin.tvhome;

import android.app.Activity;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w1000dp-h800dp")
public class PodcastUiTest {
    private org.robolectric.android.controller.ActivityController<Activity> activity;
    private PodcastExpanded content;
    @Before public void open(){
        var c=RuntimeEnvironment.getApplication();c.deleteDatabase("podcasts.db");
        try(var store=new PodcastStore(c)){store.set("initialized","1");}
        activity=Robolectric.buildActivity(Activity.class).create();
        var a=activity.get();a.setTheme(android.R.style.Theme_DeviceDefault_NoActionBar);
        var host=new WidgetExpansion(a,HomeLayout.PODCAST,"Podcasts",PaletteColors.from(0xff101a23),100,0,null,(h,b)->null,()->{},()->{});
        content=new PodcastExpanded(host,new Bundle());
    }
    @After public void close(){if(content!=null)content.close();if(activity!=null)activity.destroy();}
    @Test public void unchangedStateDoesNotRewriteAccessibleText(){
        TextView now=ReflectionHelpers.getField(content,"now");int[] writes={0};
        now.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){writes[0]++;}public void afterTextChanged(Editable e){}});
        ReflectionHelpers.callInstanceMethod(content,"update");ReflectionHelpers.callInstanceMethod(content,"update");
        assertEquals(0,writes[0]);
    }
    @Test public void wideLibraryStartsAtTopAndDoesNotInitiallyFocusFeedEntry(){
        EditText address=ReflectionHelpers.getField(content,"address");
        LinearLayout panels=(LinearLayout)((View)address.getParent()).getParent();
        assertEquals(Gravity.TOP,panels.getGravity()&Gravity.VERTICAL_GRAVITY_MASK);
        assertFalse(address.hasFocus());
    }
}
