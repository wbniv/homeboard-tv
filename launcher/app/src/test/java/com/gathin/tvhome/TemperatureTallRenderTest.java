package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Native canvas fixture for a tall dashboard body with real past and future data. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class TemperatureTallRenderTest {
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void tallBodyKeepsPastAndForecastAroundCurrentReading()throws Exception{
        long now=Instant.now().getEpochSecond(),hour=now-now%3600;
        var samples=new ArrayList<TemperatureForecast.Hour>();
        for(int i=-12;i<=24;i++)samples.add(new TemperatureForecast.Hour(hour+i*3600,29+Math.sin(i/3.0)*4,32,70+Math.sin(i/5.0)*15));
        var settings=new TemperatureSettings();settings.name="Bangkok";settings.latitude=13.7;settings.longitude=100.5;
        var view=new TemperatureView(RuntimeEnvironment.getApplication(),settings,PaletteColors.from(0xff101820),100);
        view.forecast=new TemperatureForecast(samples,java.util.List.of(),ZoneId.of("Asia/Bangkok"));view.fetched=System.currentTimeMillis();
        view.measure(View.MeasureSpec.makeMeasureSpec(240,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(440,View.MeasureSpec.EXACTLY));view.layout(0,0,240,440);
        assertTrue(view.description().contains("Past model estimates and forecasts"));
        Bitmap image=Bitmap.createBitmap(240,440,Bitmap.Config.ARGB_8888);view.draw(new Canvas(image));
        File out=new File("/workspace/docs/diagnostics/temp-tall-native.png");out.getParentFile().mkdirs();try(var stream=new FileOutputStream(out)){assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,stream));}image.recycle();
    }
}
