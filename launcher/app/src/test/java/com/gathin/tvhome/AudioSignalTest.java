package com.gathin.tvhome;

import java.nio.*;
import org.junit.*;
import static org.junit.Assert.*;

public class AudioSignalTest {
    private AudioSignalHub hub;
    private final AudioSignalHub.Frame frame=new AudioSignalHub.Frame();
    @Before public void setup(){hub=new AudioSignalHub();hub.subscribe();hub.playing(true);}
    private void pcm(float[] left,float[] right){ByteBuffer b=ByteBuffer.allocate(left.length*(right==null?4:8)).order(ByteOrder.LITTLE_ENDIAN);for(int i=0;i<left.length;i++){b.putFloat(left[i]);if(right!=null)b.putFloat(right[i]);}b.flip();hub.offer(AudioSignalHub.Source.HOMEBOARD,b,48000,right==null?1:2,4,1_000_000_000L);hub.read(frame,100,1_100_000_000L);}
    @Test public void separatesLeftRightAndPreservesAntiphase(){float[] l=new float[2400],r=new float[2400];for(int i=0;i<l.length;i++){l[i]=(float)Math.sin(i*.2);r[i]=-l[i];}pcm(l,r);assertEquals(2,frame.channels);for(int i=0;i<l.length;i++){assertEquals(l[i],frame.samples[0][i],0);assertEquals(r[i],frame.samples[1][i],0);}assertTrue(AudioSignalHub.rms(frame,0)>.7);assertEquals(AudioSignalHub.rms(frame,0),AudioSignalHub.rms(frame,1),0);}
    @Test public void monoHasOneLaneAndDoesNotInventRightChannel(){pcm(new float[]{.4f,.2f},null);assertEquals(1,frame.channels);assertEquals(2,frame.count);}
    @Test public void transientSurvivesEnvelopeAndZeroHasFiniteLevelText(){float[] l=new float[2400];l[1199]=1;pcm(l,new float[2400]);float[] minmax=new float[2];AudioSignalHub.envelope(frame,0,1,4,minmax);assertEquals(1,minmax[1],0);assertEquals(0,AudioSignalHub.rms(frame,1),0);assertEquals("−∞",AudioSignalHub.db(0));}
    private static float[] filled(float value){float[] block=new float[480];java.util.Arrays.fill(block,value);return block;}
    @Test public void monoEnvelopeOfOppositeChannelsCancels(){
        float[] minmax=new float[2];pcm(filled(1),filled(-1));AudioSignalHub.envelope(frame,AudioSignalHub.MONO,0,4,minmax);
        assertEquals(0f,minmax[0],0);assertEquals(0f,minmax[1],0);
    }
    @Test public void monoEnvelopeOfEqualChannelsKeepsTheLevel(){
        float[] minmax=new float[2];pcm(filled(1),filled(1));AudioSignalHub.envelope(frame,AudioSignalHub.MONO,0,4,minmax);
        assertEquals(1f,minmax[0],0);assertEquals(1f,minmax[1],0);
    }
    @Test public void monoEnvelopeIsTheMeanNotTheLouderChannel(){
        float[] minmax=new float[2];pcm(filled(1),filled(.5f));AudioSignalHub.envelope(frame,AudioSignalHub.MONO,0,4,minmax);
        assertEquals(.75f,minmax[0],1e-6f);assertEquals(.75f,minmax[1],1e-6f);
    }
    @Test public void monoEnvelopeOfAMonoSourceIsThatChannel(){
        float[] minmax=new float[2],samples=new float[480];java.util.Arrays.fill(samples,.25f);samples[100]=-.5f;
        pcm(samples,null);AudioSignalHub.envelope(frame,AudioSignalHub.MONO,0,1,minmax);
        float[] direct=new float[2];AudioSignalHub.envelope(frame,0,0,1,direct);
        assertArrayEquals(direct,minmax,0f);assertEquals(-.5f,minmax[0],0);
    }
    @Test public void pauseSourceSwitchAndStalenessClearLiveSamples(){pcm(new float[]{1},null);assertTrue(frame.live);hub.playing(false);hub.read(frame,50,1_100_000_000L);assertFalse(frame.live);hub.playing(true);pcm(new float[]{1},null);hub.read(frame,50,2_000_000_000L);assertEquals(0,frame.count);hub.select(AudioSignalHub.Source.SYSTEM);pcm(new float[]{1},null);assertEquals(0,frame.count);}
    @Test public void pcm16ConversionUsesLittleEndianWithoutMovingInputPosition(){ByteBuffer b=ByteBuffer.wrap(new byte[]{0,0,0,(byte)128,(byte)255,127,0,0});b.position(2);hub.offer(AudioSignalHub.Source.HOMEBOARD,b,48000,1,2,100);assertEquals(2,b.position());hub.read(frame,50,101);assertEquals(-1,frame.samples[0][0],0);assertEquals(32767/32768f,frame.samples[0][1],0);}
    @Test public void boundedTailAndWindowMath(){ByteBuffer b=ByteBuffer.allocate(20000*4).order(ByteOrder.LITTLE_ENDIAN);for(int i=0;i<20000;i++)b.putFloat(i);b.flip();hub.offer(AudioSignalHub.Source.HOMEBOARD,b,48000,1,4,100);hub.read(frame,20,101);assertEquals(960,frame.count);assertEquals(19999,frame.samples[0][959],0);}
    @Test public void lastViewerClearsButOtherViewerKeepsSignal(){hub.subscribe();pcm(new float[]{1},null);hub.unsubscribe();hub.read(frame,50,1_100_000_000L);assertTrue(frame.live);hub.unsubscribe();hub.read(frame,50,1_100_000_000L);assertFalse(frame.live);}
    @Test public void unsupportedLayoutDoesNotShowOldData(){pcm(new float[]{1},null);hub.offer(AudioSignalHub.Source.HOMEBOARD,ByteBuffer.allocate(64),48000,6,2,1_100_000_000L);hub.read(frame,50,1_100_000_000L);assertFalse(frame.live);assertEquals(R.string.hb_scope_format_unavailable,hub.status());}
    @Test public void invalidFloatDoesNotPoisonMetrics(){pcm(new float[]{Float.NaN,Float.POSITIVE_INFINITY,.5f},null);assertTrue(Double.isFinite(AudioSignalHub.rms(frame,0)));assertEquals(.5,AudioSignalHub.peak(frame,0),0);}
    @Test public void fftPowerMatchesFullScaleSineAndBothChannels(){float[] l=new float[2048],r=new float[2048];for(int i=0;i<l.length;i++){l[i]=(float)Math.sin(2*Math.PI*64*i/1024);r[i]=-l[i];}pcm(l,r);ScopeSpectrum fft=new ScopeSpectrum();fft.compute(frame);double power=0;for(int b=0;b<32;b++){power+=Math.pow(10,fft.db[0][b]/10);assertEquals(fft.db[0][b],fft.db[1][b],.001);}assertEquals(.5,power,.001);}
    @Test public void systemSourceDoesNotDependOnHomeboardPlaying(){hub.select(AudioSignalHub.Source.SYSTEM);hub.playing(false);hub.offer(AudioSignalHub.Source.SYSTEM,ByteBuffer.wrap(new byte[]{0,64}),48000,1,2,100);hub.read(frame,50,101);assertEquals(.5,frame.samples[0][0],0);}
}
