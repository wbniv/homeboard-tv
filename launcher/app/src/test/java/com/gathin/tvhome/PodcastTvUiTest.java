package com.gathin.tvhome;

import android.app.Activity;
import android.os.Bundle;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** The two-column TV layout of the Podcasts full screen (docs/plans/2026-12-13-podcast-oscilloscope.md). */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w960dp-h540dp-land-television")
public class PodcastTvUiTest {
    /** .invalid never resolves, so the stale-feed case cannot reach the network. */
    private static final String FEED="https://podcast.invalid/f";
    private org.robolectric.android.controller.ActivityController<Activity> activity;
    private PodcastExpanded content;
    private final List<PodcastFeed.Episode> episodes=new ArrayList<>();private boolean shown;

    @Before public void open(){
        var c=RuntimeEnvironment.getApplication();c.deleteDatabase("podcasts.db");
        long now=System.currentTimeMillis(),hour=3_600_000L;
        for(long[] e:new long[][]{{2,304},{6,303},{10,302},{4*24,304},{5*24,301}})episodes.add(new PodcastFeed.Episode("e"+e[0],"Episode published "+e[0]+" hours ago, with a title long enough to need an ellipsis on a television screen","https://example.com/"+e[0]+".mp3","<p>Details "+e[0]+"</p>",now-e[0]*hour,e[1]*1000));
        try(var store=new PodcastStore(c)){store.set("initialized","1");store.subscribe(new PodcastFeed.Feed(FEED,"Show",episodes));store.subscribe(new PodcastFeed.Feed("https://podcast.invalid/g","Another show",List.of()));store.fetched(FEED,now);store.select(HomeLayout.PODCAST,FEED);}
        // No media session in a unit test: binding fails, so the screen stays with no player, as before a connection.
        shadowOf(c).declareComponentUnbindable(new android.content.ComponentName(c,PodcastService.class));
        activity=Robolectric.buildActivity(Activity.class).create();
        assertTrue("the qualifier makes this a TV",TouchUi.television(activity.get()));
        content=build();
    }
    private PodcastExpanded build(){
        var a=activity.get();a.setTheme(android.R.style.Theme_DeviceDefault_NoActionBar);
        var host=new WidgetExpansion(a,HomeLayout.PODCAST,"Podcasts",PaletteColors.from(0xff101a23),100,0,null,(h,b)->null,()->{},()->{});
        var built=new PodcastExpanded(host,new Bundle(),false);
        a.setContentView(built.view());if(!shown){activity.start().resume().visible();shown=true;}shadowOf(Looper.getMainLooper()).idle();
        return built;
    }
    @After public void close(){PodcastTimeline.TIMELINE=true;if(content!=null)content.close();if(activity!=null)activity.destroy();}

    private static List<View> all(View v){List<View> out=new ArrayList<>();out.add(v);if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)out.addAll(all(g.getChildAt(i)));return out;}
    private List<String> texts(){List<String> out=new ArrayList<>();for(View v:all(content.view()))if(v instanceof TextView t&&v.isShown())out.add(t.getText().toString());return out;}
    private View tagged(String tag){return content.view().findViewWithTag(tag);}
    private String tagOf(View v){return v==null||!(v.getTag() instanceof String s)?null:s;}
    private void enableTransport(){LinearLayout transport=ReflectionHelpers.getField(content,"transport");ReflectionHelpers.callInstanceMethod(content,"enable",ClassParameter.from(View.class,transport),ClassParameter.from(boolean.class,true));shadowOf(Looper.getMainLooper()).idle();}
    private void focus(View v){assertTrue("focusable: "+tagOf(v),v.requestFocus());shadowOf(Looper.getMainLooper()).idle();}

    @Test public void refreshAndUnsubscribeLeaveThePageButStayInOptions(){
        var a=activity.get();List<String> shown=texts();
        assertFalse(shown.contains(a.getString(R.string.hb_pc_refresh)));assertFalse(shown.contains(a.getString(R.string.hb_pc_unsubscribe)));
        assertTrue(shown.contains(a.getString(R.string.hb_touch_add_podcast)));assertTrue(shown.contains(a.getString(R.string.hb_pc_queue)));assertTrue(shown.contains(a.getString(R.string.hb_touch_show_options)));
        assertTrue("the fresh fetch time is shown",shown.contains(a.getString(R.string.hb_pc_updated_now)));
        assertTrue(shown.contains(a.getString(R.string.hb_pc_episodes_week)));
        assertTrue("the scope strip is on the page",all(content.view()).stream().anyMatch(v->v instanceof ScopeWidgetView&&v.getHeight()>0));
    }
    @Test public void timelineHasTicksRailGapAndEllipsizedRows(){
        EpisodeTimelineStrip strip=ReflectionHelpers.getField(content,"strip");assertNotNull(strip);
        assertEquals("every episode of the last 7 days has a tick",5,strip.ticks().size());
        String gap=texts().stream().filter(t->t.contains("with no new episode")).findFirst().orElse(null);assertNotNull("a gap marker between the recent episodes and the older ones",gap);
        List<?> rows=ReflectionHelpers.getField(content,"tvRows");assertEquals(5,rows.size());
        assertTrue("newest first",((View)tagged("ep:e2").getParent().getParent()).getTop()<((View)tagged("ep:e120").getParent().getParent()).getTop());
        TextView title=(TextView)((ViewGroup)tagged("ep:e2")).getChildAt(0);assertEquals(android.text.TextUtils.TruncateAt.END,title.getEllipsize());assertEquals(1,title.getMaxLines());
        assertTrue("duration · state","5:04 · New".equals(((TextView)((ViewGroup)tagged("ep:e2")).getChildAt(1)).getText().toString()));
    }
    @Test public void focusedRowShowsItsActionsAndTheStripFollows(){
        View first=tagged("ep:e2"),play=tagged("play:e2");assertEquals(View.GONE,((View)play.getParent()).getVisibility());
        focus(first);
        assertEquals(View.VISIBLE,((View)play.getParent()).getVisibility());assertEquals(activity.get().getString(R.string.hb_pc_row_play),((Button)play).getText().toString());
        EpisodeTimelineStrip strip=ReflectionHelpers.getField(content,"strip");assertEquals("e2",strip.focused());
        focus(tagged("ep:e6"));assertEquals(View.GONE,((View)play.getParent()).getVisibility());assertEquals("e6",strip.focused());
    }
    @Test public void dpadReachesEveryControl(){
        enableTransport();
        View first=tagged("ep:e2");focus(first);
        assertEquals("Right from a row reaches its Play","play:e2",tagOf(first.focusSearch(View.FOCUS_RIGHT)));
        View play=tagged("play:e2");focus(play);
        assertEquals("Right from Play reaches Add to queue","queue:e2",tagOf(play.focusSearch(View.FOCUS_RIGHT)));
        focus(first);assertEquals("Down moves to the next row","ep:e6",tagOf(first.focusSearch(View.FOCUS_DOWN)));
        View up=first.focusSearch(View.FOCUS_UP);assertTrue("Up from the first row reaches a show chip: "+tagOf(up),tagOf(up)!=null&&tagOf(up).startsWith("show:"));
        focus(up);View title=up.focusSearch(View.FOCUS_UP);assertTrue("Up from the chips reaches the title row",title instanceof Button&&List.of(activity.get().getString(R.string.hb_touch_add_podcast),activity.get().getString(R.string.hb_pc_queue),activity.get().getString(R.string.hb_touch_show_options)).contains(((Button)title).getText().toString()));
        focus(first);View left=first.focusSearch(View.FOCUS_LEFT);
        LinearLayout transport=ReflectionHelpers.getField(content,"transport");assertTrue("Left from the episodes reaches the transport: "+left,left!=null&&all(transport).contains(left));
        SpeedChip chip=ReflectionHelpers.getField(content,"speedChip");Button pause=ReflectionHelpers.getField(content,"playPause");
        focus(pause);View next=pause.focusSearch(View.FOCUS_RIGHT);assertNotNull(next);focus(next);assertSame("Right along the transport row reaches the speed chip",chip,next.focusSearch(View.FOCUS_RIGHT));
        View right=chip.focusSearch(View.FOCUS_RIGHT);assertTrue("Right from the chip reaches the episodes: "+tagOf(right),tagOf(right)!=null);
    }
    @Test public void speedChipShowsNotchesAndWhatOkGivesNext(){
        enableTransport();SpeedChip chip=ReflectionHelpers.getField(content,"speedChip");TextView caption=ReflectionHelpers.getField(content,"speedCaption");
        assertEquals(View.INVISIBLE,caption.getVisibility());
        focus(chip);assertEquals(View.VISIBLE,caption.getVisibility());assertEquals("OK → 1.25×",caption.getText().toString());
        chip.speed(2f);assertEquals("OK → 1.0×",caption.getText().toString());
        assertTrue(texts().contains(activity.get().getString(R.string.hb_pc_speed_label)));assertTrue(texts().contains("2.0×"));
    }
    @Test public void focusComesBackToTheSameRowAfterARerender(){
        focus(tagged("ep:e6"));ReflectionHelpers.callInstanceMethod(content,"render");shadowOf(Looper.getMainLooper()).idle();
        assertEquals("ep:e6",tagOf(content.view().findFocus()));
        focus(tagged("ep:e6"));focus(tagged("play:e6"));ReflectionHelpers.callInstanceMethod(content,"render");shadowOf(Looper.getMainLooper()).idle();
        assertEquals("play:e6",tagOf(content.view().findFocus()));
    }
    @Test public void variantAIsPlainRowsInTheSameColumns(){
        content.close();PodcastTimeline.TIMELINE=false;content=build();
        assertNull(ReflectionHelpers.getField(content,"strip"));
        assertTrue(texts().contains(activity.get().getString(R.string.hb_pc_episodes)));
        assertFalse(texts().stream().anyMatch(t->t.contains("with no new episode")));
        assertFalse(all(content.view()).stream().anyMatch(v->v instanceof EpisodeTimelineStrip.Rail));
        List<?> rows=ReflectionHelpers.getField(content,"tvRows");assertEquals(5,rows.size());
    }
    @Test public void aFreshFeedIsNotFetchedAndAStaleOneIs(){
        assertFalse("fetched just now: no refresh on open",ReflectionHelpers.<Boolean>getField(content,"busy"));
        content.close();try(var store=new PodcastStore(RuntimeEnvironment.getApplication())){store.fetched(FEED,System.currentTimeMillis()-31*60_000L);}
        content=build();assertTrue("older than 30 minutes: refreshed on open",ReflectionHelpers.<Boolean>getField(content,"busy"));
    }
}
