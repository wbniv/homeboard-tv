package com.gathin.tvhome;

import fi.iki.elonen.NanoHTTPD;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/**
 * Bounded HTTP transport: exact same origin, fixed assets, a JSON API, and one raw-body route for video upload slices
 * (docs/plans/2026-12-11-play-from-phone.md). It never serves a file back.
 */
final class PhoneEditorServer extends NanoHTTPD {
    interface Host {JSONObject command(String path,JSONObject body,String credential)throws Exception;void pairing(String request,String code);default void joined(String name){}default String name(){return "TV";}default String id(){return "";}default long revision(){return 0;}
        /** One video upload slice; {@code length} bytes of {@code in}, already bounded by {@link SentVideoStore#SLICE}. */
        default JSONObject upload(String uploadId,String contentRange,long length,InputStream in,String credential)throws Exception{throw new IllegalArgumentException("Unknown action");}
        /** The phones paired with this TV, or null where pairing is not offered (docs/plans/2026-12-19-prefer-homeboard-pairing.md). */
        default PairedPhones paired(){return null;}
        /** A phone that scanned the code has paired: the TV says so. */
        default void phonePaired(String name){}
        /** A paired phone has a new session, which the TV does not announce. */
        default void pairedConnected(){}}
    /** A refusal with its own status and extra fields, such as 409 with the offset the TV really has. */
    static final class Rejected extends Exception {
        final int code;final String field;final JSONObject extra;
        Rejected(int code,String field,String message,JSONObject extra){super(message);this.code=code;this.field=field;this.extra=extra;}
    }
    static final String UPLOAD="/api/video-upload/";
    private final ThreadLocal<Runnable> afterResponse=new ThreadLocal<>();
    private final Host host;
    final PhoneEditorSession session;
    private final Map<String,byte[]> assets;
    private final Set<ClientHandler> clients=Collections.synchronizedSet(new HashSet<>());
    /**
     * One worker holds one connection, and each connected device keeps a request held open (/api/events, up to 25 s) and
     * uses several more for pages, status and changes. Four workers, which was enough for one phone, starved the second and
     * third device (pages took 20 s to load); 32 cover five devices, and idle ones are given back.
     */
    private final ThreadPoolExecutor workers=newWorkers();
    private static ThreadPoolExecutor newWorkers(){ThreadPoolExecutor pool=new ThreadPoolExecutor(32,32,20,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32));pool.allowCoreThreadTimeOut(true);return pool;}
    private String authority;
    PhoneEditorServer(String address,int port,Host host,PhoneEditorSession session,Map<String,byte[]> assets){
        super(address,port);this.host=host;this.session=session;this.assets=assets;
        setAsyncRunner(new AsyncRunner(){
            public void exec(ClientHandler client){clients.add(client);try{workers.execute(client);}catch(RejectedExecutionException full){clients.remove(client);client.close();}}
            public void closed(ClientHandler client){clients.remove(client);Runnable after=afterResponse.get();afterResponse.remove();if(after!=null)after.run();}
            public void closeAll(){synchronized(clients){for(ClientHandler client:clients)client.close();clients.clear();}workers.shutdownNow();}
        });
    }
    void open()throws IOException{start(5000,false);authority=getHostname()+":"+getListeningPort();}
    String url(){return "http://"+authority;}
    /**
     * Run {@code action} once the current response has been written and its connection closed. Starting the video player
     * pauses Home, which stops this server; doing that first would cut off the answer the phone is waiting for.
     */
    void afterResponse(Runnable action){afterResponse.set(action);}
    @Override public Response serve(IHTTPSession request){
        afterResponse.remove();
        try{
            if(!session.running())return json(403,"Session expired; reconnect on the TV");
            String origin=request.getHeaders().get("origin"),hostHeader=request.getHeaders().get("host");
            if(!authority.equals(hostHeader)||origin!=null&&!url().equals(origin))return json(403,"Wrong origin");
            String path=request.getUri();
            if(request.getMethod()==Method.GET&&path.equals("/shortcut.webmanifest")){
                String label=shortcutName(request);
                JSONObject manifest=new JSONObject().put("id","/?tv="+host.id()).put("name",label).put("short_name",label)
                    .put("start_url","/?tv="+host.id()+"&name="+java.net.URLEncoder.encode(label,"UTF-8")).put("display","browser")
                    .put("theme_color","#101a23").put("background_color","#101a23")
                    .put("icons",new JSONArray().put(new JSONObject().put("src","/tv-icon.png").put("sizes","192x192").put("type","image/png")));
                return secure(newFixedLengthResponse(Response.Status.OK,"application/manifest+json; charset=utf-8",manifest.toString()));
            }
            if(request.getMethod()==Method.GET&&assets.containsKey(path)){
                byte[] body=assets.get(path);
                if(path.equals("/")){String title=escape(shortcutName(request));body=new String(body,StandardCharsets.UTF_8).replace("Homeboard · Your dashboard",title)
                    .replace("name=\"apple-mobile-web-app-title\" content=\"Homeboard\"","name=\"apple-mobile-web-app-title\" content=\""+title+"\"").getBytes(StandardCharsets.UTF_8);}
                String mime=path.endsWith(".png")?"image/png":path.endsWith(".js")?"text/javascript; charset=utf-8":path.endsWith(".css")?"text/css; charset=utf-8":"text/html; charset=utf-8";
                return secure(newFixedLengthResponse(Response.Status.OK,mime,new ByteArrayInputStream(body),body.length));
            }
            if(request.getMethod()==Method.PUT&&path.startsWith(UPLOAD))return upload(request,path.substring(UPLOAD.length()),origin);
            if(request.getMethod()!=Method.POST||!url().equals(origin)||!request.getHeaders().getOrDefault("content-type","").split(";")[0].trim().equals("application/json"))return json(403,"JSON requests from this editor required");
            if(request.getHeaders().containsKey("transfer-encoding"))return json(400,"Chunked requests unsupported");
            int length=Integer.parseInt(request.getHeaders().getOrDefault("content-length","-1"));
            if(length<2||length>524288)return json(413,"Request is too large");
            byte[] bytes=new byte[length];int offset=0;
            while(offset<length){int read=request.getInputStream().read(bytes,offset,length-offset);if(read<0)return json(400,"Incomplete request");offset+=read;}
            JSONObject body=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            if(path.equals("/api/pair")){
                if(!body.optString("tvId","").isEmpty()&&!host.id().equals(body.getString("tvId")))return error(422,"tvId","This shortcut belongs to another TV. Scan this TV's QR code.");
                String invite=body.optString("invitation",""),device=PhoneEditorSession.deviceName(body.optString("name",""),request.getHeaders().get("user-agent"));
                if(!invite.isEmpty()){   // it scanned the code: connected at once, and the code changes
                    String id=session.join(invite,device);boolean in=session.authorized(id,false);if(in)host.joined(session.name(id));
                    return response(new JSONObject().put("token",id).put("code","").put("status",in?"approved":"pending").put("tv",host.name()).put("tvId",host.id()));
                }
                String id=session.request(invite,device);host.pairing(id,session.code(id));
                return response(new JSONObject().put("token",id).put("code",session.code(id)).put("status","pending").put("tv",host.name()).put("tvId",host.id()));
            }
            String token=request.getHeaders().getOrDefault("x-homeboard-session","");
            if(path.equals("/api/paired-session"))return pairedSession(body,request.getRemoteIpAddress());
            if(path.equals("/api/pair-phone"))return pairPhone(body,token,request.getHeaders().get("user-agent"));
            if(path.equals("/api/paired-forget"))return pairedForget(token);
            if(path.equals("/api/status"))return response(new JSONObject().put("status",session.status(token)).put("remaining",session.remaining(token)).put("revision",host.revision()).put("tvId",host.id()).put("who",session.name(token)).put("reason",session.reason(token)));
            // Reading what plays is a poll, like /api/status: it must not keep an idle phone attached (15 min idle rule).
            boolean polling=(path.equals("/api/operation")||path.equals("/api/video-status")||path.equals("/api/events")||((path.equals("/api/video-volume")||path.equals("/api/video-volume-conditional"))&&body.optString("action").equals("get")))&&!body.optBoolean("keepAlive",false);   // a poll that says keepAlive is activity: the stream screen on a phone is in use while the video is paused
            if(!session.authorized(token,!polling))return json(403,"Approval expired or revoked; reconnect on TV");
            if(path.equals("/api/video-play-conditional")&&(body.optString("tvId","").isEmpty()||!host.id().equals(body.optString("tvId",""))))return error(412,"tvId","Screen identity changed; reconnect to the intended TV");
            if(!Set.of("/api/video-status","/api/video-control","/api/video-control-conditional","/api/video-volume","/api/video-volume-conditional","/api/video-upload/space","/api/video-upload/start","/api/video-upload/status","/api/video-upload/cancel","/api/video-play","/api/video-play-conditional","/api/podcast-search","/api/podcast-preview","/api/podcast-subscribe","/api/timers","/api/timer-state","/api/touch","/api/icon","/api/state","/api/apply","/api/undo","/api/ops","/api/live-undo","/api/live-redo","/api/live-history","/api/events","/api/preview","/api/cancel-preview","/api/lookup","/api/operation","/api/stop").contains(path))return json(404,"Unknown action");
            return response(host.command(path,body,token));
        }catch(Rejected rejected){return error(rejected.code,rejected.field,rejected.getMessage(),rejected.extra);}
        catch(PhoneConfiguration.Invalid invalid){return error(422,invalid.field,invalid.getMessage());}
        catch(IllegalArgumentException|JSONException bad){return error(422,"request",bad.getMessage());}
        catch(Exception failure){return json(503,"TV unavailable or busy; keep your draft and retry");}
    }
    private Response upload(IHTTPSession request,String uploadId,String origin)throws Exception {
        if(!url().equals(origin)||!request.getHeaders().getOrDefault("content-type","").split(";")[0].trim().equals("application/octet-stream"))return json(403,"Video slices from this editor required");
        if(request.getHeaders().containsKey("transfer-encoding"))return json(400,"Chunked requests unsupported");
        long length;try{length=Long.parseLong(request.getHeaders().getOrDefault("content-length","-1"));}catch(NumberFormatException bad){return json(400,"Bad length");}
        if(length<1||length>SentVideoStore.SLICE)return json(413,"Slice is too large");
        String token=request.getHeaders().getOrDefault("x-homeboard-session","");
        if(!session.authorized(token,true))return json(403,"Approval expired or revoked; reconnect on TV");
        return response(host.upload(uploadId,request.getHeaders().getOrDefault("content-range",""),length,request.getInputStream(),token));
    }
    /**
     * Pairs the Homeboard app on a phone that has just scanned the code (part 1). The scan is the consent; a session that was allowed after
     * typing the address, or that came from a pairing, cannot pair, and each scan pairs once. The TV keeps the phone's public key only.
     */
    private Response pairPhone(JSONObject body,String token,String userAgent)throws Exception{
        PairedPhones phones=host.paired();if(phones==null)return json(404,"Unknown action");
        if(!session.authorized(token,true))return json(403,"Approval expired or revoked; reconnect on TV");
        String key=body.optString("publicKey","");
        try{PairingCrypto.publicKey(key);}catch(IllegalArgumentException invalid){return error(422,"publicKey","Not a P-256 public key");}
        if(!session.claimPairing(token))return error(403,"pair","Only a phone that scanned this TV's code can pair");
        PairedPhones.Phone phone;
        try{phone=phones.pair(PhoneEditorSession.deviceName(body.optString("name",""),userAgent),key);}
        catch(PairedPhones.Full full){return error(409,"pair",full.getMessage());}
        session.pairedAs(token,phone.pairId);host.phonePaired(phone.name);
        return response(new JSONObject().put("pairId",phone.pairId).put("tvKey",phones.tvKey()).put("tvId",host.id()).put("tv",host.name()));
    }
    /**
     * Silent renewal (part 2). With {@code phoneNonce}: the TV's nonce and its signature. With {@code tvNonce} and {@code signature}: a session
     * token, as from a scan. An unknown pairing is 401 with the TV's signature over the nonce, so the phone deletes its key only on the real TV's word.
     */
    private Response pairedSession(JSONObject body,String address)throws Exception{
        PairedPhones phones=host.paired();if(phones==null)return json(404,"Unknown action");
        String pairId=body.optString("pairId","");
        try{
            if(body.has("phoneNonce")){
                PairedPhones.Challenge challenge=phones.challenge(address,pairId,body.optString("phoneNonce",""));
                return response(new JSONObject().put("tvId",host.id()).put("tvNonce",challenge.tvNonce).put("signature",challenge.signature));
            }
            PairedPhones.Phone phone=phones.answer(address,pairId,body.optString("tvNonce",""),body.optString("signature",""));
            String id;
            try{id=session.joinPaired(phone.pairId,phone.name);}catch(IllegalArgumentException full){return error(409,"request","This TV already has "+PhoneEditorSession.MAX_CLIENTS+" devices connected",new JSONObject().put("reason","full"));}
            host.pairedConnected();
            return response(new JSONObject().put("token",id).put("status","approved").put("remaining",session.remaining(id)).put("tvId",host.id()).put("who",session.name(id)));
        }catch(PairedPhones.Unpaired unpaired){
            return error(401,"pairId","This phone is not paired with this TV",new JSONObject().put("tvId",host.id()).put("nonce",unpaired.nonce).put("signature",phones.unpairedSignature(unpaired.nonce)));
        }catch(PairedPhones.Blocked blocked){return error(429,"request","Too many attempts; try again in a few minutes");}
        catch(PairedPhones.Refused refused){return error(403,"request","Pairing check failed");}
    }
    /** Forget this TV on the phone (part 3): the phone's live session names the pairing to delete. */
    private Response pairedForget(String token)throws Exception{
        PairedPhones phones=host.paired();if(phones==null)return json(404,"Unknown action");
        if(!session.authorized(token,false))return json(403,"Approval expired or revoked; reconnect on TV");
        String pairId=session.pairIdOf(token);
        if(pairId==null)return error(422,"pairId","This session is not a paired phone's");
        phones.remove(pairId);session.dropPaired(pairId);
        return response(new JSONObject().put("ok",true));
    }
    private String shortcutName(IHTTPSession request){String name=request.getParms().get("name");return name==null||name.isBlank()||name.length()>60?host.name():name;}
    private static String escape(String value){return value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
    private static Response response(JSONObject body){return secure(newFixedLengthResponse(Response.Status.OK,"application/json; charset=utf-8",body.toString()));}
    private static Response json(int code,String message){return error(code,"request",message);}
    private static Response error(int code,String field,String message){return error(code,field,message,null);}
    private static Response error(int code,String field,String message,JSONObject extra){
        JSONObject body=new JSONObject();try{if(extra!=null)for(Iterator<String> keys=extra.keys();keys.hasNext();){String key=keys.next();body.put(key,extra.get(key));}body.put("error",message).put("field",field);}catch(JSONException ignored){}
        Response.IStatus status=new Response.IStatus(){public int getRequestStatus(){return code;}public String getDescription(){return code+" Error";}};
        return secure(newFixedLengthResponse(status,"application/json; charset=utf-8",body.toString()));
    }
    private static Response secure(Response r){
        r.addHeader("Cache-Control","no-store");r.addHeader("Referrer-Policy","no-referrer");r.addHeader("X-Content-Type-Options","nosniff");
        r.addHeader("Content-Security-Policy","default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");
        r.addHeader("X-Frame-Options","DENY");r.addHeader("Connection","close");r.setKeepAlive(false);return r;
    }
    @Override public void stop(){session.close();super.stop();}
}
