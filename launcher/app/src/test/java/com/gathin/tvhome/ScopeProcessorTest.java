package com.gathin.tvhome;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import androidx.media3.common.audio.AudioProcessor;
import java.nio.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class ScopeProcessorTest {
    @Test public void productionProcessorNeverChangesPlaybackBytesAndFlushClears()throws Exception{
        AudioSignalHub hub=new AudioSignalHub();hub.subscribe();hub.playing(true);ScopeAudioProcessor tap=new ScopeAudioProcessor(hub);
        tap.configure(new AudioProcessor.AudioFormat(48000,2,2));tap.flush();
        byte[] pcm={0,64,0,(byte)192,1,0,2,0};ByteBuffer input=ByteBuffer.allocateDirect(pcm.length).order(ByteOrder.nativeOrder());input.put(pcm).flip();tap.queueInput(input);
        byte[] actual=new byte[pcm.length];tap.getOutput().get(actual);assertArrayEquals(pcm,actual);assertFalse(input.hasRemaining());
        AudioSignalHub.Frame frame=new AudioSignalHub.Frame();hub.read(frame,50,System.nanoTime());assertEquals(2,frame.channels);assertEquals(.5,frame.samples[0][0],0);assertEquals(-.5,frame.samples[1][0],0);
        tap.flush();hub.read(frame,50,System.nanoTime());assertEquals(0,frame.count);
    }
    @Test public void noViewerStillPassesAudio()throws Exception{AudioSignalHub hub=new AudioSignalHub();ScopeAudioProcessor tap=new ScopeAudioProcessor(hub);tap.configure(new AudioProcessor.AudioFormat(48000,1,2));tap.flush();ByteBuffer pcm=ByteBuffer.allocateDirect(2).order(ByteOrder.LITTLE_ENDIAN).putShort((short)8192);pcm.flip();tap.queueInput(pcm);assertEquals(2,tap.getOutput().remaining());assertEquals(0,hub.viewers());}
    @Test public void scopeLayoutPersistsAndPhoneSnapshotRecognizesIt()throws Exception{HomeLayout l=new HomeLayout();l.addPanel(HomeLayout.SCOPE+":2");l.scopeSettings.put(HomeLayout.SCOPE+":2",new ScopeSettings(100,4));HomeLayout copy=HomeLayout.parse(l.encode());assertEquals(WidgetKind.SCOPE,WidgetKind.of(HomeLayout.SCOPE+":2"));assertEquals(100,copy.scope(HomeLayout.SCOPE+":2").millis);assertEquals(4,copy.scope(HomeLayout.SCOPE+":2").gain);assertTrue(PhoneConfiguration.snapshot(copy,new org.json.JSONObject(),8,4).toString().contains("scope"));}
}
