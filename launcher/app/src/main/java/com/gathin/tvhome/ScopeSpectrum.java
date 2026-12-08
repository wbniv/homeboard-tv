package com.gathin.tvhome;

/** 1024-point Hann FFT, power normalized to peak-full-scale reference (sine RMS ≈ −3 dBFS). */
final class ScopeSpectrum {
    static final int N=1024, BANDS=32;
    private final double[] real=new double[N],imag=new double[N];
    final float[][] db=new float[2][BANDS];
    void compute(AudioSignalHub.Frame frame) {
        for(int ch=0;ch<2;ch++)java.util.Arrays.fill(db[ch],-90);
        if(frame.count<N)return;
        for(int ch=0;ch<frame.channels;ch++) {
            double energy=0;
            for(int i=0;i<N;i++){double w=.5-.5*Math.cos(2*Math.PI*i/(N-1));energy+=w*w;real[i]=frame.samples[ch][frame.count-N+i]*w;imag[i]=0;}
            for(int i=1,j=0;i<N;i++){int bit=N>>1;for(; (j&bit)!=0;bit>>=1)j^=bit;j^=bit;if(i<j){double t=real[i];real[i]=real[j];real[j]=t;}}
            for(int len=2;len<=N;len<<=1)for(int start=0;start<N;start+=len)for(int j=0;j<len/2;j++) {
                double a=-2*Math.PI*j/len,c=Math.cos(a),s=Math.sin(a);int u=start+j,v=u+len/2;
                double r=real[v]*c-imag[v]*s,m=real[v]*s+imag[v]*c;
                real[v]=real[u]-r;imag[v]=imag[u]-m;real[u]+=r;imag[u]+=m;
            }
            // Linear bands avoid implying more bass resolution than this short FFT supplies.
            for(int b=0;b<BANDS;b++){double power=0;int first=b*(N/2)/BANDS,last=(b+1)*(N/2)/BANDS;
                for(int k=first;k<last;k++)power+=(real[k]*real[k]+imag[k]*imag[k])*(k==0?1:2)/(N*energy);
                if(b==BANDS-1)power+=(real[N/2]*real[N/2]+imag[N/2]*imag[N/2])/(N*energy);
                db[ch][b]=(float)Math.max(-90,10*Math.log10(Math.max(1e-9,power)));
            }
        }
    }
}
