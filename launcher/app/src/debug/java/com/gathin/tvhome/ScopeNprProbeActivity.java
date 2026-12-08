package com.gathin.tvhome;

import android.app.Activity;
import android.os.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;

/** Real NPR stream through the production audio factory and scope. No fixture waveform or saved settings. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public final class ScopeNprProbeActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ExoPlayer player;
    private ScopeWidgetView plot;
    private TextView status;
    private long start,ready,previousSequence,playingPosition,frozenSequence;
    private int phase,changingFrames;
    private boolean failed,complete;
    private WidgetExpansion expanded;
    private ScopeExpanded content;
    private final StringBuilder ledger=new StringBuilder();
    private final Runnable tick=new Runnable(){public void run(){check();if(!complete&&!failed)handler.postDelayed(this,250);}};
    @Override public void onCreate(Bundle saved){super.onCreate(saved);
        AudioSignalHub.INSTANCE.foreground=true;AudioSignalHub.INSTANCE.select(AudioSignalHub.Source.HOMEBOARD);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(24,16,24,16);root.setBackgroundColor(0xff101a23);
        TextView title=new TextView(this);title.setText("NPR live stream · production oscilloscope acceptance");title.setTextColor(0xffffffff);title.setTextSize(22);root.addView(title);
        TextView source=new TextView(this);source.setText("https://npr-ice.streamguys1.com/live.mp3\nActual decoded audio · no generated trace · no library/layout changes");source.setTextColor(0xffb5c6d8);root.addView(source);
        plot=new ScopeWidgetView(this,PaletteColors.from(0xff101a23),100,false,false,new ScopeSettings());root.addView(plot,new LinearLayout.LayoutParams(-1,0,1));
        status=new TextView(this);status.setTextColor(0xff70edcc);status.setTextSize(16);root.addView(status);
        Button done=new Button(this);done.setText("Stop test and return");done.setOnClickListener(v->finish());root.addView(done);setContentView(root);
        player=PodcastService.createAudioPlayer(this);player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),true);
        player.setMediaItem(MediaItem.fromUri("https://npr-ice.streamguys1.com/live.mp3"));player.prepare();player.play();start=SystemClock.elapsedRealtime();handler.post(tick);
    }
    private void result(boolean pass,String name){ledger.append(pass?"PASS · ":"FAIL · ").append(name).append('\n');android.util.Log.i("HomeboardScopeTest",(pass?"PASS ":"FAIL ")+name);if(!pass){failed=true;player.pause();handler.post(()->player.pause());}status.setText(ledger);}
    private void check(){
        long now=SystemClock.elapsedRealtime();AudioSignalHub.Frame frame=plot.frame;
        if(player.getPlayerError()!=null){result(false,"NPR playback: "+player.getPlayerError().getErrorCodeName());return;}
        if(ready==0){status.setText("Waiting for NPR decoded PCM · "+(now-start)/1000+" s");if(player.isPlaying()&&frame.live&&AudioSignalHub.peak(frame,0)>.0001){ready=now;previousSequence=frame.sequence;}else if(now-start>60000)result(false,"Timed out waiting for NPR signal");return;}
        long elapsed=now-ready;
        if(frame.sequence!=previousSequence&&frame.live&&AudioSignalHub.peak(frame,0)>.0001){changingFrames++;previousSequence=frame.sequence;}
        if(phase==0&&elapsed>=8000){result(changingFrames>=8&&player.isPlaying(),"NPR drives changing live PCM and rendered traces ("+frame.channels+" ch, "+frame.rate+" Hz; "+changingFrames+" changes)");player.pause();phase++;}
        else if(phase==1&&elapsed>=11000){result(!player.isPlaying()&&!frame.live&&frame.count==0,"Pause clears live waveform");player.play();changingFrames=0;phase++;}
        else if(phase==2&&elapsed>=18000){result(player.isPlaying()&&changingFrames>=4,"Resume restores NPR signal");expanded=new WidgetExpansion(this,HomeLayout.SCOPE,"Oscilloscope",PaletteColors.from(0xff101a23),100,0,null,(host,b)->{content=new ScopeExpanded(host,new ScopeSettings(),false,s->{});return content;},()->{},()->{expanded=null;});expanded.open(plot,false);phase++;}
        else if(phase==3&&elapsed>=22000){result(content!=null&&content.plot.frame.live&&content.plot.frame.count>0,"Expanded scope receives real PCM");if(content!=null){content.plot.freeze();frozenSequence=content.plot.frame.sequence;}playingPosition=player.getCurrentPosition();phase++;}
        else if(phase==4&&elapsed>=26000){result(content!=null&&content.plot.frame.sequence==frozenSequence&&player.isPlaying()&&player.getCurrentPosition()>playingPosition+1000,"Freeze holds trace while NPR keeps playing");if(expanded!=null)expanded.dismiss();phase++;}
        else if(phase==5&&elapsed>=30000){result(expanded==null&&plot.frame.live&&AudioSignalHub.INSTANCE.viewers()==1,"Restore returns to live dashboard card; expanded subscriber released");player.pause();phase++;}
        else if(phase==6&&elapsed>=32000){result(!plot.frame.live,"Test stopped audio and cleared trace");complete=true;status.setText(ledger+"COMPLETE · stream stopped; subscriptions/layout unchanged");}
    }
    @Override protected void onPause(){super.onPause();if(player!=null)player.pause();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(expanded!=null)expanded.release();if(player!=null)player.release();AudioSignalHub.INSTANCE.playing(false);super.onDestroy();}
}
