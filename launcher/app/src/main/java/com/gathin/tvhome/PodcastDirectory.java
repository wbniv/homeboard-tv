package com.gathin.tvhome;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Catalog metadata only. Listening always uses the publisher's independently previewed feed. */
final class PodcastDirectory {
    record Show(String title,String author,String feed,String catalog) {}
    interface Fetch {String get(String url)throws Exception;}
    private record Cached(long at,List<Show> shows) {}
    private static final PodcastDirectory INSTANCE=new PodcastDirectory(PodcastDirectory::download,android.os.SystemClock::elapsedRealtime);
    static PodcastDirectory shared(){return INSTANCE;}
    private final Fetch fetch;private final java.util.function.LongSupplier clock;
    private final LinkedHashMap<String,Cached> cache=new LinkedHashMap<>();
    private final ArrayDeque<Long> requests=new ArrayDeque<>();
    PodcastDirectory(Fetch fetch,java.util.function.LongSupplier clock){this.fetch=fetch;this.clock=clock;}
    synchronized List<Show> search(String query,String country)throws Exception {
        query=query.trim();if(query.isEmpty()||query.length()>120)throw new IllegalArgumentException("Enter a name or topic (up to 120 characters)");
        country=country.toUpperCase(Locale.ROOT);if(!country.matches("[A-Z]{2}"))country="US";
        String key=country+":"+query.toLowerCase(Locale.ROOT);long now=clock.getAsLong();
        Cached hit=cache.get(key);if(hit!=null&&now-hit.at()<300000)return hit.shows();
        while(!requests.isEmpty()&&now-requests.peekFirst()>=60000)requests.removeFirst();
        if(requests.size()>=15)throw new IOException("Search busy; retry in a minute");requests.addLast(now);
        String url="https://itunes.apple.com/search?media=podcast&entity=podcast&limit=20&country="+country+"&term="+URLEncoder.encode(query,"UTF-8");
        List<Show> shows=parse(fetch.get(url));cache.put(key,new Cached(now,shows));
        while(cache.size()>24)cache.remove(cache.keySet().iterator().next());return shows;
    }
    static List<Show> parse(String json)throws Exception {
        if(json.length()>2*1024*1024)throw new IOException("Search response too large");
        JSONArray rows=new JSONObject(json).getJSONArray("results");List<Show> result=new ArrayList<>();Set<String> feeds=new HashSet<>();
        for(int i=0;i<Math.min(rows.length(),200)&&result.size()<20;i++){
            JSONObject row=rows.optJSONObject(i);if(row==null||!"podcast".equals(row.optString("kind")))continue;
            try{String feed=PodcastFeed.https(row.getString("feedUrl")),title=row.optString("collectionName").trim();
                if(title.isEmpty()||!feeds.add(feed))continue;
                String catalog="";try{String link=PodcastFeed.https(row.optString("collectionViewUrl"));if("podcasts.apple.com".equalsIgnoreCase(new URI(link).getHost()))catalog=link;}catch(Exception ignored){}
                result.add(new Show(title.substring(0,Math.min(300,title.length())),row.optString("artistName").substring(0,Math.min(300,row.optString("artistName").length())),feed,catalog));
            }catch(IllegalArgumentException|JSONException ignored){}
        }return List.copyOf(result);
    }
    private static String download(String url)throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
        try{if(c.getResponseCode()!=200)throw new IOException("Catalog HTTP "+c.getResponseCode());
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>2*1024*1024)throw new IOException("Search response too large");out.write(b,0,n);}return out.toString(StandardCharsets.UTF_8.name());
            }
        }finally{c.disconnect();}
    }
}
