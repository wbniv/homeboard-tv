package com.gathin.tvhome;

import org.json.*;
import java.util.Set;

/** Nullable overrides inherit dashboard defaults; never stores credentials or widget data. */
final class WidgetAppearance {
    static final Set<String> ICONS=Set.of("auto","none","pin","home","cup","star","list");
    String icon="auto"; Integer color,opacity;
    static WidgetAppearance parse(JSONObject json)throws JSONException {
        WidgetAppearance a=new WidgetAppearance();if(json==null)return a;
        for(java.util.Iterator<String> i=json.keys();i.hasNext();)if(!Set.of("icon","color","opacity").contains(i.next()))throw new JSONException("Unknown appearance field");
        a.icon=json.optString("icon","auto");if(!ICONS.contains(a.icon))throw new JSONException("Unknown icon");
        if(json.has("color")){String s=json.getString("color");if(!s.matches("#[0-9a-fA-F]{6}"))throw new JSONException("Use #RRGGBB");a.color=android.graphics.Color.parseColor(s);}
        if(json.has("opacity")){Object n=json.get("opacity");if(!(n instanceof Number)||((Number)n).doubleValue()!=((Number)n).intValue()||((Number)n).intValue()<0||((Number)n).intValue()>100)throw new JSONException("Opacity must be 0–100");a.opacity=((Number)n).intValue();}
        return a;
    }
    JSONObject json(){try{JSONObject j=new JSONObject().put("icon",icon);if(color!=null)j.put("color",String.format(java.util.Locale.ROOT,"#%06X",color&0xffffff));if(opacity!=null)j.put("opacity",opacity);return j;}catch(JSONException e){throw new IllegalStateException(e);}}
    int opacity(int inherited){return opacity==null?inherited:opacity;}
    PaletteColors palette(PaletteColors inherited){return color==null?inherited:PaletteColors.withSurface(color);}
    String glyph(String key){return "auto".equals(icon)?HomeLayout.isNoticeWidget(key)?"pin":"":"none".equals(icon)?"":icon;}
}
