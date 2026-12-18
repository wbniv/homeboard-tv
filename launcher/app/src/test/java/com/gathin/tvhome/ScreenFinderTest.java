package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.net.InetAddress;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.Test;

/** A TV that is both a Homeboard TV and a Cast screen is one row, not two. */
public class ScreenFinderTest {
    private static InetAddress at(int host) { try { return InetAddress.getByAddress(new byte[]{(byte) 192, (byte) 168, 4, (byte) host}); } catch (Exception e) { throw new AssertionError(e); } }
    private static String merged(ScreenApprovals.State state, int homeboardAt, int castAt) {
        Map<String, InetAddress> cast = new LinkedHashMap<>(); cast.put("cast:nest", at(39)); cast.put("cast:tv", at(castAt));
        List<ScreenFinder.Found> found = ScreenFinder.merge(List.of(new ScreenApprovals.Screen("tv", "Bedroom TV", state, at(homeboardAt))), cast, Map.of("cast:nest", "Kitchen", "cast:tv", "Bedroom Cast"));
        return found.stream().map(f -> f.id + (f.ready() ? "" : "?")).collect(Collectors.joining(" "));
    }
    @Test public void anApprovedHomeboardTvHidesItsOwnCastScreen() { assertEquals("homeboard:tv cast:nest", merged(ScreenApprovals.State.READY, 27, 27)); }
    @Test public void withoutApprovalTheCastScreenStands() { assertEquals("cast:nest cast:tv", merged(ScreenApprovals.State.EXPIRED, 27, 27)); }
    @Test public void twoDifferentTvsBothStay() {
        assertEquals("homeboard:tv cast:nest cast:tv", merged(ScreenApprovals.State.READY, 27, 61));
        assertEquals("its row says why it cannot be used", "homeboard:tv? cast:nest cast:tv", merged(ScreenApprovals.State.EXPIRED, 27, 61));
    }

    /** docs/plans/2026-12-18-stream-screens-remembered.md, verification step 3. */
    @Test public void aCastRowIsNamedAfterTheHomeboardTvAtItsAddress() {
        Map<String, InetAddress> cast = new LinkedHashMap<>(); cast.put("cast:pr", at(27)); cast.put("cast:nest", at(39));
        List<ScreenFinder.Found> found = ScreenFinder.merge(List.of(
                new ScreenApprovals.Screen("c1", "Cast1", ScreenApprovals.State.EXPIRED, at(61)),
                new ScreenApprovals.Screen("c2", "Cast2", ScreenApprovals.State.EXPIRED, at(27))),
            cast, Map.of("cast:pr", "Project Room", "cast:nest", "kitchen"));
        assertEquals("homeboard:c1? cast:pr cast:nest", found.stream().map(f -> f.id + (f.ready() ? "" : "?")).collect(Collectors.joining(" ")));
        assertEquals("Cast1", found.get(0).name); assertNull(found.get(0).castName);
        assertEquals("one name per screen", "Cast2", found.get(1).name); assertEquals("its Cast name follows", "Project Room", found.get(1).castName);
        assertTrue(found.get(1).cast()); assertTrue(found.get(1).ready());
        assertEquals("a lone Cast screen keeps its name", "kitchen", found.get(2).name); assertNull(found.get(2).castName);
    }
    @Test public void aCastNameLikeTheTvsIsNotRepeated() {
        List<ScreenFinder.Found> found = ScreenFinder.merge(List.of(new ScreenApprovals.Screen("tv", "Bedroom TV", ScreenApprovals.State.EXPIRED, at(27))),
            Map.of("cast:tv", at(27)), Map.of("cast:tv", "Bedroom TV"));
        assertEquals("Bedroom TV", found.get(0).name); assertNull(found.get(0).castName);
    }
}
