package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class CastProbeOwnershipTest {
    @Test public void capturesOnlyItsCorrelatedLoadAndRefusesReplacementAndStaleStatus() {
        CastProbeOwnership owner = new CastProbeOwnership("private-url", 11);
        owner.status(12, 7, "private-url", 100);
        assertEquals(-1, owner.controllableId(100));
        owner.status(11, 7, "different-url", 101);
        assertEquals(-1, owner.controllableId(101));
        owner.status(11, 7, "private-url", 102);
        assertEquals(7, owner.controllableId(102));
        owner.status(13, 7, null, 103); // ordinary updates may omit unchanged metadata
        assertEquals(7, owner.controllableId(103));
        assertEquals(-1, owner.controllableId(5104));
        owner.status(14, 8, "private-url", 5200); // another load, even of the same URL
        assertEquals(-1, owner.controllableId(5200));
        owner.status(15, 7, null, 5201); // a delayed old status cannot restore authority
        assertEquals(-1, owner.controllableId(5201));
        owner.absent(5202);
        assertEquals(-1, owner.controllableId(5202));
        owner.disconnected();
        owner.status(11, 7, "private-url", 5203);
        assertEquals(-1, owner.controllableId(5203));
    }
}
