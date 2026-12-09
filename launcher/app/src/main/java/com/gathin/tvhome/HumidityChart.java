package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import java.time.Instant;

/** Passive 24-hour humidity chart; exact readings remain in the hourly table. */
final class HumidityChart extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TemperatureForecast forecast;
    private final PaletteColors palette;
    private final long start,now;
    HumidityChart(Context context,TemperatureForecast forecast,PaletteColors palette,long start){
        super(context);this.forecast=forecast;this.palette=palette;this.now=start;this.start=start-43200;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float d=getResources().getDisplayMetrics().density,scale=getResources().getConfiguration().fontScale;
        float left=50*d*scale,right=getWidth()-12*d,top=12*d,bottom=getHeight()-28*d*scale;
        if(right<=left||bottom<=top)return;
        paint.setTextSize(12*d*scale);paint.setStrokeWidth(d);paint.setColor(palette.muted);
        for(int value:new int[]{100,50,0}){float y=bottom-(bottom-top)*value/100f;c.drawLine(left,y,right,y,paint);c.drawText(value+"%",2*d,y+4*d*scale,paint);}
        Path path=new Path(),future=new Path();boolean connected=false;long previous=0;boolean previousPast=false;int points=0;
        paint.setColor(palette.text);
        for(var hour:forecast.hours){long time=hour.time();if(time<start||time>=start+129600)continue;double v=hour.humidity();if(!Double.isFinite(v)){connected=false;continue;}
            float x=left+(right-left)*(time-start)/129600f,y=bottom-(bottom-top)*(float)v/100f;
            boolean past=time<now;Path active=past?path:future;if(!connected||time-previous>3600||past!=previousPast)active.moveTo(x,y);else active.lineTo(x,y);c.drawCircle(x,y,2.5f*d,paint);previous=time;previousPast=past;connected=true;points++;
        }
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*d);c.drawPath(path,paint);paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{5*d,3*d},0));c.drawPath(future,paint);paint.setPathEffect(null);paint.setStyle(Paint.Style.FILL);float nowX=left+(right-left)*(now-start)/129600f;paint.setColor(palette.muted);paint.setStrokeWidth(d);c.drawLine(nowX,top,nowX,bottom,paint);
        if(points==0){paint.setColor(palette.muted);c.drawText(getContext().getString(R.string.hb_temp_humidity_unavailable),left,top+25*d*scale,paint);}
        paint.setColor(palette.muted);float last=left-100*d;
        for(var tick=Instant.ofEpochSecond(start).atZone(forecast.zone).withMinute(0).withSecond(0).withNano(0);tick.toEpochSecond()<start+129600;tick=tick.plusHours(1)){
            if(tick.toEpochSecond()<start||tick.getHour()%6!=0)continue;
            String label=DisplayTime.formatter("HH:mm",DisplayTime.locale(getContext())).withZone(forecast.zone).format(tick);
            float x=left+(right-left)*(tick.toEpochSecond()-start)/129600f,width=paint.measureText(label),labelX=Math.max(left,Math.min(right-width,x-width/2));
            if(labelX>=last+8*d){c.drawText(label,labelX,bottom+19*d*scale,paint);last=labelX+width;}
        }
    }
}
