package com.gathin.tvhome;

import android.content.Context;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

/** Shared processing policy for every audible Homeboard player. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class HomeboardAudio {
    private static final java.util.Set<Player> playing=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    static ExoPlayer create(Context context){
        ExoPlayer result=new ExoPlayer.Builder(context,new androidx.media3.exoplayer.DefaultRenderersFactory(context){
            @Override protected androidx.media3.exoplayer.audio.AudioSink buildAudioSink(Context c,boolean floating,boolean params){
                return new androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(c)
                    .setAudioCapabilities(androidx.media3.exoplayer.audio.AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                    .setAudioProcessors(new androidx.media3.common.audio.AudioProcessor[]{new SoundAudioProcessor(SoundSettings.get(c)),new ScopeAudioProcessor(AudioSignalHub.INSTANCE)}).build();
            }
        }).build();
        result.addListener(new Player.Listener(){public void onIsPlayingChanged(boolean active){synchronized(playing){if(active)playing.add(result);else playing.remove(result);AudioSignalHub.INSTANCE.playing(!playing.isEmpty());}}});
        return result;
    }
    static void release(ExoPlayer player){if(player==null)return;synchronized(playing){playing.remove(player);AudioSignalHub.INSTANCE.playing(!playing.isEmpty());}player.release();}
}
