package com.gathin.tvhome;

import java.security.SecureRandom;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * The phone link and the devices connected to it (docs/plans/2026-12-12-live-sync-multi-client.md, decision 5).
 * Up to {@link #MAX_CLIENTS} devices at once, each approved on its own by a person on the TV after checking its
 * six-digit code, each with its own secret token and its own {@link #IDLE} clock that restarts when that device acts.
 * The link stays open while any device is active. A device that arrives with the current invitation (it scanned the QR code on the TV, so it
 * is in the room) is connected at once, and the invitation changes, so a photo of the code stops working the moment anyone uses it. A device
 * that arrives without the invitation (the address typed by hand) waits for a person on the TV to allow it after checking its six-digit
 * code. Pending devices have no configuration access. Nothing is persisted.
 */
final class PhoneEditorSession {
    static final long IDLE=15*60_000L,PENDING=120_000L,REQUEST_GAP=3_000L;
    static final int MAX_CLIENTS=5,MAX_PENDING=3;

    /** A connected device as the TV lists it. The token never leaves the session. */
    static final class Client {
        final String token,name,tag;final long since;long lastActivity,lastEdit=-1;
        /** The pairing this session came from or made (docs/plans/2026-12-19-prefer-homeboard-pairing.md); null for a browser. Removing the pairing ends the session. */
        String pairId;
        /** It scanned the code (not typed the address and was allowed), and has not paired yet: only such a session may pair, once. */
        boolean mayPair;
        Client(String token,String name,long now){this.token=token;this.name=name;this.tag=token.substring(token.length()-4).toLowerCase(java.util.Locale.ROOT);this.since=now;this.lastActivity=now;}
    }
    private static final class Pending {final String code,name;final long at;Pending(String code,String name,long at){this.code=code;this.name=name;this.at=at;}}

    private final LongSupplier clock;
    private String invitation=random();
    private final LinkedHashMap<String,Client> clients=new LinkedHashMap<>();
    private final LinkedHashMap<String,Pending> pending=new LinkedHashMap<>();
    private final LinkedHashMap<String,String> refused=new LinkedHashMap<>();
    private long lastActivity,lastRequest;
    private boolean enabled=true;

    PhoneEditorSession(LongSupplier clock){this.clock=clock;lastActivity=clock.getAsLong();lastRequest=lastActivity-REQUEST_GAP;}
    static String random(){byte[] bytes=new byte[24];new SecureRandom().nextBytes(bytes);return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
    synchronized String invitation(){return invitation;}

    /** A readable device name: the one the page sent if it is plain text, else a guess from the browser's user agent. */
    static String deviceName(String sent,String userAgent){
        String s=sent==null?"":sent.replaceAll("[^\\p{L}\\p{N} .'-]","").trim();
        if(!s.isEmpty())return s.length()>24?s.substring(0,24):s;
        String ua=userAgent==null?"":userAgent;
        if(ua.contains("iPhone"))return "iPhone";if(ua.contains("iPad"))return "iPad";
        if(ua.contains("Android"))return ua.contains("Mobile")?"Android phone":"Android tablet";
        if(ua.contains("Macintosh"))return "Mac";if(ua.contains("Windows"))return "Windows PC";if(ua.contains("Linux"))return "Linux PC";
        return "Device";
    }

    /**
     * Connects a device that scanned the QR code, with no Allow step. Returns its token, which is also what a turned-away device polls with:
     * when the TV is full that device has no client and its status reads "expired" with the reason "full". The invitation changes at once.
     */
    synchronized String join(String invite,String name){
        long now=clock.getAsLong();purge(now);
        if(!running()||now-lastRequest<REQUEST_GAP)throw new IllegalArgumentException("Please wait before requesting another connection");
        if(invite.isEmpty()||!equal(invitation,invite))throw new IllegalArgumentException("Invitation expired; scan the current QR code");
        lastRequest=now;String key=random();
        if(clients.size()>=MAX_CLIENTS){remember(key,"full");return key;}
        Client c=new Client(key,uniqueName(name),now);c.mayPair=true;clients.put(key,c);lastActivity=now;invitation=random();
        return key;
    }

    /**
     * A session for a paired phone that has just proved itself with its key: no invitation, no Allow, and the code does not change. Any session
     * the same pairing still holds is replaced, so a phone has one at a time. Refused when the link is closed or {@link #MAX_CLIENTS} are connected.
     */
    synchronized String joinPaired(String pairId,String name){
        long now=clock.getAsLong();purge(now);
        if(!running())throw new IllegalStateException("Link closed");
        dropPaired(pairId);
        if(clients.size()>=MAX_CLIENTS)throw new IllegalArgumentException("full");
        String key=random();Client c=new Client(key,uniqueName(name),now);c.pairId=pairId;clients.put(key,c);lastActivity=now;
        return key;
    }
    /** Whether this session scanned the code and may pair now; true once per session. */
    synchronized boolean claimPairing(String candidate){Client c=find(clients,candidate);if(!running()||c==null||!c.mayPair)return false;c.mayPair=false;return true;}
    /** Links a session to the pairing it made, so removing the pairing ends it. */
    synchronized void pairedAs(String candidate,String pairId){Client c=find(clients,candidate);if(c!=null)c.pairId=pairId;}
    /** The pairing behind this session, or null. */
    synchronized String pairIdOf(String candidate){Client c=find(clients,candidate);return c==null?null:c.pairId;}
    /** Ends every session of this pairing at once. Returns how many ended. */
    synchronized int dropPaired(String pairId){
        int n=0;if(pairId==null)return 0;
        for(Iterator<Client> it=clients.values().iterator();it.hasNext();)if(pairId.equals(it.next().pairId)){it.remove();n++;}
        return n;
    }
    synchronized String request(String invite){return request(invite,"Phone");}
    synchronized String request(String invite,String name){
        long now=clock.getAsLong();purge(now);
        if(!running()||now-lastRequest<REQUEST_GAP)throw new IllegalArgumentException("Please wait before requesting another connection");
        if(!invite.isEmpty()&&!equal(invitation,invite))throw new IllegalArgumentException("Invitation expired; scan the current QR code");
        if(pending.size()>=MAX_PENDING)throw new IllegalArgumentException("Other devices are waiting to be allowed on the TV");
        lastRequest=now;String id=random();
        pending.put(id,new Pending(String.format(java.util.Locale.US,"%06d",new SecureRandom().nextInt(1_000_000)),name,now));
        return id;
    }
    synchronized String code(String request){Pending p=find(pending,request);return p==null?"":p.code;}
    synchronized String pendingName(String request){Pending p=find(pending,request);return p==null?"":p.name;}
    /** Whether any device is waiting to be allowed. */
    synchronized boolean pending(){purge(clock.getAsLong());return running()&&!pending.isEmpty();}
    synchronized boolean pending(String request){purge(clock.getAsLong());return running()&&find(pending,request)!=null;}

    /** Allow or deny a waiting device. False when it was denied, has expired, or the TV already has {@link #MAX_CLIENTS} devices. */
    synchronized boolean approve(String request,boolean allow){
        long now=clock.getAsLong();purge(now);
        String key=keyOf(pending,request);if(!running()||key==null)return false;
        Pending p=pending.remove(key);
        if(!allow){remember(key,"denied");return false;}
        if(clients.size()>=MAX_CLIENTS){remember(key,"full");return false;}
        clients.put(key,new Client(key,uniqueName(p.name),now));lastActivity=now;return true;
    }

    /** Turns a waiting request away without asking, with the reason the page will show ("full"). */
    synchronized void refuse(String request,String reason){String key=keyOf(pending,request);if(key==null)return;pending.remove(key);remember(key,reason);}
    /** Why a request that is no longer waiting was not approved: "denied" (the TV said no), "full", or empty. */
    synchronized String reason(String candidate){String key=keyOf(refused,candidate);return key==null?"":refused.get(key);}
    private void remember(String key,String reason){refused.put(key,reason);while(refused.size()>20)refused.remove(refused.keySet().iterator().next());}

    synchronized boolean authorized(String candidate,boolean touch){
        long now=clock.getAsLong();purge(now);
        Client c=find(clients,candidate);
        boolean ok=running()&&c!=null;
        if(ok&&touch){c.lastActivity=now;lastActivity=now;}
        return ok;
    }
    synchronized String status(String candidate){if(authorized(candidate,false))return "approved";return pending(candidate)?"pending":"expired";}
    /** Time this device has left before it is dropped for inactivity; 0 when it is not connected. */
    synchronized long remaining(String candidate){Client c=find(clients,candidate);return c==null?0:Math.max(0,IDLE-(clock.getAsLong()-c.lastActivity));}
    /** The link stays open while any device is active, or for {@link #IDLE} after it opened. */
    synchronized boolean running(){return enabled&&clock.getAsLong()-lastActivity<IDLE;}

    /** The unique display name of a connected device, which is also its identity in the undo history; empty if not connected. */
    synchronized String name(String candidate){Client c=find(clients,candidate);return c==null?"":c.name;}
    /** Marks a change by this device, for the TV's list. */
    synchronized void edited(String candidate){Client c=find(clients,candidate);if(c!=null)c.lastEdit=clock.getAsLong();}
    /** The connected devices, oldest first, as copies the TV can show. */
    synchronized List<Client> clients(){purge(clock.getAsLong());return new ArrayList<>(clients.values());}
    synchronized int clientCount(){purge(clock.getAsLong());return clients.size();}
    /** Drops a device by the short tag the TV shows next to its name. */
    synchronized boolean disconnect(String tag){
        for(Iterator<Client> it=clients.values().iterator();it.hasNext();)if(it.next().tag.equals(tag)){it.remove();return true;}
        return false;
    }
    /** The device itself says it is done (Done editing on its page): only it leaves; the others carry on. Returns how many remain. */
    synchronized int leave(String candidate){String key=keyOf(clients,candidate);if(key!=null)clients.remove(key);purge(clock.getAsLong());return clients.size();}
    synchronized void close(){enabled=false;clients.clear();pending.clear();refused.clear();}

    private void purge(long now){
        for(Iterator<Client> it=clients.values().iterator();it.hasNext();)if(now-it.next().lastActivity>=IDLE)it.remove();
        for(Iterator<Pending> it=pending.values().iterator();it.hasNext();)if(now-it.next().at>=PENDING)it.remove();
    }
    private String uniqueName(String base){
        String name=base;
        for(int n=2;taken(name);n++)name=base+" "+n;
        return name;
    }
    private boolean taken(String name){for(Client c:clients.values())if(c.name.equals(name))return true;return false;}
    /** Looks a token up without comparing secrets by early exit. */
    private static <T> T find(LinkedHashMap<String,T> map,String candidate){String key=keyOf(map,candidate);return key==null?null:map.get(key);}
    private static <T> String keyOf(LinkedHashMap<String,T> map,String candidate){
        String found=null;
        for(String key:map.keySet())if(equal(key,candidate==null?"":candidate))found=key;
        return found;
    }
    static boolean equal(String a,String b){return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8),b.getBytes(StandardCharsets.UTF_8));}
}
