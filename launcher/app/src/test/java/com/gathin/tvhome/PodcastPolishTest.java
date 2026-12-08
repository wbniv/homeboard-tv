package com.gathin.tvhome;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.json.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import android.view.*;
import android.widget.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class PodcastPolishTest {
    private PodcastStore store;
    @Before public void setup(){var context=RuntimeEnvironment.getApplication();context.deleteDatabase("podcasts.db");store=new PodcastStore(context);}
    @After public void close(){store.close();}
    private PodcastFeed.Feed feed(String name){return new PodcastFeed.Feed("https://example.com/"+name,name,List.of(new PodcastFeed.Episode(name,name,"https://example.com/"+name+".mp3","Notes")));}
    @Test public void browsingIsIndependentPerCardAndSurvivesReopening(){
        store.subscribe(feed("A"));store.subscribe(feed("B"));store.set("current","A");store.select("widget:podcast","https://example.com/B");store.select("widget:podcast:2","https://example.com/A");store.close();store=new PodcastStore(RuntimeEnvironment.getApplication());
        assertEquals("https://example.com/B",store.selection("widget:podcast",""));assertEquals("https://example.com/A",store.selection("widget:podcast:2",""));
        assertEquals("https://example.com/A",store.selection("widget:podcast","https://example.com/A"));
        store.unsubscribe("https://example.com/B");assertEquals("https://example.com/A",store.selection("widget:podcast",""));assertEquals("A",store.setting("current",""));
        store.unsubscribe("https://example.com/A");assertEquals("",store.selection("widget:podcast",""));
    }
    private String catalog() {return "{\"results\":[{\"kind\":\"podcast\",\"collectionName\":\"ข่าว Science\",\"artistName\":\"NPR\",\"feedUrl\":\"https://example.com/feed\",\"collectionViewUrl\":\"https://podcasts.apple.com/us/podcast/test/id1\"},{\"kind\":\"podcast\",\"collectionName\":\"Duplicate\",\"feedUrl\":\"https://example.com/feed\"},{\"kind\":\"podcast\",\"collectionName\":\"Unsafe\",\"feedUrl\":\"http://example.com/feed\"},{\"kind\":\"podcast\",\"collectionName\":\"Missing feed\"},null,{\"kind\":\"song\",\"feedUrl\":\"https://example.com/audio\"}]}";}
    @Test public void directoryUsesPublisherFeedsFiltersAndCachesWithoutSubscribing()throws Exception{
        AtomicLong time=new AtomicLong();AtomicInteger calls=new AtomicInteger();List<String> urls=new ArrayList<>();
        var directory=new PodcastDirectory(url->{calls.incrementAndGet();urls.add(url);return catalog();},time::get);
        var found=directory.search("ข่าว science","TH");assertEquals(1,found.size());assertEquals("ข่าว Science",found.get(0).title());assertEquals("https://example.com/feed",found.get(0).feed());
        assertTrue(urls.get(0).contains("country=TH"));assertTrue(urls.get(0).contains("%E0"));assertSame(found,directory.search("ข่าว SCIENCE","TH"));assertEquals(1,calls.get());assertTrue(store.shows().isEmpty());
        time.set(300001);directory.search("ข่าว science","TH");assertEquals(2,calls.get());
        for(int i=0;i<14;i++)directory.search("topic "+i,"US");try{directory.search("one too many","US");fail();}catch(java.io.IOException expected){}
        time.addAndGet(60001);directory.search("another","US");
    }
    @Test public void directoryBoundsResultsAndDoesNotCacheFailure()throws Exception{
        JSONArray rows=new JSONArray();for(int i=0;i<50;i++)rows.put(new JSONObject().put("kind","podcast").put("collectionName","Show "+i).put("feedUrl","https://example.com/"+i).put("collectionViewUrl","https://evil.example/"));
        var parsed=PodcastDirectory.parse(new JSONObject().put("results",rows).toString());assertEquals(20,parsed.size());assertEquals("",parsed.get(0).catalog());
        AtomicInteger tries=new AtomicInteger();var directory=new PodcastDirectory(url->{if(tries.getAndIncrement()==0)throw new java.io.IOException("Offline");return catalog();},()->0);
        try{directory.search("NPR","US");fail();}catch(java.io.IOException expected){}assertEquals(1,directory.search("NPR","US").size());assertEquals(2,tries.get());
        try{directory.search(" ","US");fail();}catch(IllegalArgumentException expected){}
        try{PodcastDirectory.parse("x".repeat(2097153));fail();}catch(java.io.IOException expected){}
    }
    @Test public void phonePreviewIsBoundToSessionExpiresAndRetriesIdempotently()throws Exception{
        AtomicLong time=new AtomicLong();var phone=new PhonePodcasts(url->feed("Show"),time::get);
        var preview=phone.preview(new JSONObject().put("url","https://example.com/Show"),"owner");assertTrue(store.shows().isEmpty());
        var commit=new JSONObject().put("token",preview.getString("token"));
        try{phone.subscribe(commit,"other",store);fail();}catch(PhoneConfiguration.Invalid expected){}
        phone.subscribe(commit,"owner",store);store.position("Show",42000);store.enqueue("Show");phone.subscribe(commit,"owner",store);
        assertEquals(1,store.shows().size());assertEquals(42000,store.position("Show"));assertEquals(List.of("Show"),store.queue());
        store.unsubscribe("https://example.com/Show");phone.subscribe(commit,"owner",store);assertTrue(store.shows().isEmpty());time.set(600000);try{phone.subscribe(commit,"owner",store);fail();}catch(PhoneConfiguration.Invalid expected){}assertTrue(store.shows().isEmpty());
        for(int i=0;i<9;i++)phone.preview(new JSONObject().put("url","https://example.com/Show"),"owner");
        try{phone.subscribe(commit,"owner",store);fail();}catch(PhoneConfiguration.Invalid expected){}
    }
    @Test public void cardFamiliesFitEverySpanAtNormalAndLargeFont(){
        var context=RuntimeEnvironment.getApplication();var resources=context.getResources();float original=resources.getConfiguration().fontScale;
        try{for(float scale:new float[]{1,1.6f}){var config=new android.content.res.Configuration(resources.getConfiguration());config.fontScale=scale;resources.updateConfiguration(config,resources.getDisplayMetrics());
            for(int w=1;w<=24;w++)for(int h=1;h<=24;h++){
                var card=new PodcastWidgetView(context,PaletteColors.from(0xff101a23),100,()->{});((TextView)card.getChildAt(0)).setText("ข่าวและเรื่องราวที่มีชื่อยาวมาก Long episode title ".repeat(8));
                int width=w*80,height=h*72;card.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));card.layout(0,0,width,height);
                assertTrue(card.getChildAt(0).isClickable());assertTrue(card.getChildAt(0).getHeight()>0);
                for(int i=0;i<card.getChildCount();i++){View child=card.getChildAt(i);if(child.getVisibility()!=View.VISIBLE)continue;assertTrue("Bottom "+w+"×"+h+" @"+scale,child.getBottom()<=height-card.getPaddingBottom());
                    if(child instanceof LinearLayout row)for(int j=0;j<row.getChildCount();j++){View button=row.getChildAt(j);if(button.getVisibility()==View.VISIBLE){assertTrue(button.getHeight()>=48*resources.getDisplayMetrics().density);assertTrue(button.getWidth()>=48*resources.getDisplayMetrics().density);}}}
                if(w==24&&h==24)for(int i=0;i<card.getChildCount();i++)assertEquals(View.VISIBLE,card.getChildAt(i).getVisibility());
            }
        }}finally{var config=new android.content.res.Configuration(resources.getConfiguration());config.fontScale=original;resources.updateConfiguration(config,resources.getDisplayMetrics());}
    }
}
