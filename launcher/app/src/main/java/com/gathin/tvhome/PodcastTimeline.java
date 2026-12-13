package com.gathin.tvhome;

import java.time.*;
import java.util.*;
import java.util.function.ToLongFunction;

/**
 * The Podcasts full screen's decisions, with no Android types so they are unit tested: episodes grouped by day,
 * the quiet days between groups, where an episode sits on the 7-day strip, the speed chip's notch, and when a
 * feed is stale enough to fetch again. See docs/plans/2026-12-13-podcast-oscilloscope.md.
 */
final class PodcastTimeline {
    private PodcastTimeline(){}
    /** Variant B, episodes on a timeline (strip, rail and day labels). False draws Variant A: plain rows in the same two columns. */
    static boolean TIMELINE=true;
    /** A feed fetched longer ago than this is fetched again when the screen opens. */
    static final long STALE_MS=30*60_000L;
    static final int STRIP_DAYS=7;
    /** A gap marker appears when at least this many days without an episode separate two day groups. */
    static final int GAP_DAYS=2;
    static final long UNDATED=Long.MIN_VALUE;
    /** The speed chip's five notches; OK steps to the next and wraps from the last to the first. */
    static final float[] SPEEDS={1f,1.25f,1.5f,1.75f,2f};

    enum State{NEW,STARTED,PLAYING,PLAYED}
    static State state(long position,boolean played,boolean playing){return playing?State.PLAYING:played?State.PLAYED:position>0?State.STARTED:State.NEW;}

    /** One day of episodes, newest first. {@code quietDaysBefore} counts the empty days between this day and the newer day above it, 0 unless it reaches {@link #GAP_DAYS}. */
    record Day<T>(long epochDay,List<T> items,int quietDaysBefore){
        boolean dated(){return epochDay!=UNDATED;}
    }

    static long epochDay(long ms,ZoneId zone){return Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay();}

    /** Groups items by local publication day, newest day first; items with no date (published &lt;= 0) come last in one undated group. Ties keep their input order. */
    static <T> List<Day<T>> byDay(List<T> items,ToLongFunction<T> published,ZoneId zone){
        List<T> sorted=new ArrayList<>(items);
        sorted.sort(Comparator.comparingLong(t->{long p=published.applyAsLong(t);return p>0?-p:Long.MAX_VALUE;}));
        Map<Long,List<T>> days=new LinkedHashMap<>();
        for(T t:sorted){long p=published.applyAsLong(t);days.computeIfAbsent(p>0?epochDay(p,zone):UNDATED,k->new ArrayList<>()).add(t);}
        List<Day<T>> result=new ArrayList<>();long newer=UNDATED;
        for(var day:days.entrySet()){
            long d=day.getKey();int quiet=0;
            if(d!=UNDATED&&newer!=UNDATED){long empty=newer-d-1;if(empty>=GAP_DAYS)quiet=(int)Math.min(Integer.MAX_VALUE,empty);}
            result.add(new Day<>(d,List.copyOf(day.getValue()),quiet));
            if(d!=UNDATED)newer=d;
        }
        return result;
    }

    /** Where a publication time sits on the strip of the last {@link #STRIP_DAYS} days ending today, from 0 (start of the oldest day) to 1 (end of today); -1 outside it. */
    static float stripPosition(long published,long now,ZoneId zone){
        if(published<=0)return -1;
        ZonedDateTime at=Instant.ofEpochMilli(published).atZone(zone);
        long column=at.toLocalDate().toEpochDay()-(epochDay(now,zone)-(STRIP_DAYS-1));
        if(column<0||column>=STRIP_DAYS)return -1;
        return (column+at.toLocalTime().toSecondOfDay()/86400f)/STRIP_DAYS;
    }
    /** Where a publication time sits on an axis running from the start of {@code firstDay} to the end of {@code lastDay}, from 0 to 1; -1 outside it. */
    static float position(long published,long firstDay,long lastDay,ZoneId zone){
        if(published<=0||lastDay<firstDay)return -1;
        ZonedDateTime at=Instant.ofEpochMilli(published).atZone(zone);long column=at.toLocalDate().toEpochDay()-firstDay,span=lastDay-firstDay+1;
        if(column<0||column>=span)return -1;
        return (column+at.toLocalTime().toSecondOfDay()/86400f)/span;
    }
    /** The local day of each strip column, oldest first. */
    static long[] stripDays(long now,ZoneId zone){long today=epochDay(now,zone);long[] days=new long[STRIP_DAYS];for(int i=0;i<STRIP_DAYS;i++)days[i]=today-(STRIP_DAYS-1)+i;return days;}

    // Browse by date (plan item 8) and the Earlier row (item 9). Days are local epoch days.

    /** A span of days, first to last inclusive, and how many episodes it holds. */
    record Window(long first,long last,int count){}
    /** How many of the episode days fall on {@code day}. */
    static int countOn(long[] days,long day){int n=0;for(long d:days)if(d==day)n++;return n;}
    static int countIn(long[] days,long first,long last){int n=0;for(long d:days)if(d>=first&&d<=last)n++;return n;}
    /**
     * What the Earlier row adds below a list that starts at {@code listFrom}: the 7 days ending on the newest episode day
     * before it, so one press never adds an empty week; null when no older episode exists.
     */
    static Window earlier(long[] days,long listFrom){
        long newest=UNDATED;for(long d:days)if(d<listFrom&&d>newest)newest=d;
        return newest==UNDATED?null:new Window(newest-(STRIP_DAYS-1),newest,countIn(days,newest-(STRIP_DAYS-1),newest));
    }
    /** The day the strip highlights when it gets focus: the newest day with an episode on the axis ending at {@code axisEnd}, else that last day. */
    static long firstPick(long[] days,long axisEnd){long best=UNDATED;for(long d:days)if(d<=axisEnd&&d>axisEnd-STRIP_DAYS&&d>best)best=d;return best==UNDATED?axisEnd:best;}
    /** Left or Right on the strip: one day, never after today, never before the oldest episode's week. */
    static long movePick(long picked,int delta,long[] days,long today){
        long oldest=today-(STRIP_DAYS-1);for(long d:days)oldest=Math.min(oldest,d);
        return Math.max(oldest,Math.min(today,picked+delta));
    }
    /** The axis's last day once {@code picked} must be on it: scrolled by whole weeks, never past today. */
    static long axisEnd(long axisEnd,long picked,long today){
        long end=Math.min(axisEnd,today);
        while(picked<end-(STRIP_DAYS-1))end-=STRIP_DAYS;
        while(picked>end)end=Math.min(today,end+STRIP_DAYS);
        return end;
    }

    // Find episode (plan item 10).

    /** The words of a search, lower-cased; blank text has none. */
    static List<String> terms(String query){
        List<String> out=new ArrayList<>();if(query==null)return out;
        for(String t:query.trim().split("\\s+"))if(!t.isEmpty())out.add(t.toLowerCase(Locale.ROOT));
        return out;
    }
    /** True when every word of the search appears, ignoring case, in one of the texts (the title, then the date written out). */
    static boolean matches(String query,String... texts){
        List<String> terms=terms(query);if(terms.isEmpty())return false;
        for(String term:terms){boolean found=false;for(String t:texts)if(t!=null&&indexOf(t,term,0)>=0){found=true;break;}if(!found)return false;}
        return true;
    }
    /** Every place a search word appears in {@code text}, as merged [start, end) ranges in the text's own indices. */
    static List<int[]> highlights(String query,String text){
        List<int[]> ranges=new ArrayList<>();if(text==null)return ranges;
        for(String term:terms(query))for(int at=indexOf(text,term,0);at>=0;at=indexOf(text,term,at+1))ranges.add(new int[]{at,at+term.length()});
        ranges.sort(Comparator.comparingInt(r->r[0]));List<int[]> merged=new ArrayList<>();
        for(int[] r:ranges){if(!merged.isEmpty()&&r[0]<=merged.get(merged.size()-1)[1])merged.get(merged.size()-1)[1]=Math.max(merged.get(merged.size()-1)[1],r[1]);else merged.add(r);}
        return merged;
    }
    /** Case-insensitive search that keeps the text's own indices (lower-casing can change a string's length). */
    private static int indexOf(String text,String term,int from){for(int i=Math.max(0,from);i+term.length()<=text.length();i++)if(text.regionMatches(true,i,term,0,term.length()))return i;return -1;}

    /** The lit notch: the nearest of {@link #SPEEDS}. */
    static int notch(float speed){int best=0;for(int i=1;i<SPEEDS.length;i++)if(Math.abs(SPEEDS[i]-speed)<Math.abs(SPEEDS[best]-speed))best=i;return best;}
    /** What OK gives next: 1.0, 1.25, 1.5, 1.75, 2.0 and back to 1.0. */
    static float nextSpeed(float speed){return SPEEDS[(notch(speed)+1)%SPEEDS.length];}
    /** "1.0", "1.25", "1.5": two decimals with a trailing zero dropped, never fewer than one. */
    static String speedLabel(float speed){String s=String.format(Locale.ROOT,"%.2f",speed);return s.endsWith("0")?s.substring(0,s.length()-1):s;}

    /** True when the feed was never fetched, was fetched {@link #STALE_MS} or longer ago, or the clock moved back past the fetch. */
    static boolean stale(long fetchedAt,long now){return fetchedAt<=0||now<fetchedAt||now-fetchedAt>=STALE_MS;}

    enum Unit{NEVER,NOW,MINUTES,HOURS,DAYS}
    record Ago(Unit unit,long value){}
    /** How long ago a fetch was, in the largest whole unit; under a minute (or a clock that moved back) is NOW. */
    static Ago ago(long fetchedAt,long now){
        if(fetchedAt<=0)return new Ago(Unit.NEVER,0);
        long minutes=Math.max(0,now-fetchedAt)/60_000;
        if(minutes<1)return new Ago(Unit.NOW,0);
        if(minutes<60)return new Ago(Unit.MINUTES,minutes);
        if(minutes<24*60)return new Ago(Unit.HOURS,minutes/60);
        return new Ago(Unit.DAYS,minutes/(24*60));
    }
}
