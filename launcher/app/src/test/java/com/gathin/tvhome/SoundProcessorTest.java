package com.gathin.tvhome;
import androidx.media3.common.audio.AudioProcessor;
import org.robolectric.RuntimeEnvironment;
import java.nio.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class SoundProcessorTest {
 @Test public void actualPipelineChangesPcmAndCancelRestoresSavedSound()throws Exception{
  SoundSettings s=SoundSettings.get(RuntimeEnvironment.getApplication());Object owner=new Object();assertNotNull(s.begin(owner));double[] g=new double[10];g[5]=-12;s.preview(owner,new SoundEq.Profile(g,false));
  SoundAudioProcessor p=new SoundAudioProcessor(s);p.configure(new AudioProcessor.AudioFormat(48000,2,2));p.flush();ByteBuffer in=ByteBuffer.allocateDirect(48000*4).order(ByteOrder.LITTLE_ENDIAN);for(int i=0;i<48000;i++){in.putShort((short)(10000*Math.sin(2*Math.PI*1000*i/48000)));in.putShort((short)0);}in.flip();p.queueInput(in);ByteBuffer out=p.getOutput().order(ByteOrder.LITTLE_ENDIAN);double energy=0;for(int i=0;i<48000;i++){double v=out.getShort();assertEquals(0,out.getShort());if(i>24000)energy+=v*v;}assertEquals(.251,Math.sqrt(energy/23999)/(10000/Math.sqrt(2)),.005);
  s.finish(owner,false);assertNotNull(s.begin(owner));s.preview(owner,new SoundEq.Profile(g,false));s.finish(owner,true);assertNotNull(s.begin(owner));assertNotNull(s.undo(owner));s.finish(owner,false);p.reset();
 }
 @Test public void floatProcessingAndUnsupportedFormatsAreExplicit()throws Exception{
  SoundSettings s=SoundSettings.get(RuntimeEnvironment.getApplication());SoundAudioProcessor p=new SoundAudioProcessor(s);
  p.configure(new AudioProcessor.AudioFormat(44100,1,4));p.flush();ByteBuffer in=ByteBuffer.allocateDirect(12).order(ByteOrder.LITTLE_ENDIAN);in.putFloat(.25f).putFloat(Float.NaN).putFloat(-.25f).flip();p.queueInput(in);ByteBuffer out=p.getOutput().order(ByteOrder.LITTLE_ENDIAN);assertEquals(.25f,out.getFloat(),0);assertEquals(0,out.getFloat(),0);assertEquals(-.25f,out.getFloat(),0);
  p.configure(new AudioProcessor.AudioFormat(48000,6,2));p.flush();assertFalse(s.supported);ByteBuffer raw=ByteBuffer.allocateDirect(12);for(int i=0;i<12;i++)raw.put((byte)i);raw.flip();p.queueInput(raw);out=p.getOutput();for(int i=0;i<12;i++)assertEquals((byte)i,out.get());p.reset();s.supported=true;
 }
 @Test public void emptyInputDoesNotInterruptPlayback()throws Exception{
  SoundAudioProcessor p=new SoundAudioProcessor(SoundSettings.get(RuntimeEnvironment.getApplication()));p.configure(new AudioProcessor.AudioFormat(48000,2,2));p.flush();p.queueInput(AudioProcessor.EMPTY_BUFFER);assertFalse(p.getOutput().hasRemaining());ByteBuffer pcm=ByteBuffer.allocateDirect(4).order(ByteOrder.LITTLE_ENDIAN).putShort((short)1000).putShort((short)-1000);pcm.flip();p.queueInput(pcm);assertEquals(4,p.getOutput().remaining());p.reset();
 }
 @Test public void simultaneousPlayersReceiveRateSpecificCurvesAndOneSavedProfile(){
  SoundSettings s=SoundSettings.get(RuntimeEnvironment.getApplication());SoundSettings.Endpoint a=new SoundSettings.Endpoint(),b=new SoundSettings.Endpoint();s.configure(a,8000,true);s.configure(b,48000,true);Object token=new Object();assertNotNull(s.begin(token));double[] gains=new double[10];gains[9]=6;s.preview(token,new SoundEq.Profile(gains,false));assertEquals(8000,a.curve.rate);assertEquals(48000,b.curve.rate);assertEquals(1,a.curve.trim,0);assertEquals(Math.pow(10,-6.0/20),b.curve.trim,1e-10);s.finish(token,false);s.release(a);s.release(b);
 }
}
