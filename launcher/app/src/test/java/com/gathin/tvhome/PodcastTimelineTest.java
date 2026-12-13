package com.gathin.tvhome;

import java.time.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** The pure decisions behind the Podcasts full screen (plan 2026-12-13-podcast-oscilloscope). */
public class PodcastTimelineTest {
    private static final ZoneId BANGKOK=ZoneId.of("Asia/Bangkok");
    private static long at(String local){return LocalDateTime.parse(local).atZone(BANGKOK).toInstant().toEpochMilli();}
    private record E(String id,long published){}

    @Test public void groupsByLocalDayNewestFirstWithUndatedLast(){
        var episodes=List.of(new E("dec08",at("2026-12-08T07:00")),new E("undated",0),new E("dec12-21",at("2026-12-12T21:00")),new E("dec12-13",at("2026-12-12T13:00")),new E("dec07",at("2026-12-07T17:00")),new E("dec12-17",at("2026-12-12T17:00")));
        var days=PodcastTimeline.byDay(episodes,E::published,BANGKOK);
        assertEquals(4,days.size());
        assertEquals(LocalDate.parse("2026-12-12").toEpochDay(),days.get(0).epochDay());
        assertEquals(List.of("dec12-21","dec12-17","dec12-13"),days.get(0).items().stream().map(E::id).toList());
        assertEquals(List.of("dec08"),days.get(1).items().stream().map(E::id).toList());
        assertEquals(List.of("dec07"),days.get(2).items().stream().map(E::id).toList());
        assertFalse(days.get(3).dated());assertEquals(List.of("undated"),days.get(3).items().stream().map(E::id).toList());
    }
    @Test public void dayIsTheLocalDayNotTheUtcDay(){
        // 2026-12-12T23:30 in Bangkok is 16:30 UTC the same day; 00:30 local on the 13th is still the 12th in UTC.
        var days=PodcastTimeline.byDay(List.of(new E("late",at("2026-12-13T00:30")),new E("early",at("2026-12-12T23:30"))),E::published,BANGKOK);
        assertEquals(2,days.size());
    }
    @Test public void gapMarkerCountsEmptyDaysAndOnlyFromTwo(){
        var days=PodcastTimeline.byDay(List.of(new E("a",at("2026-12-12T09:00")),new E("b",at("2026-12-08T09:00")),new E("c",at("2026-12-07T09:00")),new E("d",at("2026-12-05T09:00")),new E("e",0)),E::published,BANGKOK);
        assertEquals(0,days.get(0).quietDaysBefore());
        assertEquals("12th then 8th: the 9th, 10th and 11th were quiet",3,days.get(1).quietDaysBefore());
        assertEquals("consecutive days",0,days.get(2).quietDaysBefore());
        assertEquals("one quiet day (the 6th) is not a gap",0,days.get(3).quietDaysBefore());
        assertEquals("undated never gets a gap",0,days.get(4).quietDaysBefore());
    }
    @Test public void gapIsMeasuredFromTheNearestDatedDayAbove(){
        var days=PodcastTimeline.byDay(List.of(new E("a",at("2026-12-12T09:00")),new E("b",at("2026-12-09T09:00"))),E::published,BANGKOK);
        assertEquals(2,days.get(1).quietDaysBefore());
    }
    @Test public void stripPlacesTodayAtTheRightAndDropsOlderThanSevenDays(){
        long now=at("2026-12-13T12:00");
        assertEquals((6+0.5f)/7,PodcastTimeline.stripPosition(at("2026-12-13T12:00"),now,BANGKOK),1e-4);
        assertEquals(0f,PodcastTimeline.stripPosition(at("2026-12-07T00:00"),now,BANGKOK),1e-4);
        assertEquals(-1f,PodcastTimeline.stripPosition(at("2026-12-06T23:59"),now,BANGKOK),0);
        assertEquals("a date in the future is off the strip",-1f,PodcastTimeline.stripPosition(at("2026-12-14T01:00"),now,BANGKOK),0);
        assertEquals(-1f,PodcastTimeline.stripPosition(0,now,BANGKOK),0);
        long[] days=PodcastTimeline.stripDays(now,BANGKOK);
        assertEquals(LocalDate.parse("2026-12-07").toEpochDay(),days[0]);assertEquals(LocalDate.parse("2026-12-13").toEpochDay(),days[6]);
    }
    @Test public void speedNotchesStepAndWrapLikeTheOldButton(){
        float[] expectedNext={1.25f,1.5f,1.75f,2f,1f};
        for(int i=0;i<5;i++){assertEquals(i,PodcastTimeline.notch(PodcastTimeline.SPEEDS[i]));assertEquals(expectedNext[i],PodcastTimeline.nextSpeed(PodcastTimeline.SPEEDS[i]),0);}
        assertEquals("an off-grid speed lights the nearest notch",1,PodcastTimeline.notch(1.3f));
        assertEquals(0,PodcastTimeline.notch(.5f));assertEquals(4,PodcastTimeline.notch(3f));
        assertEquals("1.0",PodcastTimeline.speedLabel(1f));assertEquals("1.25",PodcastTimeline.speedLabel(1.25f));assertEquals("1.5",PodcastTimeline.speedLabel(1.5f));assertEquals("2.0",PodcastTimeline.speedLabel(2f));
    }
    @Test public void staleAfterThirtyMinutesOrWhenNeverFetched(){
        long now=at("2026-12-13T12:00");
        assertTrue("never fetched",PodcastTimeline.stale(0,now));
        assertFalse(PodcastTimeline.stale(now-29*60_000,now));
        assertTrue(PodcastTimeline.stale(now-30*60_000,now));
        assertTrue("clock moved back",PodcastTimeline.stale(now+60_000,now));
    }
    @Test public void agoPicksTheLargestWholeUnit(){
        long now=at("2026-12-13T12:00");
        assertEquals(PodcastTimeline.Unit.NEVER,PodcastTimeline.ago(0,now).unit());
        assertEquals(PodcastTimeline.Unit.NOW,PodcastTimeline.ago(now-59_000,now).unit());
        assertEquals(new PodcastTimeline.Ago(PodcastTimeline.Unit.MINUTES,4),PodcastTimeline.ago(now-4*60_000-10_000,now));
        assertEquals(new PodcastTimeline.Ago(PodcastTimeline.Unit.HOURS,2),PodcastTimeline.ago(now-150*60_000,now));
        assertEquals(new PodcastTimeline.Ago(PodcastTimeline.Unit.DAYS,3),PodcastTimeline.ago(now-3*24*3_600_000L,now));
    }
    @Test public void stateOrder(){
        assertEquals(PodcastTimeline.State.PLAYING,PodcastTimeline.state(10,true,true));
        assertEquals(PodcastTimeline.State.PLAYED,PodcastTimeline.state(0,true,false));
        assertEquals(PodcastTimeline.State.STARTED,PodcastTimeline.state(10,false,false));
        assertEquals(PodcastTimeline.State.NEW,PodcastTimeline.state(0,false,false));
    }
    @Test public void feedDatesAndDurations(){
        assertEquals(Instant.parse("2026-12-13T02:00:00Z").toEpochMilli(),PodcastFeed.published("Sat, 12 Dec 2026 21:00:00 -0500"));
        assertEquals(Instant.parse("2026-12-12T21:00:00Z").toEpochMilli(),PodcastFeed.published("Sat, 12 Dec 2026 21:00:00 GMT"));
        assertEquals(Instant.parse("2026-12-13T02:00:00Z").toEpochMilli(),PodcastFeed.published("Sat, 12 Dec 2026 21:00:00 EST"));
        assertEquals(Instant.parse("2026-12-12T21:00:00Z").toEpochMilli(),PodcastFeed.published("2026-12-12T21:00:00Z"));
        assertEquals(0,PodcastFeed.published("yesterday"));assertEquals(0,PodcastFeed.published(""));
        assertEquals(304_000,PodcastFeed.duration("5:04"));assertEquals(3_723_000,PodcastFeed.duration("1:02:03"));assertEquals(304_000,PodcastFeed.duration("304"));
        assertEquals(0,PodcastFeed.duration("NaN"));assertEquals(0,PodcastFeed.duration("-5"));assertEquals(0,PodcastFeed.duration("abc"));assertEquals(0,PodcastFeed.duration("1::2"));
    }
}
