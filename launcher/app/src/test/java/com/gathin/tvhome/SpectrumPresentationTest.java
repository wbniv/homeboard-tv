package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class SpectrumPresentationTest {
    @Test public void logBandsPreserveTonePowerAndStereo(){
        AudioSignalHub.Frame f=new AudioSignalHub.Frame();f.count=4096;f.channels=2;f.rate=48000;
        for(int i=0;i<f.count;i++){f.samples[0][i]=(float)Math.sin(2*Math.PI*128*i/4096);f.samples[1][i]=-f.samples[0][i];}
        ScopeSpectrum fft=new ScopeSpectrum();fft.compute(f,true);double sum=0;int strongest=0;
        for(int b=0;b<32;b++){assertTrue(fft.edges[b+1]>fft.edges[b]);sum+=Math.pow(10,fft.db[0][b]/10);assertEquals(fft.db[0][b],fft.db[1][b],.001);if(fft.db[0][b]>fft.db[0][strongest])strongest=b;}
        assertEquals(.5,sum,.001);assertTrue(fft.edges[strongest]<=128&&fft.edges[strongest+1]>128);
    }
    @Test public void peaksHoldDecayAndResetOnSourceChange(){
        SpectrumPeaks p=new SpectrumPeaks();float[][] levels=new float[2][32];for(float[] l:levels)java.util.Arrays.fill(l,-90);levels[0][0]=-10;
        p.update(levels,0,true,1);levels[0][0]=-80;p.update(levels,500_000_000L,true,1);assertEquals(-10,p.values[0][0],0);
        p.update(levels,1_500_000_000L,true,1);assertEquals(-20,p.values[0][0],.01);assertEquals(-90,p.values[1][0],0);
        p.update(levels,1_600_000_000L,true,2);assertEquals(-80,p.values[0][0],0);
        p.update(levels,1_700_000_000L,false,2);assertEquals(-90,p.values[0][0],0);
    }
}
