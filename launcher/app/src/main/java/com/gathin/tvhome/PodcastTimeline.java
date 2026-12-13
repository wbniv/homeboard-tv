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
    /** The local day of each strip column, oldest first. */
    static long[] stripDays(long now,ZoneId zone){long today=epochDay(now,zone);long[] days=new long[STRIP_DAYS];for(int i=0;i<STRIP_DAYS;i++)days[i]=today-(STRIP_DAYS-1)+i;return days;}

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
