package com.gathin.tvhome;

import android.os.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.*;

/** One service/player/session; views never own the lifetime of audio. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public final class PodcastService extends MediaSessionService {
    private ExoPlayer player;private MediaSession session;private PodcastStore store;
    private String current="",completed="";private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable checkpoint=new Runnable(){public void run(){save();handler.postDelayed(this,5000);}};
    public void onCreate(){super.onCreate();store=new PodcastStore(this);
        player=createAudioPlayer(this);
        player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),true);
        player.setHandleAudioBecomingNoisy(true);
        player.addListener(new Player.Listener(){
            public void onMediaItemTransition(MediaItem item,int reason){if(AudioSignalHub.INSTANCE.source()==AudioSignalHub.Source.HOMEBOARD)AudioSignalHub.INSTANCE.clear();current=item==null?"":item.mediaId;completed="";store.set("current",current);}
            public void onIsPlayingChanged(boolean playing){AudioSignalHub.INSTANCE.playing(playing);save();}
            public void onPositionDiscontinuity(Player.PositionInfo old,Player.PositionInfo next,int reason){if(old.mediaItem!=null)store.position(old.mediaItem.mediaId,old.mediaItem.mediaId.equals(completed)?0:old.positionMs);if(next.mediaItem!=null)store.position(next.mediaItem.mediaId,next.positionMs);}
            public void onPlaybackStateChanged(int state){if(state==Player.STATE_ENDED){completed=current;store.position(current,0);java.util.List<String> q=store.queue();if(!q.isEmpty()){String id=q.get(0);store.dequeue(id);PodcastFeed.Episode e=store.episode(id);if(e!=null){player.setMediaItem(item(e),store.position(id));player.prepare();player.play();}}}else save();}
            public void onPlaybackParametersChanged(PlaybackParameters p){store.set("speed",Float.toString(p.speed));}
        });
        session=new MediaSession.Builder(this,player).setSessionActivity(android.app.PendingIntent.getActivity(this,0,new android.content.Intent(this,MainActivity.class).setAction("homeboard.OPEN_PODCAST"),android.app.PendingIntent.FLAG_IMMUTABLE|android.app.PendingIntent.FLAG_UPDATE_CURRENT)).build();
        PodcastFeed.Episode e=store.episode(store.setting("current",""));
        if(e!=null)player.setMediaItem(item(e),store.position(e.id()));
        try{player.setPlaybackSpeed(Float.parseFloat(store.setting("speed","1")));}catch(NumberFormatException ignored){}
        handler.postDelayed(checkpoint,5000);
    }
    static ExoPlayer createAudioPlayer(android.content.Context context){
        ExoPlayer result=new ExoPlayer.Builder(context,new androidx.media3.exoplayer.DefaultRenderersFactory(context){
            @Override protected androidx.media3.exoplayer.audio.AudioSink buildAudioSink(android.content.Context context,boolean enableFloatOutput,boolean enableAudioTrackPlaybackParams){
                return new androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setAudioCapabilities(androidx.media3.exoplayer.audio.AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                    .setAudioProcessors(new androidx.media3.common.audio.AudioProcessor[]{new ScopeAudioProcessor(AudioSignalHub.INSTANCE)}).build();
            }
        }).build();
        result.addListener(new Player.Listener(){public void onIsPlayingChanged(boolean playing){AudioSignalHub.INSTANCE.playing(playing);}});
        return result;
    }
    static MediaItem item(PodcastFeed.Episode e){return new MediaItem.Builder().setMediaId(e.id()).setUri(e.url()).setMediaMetadata(new MediaMetadata.Builder().setTitle(e.title()).setIsPlayable(true).build()).build();}
    private void save(){if(player!=null&&player.getCurrentMediaItem()!=null&&player.getPlaybackState()!=Player.STATE_ENDED)store.position(player.getCurrentMediaItem().mediaId,player.getCurrentPosition());}
    public MediaSession onGetSession(MediaSession.ControllerInfo info){return info.getPackageName().equals(getPackageName())||info.isTrusted()?session:null;}
    public void onDestroy(){AudioSignalHub.INSTANCE.playing(false);handler.removeCallbacksAndMessages(null);save();if(session!=null){player.release();session.release();}if(store!=null)store.close();super.onDestroy();}
}
