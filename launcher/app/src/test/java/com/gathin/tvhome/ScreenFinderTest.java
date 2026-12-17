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
}
