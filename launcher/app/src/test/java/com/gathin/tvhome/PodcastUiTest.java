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
        content=new PodcastExpanded(host,new Bundle(),false);
    }
    @After public void close(){if(content!=null)content.close();if(activity!=null)activity.destroy();}
    @Test public void wideLibraryAndEpisodesScrollIndependently(){LinearLayout panels=ReflectionHelpers.getField(content,"libraryPanels");assertTrue(panels.getChildAt(0) instanceof ScrollView);assertTrue(panels.getChildAt(1) instanceof ScrollView);assertNotSame(panels.getChildAt(0),panels.getChildAt(1));}
    @Test public void unchangedStateDoesNotRewriteAccessibleText(){
        TextView now=ReflectionHelpers.getField(content,"now");int[] writes={0};
        now.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){writes[0]++;}public void afterTextChanged(Editable e){}});
        ReflectionHelpers.callInstanceMethod(content,"update");ReflectionHelpers.callInstanceMethod(content,"update");
        assertEquals(0,writes[0]);
    }
    /** 9 Dec 2026: the playing row kept its Play icon and pressing it again did nothing, so a person could not pause. */
    @Test public void playingEpisodeRowShowsPauseAndPausesOnTap(){
        var a=new PodcastFeed.Episode("a","Episode A","https://example.com/a.mp3","");var b=new PodcastFeed.Episode("b","Episode B","https://example.com/b.mp3","");
        PodcastStore store=ReflectionHelpers.getField(content,"store");store.subscribe(new PodcastFeed.Feed("https://example.com/f","Show",java.util.List.of(a,b)));
        ReflectionHelpers.setField(content,"selected","https://example.com/f");ReflectionHelpers.callInstanceMethod(content,"render");
        java.util.Map<String,Button> rows=ReflectionHelpers.getField(content,"rowPlay");assertEquals(java.util.List.of("a","b"),new java.util.ArrayList<>(rows.keySet()));
        String play=activity.get().getString(R.string.hb_pc_play),pause=activity.get().getString(R.string.hb_pc_pause);
        androidx.media3.exoplayer.ExoPlayer player=new androidx.media3.exoplayer.ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build();
        try{
            content.rowPlayer=player;
            player.setMediaItem(PodcastService.item(a));player.setPlayWhenReady(true);
            ReflectionHelpers.callInstanceMethod(content,"syncRows");
            assertTrue("playing row is Pause",rows.get("a").getContentDescription().toString().startsWith(pause));
            assertTrue("other row stays Play",rows.get("b").getContentDescription().toString().startsWith(play));
            rows.get("a").performClick();
            assertFalse("tap on the playing row pauses",player.getPlayWhenReady());
            assertTrue("row returns to Play",rows.get("a").getContentDescription().toString().startsWith(play));
        }finally{content.rowPlayer=null;player.release();}
    }
    @Test public void wideLibraryStartsAtTopAndDoesNotInitiallyFocusFeedEntry(){
        EditText address=ReflectionHelpers.getField(content,"address");
        LinearLayout setup=ReflectionHelpers.getField(content,"setup");assertEquals(View.GONE,setup.getVisibility());
        assertTrue(content.back()==false);
        assertFalse(address.hasFocus());
    }
}
