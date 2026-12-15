package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class CastPlaybackOwnershipTest {
    @Test public void controlsOnlyTheLoadCorrelatedMediaSessionAndRejectsReplacement() {
        CastPlaybackOwnership ownership = new CastPlaybackOwnership("private-endpoint", 11);
        ownership.status(12, 7, "private-endpoint", 100);
        assertEquals(-1, ownership.controllableId(100));
        ownership.status(11, 7, "other-endpoint", 101);
        assertEquals(-1, ownership.controllableId(101));
        ownership.status(11, 7, "private-endpoint", 102);
        assertEquals(7, ownership.controllableId(102));
        ownership.status(13, 7, null, 103);
        assertEquals(7, ownership.controllableId(103));
        ownership.status(14, 8, "private-endpoint", 104);
        assertEquals(-1, ownership.controllableId(104));
        ownership.status(15, 7, "private-endpoint", 105);
        assertEquals(-1, ownership.controllableId(105));
    }

    @Test public void expiresStaleStatusAndRevokesAfterMissingMediaOrDisconnect() {
        CastPlaybackOwnership ownership = new CastPlaybackOwnership("private-endpoint", 11);
        ownership.status(11, 7, "private-endpoint", 100);
        assertEquals(7, ownership.controllableId(5_100));
        assertEquals(-1, ownership.controllableId(5_101));
        ownership.absent(5_102);
        ownership.status(12, 7, "private-endpoint", 5_103);
        assertEquals(-1, ownership.controllableId(5_103));

        CastPlaybackOwnership disconnected = new CastPlaybackOwnership("private-endpoint", 11);
        disconnected.status(11, 7, "private-endpoint", 100);
        disconnected.disconnected();
        assertEquals(-1, disconnected.controllableId(101));
    }
}
