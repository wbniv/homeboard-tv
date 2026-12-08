package com.gathin.tvhome;
import org.json.*;
final class TemperatureSettings {
    double latitude=Double.NaN,longitude=Double.NaN;String name="";boolean fahrenheit,uv;
    boolean located(){return RainSettings.coordinates(latitude,longitude);}
    RainSettings location(){RainSettings r=new RainSettings();r.latitude=latitude;r.longitude=longitude;r.name=name;r.automatic=false;return r;}
    JSONObject json(){try{JSONObject j=new JSONObject().put("name",name).put("fahrenheit",fahrenheit).put("uv",uv);if(located())j.put("latitude",latitude).put("longitude",longitude);return j;}catch(JSONException e){throw new IllegalStateException(e);}}
    static TemperatureSettings parse(JSONObject j){TemperatureSettings s=new TemperatureSettings();if(j==null)return s;s.name=j.optString("name","");s.latitude=j.optDouble("latitude",Double.NaN);s.longitude=j.optDouble("longitude",Double.NaN);if(!s.located()){s.latitude=Double.NaN;s.longitude=Double.NaN;}s.fahrenheit=j.optBoolean("fahrenheit");s.uv=j.optBoolean("uv");return s;}
    String degrees(double value){return Double.isFinite(value)?String.format(java.util.Locale.getDefault(),"%.0f°%s",fahrenheit?value*1.8+32:value,fahrenheit?"F":"C"):"—";}
}
