package com.gathin.tvhome;

/** Hann FFT: fixed 1024-point scope inset or adaptive logarithmic analyzer, normalized power. */
final class ScopeSpectrum {
    static final int N=1024, BANDS=32;
    private final double[] real=new double[4096],imag=new double[4096];
    int size=N;
    final int[] edges=new int[BANDS+1];
    final float[][] db=new float[2][BANDS];
    void compute(AudioSignalHub.Frame frame) { compute(frame,false); }
    void compute(AudioSignalHub.Frame frame,boolean logarithmic) {
        int n=logarithmic?Integer.highestOneBit(Math.min(4096,frame.count)):N;
        size=Math.max(128,n);
        for(int b=0;b<=BANDS;b++)edges[b]=logarithmic?(int)Math.round(Math.pow(size/2.0+1,b/(double)BANDS)):b*(size/2)/BANDS;
        if(logarithmic)for(int b=1;b<=BANDS;b++)edges[b]=Math.max(edges[b],edges[b-1]+1);
        for(int ch=0;ch<2;ch++)java.util.Arrays.fill(db[ch],-90);
        if(frame.count<size)return;
        for(int ch=0;ch<frame.channels;ch++) {
            double energy=0;
            for(int i=0;i<size;i++){double w=.5-.5*Math.cos(2*Math.PI*i/(size-1));energy+=w*w;real[i]=frame.samples[ch][frame.count-size+i]*w;imag[i]=0;}
            for(int i=1,j=0;i<size;i++){int bit=size>>1;for(; (j&bit)!=0;bit>>=1)j^=bit;j^=bit;if(i<j){double t=real[i];real[i]=real[j];real[j]=t;}}
            for(int len=2;len<=size;len<<=1)for(int start=0;start<size;start+=len)for(int j=0;j<len/2;j++) {
                double a=-2*Math.PI*j/len,c=Math.cos(a),s=Math.sin(a);int u=start+j,v=u+len/2;
                double r=real[v]*c-imag[v]*s,m=real[v]*s+imag[v]*c;
                real[v]=real[u]-r;imag[v]=imag[u]-m;real[u]+=r;imag[u]+=m;
            }
            // Disjoint whole-bin bands preserve power; logarithmic bands never invent sub-bin detail.
            for(int b=0;b<BANDS;b++){double power=0;int first=edges[b],last=Math.min(size/2+1,edges[b+1]);
                for(int k=first;k<last;k++)power+=(real[k]*real[k]+imag[k]*imag[k])*(k==0||k==size/2?1:2)/(size*energy);
                if(!logarithmic&&b==BANDS-1)power+=(real[size/2]*real[size/2]+imag[size/2]*imag[size/2])/(size*energy);
                db[ch][b]=(float)Math.max(-90,10*Math.log10(Math.max(1e-9,power)));
            }
        }
    }
}
