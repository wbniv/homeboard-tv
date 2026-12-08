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
    String description(){var h=current();return settings.name+" · "+text(R.string.hb_temp_outdoors)+" · "+settings.degrees(h==null?Double.NaN:h.temperature())+" · "+text(R.string.hb_temp_humidity,percent(h==null?Double.NaN:h.humidity()))+" · "+status();}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();attached=true;handler.post(tick);}
    @Override protected void onDetachedFromWindow(){attached=false;generation++;loading=false;handler.removeCallbacksAndMessages(null);super.onDetachedFromWindow();}
    private void line(Canvas c,String value,float x,float y,float size,int color,float width){p.setTextSize(size);p.setColor(color);String fit=android.text.TextUtils.ellipsize(value,new android.text.TextPaint(p),Math.max(1,width),android.text.TextUtils.TruncateAt.END).toString();c.drawText(fit,x,y,p);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float d=getResources().getDisplayMetrics().density,scale=getResources().getConfiguration().fontScale,w=getWidth(),h=getHeight(),pad=8*d;
        var hour=current();c.save();c.clipRect(pad,pad,w-pad,h-pad);
        float header=pad+12*d*scale;
        line(c,settings.name.isEmpty()?text(R.string.hb_temp_title):settings.name,pad,header,12*d*scale,palette.muted,w-2*pad);
        boolean shallow=h<160*d*scale&&!glance&&w>200*d*scale;
        float mainY=header+30*d*scale;
        line(c,settings.degrees(hour==null?Double.NaN:hour.temperature()),pad,mainY,Math.min(32*d*scale,h*.26f),palette.text,shallow?w*.38f:w-2*pad);
        float humidityY=mainY+19*d*scale;
        line(c,text(R.string.hb_temp_humidity,percent(hour==null?Double.NaN:hour.humidity())),pad,humidityY,13*d*scale,palette.text,shallow?w*.38f:w-2*pad);
        if(!glance&&forecast!=null){
            float left=shallow?w*.44f:pad,right=w-pad,top=shallow?header+7*d:humidityY+10*d,bottom=h-pad-13*d*scale;
            if(right-left>35*d&&bottom-top>12*d){
                long start=Instant.now().getEpochSecond();float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
                for(var v:forecast.hours)if(v.time()>=start&&v.time()<start+86400&&Double.isFinite(v.temperature())){min=Math.min(min,(float)v.temperature());max=Math.max(max,(float)v.temperature());}
                if(Float.isFinite(min)){
                    if(max-min<2){max++;min--;}
                    Path path=new Path();boolean connected=false;long previous=0;
                    for(var v:forecast.hours){if(v.time()<start||v.time()>=start+86400)continue;if(!Double.isFinite(v.temperature())){connected=false;continue;}float x=left+(right-left)*(v.time()-start)/86400f,y=bottom-(bottom-top)*(float)((v.temperature()-min)/(max-min));if(!connected||v.time()-previous>3600)path.moveTo(x,y);else path.lineTo(x,y);connected=true;previous=v.time();}
                    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);p.setColor(palette.text);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
                    float last=-100*d;for(var mark=Instant.ofEpochSecond(start).atZone(forecast.zone).withMinute(0).withSecond(0).withNano(0);mark.toEpochSecond()<start+86400;mark=mark.plusHours(1))if(mark.toEpochSecond()>=start&&mark.getHour()%6==0){float x=left+(right-left)*(mark.toEpochSecond()-start)/86400f;float size=(right-left<180*d?9:11)*d*scale;String label=time(mark.toEpochSecond(),right-left<240*d?"HH":"HH:mm");p.setTextSize(size);float width=p.measureText(label);float lx=Math.max(left,Math.min(right-width,x-width/2));if(lx>=last+3*d){line(c,label,lx,bottom+11*d*scale,size,palette.muted,width+2*d);last=lx+width;}}
                }
            }
        }
        c.restore();
    }
}
