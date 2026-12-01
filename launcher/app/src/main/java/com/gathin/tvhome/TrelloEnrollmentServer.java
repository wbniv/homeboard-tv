package com.gathin.tvhome;

import fi.iki.elonen.NanoHTTPD;
import org.json.JSONObject;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Short-lived receiver for authenticated ciphertext from the trusted HTTPS setup page. */
final class TrelloEnrollmentServer extends NanoHTTPD {
    private final String origin,authority;
    private final java.util.Set<ClientHandler> clients=java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private final java.util.concurrent.ThreadPoolExecutor workers=new java.util.concurrent.ThreadPoolExecutor(4,4,0,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(8));
    private final TrelloEnrollmentSession session;
    private final TrelloEnrollmentStatus result;
    private final Consumer<TrelloCredentialStore.Credentials> received;
    TrelloEnrollmentServer(String address,int port,String origin,TrelloEnrollmentSession session,Consumer<TrelloCredentialStore.Credentials> received){
        super(address,port);
        URI site=URI.create(origin);
        if(!"https".equals(site.getScheme())||site.getHost()==null||site.getUserInfo()!=null||site.getRawQuery()!=null||site.getRawFragment()!=null||!(site.getRawPath().isEmpty()||"/".equals(site.getRawPath())))
            throw new IllegalArgumentException("HTTPS origin required");
        this.origin=origin.endsWith("/")?origin.substring(0,origin.length()-1):origin;
        if(port<1||port>65535)throw new IllegalArgumentException("Fixed port required");
        this.authority=address+":"+port;this.session=session;this.received=received;
        try { result=new TrelloEnrollmentStatus(java.util.Base64.getUrlDecoder().decode(session.qrSecret()),session.id(),()->java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime())); }
        catch(java.security.GeneralSecurityException invalid){throw new IllegalStateException(invalid);}
        setAsyncRunner(new AsyncRunner(){
            public void exec(ClientHandler client){clients.add(client);try{workers.execute(client);}catch(java.util.concurrent.RejectedExecutionException full){clients.remove(client);client.close();}}
            public void closed(ClientHandler client){clients.remove(client);}
            public void closeAll(){synchronized(clients){for(ClientHandler client:clients)client.close();clients.clear();}workers.shutdownNow();}
        });
    }
    @Override public Response serve(IHTTPSession request){
        if(!authority.equals(request.getHeaders().get("host"))||!origin.equals(request.getHeaders().get("origin"))||!("/enroll".equals(request.getUri())||"/status".equals(request.getUri())))return response(403,"forbidden",false);
        if(request.getMethod()==Method.OPTIONS){
            Response reply=response(200,"",true);
            reply.addHeader("Access-Control-Allow-Methods","POST, OPTIONS");reply.addHeader("Access-Control-Allow-Headers","content-type");
            return reply;
        }
        if(request.getMethod()!=Method.POST||!request.getHeaders().getOrDefault("content-type","").split(";")[0].trim().equals("application/json")||request.getHeaders().containsKey("transfer-encoding"))return response(403,"forbidden",false);
        try{
            int length=Integer.parseInt(request.getHeaders().getOrDefault("content-length","-1"));
            if(length<2||length>8192)return response(400,"invalid",true);
            InputStream input=request.getInputStream();byte[] data=new byte[length];int offset=0;
            while(offset<length){int n=input.read(data,offset,length-offset);if(n<0)return response(400,"invalid",true);offset+=n;}
            JSONObject body=new JSONObject(new String(data,StandardCharsets.UTF_8));
            if("/status".equals(request.getUri())){
                TrelloEnrollmentStatus.Reply reply=result.query(body.getString("session"),body.getString("nonce"),body.getString("signature"));
                return responseJson(200,new JSONObject().put("state",reply.state).put("signature",reply.signature).toString(),true);
            }
            if(session.expired())return response(403,"expired",false);
            TrelloCredentialStore.Credentials c=session.accept(body.getString("session"),body.getString("iv"),body.getString("ciphertext"));
            received.accept(c);
            return response(200,"received",true);
        }catch(Exception invalid){return response(400,"invalid",true);}
    }
    private Response response(int code,String message,boolean cors){
        return responseJson(code,"{\"status\":\""+message+"\"}",cors);
    }
    private Response responseJson(int code,String body,boolean cors){
        Response.IStatus status=new Response.IStatus(){public int getRequestStatus(){return code;}public String getDescription(){return code+" Status";}};
        Response r=newFixedLengthResponse(status,"application/json; charset=utf-8",body);
        if(cors){r.addHeader("Access-Control-Allow-Origin",origin);r.addHeader("Vary","Origin");}
        r.addHeader("Cache-Control","no-store");r.addHeader("X-Content-Type-Options","nosniff");r.addHeader("Connection","close");r.setKeepAlive(false);return r;
    }
    void finish(TrelloEnrollmentStatus.State state){result.finish(state);}
    @Override public void stop(){session.cancel();result.close();super.stop();}
}
