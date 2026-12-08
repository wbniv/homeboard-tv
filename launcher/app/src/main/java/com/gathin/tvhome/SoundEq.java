package com.gathin.tvhome;

/** Ten independent peaking filters, linked parameters but separate channel histories. */
final class SoundEq {
    static final int[] HZ={31,63,125,250,500,1000,2000,4000,8000,16000};
    static final class Profile {
        final double[] gains;
        final boolean bypass;
        Profile(double[] values,boolean bypass){
            gains=new double[10];for(int i=0;i<10;i++)gains[i]=i<values.length&&Double.isFinite(values[i])?Math.max(-12,Math.min(12,Math.rint(values[i]*2)/2)):0;
            this.bypass=bypass;
        }
    }
    static final class Curve {
        final Profile profile; final int rate; final double[][] c=new double[10][5]; final double trim;
        Curve(Profile profile,int rate){
            this.profile=profile;this.rate=rate;double boost=0;
            for(int i=0;i<10;i++){
                c[i][0]=1;
                if(profile.bypass||HZ[i]>=rate*.45)continue;
                double gain=profile.gains[i];boost+=Math.max(0,gain);
                double a=Math.pow(10,gain/40),w=2*Math.PI*HZ[i]/rate,alpha=Math.sin(w)/(2*1.4),cos=Math.cos(w),a0=1+alpha/a;
                c[i][0]=(1+alpha*a)/a0;c[i][1]=-2*cos/a0;c[i][2]=(1-alpha*a)/a0;c[i][3]=-2*cos/a0;c[i][4]=(1-alpha/a)/a0;
            }
            trim=Math.pow(10,-boost/20);
        }
    }
    private static final class Bank {
        Curve curve;final double[][] z=new double[2][20];
        void load(Curve c){curve=c;for(double[] channel:z)java.util.Arrays.fill(channel,0);}
        double sample(double x,int ch){
            x*=curve.trim;
            for(int i=0;i<10;i++){double[] c=curve.c[i];int j=i*2;double y=c[0]*x+z[ch][j];z[ch][j]=c[1]*x-c[3]*y+z[ch][j+1];z[ch][j+1]=c[2]*x-c[4]*y;x=y;}
            return x;
        }
    }
    private Bank current=new Bank(),next=new Bank();private int fade,frames;private double protection=1;
    double left,right,reduction;
    void reset(Curve curve){current.load(curve);next.load(curve);fade=frames=0;protection=1;}
    void target(Curve curve){if(fade==0&&current.curve!=curve){next.load(curve);frames=Math.max(1,curve.rate/50);fade=frames;}}
    void process(double l,double r){
        if(!Double.isFinite(l))l=0;if(!Double.isFinite(r))r=0;
        double a=current.sample(l,0),b=current.sample(r,1);
        if(fade>0){double t=1-(double)fade/frames;a=a*(1-t)+next.sample(l,0)*t;b=b*(1-t)+next.sample(r,1)*t;if(--fade==0){Bank old=current;current=next;next=old;}}
        double peak=Math.max(Math.abs(a),Math.abs(b));double wanted=peak>1?1/peak:1;
        protection=Math.min(wanted,protection+(1-protection)/(current.curve.rate*.1));
        left=a*protection;right=b*protection;reduction=-20*Math.log10(protection);
    }
}
