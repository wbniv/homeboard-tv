package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class TrelloRefreshPolicyTest {
    @Test public void failuresBackOffAndSuccessRestoresNormalInterval(){
        TrelloRefreshPolicy policy=new TrelloRefreshPolicy();long now=1000;
        assertEquals(0,policy.remaining(now));
        long[] expected={5,10,20,40,60,60};
        for(long minutes:expected){policy.completed(false,now);assertEquals(minutes*60000,policy.remaining(now));}
        assertEquals(59*60000,policy.remaining(now+60000));
        policy.completed(true,now);assertEquals(5*60000,policy.remaining(now));
        policy.reset();assertEquals(0,policy.remaining(now));
    }
}
