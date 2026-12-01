package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Single-board lifecycle. Public methods and callbacks run on the main thread. */
final class TrelloRepository {
    enum Status { NOT_CONNECTED, LOADING, CACHED, CURRENT, STALE, AUTHORIZATION, BOARD_NOT_FOUND, UNAVAILABLE }
    interface Listener { void changed(); }
    private final TrelloRefreshPolicy refreshPolicy=new TrelloRefreshPolicy();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final TrelloCredentialStore credentials;
    private final SharedPreferences cache;
    private final TrelloBoardClient client=new TrelloBoardClient();
    private final Listener listener;
    private final Runnable scheduled=this::refresh;
    private TrelloBoardSnapshot board;
    private Status status=Status.LOADING;
    private long updatedAt;
    private int generation;
    private boolean closed, active, pending;
    TrelloRepository(Context context,Listener listener){
        credentials=new TrelloCredentialStore(context.getApplicationContext());
        cache=context.getApplicationContext().getSharedPreferences("trello_board_cache",Context.MODE_PRIVATE);
        this.listener=listener;
    }
    TrelloBoardSnapshot board(){return board;}
    Status status(){return status;}
    long updatedAt(){return updatedAt;}
    void start(){ if(closed||active)return;active=true;if(status!=Status.NOT_CONNECTED&&status!=Status.AUTHORIZATION)schedule(); }
    void stop(){active=false;main.removeCallbacks(scheduled);}
    void close(){closed=true;generation++;stop();worker.shutdownNow();}
    void refresh(){
        if(closed || pending)return;
        main.removeCallbacks(scheduled);
        pending=true;int request=generation;
        if(board==null)status=Status.LOADING;
        listener.changed();
        worker.execute(()->{
            TrelloCredentialStore.Credentials c=null; TrelloBoardSnapshot cached=null, result=null;
            long cachedAt=0; Status failure=Status.UNAVAILABLE;
            try {
                c=credentials.load();
                if(c==null)failure=Status.NOT_CONNECTED;
                else {
                    String raw=cache.getString("snapshot",null);
                    if(raw!=null && c.board.equals(cache.getString("board",null)))try{
                        cached=TrelloBoardSnapshot.parse(new JSONObject(raw)); cachedAt=cache.getLong("updatedAt",0);
                    }catch(Exception ignored){cached=null;}
                    if(cached!=null){
                        final TrelloBoardSnapshot saved=cached;final long when=cachedAt;
                        main.post(()->{if(!closed&&request==generation&&pending&&board==null){board=saved;updatedAt=when;status=Status.CACHED;listener.changed();}});
                    }
                    result=client.fetch(c.board,c.key,c.token);
                }
            }catch(TrelloBoardClient.Failure e){failure=e.reason==TrelloBoardClient.Failure.Reason.AUTHORIZATION?Status.AUTHORIZATION:e.reason==TrelloBoardClient.Failure.Reason.BOARD_NOT_FOUND?Status.BOARD_NOT_FOUND:Status.UNAVAILABLE;}
            catch(Exception ignored){failure=Status.UNAVAILABLE;}
            String encoded=null;if(result!=null)try{encoded=result.json().toString();}catch(Exception ignored){}
            final TrelloCredentialStore.Credentials loaded=c;final TrelloBoardSnapshot fresh=result, saved=cached;
            final String serialized=encoded;final long savedAt=cachedAt;final Status error=failure;
            main.post(()->{
                if(closed||request!=generation)return;
                pending=false;
                if(fresh!=null){
                    board=fresh;updatedAt=System.currentTimeMillis();status=Status.CURRENT;
                    if(serialized!=null)cache.edit().putString("board",loaded.board).putLong("updatedAt",updatedAt).putString("snapshot",serialized).apply();
                }else if(error==Status.NOT_CONNECTED){
                    board=null;updatedAt=0;status=Status.NOT_CONNECTED;cache.edit().clear().apply();
                }else{
                    if(board==null && saved!=null){board=saved;updatedAt=savedAt;}
                    status=board!=null && error==Status.UNAVAILABLE?Status.STALE:error;
                }
                if(error!=Status.NOT_CONNECTED)refreshPolicy.completed(fresh!=null,android.os.SystemClock.elapsedRealtime());
                else refreshPolicy.reset();
                listener.changed();schedule();
            });
        });
    }
    /** Fetch the board name for explicit confirmation without changing the saved connection. */
    void probe(TrelloCredentialStore.Credentials candidate,java.util.function.Consumer<TrelloBoardSnapshot> done){
        if(closed)return;
        worker.execute(()->{
            TrelloBoardSnapshot value=null;try{value=client.fetch(candidate.board,candidate.key,candidate.token);}catch(Exception ignored){}
            final TrelloBoardSnapshot result=value;main.post(()->{if(!closed)done.accept(result);});
        });
    }
    /** Validate before replacing an existing connection; no credentials leave this process except TLS to Trello. */
    void connect(TrelloCredentialStore.Credentials candidate,java.util.function.Consumer<Boolean> done){
        if(closed)return;
        final int request=++generation;pending=true;main.removeCallbacks(scheduled);
        worker.execute(()->{
            TrelloBoardSnapshot result=null;
            try{TrelloBoardSnapshot fetched=client.fetch(candidate.board,candidate.key,candidate.token);credentials.save(candidate);result=fetched;}catch(Exception ignored){}
            String encoded=null;if(result!=null)try{encoded=result.json().toString();}catch(Exception ignored){}
            final TrelloBoardSnapshot fresh=result;final String serialized=encoded;
            main.post(()->{
                if(closed||request!=generation)return;
                pending=false;
                if(fresh!=null){
                    refreshPolicy.completed(true,android.os.SystemClock.elapsedRealtime());
                    board=fresh;updatedAt=System.currentTimeMillis();status=Status.CURRENT;
                    SharedPreferences.Editor editor=cache.edit().clear();
                    if(serialized!=null)editor.putString("board",candidate.board).putLong("updatedAt",updatedAt).putString("snapshot",serialized);
                    editor.apply();
                }
                done.accept(fresh!=null);listener.changed();schedule();
            });
        });
    }
    void disconnect(java.util.function.Consumer<Boolean> done){
        if(closed)return;final int request=++generation;pending=true;main.removeCallbacks(scheduled);
        worker.execute(()->{
            boolean success=true;try{credentials.clear();}catch(Exception ignored){success=false;}
            final boolean removed=success;
            main.post(()->{
                if(closed||request!=generation)return;
                pending=false;if(removed){refreshPolicy.reset();cache.edit().clear().apply();board=null;updatedAt=0;status=Status.NOT_CONNECTED;}
                done.accept(removed);listener.changed();
            });
        });
    }
    private void schedule(){main.removeCallbacks(scheduled);if(active&&!closed&&!pending&&status!=Status.NOT_CONNECTED&&status!=Status.AUTHORIZATION)main.postDelayed(scheduled,refreshPolicy.remaining(android.os.SystemClock.elapsedRealtime()));}
}
