package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import java.time.Instant;

/** Draws model history and forecast without joining gaps or dissimilar units. */
final class TemperatureTrends {
    enum Mode { PAST, FUTURE, BOTH }
    static boolean usable(TemperatureForecast.Hour h,boolean humidity){return Double.isFinite(humidity?h.humidity():h.temperature());}
    static int points(TemperatureForecast f,long from,long to,boolean humidity){int n=0;for(var v:f.hours)if(v.time()>=from&&v.time()<to&&usable(v,humidity))n++;return n;}
    private final Context context;private final TemperatureForecast data;private final PaletteColors colors;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final float d,scale;private final long now;
    TemperatureTrends(Context context,TemperatureForecast data,PaletteColors colors,long now){this.context=context;this.data=data;this.colors=colors;this.now=now;d=context.getResources().getDisplayMetrics().density;scale=context.getResources().getConfiguration().fontScale;}
    void draw(Canvas c,float left,float top,float right,float bottom,boolean humidity,Mode mode,long pastSeconds,long futureSeconds,boolean ticks){
        long from=mode==Mode.FUTURE?now:now-pastSeconds,to=mode==Mode.PAST?now:now+futureSeconds;
        if(right<=left||bottom<=top||to<=from)return;
        float labelWidth=Math.min(35*d*scale,(right-left)*.32f),x0=left+labelWidth, labelSize=Math.min(10*d*scale,Math.max(7*d,(bottom-top)*.6f));
        float tickHeight=ticks?12*d*scale:0, chartBottom=bottom-tickHeight;
        if(right-x0<18*d||chartBottom-top<4*d)return;
        p.reset();p.setAntiAlias(true);p.setTextSize(labelSize);p.setColor(colors.muted);
        c.drawText(humidity?"%":"°",left,top+Math.min(chartBottom-top,labelSize),p);
        if(points(data,from,to,humidity)==0){c.drawText(context.getString(R.string.hb_temp_no_data),x0,top+Math.min(chartBottom-top,labelSize),p);return;}
        if(mode!=Mode.PAST){float x=x0+(right-x0)*(Math.max(from,now)-from)/(float)(to-from);p.setColor(colors.raised);c.drawRect(x,top,right,chartBottom,p);}
        float min=humidity?0:Float.POSITIVE_INFINITY,max=humidity?100:Float.NEGATIVE_INFINITY;
        if(!humidity){for(var v:data.hours)if(v.time()>=from&&v.time()<to&&usable(v,false)){min=Math.min(min,(float)v.temperature());max=Math.max(max,(float)v.temperature());}if(Float.isFinite(min)&&max-min<2){min-=1;max+=1;}}
        if(!Float.isFinite(min)){p.setColor(colors.muted);p.setTextSize(labelSize);c.drawText(context.getString(R.string.hb_temp_no_data),x0,top+Math.min(chartBottom-top,labelSize),p);return;}
        drawPart(c,x0,top,right,chartBottom,from,to,humidity,min,max,true);
        drawPart(c,x0,top,right,chartBottom,from,to,humidity,min,max,false);
        if(mode==Mode.BOTH){float x=x0+(right-x0)*(now-from)/(float)(to-from);p.setColor(colors.muted);p.setStrokeWidth(d);c.drawLine(x,top,x,chartBottom,p);}
        if(ticks){p.setTextSize(Math.min(10*d*scale,12*d));p.setColor(colors.muted);float last=x0-100*d;for(var mark=Instant.ofEpochSecond(from).atZone(data.zone).withMinute(0).withSecond(0).withNano(0);mark.toEpochSecond()<to;mark=mark.plusHours(1)){if(mark.toEpochSecond()<from||mark.getHour()%6!=0)continue;String label=DisplayTime.formatter("HH",DisplayTime.locale(context)).withZone(data.zone).format(mark);float x=x0+(right-x0)*(mark.toEpochSecond()-from)/(float)(to-from),width=p.measureText(label),lx=Math.max(x0,Math.min(right-width,x-width/2));if(lx>=last+3*d){c.drawText(label,lx,bottom,p);last=lx+width;}}}
    }
    private void drawPart(Canvas c,float left,float top,float right,float bottom,long from,long to,boolean humidity,float min,float max,boolean past){
        Path path=new Path();boolean connected=false;long previous=0;int count=0;float lastX=0,lastY=0;
        for(var v:data.hours){long t=v.time();if(t<from||t>=to||(past?t>=now:t<now))continue;if(!usable(v,humidity)){connected=false;continue;}float value=(float)(humidity?v.humidity():v.temperature());float x=left+(right-left)*(t-from)/(float)(to-from),y=bottom-(bottom-top)*(value-min)/(max-min);if(!connected||t-previous>3600)path.moveTo(x,y);else path.lineTo(x,y);previous=t;connected=true;count++;lastX=x;lastY=y;}
        p.setColor(colors.text);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f*d);p.setPathEffect(past?null:new DashPathEffect(new float[]{4*d,2*d},0));c.drawPath(path,p);p.setPathEffect(null);p.setStyle(Paint.Style.FILL);if(count==1)c.drawCircle(lastX,lastY,2*d,p);
    }
}
