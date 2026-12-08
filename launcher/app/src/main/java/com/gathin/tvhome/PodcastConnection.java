package com.gathin.tvhome;

import android.content.*;
import androidx.media3.common.Player;
import androidx.media3.session.*;
import com.google.common.util.concurrent.ListenableFuture;

final class PodcastConnection {
    private final ListenableFuture<MediaController> future;
    MediaController player;private boolean closed;
    PodcastConnection(Context c,Runnable changed){
        future=new MediaController.Builder(c,new SessionToken(c,new ComponentName(c,PodcastService.class))).buildAsync();
        future.addListener(()->{if(closed)return;try{player=future.get();player.addListener(new Player.Listener(){public void onEvents(Player p,Player.Events e){changed.run();}});changed.run();}catch(Exception e){changed.run();}},command->new android.os.Handler(android.os.Looper.getMainLooper()).post(command));
    }
    static boolean wantsPause(Player p){return p.getPlayWhenReady()&&p.getPlaybackState()!=Player.STATE_ENDED&&p.getPlayerError()==null;}
    static void seek(Player p,long delta){long target=Math.max(0,p.getCurrentPosition()+delta);if(p.getDuration()>=0)target=Math.min(target,p.getDuration());if(p.getPlaybackState()==Player.STATE_IDLE&&p.getCurrentMediaItem()!=null)p.setMediaItem(p.getCurrentMediaItem(),target);else p.seekTo(target);}
    static void toggle(Player p){if(wantsPause(p)){p.pause();return;}if(p.getPlaybackState()==Player.STATE_ENDED)p.seekTo(0);if(p.getPlaybackState()==Player.STATE_IDLE)p.prepare();p.play();}
    void close(){closed=true;MediaController.releaseFuture(future);player=null;}
}
