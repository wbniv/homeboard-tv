package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.*;
import android.os.SystemClock;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import org.json.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Foreground-only phone editor, lifecycle and UI bridge. */
final class PhoneEditor implements PhoneEditorServer.Host {
    private final MainActivity activity;
    PhoneEditorServer server;
    private PhoneEditorSession session;
    private String address;
    private PhonePodcasts podcasts=new PhonePodcasts();
    private PhoneVideos videos;
    /** What changed on the TV, for every connected phone's held /api/events request (live sync plan, decision 3). */
    private PhoneChangeLog log=new PhoneChangeLog();
    /** Ends the session when the last Homeboard screen leaves (Decision 2 reversed: the player alone does not end it). */
    private final Runnable hidden=this::stop;
    private final Runnable tick=new Runnable(){public void run(){
        if(server==null)return;
        if(!session.running()||!Objects.equals(address,address(activity))){renew();return;}
        activity.getWindow().getDecorView().postDelayed(this,5000);
    }};
    PhoneEditor(MainActivity activity){this.activity=activity;}
    private PairedPhones paired;
    /** The phones paired with this TV; removing one ends the session it holds at once (docs/plans/2026-12-19-prefer-homeboard-pairing.md). */
    @Override public synchronized PairedPhones paired(){
        if(paired==null){
            paired=PairedPhones.get(activity);
            paired.onRemoved(pairId->{PhoneEditorSession live=session;if(live!=null&&live.dropPaired(pairId)>0)activity.runOnUiThread(()->activity.phoneConnectionChanged(live.clientCount()>0));});
        }
        return paired;
    }
    /** A phone scanned the code from the Homeboard app and paired: the TV says so in the corner. */
    @Override public void phonePaired(String name){activity.runOnUiThread(()->activity.phoneNotice(activity.getString(R.string.hb_phone_paired_notice,name)));}
    @Override public void pairedConnected(){activity.runOnUiThread(()->{if(server!=null)activity.phoneConnectionChanged(session.clientCount()>0);});}
    boolean running(){return server!=null&&session.running();}
    void open(){
        if(running()){show();return;}
        if(start(true))show();
    }
    /**
     * Starts the phone link without the dialog, so the code on Home's top row can be scanned at any time. Quiet when there is no
     * network ({@code announce} false). The invitation, and so the code, stays the same until the link closes.
     */
    boolean start(boolean announce){
        if(running())return true;
        try{address=address(activity);}catch(RuntimeException noNetworkService){address=null;}
        if(address==null){problem=R.string.hb_phone_tile_no_network;if(announce)activity.phoneMessage(R.string.hb_phone_no_network);return false;}
        PhoneVideos.sweepLater(activity);videos=new PhoneVideos(PhoneVideos.store(activity),PhoneVideos.screen(activity));
        try{
            session=new PhoneEditorSession(SystemClock::elapsedRealtime);
            Map<String,byte[]> assets=new HashMap<>();
            for(String name:List.of("index.html","editor.js","editor.css","model.js","strings.js","drag.js","clock.js","grocery.js","timers.js","podcasts.js","videos.js"))try(java.io.InputStream in=activity.getAssets().open("phone/"+name)){assets.put(name.equals("index.html")?"/":"/"+name,read(in));}
            assets.put("/tv-icon.png",shortcutIcon());
            // A stable origin lets this tab recover its draft after reopening the TV editor.
            // The listener still exists only during this foreground session.
            int port=PhoneConfigurationStore.preferences(activity).getInt("phone-editor-port",8765);
            java.io.IOException last=null;
            for(int attempt=0;attempt<12;attempt++){
                int candidate=attempt==0?port:8765+(attempt-1);
                PhoneEditorServer listener=new PhoneEditorServer(address,candidate,this,session,assets);
                try{listener.open();server=listener;PhoneConfigurationStore.preferences(activity).edit().putInt("phone-editor-port",candidate).apply();break;}
                catch(java.io.IOException unavailable){listener.stop();session=new PhoneEditorSession(SystemClock::elapsedRealtime);last=unavailable;}
            }
            if(server==null)throw last;
            activity.getWindow().getDecorView().postDelayed(tick,5000);HomeboardScreens.get(activity.getApplication()).whenHidden(hidden);
            problem=0;activity.phoneQrChanged();return true;
        }catch(Exception failure){problem=R.string.hb_phone_tile_off;stop();if(announce)activity.phoneMessage(R.string.hb_phone_unavailable);return false;}
    }
    private int problem;
    /** Why the link could not start the last time it tried, as a string for the tile; 0 when it did start. */
    int problem(){return problem;}
    /** The link reached its end while Homeboard is open: everyone is disconnected, and Home starts a new one with a fresh code. */
    private void renew(){stop();activity.phoneLinkEnded();}
    /** What the code stands for (the same link as the dialog), or null while the link is not running. */
    String link(){PhoneEditorServer listening=server;return listening!=null&&session.running()?listening.url()+"/#"+session.invitation():null;}
    void show(){
        try{
        String url=server.url()+"/#"+session.invitation();
        activity.phonePanel(activity.getString(activity.tabletPairing()?R.string.hb_phone_connect_tablet:R.string.hb_phone_title),activity.phoneName()+"\n"+server.url()+"\n"+activity.getString(R.string.hb_phone_pair_hint),qr(url),
                new String[]{activity.getString(R.string.hb_phone_dashboard),activity.getString(R.string.hb_phone_devices_button,session.clientCount()),activity.getString(R.string.hb_phone_stop)},
                i->{if(i==1){devices();return;}if(i==2){stop();start(false);}activity.phoneDismiss();});   // new code: everyone is disconnected, and the link restarts with a fresh code
        }catch(Exception e){stop();activity.phoneMessage(R.string.hb_phone_unavailable);}
    }
    @Override public String id(){return PhoneConfigurationStore.tvId(PhoneConfigurationStore.preferences(activity));}
    @Override public String name(){return activity.phoneName();}
    @Override public long revision(){return PhoneConfigurationStore.preferences(activity).getLong(PhoneConfigurationStore.REVISION,0);}
    /** Devices waiting to be allowed, asked one at a time so a second request never replaces the first dialog. */
    private final ArrayDeque<String> waiting=new ArrayDeque<>();
    private boolean asking;
    /** A phone scanned the code and is in: say so on the TV, close the dialog it was scanned from, and show the new code. */
    @Override public void joined(String name){activity.runOnUiThread(()->{
        if(server==null)return;
        activity.phoneConnectionChanged(session.clientCount()>0);if(activity.trelloPairingVisible())activity.phoneDismiss();activity.phoneJoined(name);activity.phoneQrChanged();
    });}
    @Override public void pairing(String request,String code){activity.runOnUiThread(()->{
        if(server==null||!session.pending(request))return;
        if(!activity.phoneCanPair()){session.approve(request,false);return;}
        if(session.clientCount()>=PhoneEditorSession.MAX_CLIENTS){session.refuse(request,"full");activity.phoneMessage(R.string.hb_phone_full);return;}   // say so now, rather than after Allow
        waiting.add(request);askNext();
    });}
    private void askNext(){
        if(asking)return;
        for(String request;(request=waiting.poll())!=null;){
            if(server==null||!session.pending(request))continue;
            asking=true;final String asked=request;
            activity.phonePanel(activity.getString(R.string.hb_phone_allow),PhonePairingText.message(activity.getString(R.string.hb_phone_new_device,session.pendingName(asked),activity.phoneName()),session.code(asked),activity.getString(R.string.hb_phone_match)),null,
                    new String[]{activity.getString(R.string.hb_phone_accept),activity.getString(R.string.hb_phone_deny)},i->{
                        boolean allowed=session.approve(asked,i==0);asking=false;activity.phoneDismiss();
                        if(i==0&&!allowed)activity.phoneMessage(R.string.hb_phone_full);
                        activity.phoneConnectionChanged(session.clientCount()>0);askNext();});
            return;
        }
    }
    /**
     * Devices: the paired phones, each with Remove, apart from the devices connected now, each with Disconnect (live sync plan, decision 5;
     * pairing plan, part 3). Numbered rows and numbered buttons, because five names do not fit on five buttons.
     */
    private void devices(){
        java.util.List<PairedPhones.Phone> pairs=paired().phones();
        java.util.List<PhoneEditorSession.Client> list=session.clients();
        java.text.SimpleDateFormat time=new java.text.SimpleDateFormat("HH:mm",Locale.ROOT),day=new java.text.SimpleDateFormat("yyyy\u2011MM\u2011dd",Locale.ROOT);
        java.util.function.LongFunction<String> when=ms->{String d=day.format(new java.util.Date(ms));return d.equals(day.format(new java.util.Date()))?time.format(new java.util.Date(ms)):d;};
        StringBuilder text=new StringBuilder(activity.getString(R.string.hb_phone_paired_heading,pairs.size())).append('\n');
        int number=0;
        for(PairedPhones.Phone p:pairs)text.append(++number).append("  ").append(activity.getString(R.string.hb_phone_paired_line,p.name,day.format(new java.util.Date(p.paired)),when.apply(p.lastUsed))).append('\n');
        if(pairs.isEmpty())text.append(activity.getString(R.string.hb_phone_no_paired)).append('\n');
        text.append('\n').append(activity.getString(R.string.hb_phone_devices,list.size(),PhoneEditorSession.MAX_CLIENTS)).append('\n');
        number=0;
        for(PhoneEditorSession.Client c:list){
            text.append(++number).append("  ").append(c.name).append("  ·  ").append(activity.getString(R.string.hb_phone_device_since,time.format(new java.util.Date(System.currentTimeMillis()-(SystemClock.elapsedRealtime()-c.since)))));
            if(c.lastEdit>=0)text.append("  ·  ").append(activity.getString(R.string.hb_phone_device_edit,time.format(new java.util.Date(System.currentTimeMillis()-(SystemClock.elapsedRealtime()-c.lastEdit)))));
            text.append('\n');
        }
        if(list.isEmpty())text.append(activity.getString(R.string.hb_phone_no_devices)).append('\n');
        if(!pairs.isEmpty())text.append('\n').append(activity.getString(R.string.hb_phone_paired_hint));
        java.util.List<String> choices=new java.util.ArrayList<>();
        for(int i=0;i<pairs.size();i++)choices.add(activity.getString(R.string.hb_phone_remove,String.valueOf(i+1)));
        for(int i=0;i<list.size();i++)choices.add(activity.getString(R.string.hb_phone_disconnect,String.valueOf(i+1)));
        if(!pairs.isEmpty())choices.add(activity.getString(R.string.hb_phone_remove_all));
        choices.add(activity.getString(R.string.hb_phone_stop));
        choices.add(activity.getString(R.string.hb_phone_devices_back));
        int removeAll=pairs.isEmpty()?-1:pairs.size()+list.size(),newCode=pairs.size()+list.size()+(pairs.isEmpty()?0:1);
        activity.phonePanel(activity.getString(R.string.hb_phone_devices_title),text.toString().trim(),null,choices.toArray(new String[0]),i->{
            if(i<pairs.size()){confirmRemove(pairs.get(i));return;}
            if(i<pairs.size()+list.size()){session.disconnect(list.get(i-pairs.size()).tag);activity.phoneConnectionChanged(session.clientCount()>0);devices();return;}
            if(i==removeAll){confirmRemoveAll();return;}
            if(i==newCode){stop();start(false);activity.phoneDismiss();return;}   // every session ends and the code changes; paired phones come back by themselves
            show();
        });
    }
    private void confirmRemove(PairedPhones.Phone phone){
        activity.phonePanel(activity.getString(R.string.hb_phone_remove_title,phone.name),activity.getString(R.string.hb_phone_remove_message,phone.name),null,
            new String[]{activity.getString(R.string.hb_phone_remove_confirm),activity.getString(R.string.hb_phone_remove_cancel)},i->{
                if(i==0){paired().remove(phone.pairId);if(server!=null)activity.phoneConnectionChanged(session.clientCount()>0);}
                if(server!=null)devices();else activity.phoneDismiss();
            });
    }
    private void confirmRemoveAll(){
        activity.phonePanel(activity.getString(R.string.hb_phone_remove_all_title),activity.getString(R.string.hb_phone_remove_all_message),null,
            new String[]{activity.getString(R.string.hb_phone_remove_confirm),activity.getString(R.string.hb_phone_remove_cancel)},i->{
                if(i==0){paired().removeAll();if(server!=null)activity.phoneConnectionChanged(session.clientCount()>0);}
                if(server!=null)devices();else activity.phoneDismiss();
            });
    }
    @Override public JSONObject command(String path,JSONObject body,String credential)throws Exception {
        if(path.equals("/api/podcast-search")||path.equals("/api/podcast-preview")){
            if(!running()||!session.authorized(credential,false)||!activity.phoneForeground())throw new IllegalStateException("Session stopped");
            JSONObject result=path.equals("/api/podcast-search")?podcasts.search(body):podcasts.preview(body,credential);
            if(!running()||!session.authorized(credential,false))throw new IllegalStateException("Session revoked");return result;
        }
        if(path.startsWith("/api/video-")){
            PhoneEditorServer listener=server;
            if(!running()||videos==null||!session.authorized(credential,false)||!activity.phoneVisible())throw new IllegalStateException("Session stopped");
            return videos.command(path,body,step -> listener.afterResponse(() -> {
                if (running() && session.authorized(credential,false) && activity.phoneVisible()) step.run();
            }), () -> running() && session.authorized(credential,false));
        }
        if(path.equals("/api/events")){
            // Held open until something changes: answered on this server thread, never on the UI thread, and it does not touch the idle clock.
            if(!running()||!session.authorized(credential,false))throw new IllegalStateException("Session stopped");
            PhoneChangeLog held=log;long wait=Math.max(0,Math.min(25_000,body.optLong("wait",25_000)));
            try{return held.since(body.getLong("since"),this::revision,wait).json();}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new IllegalStateException("Session stopped");}
        }
        if(path.equals("/api/lookup")){JSONObject result=lookup(body);if(!session.authorized(credential,false))throw new IllegalStateException("Session revoked");return result;}
        FutureTask<JSONObject> task=new FutureTask<>(()->{
            if(!running()||!session.authorized(credential,false)||!activity.phoneForeground())throw new IllegalStateException("Session stopped");
            switch(path){
                case "/api/touch":return new JSONObject().put("ok",true);
                case "/api/icon":return activity.phoneIcon(body);
                case "/api/podcast-subscribe":try(PodcastStore store=new PodcastStore(activity)){return podcasts.subscribe(body,credential,store);}
                case "/api/timers":return activity.phoneTimers(body);
                case "/api/timer-state":return activity.phoneTimerState();
                case "/api/state":return activity.phoneState();
                case "/api/apply":return activity.phoneApply(body);
                case "/api/ops":case "/api/live-undo":case "/api/live-redo":{
                    body.put("who",session.name(credential)).remove("any");
                    JSONObject reply=path.equals("/api/ops")?activity.phoneOps(body):path.equals("/api/live-undo")?activity.phoneLiveUndo(body):activity.phoneLiveRedo(body);
                    if(reply.optBoolean("changed"))session.edited(credential);
                    announce(reply);return reply;
                }
                case "/api/live-history":return activity.phoneLiveHistory();
                case "/api/undo":return activity.phoneUndo(body);
                case "/api/preview":return activity.phonePreview(body);
                case "/api/cancel-preview":activity.phoneCancelPreview();return new JSONObject().put("ok",true);
                case "/api/operation":return activity.phoneOperation(body);
                case "/api/stop":{int left=session.leave(credential);activity.phoneConnectionChanged(left>0);if(left==0)activity.getWindow().getDecorView().postDelayed(this::renew,250);return new JSONObject().put("ok",true);}   // Done on one phone leaves the others connected
                default:throw new IllegalArgumentException("Unknown action");
            }
        });
        activity.runOnUiThread(task);
        try{return task.get(8,TimeUnit.SECONDS);}catch(ExecutionException e){if(e.getCause() instanceof Exception)throw(Exception)e.getCause();throw e;}
        catch(TimeoutException e){task.cancel(false);throw e;}
    }
    @Override public JSONObject upload(String uploadId,String contentRange,long length,java.io.InputStream in,String credential)throws Exception {
        if(!running()||videos==null||!session.authorized(credential,false)||!activity.phoneVisible())throw new IllegalStateException("Session stopped");
        return videos.upload(uploadId,contentRange,length,in);
    }
    private JSONObject lookup(JSONObject body)throws Exception {
        String query=PhoneConfiguration.bounded(body,"query",240).trim();if(query.isEmpty())throw new PhoneConfiguration.Invalid("query","Enter a place");
        JSONArray places=new JSONArray();
        if(body.optBoolean("address")){
            if(!android.location.Geocoder.isPresent())throw new PhoneConfiguration.Invalid("query","Address lookup unavailable; use a city or coordinates");
            java.util.List<android.location.Address> hits=new android.location.Geocoder(activity,Locale.getDefault()).getFromLocationName(query,5);
            if(hits!=null)for(android.location.Address a:hits)if(a.hasLatitude()&&a.hasLongitude())places.put(new JSONObject().put("name",a.getAddressLine(0)==null?query:a.getAddressLine(0)).put("latitude",a.getLatitude()).put("longitude",a.getLongitude()));
        }else{
            JSONObject result=new JSONObject(RainClient.search(query,Locale.getDefault().getLanguage()).get(7,TimeUnit.SECONDS));
            JSONArray hits=result.optJSONArray("results");
            if(hits!=null)for(int i=0;i<hits.length();i++){JSONObject p=hits.getJSONObject(i);places.put(new JSONObject().put("name",p.getString("name")+", "+p.optString("admin1")+", "+p.optString("country")).put("latitude",p.getDouble("latitude")).put("longitude",p.getDouble("longitude")));}
        }
        if(!running())throw new IllegalStateException("Session closed");return new JSONObject().put("places",places);
    }
    /** Turns a committed live change into an event for every connected phone. */
    private long announced;
    void announce(JSONObject reply)throws JSONException {
        if(!reply.optBoolean("changed"))return;announced=Math.max(announced,reply.getLong("revision"));
        JSONArray ops=reply.optJSONArray("applied");
        log.append(new PhoneChangeLog.Event(reply.getLong("revision"),reply.getString("kind"),reply.getString("who"),reply.getString("label"),reply.optString("operation",null),ops,System.currentTimeMillis()));
    }
    /** A change made on the TV itself (remote control or its own screens): phones reload their state. */
    void tvChanged(long revision){
        if(server==null||revision<=announced)return;announced=revision;
        log.append(new PhoneChangeLog.Event(revision,"tv","TV","Changed on the TV",null,null,System.currentTimeMillis()));
    }
    void stop(){
        log.closeAll();log=new PhoneChangeLog();
        activity.getWindow().getDecorView().removeCallbacks(tick);HomeboardScreens.get(activity.getApplication()).forget(hidden);
        PhoneEditorServer old=server;server=null;podcasts=new PhonePodcasts();if(old!=null)old.stop();
        activity.phoneReceiving(null,0);
        activity.phoneCancelPreview();activity.phoneConnectionChanged(false);activity.phoneQrChanged();
    }
    private byte[] shortcutIcon(){
        Bitmap bitmap=Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888);android.graphics.Canvas c=new android.graphics.Canvas(bitmap);
        c.drawColor(0xff101a23);android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(android.graphics.Color.HSVToColor(new float[]{Math.floorMod(id().hashCode(),360),.55f,.85f}));c.drawRoundRect(16,24,176,142,14,14,p);
        p.setColor(0xff101a23);c.drawRoundRect(25,33,167,133,8,8,p);p.setColor(0xffffffff);p.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE,android.graphics.Typeface.BOLD));p.setTextSize(34);p.setTextAlign(android.graphics.Paint.Align.CENTER);
        String name=name();String suffix=name.substring(Math.max(0,name.length()-4));c.drawText(suffix.toUpperCase(java.util.Locale.ROOT),96,97,p);p.setStrokeWidth(8);c.drawLine(70,158,122,158,p);
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.PNG,100,out);bitmap.recycle();return out.toByteArray();
    }
    private static byte[] read(java.io.InputStream in)throws java.io.IOException{java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);return out.toByteArray();}
    static String address(Context context){
        ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        LinkProperties links=cm.getLinkProperties(cm.getActiveNetwork());if(links==null)return null;
        for(LinkAddress link:links.getLinkAddresses()){InetAddress a=link.getAddress();if(a instanceof Inet4Address&&a.isSiteLocalAddress())return a.getHostAddress();}return null;
    }
    static Bitmap qr(String value)throws Exception{
        BitMatrix bits=new MultiFormatWriter().encode(value,BarcodeFormat.QR_CODE,384,384);
        Bitmap bitmap=Bitmap.createBitmap(bits.getWidth(),bits.getHeight(),Bitmap.Config.ARGB_8888);
        for(int y=0;y<bits.getHeight();y++)for(int x=0;x<bits.getWidth();x++)bitmap.setPixel(x,y,bits.get(x,y)?0xff101820:0xffffffff);return bitmap;
    }
}
