package com.gathin.tvhome;

import org.json.*;

final class ScopeSettings {
    final int millis, gain;
    ScopeSettings() { this(50,1); }
    ScopeSettings(int millis,int gain) { this.millis=millis;this.gain=gain; }
    static ScopeSettings parse(JSONObject j) {
        if(j==null)return new ScopeSettings();
        int ms=j.optInt("millis",50),g=j.optInt("gain",1);
        if(ms!=20&&ms!=50&&ms!=100||g!=1&&g!=2&&g!=4)throw new IllegalArgumentException("Invalid oscilloscope settings");
        return new ScopeSettings(ms,g);
    }
    JSONObject json() { try{return new JSONObject().put("millis",millis).put("gain",gain);}catch(JSONException e){throw new IllegalStateException(e);} }
}
