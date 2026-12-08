package com.gathin.tvhome;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import java.nio.ByteBuffer;

/** Eligible Android playback only. No microphone, video surface or audio file. */
@android.annotation.TargetApi(29)
public final class ScopeCaptureService extends Service {
    private static ScopeCaptureService running;
    private final Handler main=new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private MediaProjection.Callback projectionCallback;
    private AudioRecord recorder;
    private Thread reader;
    private volatile boolean stopping;
    private boolean failed;
    static void stop(Context context){context.stopService(new Intent(context,ScopeCaptureService.class));}
    static void releaseIfUnused(Context context){new Handler(Looper.getMainLooper()).postDelayed(()->{if(running!=null&&(AudioSignalHub.INSTANCE.viewers()==0||!AudioSignalHub.INSTANCE.foreground))stop(context.getApplicationContext());},1500);}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null||"stop".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(running!=null)return START_NOT_STICKY;
        running=this;
        try{
            NotificationManager notifications=getSystemService(NotificationManager.class);notifications.createNotificationChannel(new NotificationChannel("scope",getString(R.string.hb_scope_title),NotificationManager.IMPORTANCE_LOW));
            PendingIntent stop=PendingIntent.getService(this,0,new Intent(this,ScopeCaptureService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification notification=new Notification.Builder(this,"scope").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(getString(R.string.hb_scope_system)).setContentText(getString(R.string.hb_scope_capture_note)).setOngoing(true).addAction(new Notification.Action.Builder(null,getString(R.string.hb_scope_stop),stop).build()).build();
            startForeground(793,notification,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            Intent consent=intent.getParcelableExtra("consent");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(intent.getIntExtra("result",0),consent);
            projectionCallback=new MediaProjection.Callback(){@Override public void onStop(){AudioSignalHub.INSTANCE.stopped(AudioSignalHub.Source.SYSTEM,R.string.hb_scope_stopped);stopSelf();}};projection.registerCallback(projectionCallback,main);
            AudioPlaybackCaptureConfiguration config=new AudioPlaybackCaptureConfiguration.Builder(projection).addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME).addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build();
            int size=AudioRecord.getMinBufferSize(48000,AudioFormat.CHANNEL_IN_STEREO,AudioFormat.ENCODING_PCM_16BIT);
            if(size<=0)throw new IllegalStateException("Stereo recording unavailable");
            recorder=new AudioRecord.Builder().setAudioPlaybackCaptureConfig(config).setAudioFormat(new AudioFormat.Builder().setSampleRate(48000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()).setBufferSizeInBytes(Math.max(16384,size*2)).build();
            if(recorder.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Playback recording unavailable");
            AudioSignalHub.INSTANCE.select(AudioSignalHub.Source.SYSTEM);recorder.startRecording();
            if(recorder.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Playback recording failed");
            final AudioRecord input=recorder;
            reader=new Thread(()->{ByteBuffer buffer=ByteBuffer.allocateDirect(8192);try{while(!stopping){buffer.clear();int n=input.read(buffer,buffer.capacity(),AudioRecord.READ_BLOCKING);if(n<0)throw new IllegalStateException("Playback reader stopped");if(n==0){Thread.sleep(20);continue;}buffer.limit(n);buffer.position(0);if(stopping)break;AudioSignalHub.INSTANCE.offer(AudioSignalHub.Source.SYSTEM,buffer,input.getSampleRate(),input.getChannelCount(),2,System.nanoTime());}}catch(InterruptedException e){Thread.currentThread().interrupt();}catch(RuntimeException e){if(!stopping)main.post(()->{failed=true;AudioSignalHub.INSTANCE.stopped(AudioSignalHub.Source.SYSTEM,R.string.hb_scope_unavailable);stopSelf();});}finally{input.release();}},"Homeboard playback scope");
            reader.start();releaseIfUnused(this);
        }catch(RuntimeException e){failed=true;AudioSignalHub.INSTANCE.stopped(AudioSignalHub.Source.SYSTEM,R.string.hb_scope_unavailable);stopSelf();}
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){stopping=true;if(recorder!=null){try{recorder.stop();}catch(RuntimeException ignored){}if(reader==null)recorder.release();}if(projection!=null){if(projectionCallback!=null)projection.unregisterCallback(projectionCallback);projection.stop();}AudioSignalHub.INSTANCE.stopped(AudioSignalHub.Source.SYSTEM,failed?R.string.hb_scope_unavailable:R.string.hb_scope_stopped);if(running==this)running=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
