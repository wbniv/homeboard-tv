package com.gathin.tvhome;
import org.json.*;
import java.time.*;
import java.util.*;
final class TemperatureForecast {
    record Hour(long time,double temperature,double feels,double humidity){}
    record Day(long time,double low,double high,double uv){}
    final List<Hour> hours;final List<Day> days;final ZoneId zone;
    TemperatureForecast(List<Hour> hours,List<Day> days,ZoneId zone){this.hours=List.copyOf(hours);this.days=List.copyOf(days);this.zone=zone;}
    static double value(JSONArray a,int i){if(a==null||a.isNull(i))return Double.NaN;double v=a.optDouble(i,Double.NaN);return Double.isFinite(v)?v:Double.NaN;}
    static TemperatureForecast parse(String raw)throws Exception{
        JSONObject j=new JSONObject(raw),h=j.getJSONObject("hourly"),units=j.getJSONObject("hourly_units");
        if(!"°C".equals(units.optString("temperature_2m"))||!"%".equals(units.optString("relative_humidity_2m")))throw new IllegalArgumentException("Weather units unavailable");
        JSONArray times=h.getJSONArray("time"),temp=h.getJSONArray("temperature_2m"),feels=h.optJSONArray("apparent_temperature"),humidity=h.optJSONArray("relative_humidity_2m");
        if(times.length()!=temp.length()||humidity!=null&&humidity.length()!=times.length()||feels!=null&&feels.length()!=times.length())throw new IllegalArgumentException("Weather intervals unavailable");
        List<Hour> hours=new ArrayList<>();long previous=Long.MIN_VALUE;
        for(int i=0;i<Math.min(300,times.length());i++){long t=times.getLong(i);if(t<=previous)throw new IllegalArgumentException("Weather times out of order");previous=t;double rh=value(humidity,i);if(rh<0||rh>100)rh=Double.NaN;hours.add(new Hour(t,value(temp,i),value(feels,i),rh));}
        List<Day> days=new ArrayList<>();JSONObject d=j.optJSONObject("daily");if(d!=null){JSONArray dt=d.getJSONArray("time");for(int i=0;i<Math.min(11,dt.length());i++)days.add(new Day(dt.getLong(i),value(d.optJSONArray("temperature_2m_min"),i),value(d.optJSONArray("temperature_2m_max"),i),value(d.optJSONArray("uv_index_max"),i)));}
        return new TemperatureForecast(hours,days,ZoneId.of(j.getString("timezone")));
    }
    Hour current(long epoch){for(Hour h:hours)if(h.time<=epoch&&epoch<h.time+3600)return h;return null;}
}
