package com.gathin.tvhome;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Native PCM trace, never a generated animation. Does not own or control playback. */
final class ScopeWidgetView extends View {
    final AudioSignalHub.Frame frame=new AudioSignalHub.Frame();
    private final AudioSignalHub hub=AudioSignalHub.INSTANCE;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] extrema=new float[2];
    private final PaletteColors palette;
    private final boolean reducedMotion,rich,bare;
    private boolean analyzer;
    private final SpectrumPeaks peaks=new SpectrumPeaks();
    private final ScopeSpectrum spectrum=new ScopeSpectrum();
    private boolean attached,subscribed,enabled=true,frozen,refreshing;
    private long frozenAt,lastSummary,lastSpectrum;
    ScopeSettings settings;
    Runnable changed;
    private final Runnable tick=new Runnable(){public void run(){update();if(attached&&enabled&&getWindowVisibility()==VISIBLE)postDelayed(this,reducedMotion?500:rich?33:66);}};
    ScopeWidgetView(Context c,PaletteColors palette,int opacity,boolean reducedMotion,boolean rich,ScopeSettings settings){
        super(c);this.palette=palette;this.reducedMotion=reducedMotion;this.rich=rich;this.settings=settings;this.bare=false;
        UiBackgroundDrawable fill=new UiBackgroundDrawable(palette.surface);fill.setFillOpacity(opacity);fill.setCornerRadius(12*getResources().getDisplayMetrics().density);setBackground(fill);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    /** The trace alone, in one mono lane with no card, title or text: the Podcasts full screen places it beside what is playing. */
    ScopeWidgetView(Context c,PaletteColors palette,boolean reducedMotion,ScopeSettings settings){
        super(c);this.palette=palette;this.reducedMotion=reducedMotion;this.rich=false;this.settings=settings;this.bare=true;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    ScopeWidgetView(Context c,PaletteColors palette,int opacity,boolean reducedMotion,boolean rich,ScopeSettings settings,boolean analyzer){
        this(c,palette,opacity,reducedMotion,rich,settings);this.analyzer=analyzer;
    }
    private void subscription(boolean want){if(want==subscribed)return;subscribed=want;if(want)hub.subscribe();else{hub.unsubscribe();ScopeCaptureService.releaseIfUnused(getContext());}}
    void active(boolean value){enabled=value;removeCallbacks(tick);if(value&&attached)post(tick);else subscription(false);}
    void freeze(){frozen=!frozen;frozenAt=System.nanoTime();if(!frozen)frame.clear();update();invalidate();}
    boolean frozen(){return frozen;}
    private final Runnable refreshFrame=()->{refreshing=false;if(attached&&enabled&&isShown()){hub.read(frame,analyzer?100:settings.millis,System.nanoTime());spectrum.compute(frame,analyzer);peaks.update(spectrum.db,System.nanoTime(),frame.live,frame.epoch);invalidate();if(changed!=null)changed.run();}subscription(false);};
    void refresh(){if(reducedMotion){if(!attached||!enabled||!isShown())return;refreshing=true;subscription(true);removeCallbacks(refreshFrame);postDelayed(refreshFrame,150);}else update();}
    private void update(){
        boolean visible=enabled&&isShown()&&getWindowVisibility()==VISIBLE&&hub.foreground;
        subscription(visible&&!frozen&&(!reducedMotion||refreshing));
        if(!visible){if(!frozen&&frame.count>0){frame.clear();invalidate();}return;}
        if(frame.epoch!=hub.epoch){frame.clear();frame.epoch=hub.epoch;}
        if(!frozen&&!reducedMotion)hub.read(frame,analyzer?100:settings.millis,System.nanoTime());
        long now=System.nanoTime();
        if(!frozen&&(rich||analyzer)&&!reducedMotion&&now-lastSpectrum>150_000_000L){spectrum.compute(frame,analyzer);peaks.update(spectrum.db,System.nanoTime(),frame.live,frame.epoch);lastSpectrum=now;}
        if(now-lastSummary>1_000_000_000L){setContentDescription(summary());lastSummary=now;if(changed!=null)changed.run();}
        invalidate();
    }
    String summary(){
        String source=getContext().getString(hub.source()==AudioSignalHub.Source.HOMEBOARD?R.string.hb_scope_homeboard:R.string.hb_scope_system);
        if(frozen)return source+" · "+getContext().getString(R.string.hb_scope_frozen,(System.nanoTime()-frozenAt)/1_000_000_000L);
        if(reducedMotion)return source+" · "+getContext().getString(R.string.hb_scope_reduced);
        if(!frame.live)return source+" · "+getContext().getString(hub.status()==R.string.hb_scope_live?R.string.hb_scope_quiet:hub.status());
        String format=getContext().getString(frame.channels==1?R.string.hb_scope_mono:R.string.hb_scope_stereo);
        return source+" · "+format+" · "+frame.rate+" Hz";
    }
    String details(){
        StringBuilder s=new StringBuilder(summary());
        if(analyzer&&frame.rate>0)s.append(String.format(java.util.Locale.ROOT,"\nHann %d · %.1f Hz/bin · dBFS · Peak hold 1 s",spectrum.size,frame.rate/(double)spectrum.size));
        if(frame.count>0){s.append(String.format(java.util.Locale.ROOT,"\n%.1f ms · PCM %s · ×%d",1000.0*frame.count/frame.rate,frame.encoding==4?"float":"16",settings.gain));
            for(int ch=0;ch<frame.channels;ch++)s.append("\n").append(frame.channels==1?getContext().getString(R.string.hb_scope_mono):ch==0?"L":"R").append(" · ").append(getContext().getString(R.string.hb_scope_levels,AudioSignalHub.db(AudioSignalHub.peak(frame,ch)),AudioSignalHub.db(AudioSignalHub.rms(frame,ch))));
        }
        return s+"\n"+getContext().getString(hub.source()==AudioSignalHub.Source.HOMEBOARD?R.string.hb_scope_before_output:R.string.hb_scope_capture_note);
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();attached=true;removeCallbacks(tick);post(tick);}
    @Override protected void onDetachedFromWindow(){attached=false;removeCallbacks(tick);removeCallbacks(refreshFrame);refreshing=false;subscription(false);frame.clear();super.onDetachedFromWindow();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(hub==null)return;removeCallbacks(tick);if(visibility==VISIBLE&&attached&&enabled)post(tick);else subscription(false);}
    private void drawBare(Canvas canvas){
        float d=getResources().getDisplayMetrics().density,pad=4*d,w=getWidth()-2*pad,mid=getHeight()/2f,amp=getHeight()*.42f;
        if(w<=0||amp<=0)return;
        paint.setColor(palette.muted);paint.setStrokeWidth(d);canvas.drawLine(pad,mid,getWidth()-pad,mid,paint);
        paint.setColor(0xff70edcc);ScopeTrace.lane(canvas,paint,frame,AudioSignalHub.MONO,settings.gain,pad,w,mid,amp,d,extrema);
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);if(bare){drawBare(canvas);return;}float d=getResources().getDisplayMetrics().density,pad=10*d,w=getWidth()-2*pad,h=getHeight()-2*pad;
        if(w<=0||h<=0)return;canvas.save();canvas.clipRect(pad,pad,getWidth()-pad,getHeight()-pad);
        paint.setTextSize(Math.min(16*d*getResources().getConfiguration().fontScale,Math.max(10*d,h/8)));paint.setColor(palette.text);
        String title=getContext().getString(analyzer?R.string.hb_spectrum_title:R.string.hb_scope_title);if(!analyzer||rich||getContext().getPackageManager().hasSystemFeature("android.software.leanback"))canvas.drawText(title,pad,pad+paint.getTextSize(),paint);
        float top=pad+paint.getTextSize()+8*d,bottom=getHeight()-pad-18*d;
        boolean fft=!analyzer&&rich&&h>240*d&&frame.count>=ScopeSpectrum.N;
        if(fft)bottom-=70*d;
        int lanes=frame.channels==1?1:2;float laneHeight=Math.max(1,(bottom-top)/lanes);
        for(int ch=0;ch<lanes;ch++){
            float mid=top+laneHeight*(ch+.5f),amp=laneHeight*.38f;paint.setColor(palette.muted);paint.setStrokeWidth(d);
            if(!analyzer)canvas.drawLine(pad,mid,getWidth()-pad,mid,paint);
            paint.setColor(ch==0?0xff70edcc:0xffffca76);
            canvas.drawText((lanes==1?getContext().getString(R.string.hb_scope_mono):ch==0?"L":"R")+(analyzer?" · dBFS":""),pad,mid-amp,paint);
            if(analyzer){
                float left=pad+48*d,right=getWidth()-pad,base=top+laneHeight*(ch+1)-22*d,plotTop=top+laneHeight*ch+18*d,ph=Math.max(1,base-plotTop);
                paint.setTextSize(10*d);
                for(int level=0;level>=-90;level-=30){float yy=base-ph*(level+90)/90;paint.setColor(palette.muted);canvas.drawLine(left,yy,right,yy,paint);canvas.drawText(Integer.toString(level),pad,yy+3*d,paint);}
                if(frame.count>=spectrum.size&&ch<frame.channels){
                    double logMax=Math.log(spectrum.size/2.0+1);
                    for(int b=0;b<ScopeSpectrum.BANDS;b++){
                        float x=left+(float)(Math.log(spectrum.edges[b])/logMax)*(right-left),x2=left+(float)(Math.log(spectrum.edges[b+1])/logMax)*(right-left);
                        paint.setColor(ch==0?0xff70edcc:0xffffca76);
                        canvas.drawRect(x,base-ph*Math.max(0,Math.min(1,(spectrum.db[ch][b]+90)/90)),Math.max(x+1,x2-d),base,paint);
                        float yy=base-ph*Math.max(0,Math.min(1,(peaks.values[ch][b]+90)/90));canvas.drawLine(x,yy,x2-d,yy,paint);
                    }
                    paint.setColor(palette.text);
                    for(int hz:new int[]{100,1000,10000})if(hz>frame.rate/(double)spectrum.size&&hz<frame.rate/2){float x=left+(float)(Math.log(hz*spectrum.size/(double)frame.rate)/logMax)*(right-left);canvas.drawText(hz>=1000?hz/1000+"k":Integer.toString(hz),x,base+13*d,paint);}
                }
                paint.setColor(palette.muted);canvas.drawText("Hz",right-15*d,base+13*d,paint);
            }
            if(!analyzer)ScopeTrace.lane(canvas,paint,frame,ch,settings.gain,pad+28*d,w-28*d,mid,amp,d,extrema);
        }
        if(fft){float base=getHeight()-pad-25*d,bw=w/ScopeSpectrum.BANDS;
            for(int ch=0;ch<frame.channels;ch++){paint.setColor(ch==0?0xff70edcc:0xffffca76);for(int b=0;b<ScopeSpectrum.BANDS;b++){float x=pad+b*bw+ch*bw/2;canvas.drawRect(x,base-45*d*Math.max(0,Math.min(1,(spectrum.db[ch][b]+90)/90)),x+bw/2-1,base,paint);}}
            paint.setColor(palette.muted);paint.setTextSize(11*d);canvas.drawText("0 — "+frame.rate/2+" Hz · Hann 1024 · dBFS",pad,base+13*d,paint);
        }
        paint.setTextSize(12*d);paint.setColor(palette.text);
        String status=frozen?getContext().getString(R.string.hb_scope_frozen,(System.nanoTime()-frozenAt)/1_000_000_000L):frame.count>0?getContext().getString(hub.source()==AudioSignalHub.Source.HOMEBOARD?R.string.hb_scope_homeboard:R.string.hb_scope_system):getContext().getString(reducedMotion?R.string.hb_scope_reduced:hub.status()==R.string.hb_scope_live?R.string.hb_scope_quiet:hub.status());
        canvas.drawText(status,pad,getHeight()-pad,paint);canvas.restore();
    }
}
