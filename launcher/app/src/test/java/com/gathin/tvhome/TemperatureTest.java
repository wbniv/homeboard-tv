package com.gathin.tvhome;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.json.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class TemperatureTest {
    private JSONObject fixture()throws Exception{return new JSONObject("{\"timezone\":\"Asia/Bangkok\",\"hourly_units\":{\"temperature_2m\":\"°C\",\"relative_humidity_2m\":\"%\"},\"hourly\":{\"time\":[10000,13600],\"temperature_2m\":[-15,0],\"apparent_temperature\":[null,-2],\"relative_humidity_2m\":[0,100]}}");}
    @Test public void preservesZeroNegativeAndMissingValues()throws Exception{var f=TemperatureForecast.parse(fixture().toString());assertEquals(-15,f.current(10001).temperature(),0);assertEquals(0,f.current(10001).humidity(),0);assertTrue(Double.isNaN(f.current(10001).feels()));assertEquals(100,f.current(13600).humidity(),0);assertNull(f.current(17200));}
    @Test public void mismatchedUnitsAndIntervalsAreRejected()throws Exception{var j=fixture();j.getJSONObject("hourly_units").put("temperature_2m","°F");try{TemperatureForecast.parse(j.toString());fail();}catch(IllegalArgumentException expected){}j=fixture();j.getJSONObject("hourly").put("temperature_2m",new JSONArray("[1]"));try{TemperatureForecast.parse(j.toString());fail();}catch(IllegalArgumentException expected){}}
    @Test public void invalidHumidityIsMissingNotZero()throws Exception{var j=fixture();j.getJSONObject("hourly").put("relative_humidity_2m",new JSONArray("[-1,101]"));var f=TemperatureForecast.parse(j.toString());assertTrue(Double.isNaN(f.hours.get(0).humidity()));assertTrue(Double.isNaN(f.hours.get(1).humidity()));}
    @Test public void chartLineHasReadableContrastAgainstForecastBackground(){for(int base:new int[]{0xff101820,0xfffaf8ef}){PaletteColors palette=PaletteColors.from(base);assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(palette.text,palette.raised)>=3.0);assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(palette.text,palette.surface)>=3.0);}}
    @Test public void historyAndForecastUseIndependentWindowsAndMissingHumidity()throws Exception{var f=TemperatureForecast.parse(fixture().toString());long now=13600;assertEquals(1,TemperatureTrends.points(f,now-43200,now,false));assertEquals(1,TemperatureTrends.points(f,now,now+86400,true));var j=fixture();j.getJSONObject("hourly").put("relative_humidity_2m",new JSONArray("[null,100]"));f=TemperatureForecast.parse(j.toString());assertEquals(0,TemperatureTrends.points(f,now-43200,now,true));assertEquals(1,TemperatureTrends.points(f,now,now+86400,true));}
    @Test public void persistenceKeepsInstancesIndependent()throws Exception{HomeLayout l=new HomeLayout();l.addPanel(HomeLayout.TEMPERATURE);l.addPanel(HomeLayout.TEMPERATURE+":2");TemperatureSettings s=new TemperatureSettings();s.latitude=13.7;s.longitude=100.5;s.name="Bangkok";s.fahrenheit=true;l.temperatureSettings.put(HomeLayout.TEMPERATURE,s);HomeLayout restored=HomeLayout.parse(l.encode());assertEquals("32°F",restored.temperature(HomeLayout.TEMPERATURE).degrees(0));assertFalse(restored.temperature(HomeLayout.TEMPERATURE+":2").fahrenheit);assertEquals(WidgetKind.TEMPERATURE,WidgetKind.of(HomeLayout.TEMPERATURE+":2"));}
}
