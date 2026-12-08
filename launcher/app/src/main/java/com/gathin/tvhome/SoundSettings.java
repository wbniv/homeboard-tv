package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

/** UI owns persistence; audio reads one immutable snapshot without locks. */
final class SoundSettings {
    private static SoundSettings instance;
    static synchronized SoundSettings get(Context context){if(instance==null)instance=new SoundSettings(context);return instance;}
    static final class Endpoint { volatile SoundEq.Curve curve; int rate; boolean supported; }
    private final java.util.Set<Endpoint> endpoints=new java.util.HashSet<>();
    private final SharedPreferences prefs;
    private SoundEq.Profile saved,undo;private Object owner;
    private volatile SoundEq.Profile active;
    volatile SoundEq.Curve curve;
    volatile int rate;
    volatile double reduction;
    volatile boolean supported=true;
    private SoundSettings(Context c){prefs=c.getApplicationContext().getSharedPreferences("sound-eq",0);double[] g=new double[10];for(int i=0;i<10;i++)g[i]=prefs.getFloat("band"+i,0);saved=new SoundEq.Profile(g,prefs.getBoolean("bypass",false));active=saved;}
    synchronized void configure(Endpoint e,int rate,boolean supported){e.rate=rate;e.supported=supported;if(supported)e.curve=new SoundEq.Curve(active,rate);endpoints.add(e);refresh();}
    synchronized void release(Endpoint e){endpoints.remove(e);refresh();}
    private void refresh(){rate=0;curve=null;supported=true;for(Endpoint e:endpoints){supported &= e.supported;if(e.supported){rate=rate==0?e.rate:Math.min(rate,e.rate);curve=e.curve;}}}
    synchronized SoundEq.Profile begin(Object token){if(owner!=null)return null;owner=token;return saved;}
    synchronized void preview(Object token,SoundEq.Profile profile){if(owner!=token)return;set(profile);}
    private void set(SoundEq.Profile p){active=p;for(Endpoint e:endpoints)if(e.supported)e.curve=new SoundEq.Curve(p,e.rate);refresh();}
    synchronized void finish(Object token,boolean save){if(owner!=token)return;if(save){undo=saved;saved=active;persist();}else set(saved);owner=null;}
    synchronized SoundEq.Profile undo(Object token){if(owner!=token||undo==null)return null;SoundEq.Profile p=undo;undo=saved;saved=p;set(saved);persist();return saved;}
    synchronized boolean canUndo(){return undo!=null;}
    private void persist(){SharedPreferences.Editor e=prefs.edit().putBoolean("bypass",saved.bypass);for(int i=0;i<10;i++)e.putFloat("band"+i,(float)saved.gains[i]);e.apply();}
}
