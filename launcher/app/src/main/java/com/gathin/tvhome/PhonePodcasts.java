package com.gathin.tvhome;

import org.json.*;
import java.util.*;

/** One approved phone session owns bounded, expiring feed previews. */
final class PhonePodcasts {
    interface Fetch {PodcastFeed.Feed get(String url)throws Exception;}
    private static final class Preview {final String credential;final PodcastFeed.Feed feed;final long at;boolean committed;Preview(String credential,PodcastFeed.Feed feed,long at){this.credential=credential;this.feed=feed;this.at=at;}}
    private final LinkedHashMap<String,Preview> previews=new LinkedHashMap<>();
    private final Fetch fetch;private final java.util.function.LongSupplier clock;
    PhonePodcasts(){this(PodcastFeed::fetch,android.os.SystemClock::elapsedRealtime);}
    PhonePodcasts(Fetch fetch,java.util.function.LongSupplier clock){this.fetch=fetch;this.clock=clock;}
    JSONObject search(JSONObject body)throws Exception {
        JSONArray rows=new JSONArray();for(var s:PodcastDirectory.shared().search(PhoneConfiguration.bounded(body,"query",120),Locale.getDefault().getCountry()))
            rows.put(new JSONObject().put("title",s.title()).put("author",s.author()).put("feed",s.feed()).put("catalog",s.catalog()));
        return new JSONObject().put("shows",rows);
    }
    JSONObject preview(JSONObject body,String credential)throws Exception {
        PodcastFeed.Feed feed=fetch.get(PhoneConfiguration.bounded(body,"url",2048));String token=UUID.randomUUID().toString();
        synchronized(this){previews.put(token,new Preview(credential,feed,clock.getAsLong()));while(previews.size()>8)previews.remove(previews.keySet().iterator().next());}
        JSONArray episodes=new JSONArray();for(var e:feed.episodes().subList(0,Math.min(3,feed.episodes().size())))episodes.put(e.title());
        return new JSONObject().put("token",token).put("title",feed.title()).put("url",feed.url()).put("count",feed.episodes().size()).put("episodes",episodes);
    }
    synchronized JSONObject subscribe(JSONObject body,String credential,PodcastStore store)throws Exception {
        Preview p=previews.get(body.optString("token"));
        if(p==null||!p.credential.equals(credential)||clock.getAsLong()-p.at>=600000)throw new PhoneConfiguration.Invalid("token","Preview expired; preview the feed again");
        if(!p.committed){store.subscribe(p.feed);p.committed=true;}return new JSONObject().put("subscribed",true).put("title",p.feed.title()).put("url",p.feed.url());
    }
}
