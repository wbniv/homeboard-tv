package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLog;

@RunWith(RobolectricTestRunner.class)
public class WidgetUpdateStatsTest {
    /** HB_WIDGET_STATS lines: exact JSON, first update always, then at most one per widget per 60 s. */
    @Test public void widgetUpdateStatsFormatAndRateLimit(){
        long[] now={1_000};WidgetUpdateStats stats=new WidgetUpdateStats(()->now[0]);
        assertEquals("{\"event\":\"widget_updates\",\"id\":7,\"updates\":1}",stats.record(7));
        now[0]+=10_000;assertNull(stats.record(7));
        assertEquals("{\"event\":\"widget_updates\",\"id\":9,\"updates\":1}",stats.record(9));
        now[0]+=49_999;assertNull(stats.record(7));
        now[0]+=1;assertEquals("{\"event\":\"widget_updates\",\"id\":7,\"updates\":4}",stats.record(7));
        now[0]+=59_999;assertNull(stats.record(7));
        now[0]+=1;assertEquals(WidgetUpdateStats.line(7,6),stats.record(7));
    }

    @Test public void debugBuildsLogTheFirstUpdateOfAWidget(){
        ShadowLog.clear();
        WidgetUpdateStats.report(987_654);
        List<ShadowLog.LogItem> logs=ShadowLog.getLogsForTag(WidgetUpdateStats.TAG);
        assertEquals(1,logs.size());
        assertTrue(logs.get(0).msg,logs.get(0).msg.contains("\"id\":987654"));
    }
}
