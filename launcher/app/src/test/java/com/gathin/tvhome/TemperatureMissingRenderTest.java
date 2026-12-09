package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Exercises the actual view with absent location and absent weather samples. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class TemperatureMissingRenderTest {
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void absentLocationAndSamplesAreNotReportedAsZero() {
        var context=RuntimeEnvironment.getApplication();
        var settings=new TemperatureSettings();
        var view=new TemperatureView(context,settings,PaletteColors.from(0xff101820),100);
        view.measure(View.MeasureSpec.makeMeasureSpec(400,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(250,View.MeasureSpec.EXACTLY));
        view.layout(0,0,400,250);
        assertEquals(context.getString(R.string.hb_temp_choose),view.status());
        assertTrue(view.description().contains("—"));
        settings.name="Fixture"; settings.latitude=13.7; settings.longitude=100.5;
        view.forecast=null;
        assertEquals(context.getString(R.string.hb_rain_unavailable),view.status());
        long now=Instant.now().getEpochSecond();
        view.forecast=new TemperatureForecast(List.of(new TemperatureForecast.Hour(now,Double.NaN,Double.NaN,Double.NaN)),List.of(),ZoneId.of("UTC"));
        view.fetched=System.currentTimeMillis();
        assertTrue(view.description().contains(context.getString(R.string.hb_temp_humidity,"—")));
        assertFalse(view.description().contains("0%"));
        Bitmap image=Bitmap.createBitmap(400,250,Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(image));
        image.recycle();
    }
}
