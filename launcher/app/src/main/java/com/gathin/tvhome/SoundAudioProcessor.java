package com.gathin.tvhome;

import androidx.media3.common.audio.BaseAudioProcessor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Service-owned decoded PCM insert, independent of visualization demand. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class SoundAudioProcessor extends BaseAudioProcessor {
    private final SoundSettings.Endpoint endpoint=new SoundSettings.Endpoint();
    private final SoundSettings settings;private final SoundEq dsp=new SoundEq();private boolean supported;
    SoundAudioProcessor(SoundSettings settings){this.settings=settings;}
    @Override public AudioFormat onConfigure(AudioFormat f){supported=f.sampleRate>=8000&&f.sampleRate<=192000&&f.channelCount>=1&&f.channelCount<=2&&(f.encoding==2||f.encoding==4);settings.configure(endpoint,f.sampleRate,supported);return f;}
    @Override protected void onFlush(){if(supported)dsp.reset(endpoint.curve);}
    @Override protected void onReset(){settings.release(endpoint);}
    @Override public void queueInput(ByteBuffer input){
        if(!input.hasRemaining())return;
        if(AudioSignalHub.INSTANCE.beforeEq)AudioSignalHub.INSTANCE.offer(AudioSignalHub.Source.HOMEBOARD,input,inputAudioFormat.sampleRate,inputAudioFormat.channelCount,inputAudioFormat.encoding,System.nanoTime());
        ByteBuffer out=replaceOutputBuffer(input.remaining()).order(ByteOrder.LITTLE_ENDIAN);
        if(!supported){out.put(input).flip();return;}
        input.order(ByteOrder.LITTLE_ENDIAN);int channels=inputAudioFormat.channelCount;boolean floats=inputAudioFormat.encoding==4;
        dsp.target(endpoint.curve);
        while(input.remaining()>=(floats?4:2)*channels){double l=floats?input.getFloat():input.getShort()/32768.0,r=channels==2?(floats?input.getFloat():input.getShort()/32768.0):0;dsp.process(l,r);put(out,dsp.left,floats);if(channels==2)put(out,dsp.right,floats);}
        out.put(input);out.flip();settings.reduction=dsp.reduction;
    }
    private static void put(ByteBuffer out,double v,boolean floats){v=Double.isFinite(v)?Math.max(-1,Math.min(1,v)):0;if(floats)out.putFloat((float)v);else out.putShort((short)Math.max(-32768,Math.min(32767,Math.round(v*32768))));}
}
