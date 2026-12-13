package com.gathin.tvhome;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;

/** Transactions preserve seed, subscriptions and episode progress independently of cards. */
final class PodcastStore extends SQLiteOpenHelper {
    static final String NPR="https://feeds.npr.org/500005/podcast.xml";
    PodcastStore(Context c){super(c.getApplicationContext(),"podcasts.db",null,2);}
    public void onCreate(SQLiteDatabase d){
        d.execSQL("CREATE TABLE shows(url TEXT PRIMARY KEY,title TEXT NOT NULL)");
        d.execSQL("CREATE TABLE episodes(id TEXT PRIMARY KEY,feed TEXT,title TEXT,url TEXT,description TEXT,ordinal INTEGER DEFAULT 0,position INTEGER DEFAULT 0,published INTEGER DEFAULT 0,duration INTEGER DEFAULT 0,played INTEGER DEFAULT 0)");
        d.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY,value TEXT)");
        d.execSQL("CREATE TABLE queue(id TEXT PRIMARY KEY,ordinal INTEGER)");
    }
    /** Version 2 adds each episode's publication time, length and whether it was played to the end. */
    public void onUpgrade(SQLiteDatabase d,int old,int next){
        if(old!=1)throw new IllegalStateException("Unsupported podcast database version");
        for(String column:new String[]{"published","duration","played"})d.execSQL("ALTER TABLE episodes ADD COLUMN "+column+" INTEGER DEFAULT 0");
    }
    void seed(){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{
        if(setting("initialized","").isEmpty()){
            ContentValues v=new ContentValues();v.put("url",NPR);v.put("title","NPR News Now");d.insertWithOnConflict("shows",null,v,SQLiteDatabase.CONFLICT_IGNORE);set("initialized","1");
        }d.setTransactionSuccessful();
    }finally{d.endTransaction();}}
    String setting(String k,String fallback){try(Cursor c=getReadableDatabase().rawQuery("SELECT value FROM settings WHERE key=?",new String[]{k})){return c.moveToFirst()?c.getString(0):fallback;}}
    void set(String k,String value){ContentValues v=new ContentValues();v.put("key",k);v.put("value",value);getWritableDatabase().insertWithOnConflict("settings",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
    Map<String,String> shows(){Map<String,String> result=new LinkedHashMap<>();try(Cursor c=getReadableDatabase().rawQuery("SELECT url,title FROM shows ORDER BY title",null)){while(c.moveToNext())result.put(c.getString(0),c.getString(1));}return result;}
    void subscribe(PodcastFeed.Feed f){writeFeed(f,true);}
    boolean refresh(PodcastFeed.Feed f){return writeFeed(f,false);}
    private boolean writeFeed(PodcastFeed.Feed f,boolean allowNew){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{
        if(!allowNew){try(Cursor c=d.rawQuery("SELECT 1 FROM shows WHERE url=?",new String[]{f.url()})){if(!c.moveToFirst()){d.setTransactionSuccessful();return false;}}}
        if(!f.episodes().isEmpty())d.execSQL("UPDATE episodes SET ordinal=200 WHERE feed=?",new Object[]{f.url()});
        ContentValues v=new ContentValues();v.put("url",f.url());v.put("title",f.title());d.insertWithOnConflict("shows",null,v,SQLiteDatabase.CONFLICT_REPLACE);
        int ordinal=0;for(PodcastFeed.Episode e:f.episodes()){
            ContentValues a=new ContentValues();a.put("id",e.id());a.put("feed",f.url());a.put("title",e.title());a.put("url",e.url());a.put("description",e.description());a.put("published",e.published());a.put("duration",e.duration());a.put("ordinal",ordinal++);
            if(d.update("episodes",a,"id=?",new String[]{e.id()})==0)d.insertOrThrow("episodes",null,a);
        }d.setTransactionSuccessful();return true;
    }finally{d.endTransaction();}}
    void unsubscribe(String url){getWritableDatabase().delete("shows","url=?",new String[]{url});}
    String selection(String widget,String saved){Map<String,String> shows=shows();String value=saved==null||saved.isEmpty()?setting("browse:"+widget,""):saved;return shows.containsKey(value)?value:shows.keySet().stream().findFirst().orElse("");}
    void select(String widget,String show){set("browse:"+widget,show);}
    String showTitle(String id){try(Cursor c=getReadableDatabase().rawQuery("SELECT shows.title FROM episodes JOIN shows ON episodes.feed=shows.url WHERE episodes.id=?",new String[]{id})){return c.moveToFirst()?c.getString(0):"";}}
    private static PodcastFeed.Episode read(Cursor c){return new PodcastFeed.Episode(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getLong(4),c.getLong(5));}
    List<PodcastFeed.Episode> episodes(String feed){List<PodcastFeed.Episode> list=new ArrayList<>();try(Cursor c=getReadableDatabase().rawQuery("SELECT id,title,url,description,published,duration FROM episodes WHERE feed=? ORDER BY ordinal,rowid LIMIT 200",new String[]{feed})){while(c.moveToNext())list.add(read(c));}return list;}
    PodcastFeed.Episode episode(String id){try(Cursor c=getReadableDatabase().rawQuery("SELECT id,title,url,description,published,duration FROM episodes WHERE id=?",new String[]{id})){return c.moveToFirst()?read(c):null;}}
    record Progress(long position,boolean played){}
    /** Every episode's saved position and played mark for one feed, in one query. */
    Map<String,Progress> progress(String feed){Map<String,Progress> result=new HashMap<>();try(Cursor c=getReadableDatabase().rawQuery("SELECT id,position,played FROM episodes WHERE feed=?",new String[]{feed})){while(c.moveToNext())result.put(c.getString(0),new Progress(c.getLong(1),c.getInt(2)!=0));}return result;}
    /** Marks an episode as played to the end; the Podcasts screen draws it hollow. */
    void played(String id){ContentValues v=new ContentValues();v.put("played",1);getWritableDatabase().update("episodes",v,"id=?",new String[]{id});}
    /** When a show's feed was last fetched, in epoch milliseconds; 0 when never. */
    long fetched(String url){try{return Long.parseLong(setting("fetched:"+url,"0"));}catch(NumberFormatException invalid){return 0;}}
    void fetched(String url,long at){set("fetched:"+url,Long.toString(at));}
    long position(String id){try(Cursor c=getReadableDatabase().rawQuery("SELECT position FROM episodes WHERE id=?",new String[]{id})){return c.moveToFirst()?c.getLong(0):0;}}
    void position(String id,long value){ContentValues v=new ContentValues();v.put("position",Math.max(0,value));getWritableDatabase().update("episodes",v,"id=?",new String[]{id});}
    void enqueue(String id){ContentValues v=new ContentValues();v.put("id",id);v.put("ordinal",System.currentTimeMillis());getWritableDatabase().insertWithOnConflict("queue",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
    List<String> queue(){List<String> ids=new ArrayList<>();try(Cursor c=getReadableDatabase().rawQuery("SELECT id FROM queue ORDER BY ordinal,rowid LIMIT 100",null)){while(c.moveToNext())ids.add(c.getString(0));}return ids;}
    void dequeue(String id){getWritableDatabase().delete("queue","id=?",new String[]{id});}
}
