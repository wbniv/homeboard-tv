package com.gathin.tvhome;

/** One-second hold followed by 20 dB/second decay; independent stereo state. */
final class SpectrumPeaks {
    final float[][] values=new float[2][ScopeSpectrum.BANDS];
    private final long[][] held=new long[2][ScopeSpectrum.BANDS];
    private long last,epoch=Long.MIN_VALUE;
    void update(float[][] levels,long now,boolean live,long sourceEpoch){
        if(!live||epoch!=sourceEpoch){for(float[] lane:values)java.util.Arrays.fill(lane,-90);for(long[] lane:held)java.util.Arrays.fill(lane,now);last=now;epoch=sourceEpoch;}
        if(!live)return;
        for(int ch=0;ch<2;ch++)for(int b=0;b<ScopeSpectrum.BANDS;b++){
            if(levels[ch][b]>=values[ch][b]){values[ch][b]=levels[ch][b];held[ch][b]=now;}
            else{double elapsed=Math.max(0,now-Math.max(last,held[ch][b]+1_000_000_000L))/1e9;values[ch][b]=Math.max(levels[ch][b],values[ch][b]-(float)(20*elapsed));}
        }
        last=now;
    }
}
