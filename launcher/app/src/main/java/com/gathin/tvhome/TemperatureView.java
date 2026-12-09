package com.gathin.tvhome;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.time.*;
import java.util.*;

/** Visibility-scoped outdoor forecast. Rendering never substitutes missing data with zero. */
final class TemperatureView extends View {
    final TemperatureSettings settings; private final boolean glance;TemperatureForecast forecast;long fetched;boolean failed,loading,enabled=true,attached;Runnable changed;
    private final Paint p=new Paint(3);private final PaletteColors palette;private final Handler handler=new Handler(Looper.getMainLooper());private long attempted;private int generation,failures;private final SharedPreferences cache;
    private final Runnable tick=new Runnable(){public void run(){if(attached&&enabled){if(isShown()&&getWindowVisibility()==VISIBLE)refresh();invalidate();handler.postDelayed(this,60_000);}}};
    TemperatureView(Context c,TemperatureSettings s,PaletteColors palette,int opacity){this(c,s,palette,opacity,false);}
    TemperatureView(Context c,TemperatureSettings s,PaletteColors palette,int opacity,boolean glance){super(c);this.glance=glance;settings=s;this.palette=palette;cache=c.getSharedPreferences("temperature-cache",0);UiBackgroundDrawable bg=new UiBackgroundDrawable(palette.surface);bg.setFillOpacity(opacity);bg.setCornerRadius(12*getResources().getDisplayMetrics().density);setBackground(bg);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);String key=s.location().locationKey();try{forecast=TemperatureForecast.parse(cache.getString(key,""));fetched=cache.getLong(key+":time",0);}catch(Exception ignored){} }
    void active(boolean value){enabled=value;handler.removeCallbacks(tick);if(attached&&value)handler.post(tick);}
    void refresh(){refresh(false);}
    void refresh(boolean manual){long now=System.currentTimeMillis();if(!settings.located()||loading||now-attempted<(manual?30_000:Math.min(3600_000,60_000L<<Math.min(failures,6)))||!manual&&!failed&&forecast!=null&&now-fetched<15*60_000)return;attempted=now;loading=true;int token=++generation;RainClient.forecast(settings.location()).whenComplete((raw,error)->{TemperatureForecast parsed=null;try{if(error==null)parsed=TemperatureForecast.parse(raw);}catch(Exception ignored){}final TemperatureForecast result=parsed;handler.post(()->{if(token!=generation||!attached)return;loading=false;failed=result==null;if(failed)failures++;else failures=0;if(result!=null){forecast=result;fetched=RainClient.fetchedAt(settings.location());String key=settings.location().locationKey();SharedPreferences.Editor edit=cache.edit();if(cache.getAll().size()>=32&&!cache.contains(key))edit.clear();edit.putString(key,raw).putLong(key+":time",fetched).apply();}invalidate();setContentDescription(description());if(changed!=null)changed.run();});});}
    String text(int id,Object...args){return getContext().getString(id,args);}
    String percent(double n){return Double.isFinite(n)?String.format(Locale.getDefault(),"%.0f%%",n):"—";}
    String time(long epoch,String pattern){return DisplayTime.formatter(pattern,DisplayTime.locale(getContext())).withZone(forecast.zone).format(Instant.ofEpochSecond(epoch));}
    String status(){if(!settings.located())return text(R.string.hb_temp_choose);if(forecast==null)return text(loading?R.string.hb_rain_loading:R.string.hb_rain_unavailable);if(forecast.current(Instant.now().getEpochSecond())==null)return text(R.string.hb_rain_incomplete);long age=Math.max(0,(System.currentTimeMillis()-fetched)/60000);return text(failed||age>=60?R.string.hb_temp_saved:R.string.hb_temp_updated,age);}
    TemperatureForecast.Hour current(){return forecast==null||System.currentTimeMillis()-fetched>24*3600_000L?null:forecast.current(Instant.now().getEpochSecond());}
    String description(){var h=current();String result=settings.name+" · "+text(R.string.hb_temp_outdoors)+" · "+settings.degrees(h==null?Double.NaN:h.temperature())+" · "+text(R.string.hb_temp_humidity,percent(h==null?Double.NaN:h.humidity()))+" · "+status();float d=getResources().getDisplayMetrics().density,scale=getResources().getConfiguration().fontScale;if(!glance&&h!=null){boolean mixed=getHeight()>getWidth()&&getHeight()>=175*d*scale||getWidth()>=360*d*scale&&getHeight()>=200*d*scale;mixed=mixed&&TemperatureTrends.points(forecast,Instant.now().getEpochSecond()-43200,Instant.now().getEpochSecond(),false)>0;result+=" · "+text(mixed?R.string.hb_temp_access_mixed:R.string.hb_temp_access_forecast);}return result;}
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);setContentDescription(description());}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();attached=true;handler.post(tick);}
    @Override protected void onDetachedFromWindow(){attached=false;generation++;loading=false;handler.removeCallbacksAndMessages(null);super.onDetachedFromWindow();}
    private void line(Canvas c,String value,float x,float y,float size,int color,float width){p.setTextSize(size);p.setColor(color);String fit=android.text.TextUtils.ellipsize(value,new android.text.TextPaint(p),Math.max(1,width),android.text.TextUtils.TruncateAt.END).toString();c.drawText(fit,x,y,p);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float d=getResources().getDisplayMetrics().density,scale=getResources().getConfiguration().fontScale,w=getWidth(),h=getHeight(),pad=8*d;
        var hour=current();c.save();c.clipRect(pad,pad,w-pad,h-pad);
        float header=pad+12*d*scale;
        line(c,settings.name.isEmpty()?text(R.string.hb_temp_title):settings.name,pad,header,12*d*scale,palette.muted,w-2*pad);
        boolean valid=forecast!=null&&System.currentTimeMillis()-fetched<=24*3600_000L;
        boolean tall=!glance&&h>w&&h>=175*d*scale;
        boolean shallow=!glance&&h<160*d*scale&&w>200*d*scale;
        long now=Instant.now().getEpochSecond();TemperatureTrends trends=valid?new TemperatureTrends(getContext(),forecast,palette,now):null;
        float mainY;
        if(tall){
            float areaTop=header+5*d,areaBottom=h-pad,center=(areaTop+areaBottom)/2,summaryHeight=49*d*scale;
            float mainTop=center-summaryHeight/2,forecastTop=center+summaryHeight/2;
            float labelSize=9*d*scale,labelHeight=12*d*scale;
            line(c,text(R.string.hb_temp_past_short),pad,areaTop+labelSize,labelSize,palette.muted,w-2*pad);
            if(trends!=null){float begin=areaTop+labelHeight,end=mainTop-3*d,mid=(begin+end)/2;boolean ticks=w>=200*d*scale;
                trends.draw(c,pad,begin,w-pad,mid,false,TemperatureTrends.Mode.PAST,43200,0,ticks);
                trends.draw(c,pad,mid,w-pad,end,true,TemperatureTrends.Mode.PAST,43200,0,ticks);}
            mainY=mainTop+27*d*scale;
            line(c,settings.degrees(hour==null?Double.NaN:hour.temperature()),pad,mainY,Math.min(28*d*scale,h*.18f),palette.text,w-2*pad);
            line(c,text(R.string.hb_temp_humidity,percent(hour==null?Double.NaN:hour.humidity())),pad,mainY+15*d*scale,11*d*scale,palette.text,w-2*pad);
            line(c,text(R.string.hb_temp_future_short),pad,forecastTop+labelSize,labelSize,palette.muted,w-2*pad);
            if(trends!=null){float begin=forecastTop+labelHeight,end=areaBottom,mid=(begin+end)/2;boolean ticks=w>=200*d*scale;
                trends.draw(c,pad,begin,w-pad,mid,false,TemperatureTrends.Mode.FUTURE,0,86400,ticks);
                trends.draw(c,pad,mid,w-pad,end,true,TemperatureTrends.Mode.FUTURE,0,86400,ticks);}
        }else{
            mainY=header+30*d*scale;
            line(c,settings.degrees(hour==null?Double.NaN:hour.temperature()),pad,mainY,Math.min(32*d*scale,h*.26f),palette.text,shallow?w*.38f:w-2*pad);
            float humidityY=mainY+19*d*scale;
            line(c,text(R.string.hb_temp_humidity,percent(hour==null?Double.NaN:hour.humidity())),pad,humidityY,13*d*scale,palette.text,shallow?w*.38f:w-2*pad);
            if(!glance&&trends!=null){float left=shallow?w*.44f:pad,right=w-pad,top=shallow?header+4*d:humidityY+6*d,bottom=h-pad;
                if(right-left>35*d&&bottom-top>12*d){boolean mixed=!shallow&&w>=360*d*scale&&h>=200*d*scale;long past=mixed?(w>=600*d*scale||h>=300*d*scale?43200:21600):0,future=past==21600?64800:86400;
                    float label=10*d*scale;
                    if(bottom-top>40*d*scale){line(c,text(mixed?R.string.hb_temp_mixed_short:R.string.hb_temp_future_short),left,top+label,label,palette.muted,right-left);top+=13*d*scale;}
                    TemperatureTrends.Mode mode=mixed?TemperatureTrends.Mode.BOTH:TemperatureTrends.Mode.FUTURE;
                    boolean two=bottom-top>=24*d*scale;float mid=two?(top+bottom)/2:bottom;boolean ticks=right-left>=160*d*scale;
                    trends.draw(c,left,top,right,mid,false,mode,past,future,ticks);
                    if(two)trends.draw(c,left,mid,right,bottom,true,mode,past,future,ticks);
                }
            }
        }
        c.restore();
    }
}
