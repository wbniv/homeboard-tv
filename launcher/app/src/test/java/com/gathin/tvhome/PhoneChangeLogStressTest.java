package com.gathin.tvhome;

import org.json.JSONArray;
import org.junit.Test;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.Assert.*;

/**
 * Stress for the long poll that keeps phones in step (PhoneChangeLog). The TV commits a change (its revision moves) and then appends the
 * event, two steps, so a request that arrives between them sees "the TV is ahead and I have nothing" and used to answer snapshot,
 * which makes a phone reload its whole state for a change that was one event away. Every iteration starts the held request and the
 * producer together on a barrier, so both orders and every interleaving between them get exercised, with no delay anywhere:
 * the only waiting is the barrier and the reply itself.
 */
public class PhoneChangeLogStressTest {
    private static PhoneChangeLog.Event event(long rev){return new PhoneChangeLog.Event(rev,"ops","Pixel","Change grid","op"+rev,new JSONArray(),rev);}
    private static final int ITERATIONS=Integer.getInteger("stress.iterations",20_000);

    @Test public void aPhoneAtTheHeadOfTheLogIsNeverToldToReloadForAChangeThatIsOneAppendAway()throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2);
        int snapshots=0;String first=null;
        try{
            for(int i=0;i<ITERATIONS;i++){
                PhoneChangeLog log=new PhoneChangeLog();log.append(event(40));   // the phone is up to date: it holds the newest event
                AtomicLong revision=new AtomicLong(40);
                CyclicBarrier start=new CyclicBarrier(2);
                Future<PhoneChangeLog.Reply> held=pool.submit(()->{start.await();return log.since(40,revision::get,30_000);});
                start.await();
                revision.set(41);log.append(event(41));   // the order the TV uses: the revision moves, then the event is logged
                PhoneChangeLog.Reply reply=held.get(10,TimeUnit.SECONDS);   // a failure guard, never the success path
                if(reply.snapshot){snapshots++;if(first==null)first="iteration "+i;}
                else{assertEquals(41,reply.revision);assertEquals(1,reply.events.size());assertEquals("op41",reply.events.get(0).operation);}
            }
        }finally{pool.shutdownNow();}
        assertEquals(snapshots+" of "+ITERATIONS+" held requests were answered with a needless snapshot (first at "+first+")",0,snapshots);
    }

    @Test public void manyHeldRequestsAreAllAnsweredByOneAppend()throws Exception {
        int phones=8;ExecutorService pool=Executors.newFixedThreadPool(phones);
        try{
            for(int round=0;round<500;round++){
                PhoneChangeLog log=new PhoneChangeLog();log.append(event(40));AtomicLong revision=new AtomicLong(40);
                CyclicBarrier start=new CyclicBarrier(phones+1);
                java.util.List<Future<PhoneChangeLog.Reply>> held=new java.util.ArrayList<>();
                for(int p=0;p<phones;p++)held.add(pool.submit(()->{start.await();return log.since(40,revision::get,30_000);}));
                start.await();revision.set(41);log.append(event(41));
                for(Future<PhoneChangeLog.Reply> f:held){PhoneChangeLog.Reply r=f.get(10,TimeUnit.SECONDS);assertFalse("round "+round,r.snapshot);assertEquals(1,r.events.size());}
            }
        }finally{pool.shutdownNow();}
    }
}
