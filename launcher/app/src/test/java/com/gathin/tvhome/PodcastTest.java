package com.gathin.tvhome;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class PodcastTest {
    private PodcastStore store;
    @Before public void setup(){var c=RuntimeEnvironment.getApplication();c.deleteDatabase("podcasts.db");store=new PodcastStore(c);}
    @After public void close(){store.close();}
    private PodcastFeed.Feed parse(String xml)throws Exception{return PodcastFeed.parse("https://example.com/feed",xml.getBytes(StandardCharsets.UTF_8));}
    @Test public void acceptsValidFeedAboveOldTwoMiBLimit()throws Exception{
        String xml="<rss><channel><title>Large show</title><description>"+"x".repeat(2100000)+"</description><item><title>Episode</title><enclosure url='https://example.com/a.mp3'/></item></channel></rss>";
        assertEquals(1,parse(xml).episodes().size());
    }
    @Test public void rssPreservesUnicodeDeduplicatesAndResolvesEnclosures()throws Exception{
        var f=parse("<rss><channel><title>ข่าว &amp; News</title><item><guid>a</guid><title>หนึ่ง</title><enclosure url='/audio.mp3'/><description><![CDATA[<b>Hi</b>]]></description></item><item><guid>a</guid><enclosure url='/other.mp3'/></item></channel></rss>");
        assertEquals("ข่าว & News",f.title());assertEquals(1,f.episodes().size());assertEquals("หนึ่ง",f.episodes().get(0).title());assertEquals("https://example.com/audio.mp3",f.episodes().get(0).url());
    }
    @Test public void atomAndFallbackIdentity()throws Exception{var f=parse("<feed xmlns='http://www.w3.org/2005/Atom'><title>Test</title><entry><title>One</title><link rel='enclosure' href='https://example.com/one.mp3'/></entry></feed>");assertEquals(1,f.episodes().size());}
    @Test public void rejectsEntitiesOversizeAndNonNetworkAddresses()throws Exception{
        for(String url:List.of("file:///tmp/a","http://example.com/a","https://u:p@example.com/f"))try{PodcastFeed.https(url);fail();}catch(IllegalArgumentException expected){}
        try{parse("<!DOCTYPE rss [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><rss><title>&x;</title></rss>");fail();}catch(Exception expected){}
        try{PodcastFeed.parse("https://example.com",new byte[PodcastFeed.MAX_BYTES+1]);fail();}catch(java.io.IOException expected){}
    }
    @Test public void seedOnceAndUnsubscribeDoesNotReseed(){store.seed();store.seed();assertEquals(1,store.shows().size());store.unsubscribe(PodcastStore.NPR);store.seed();assertTrue(store.shows().isEmpty());}
    @Test public void refreshRetainsProgressAndQueueAndFeedOrder(){var a=new PodcastFeed.Episode("a","A","https://example.com/a","");var b=new PodcastFeed.Episode("b","B","https://example.com/b","");var f=new PodcastFeed.Feed("https://example.com/f","F",List.of(a,b));store.subscribe(f);store.position("a",42000);store.enqueue("a");store.enqueue("a");store.subscribe(f);assertEquals(42000,store.position("a"));assertEquals(List.of("a"),store.queue());assertEquals("a",store.episodes(f.url()).get(0).id());store.unsubscribe(f.url());assertNotNull(store.episode("a"));store.dequeue("a");assertTrue(store.queue().isEmpty());}
    @Test public void podcastLayoutPersistsAndHasFullScreenKind()throws Exception{var l=HomeLayout.firstRun();l.addPanel(HomeLayout.PODCAST);l.setPanelSpan(HomeLayout.PODCAST,1,1);var restored=HomeLayout.parse(l.encode());assertTrue(restored.widgets.contains(HomeLayout.PODCAST));assertEquals(WidgetKind.PODCAST,WidgetKind.of(HomeLayout.PODCAST));}
    @Test public void restoredPlayerNeverAutoplays() {
        var e=new PodcastFeed.Episode("saved","Saved episode","https://example.com/audio.mp3","");
        store.subscribe(new PodcastFeed.Feed("https://example.com/f","Show",List.of(e)));
        store.position("saved",35000);store.set("current","saved");
        var service=Robolectric.buildService(PodcastService.class).create();
        androidx.media3.exoplayer.ExoPlayer player=org.robolectric.util.ReflectionHelpers.getField(service.get(),"player");
        assertFalse(player.getPlayWhenReady());assertEquals("saved",player.getCurrentMediaItem().mediaId);assertEquals(35000,player.getCurrentPosition());service.destroy();
    }
    @Test public void everySpanHasAnExpansionTargetAndSafeTransportFallback(){
        var context=RuntimeEnvironment.getApplication();
        // No attachment: this checks the production measured layout without opening a service.
        for(int w=1;w<=24;w++)for(int h=1;h<=24;h++){
            var card=new PodcastWidgetView(context,PaletteColors.from(0xff101a23),100,()->{});
            int width=w*80,height=h*72;
            card.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(height,1073741824));
            card.layout(0,0,width,height);
            assertNotNull(card.getChildAt(0));
            if(card.getChildAt(1).getVisibility()==android.view.View.VISIBLE)assertTrue(card.getChildAt(1).getHeight()>=48*context.getResources().getDisplayMetrics().density);
        }
    }
    @Test public void switchingEpisodesRetainsPreviousPosition(){
        var a=new PodcastFeed.Episode("a","A","https://example.com/a.mp3","");
        var b=new PodcastFeed.Episode("b","B","https://example.com/b.mp3","");
        store.subscribe(new PodcastFeed.Feed("https://example.com/f","Show",List.of(a,b)));
        var service=Robolectric.buildService(PodcastService.class).create();
        try{
            androidx.media3.exoplayer.ExoPlayer player=org.robolectric.util.ReflectionHelpers.getField(service.get(),"player");
            player.setMediaItem(PodcastService.item(a),35000);player.seekTo(45000);
            player.setMediaItem(PodcastService.item(b),10000);
            assertEquals(45000,store.position("a"));
            assertEquals(10000,store.position("b"));
        }finally{service.destroy();}
    }
    @Test public void coldSeekUpdatesPositionWithoutPreparingOrPlaying(){
        var e=new PodcastFeed.Episode("saved","Saved","https://example.com/audio.mp3","");
        store.subscribe(new PodcastFeed.Feed("https://example.com/f","Show",List.of(e)));
        store.position("saved",35000);store.set("current","saved");
        var service=Robolectric.buildService(PodcastService.class).create();
        try{
            androidx.media3.exoplayer.ExoPlayer player=org.robolectric.util.ReflectionHelpers.getField(service.get(),"player");
            PodcastConnection.seek(player,30000);assertEquals(65000,player.getCurrentPosition());assertEquals(65000,store.position("saved"));
            PodcastConnection.seek(player,-15000);PodcastConnection.seek(player,-15000);assertEquals(35000,store.position("saved"));
            assertFalse(player.getPlayWhenReady());assertEquals(androidx.media3.common.Player.STATE_IDLE,player.getPlaybackState());
        }finally{service.destroy();}
    }
    @Test public void refreshOrdersNewEpisodesFirstAndCannotResubscribeRemovedShow(){
        var a=new PodcastFeed.Episode("a","Old","https://example.com/a","");
        var b=new PodcastFeed.Episode("b","New","https://example.com/b","");
        String url="https://example.com/f";
        store.subscribe(new PodcastFeed.Feed(url,"Show",List.of(a)));store.position("a",42000);store.enqueue("a");
        assertTrue(store.refresh(new PodcastFeed.Feed(url,"Show",List.of(b))));
        assertEquals("b",store.episodes(url).get(0).id());assertEquals(42000,store.position("a"));assertEquals(List.of("a"),store.queue());
        store.unsubscribe(url);
        assertFalse(store.refresh(new PodcastFeed.Feed(url,"Show",List.of(b))));assertTrue(store.shows().isEmpty());
        store.subscribe(new PodcastFeed.Feed(url,"Show",List.of()));assertEquals("b",store.episodes(url).get(0).id());assertEquals(42000,store.position("a"));
    }
    @Test public void rssAndAtomCarryDatesAndDurationsIntoTheStore()throws Exception{
        var rss=parse("<rss xmlns:itunes='http://www.itunes.com/dtds/podcast-1.0.dtd'><channel><title>T</title><pubDate>Mon, 01 Jan 2024 00:00:00 GMT</pubDate><item><guid>a</guid><title>A</title><pubDate>Sat, 12 Dec 2026 21:00:00 GMT</pubDate><itunes:duration>5:04</itunes:duration><enclosure url='https://example.com/a.mp3'/></item><item><guid>b</guid><title>B</title><enclosure url='https://example.com/b.mp3'/></item></channel></rss>");
        var a=rss.episodes().get(0);assertEquals(java.time.Instant.parse("2026-12-12T21:00:00Z").toEpochMilli(),a.published());assertEquals(304_000,a.duration());
        assertEquals("no date in the feed",0,rss.episodes().get(1).published());
        var atom=parse("<feed xmlns='http://www.w3.org/2005/Atom'><title>T</title><updated>2020-01-01T00:00:00Z</updated><entry><title>One</title><updated>2026-12-12T22:00:00Z</updated><published>2026-12-12T21:00:00Z</published><link rel='enclosure' href='https://example.com/one.mp3'/></entry></feed>");
        assertEquals("published wins over updated",java.time.Instant.parse("2026-12-12T21:00:00Z").toEpochMilli(),atom.episodes().get(0).published());
        store.subscribe(rss);var stored=store.episodes(rss.url()).get(0);assertEquals(a.published(),stored.published());assertEquals(304_000,stored.duration());assertEquals(a,store.episode(a.id()));
        store.played(a.id());store.position(rss.episodes().get(1).id(),5000);var progress=store.progress(rss.url());
        assertTrue(progress.get(a.id()).played());assertEquals(5000,progress.get(rss.episodes().get(1).id()).position());assertFalse(progress.get(rss.episodes().get(1).id()).played());
        assertEquals(0,store.fetched(rss.url()));store.fetched(rss.url(),1234);assertEquals(1234,store.fetched(rss.url()));
    }
    /** Installs from before 13 Dec 2026 hold a version 1 database; opening it must keep shows and progress and add the new columns. */
    @Test public void versionOneDatabaseUpgradesInPlace(){
        store.close();var c=RuntimeEnvironment.getApplication();c.deleteDatabase("podcasts.db");
        try(var d=android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(c.getDatabasePath("podcasts.db"),null)){
            d.execSQL("CREATE TABLE shows(url TEXT PRIMARY KEY,title TEXT NOT NULL)");
            d.execSQL("CREATE TABLE episodes(id TEXT PRIMARY KEY,feed TEXT,title TEXT,url TEXT,description TEXT,ordinal INTEGER DEFAULT 0,position INTEGER DEFAULT 0)");
            d.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY,value TEXT)");d.execSQL("CREATE TABLE queue(id TEXT PRIMARY KEY,ordinal INTEGER)");
            d.execSQL("INSERT INTO shows VALUES('https://example.com/f','Show')");d.execSQL("INSERT INTO episodes(id,feed,title,url,description,position) VALUES('a','https://example.com/f','A','https://example.com/a','',42000)");
            d.setVersion(1);
        }
        store=new PodcastStore(c);
        assertEquals("Show",store.shows().get("https://example.com/f"));assertEquals(42000,store.position("a"));
        var e=store.episodes("https://example.com/f").get(0);assertEquals(0,e.published());assertEquals(0,e.duration());assertFalse(store.progress("https://example.com/f").get("a").played());
    }
}
