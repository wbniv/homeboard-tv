package com.gathin.tvhome;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.*;

/**
 * The Podcasts full screen's overview of the last 7 days (Variant B): one tick per episode on a day axis, blue when
 * new, hollow when played, teal while playing, with a white outline on the focused episode and day labels under it.
 * Not focusable: the episode rows below it carry the focus, and the strip follows them.
 */
final class EpisodeTimelineStrip extends View {
    static final int BLUE=0xff6ea8fe,TEAL=0xff70edcc;
    record Tick(String id,float x,PodcastTimeline.State state){}
    private final PaletteColors palette;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<Tick> ticks=List.of();private String[] labels=new String[0];private String focused;
    EpisodeTimelineStrip(Context c,PaletteColors palette){
        super(c);this.palette=palette;setFocusable(false);
        UiBackgroundDrawable bg=new UiBackgroundDrawable(palette.raised);bg.setCornerRadius(dp(10));setBackground(bg);
        setContentDescription(c.getString(R.string.hb_pc_strip_description));
    }
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    void set(List<Tick> ticks,String[] labels){this.ticks=List.copyOf(ticks);this.labels=labels.clone();invalidate();}
    void focus(String id){if(!Objects.equals(id,focused)){focused=id;invalidate();}}
    List<Tick> ticks(){return ticks;}
    String focused(){return focused;}
    /** Shared with the rail dots so a row and its tick always match. */
    static void style(Paint paint,PodcastTimeline.State state,PaletteColors palette){
        switch(state){
            case PLAYING->{paint.setStyle(Paint.Style.FILL);paint.setColor(TEAL);}
            case PLAYED->{paint.setStyle(Paint.Style.STROKE);paint.setColor(palette.muted);}
            case STARTED->{paint.setStyle(Paint.Style.STROKE);paint.setColor(BLUE);}
            default->{paint.setStyle(Paint.Style.FILL);paint.setColor(BLUE);}
        }
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);float pad=dp(14),w=getWidth()-2*pad;if(w<=0)return;
        float textSize=dp(12)*getResources().getConfiguration().fontScale,labelY=getHeight()-dp(8),axisY=(getHeight()-textSize-dp(10))/2f+dp(4),tickW=dp(7),tickH=dp(26);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(palette.edge);canvas.drawLine(pad,axisY,pad+w,axisY,paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(palette.muted);paint.setTextSize(textSize);paint.setTextAlign(Paint.Align.CENTER);
        for(int i=0;i<labels.length;i++)canvas.drawText(labels[i],pad+w*(i+.5f)/labels.length,labelY,paint);
        List<Tick> sorted=new ArrayList<>(ticks);sorted.sort(Comparator.comparingDouble(Tick::x));
        float previous=-Float.MAX_VALUE;RectF r=new RectF();
        for(Tick t:sorted){
            // Episodes hours apart would overlap: each tick keeps at least its own width from the one before.
            float cx=Math.max(pad+tickW/2,pad+w*t.x());if(cx<previous+tickW+dp(3))cx=previous+tickW+dp(3);previous=cx;
            r.set(cx-tickW/2,axisY-tickH/2,cx+tickW/2,axisY+tickH/2);
            style(paint,t.state(),palette);paint.setStrokeWidth(dp(2));canvas.drawRoundRect(r,dp(2),dp(2),paint);
            if(t.id().equals(focused)){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setColor(palette.text);r.inset(-dp(3),-dp(3));canvas.drawRoundRect(r,dp(3),dp(3),paint);}
        }
    }

    /** One row's slice of the vertical rail: the line through it and a dot coloured like the row's tick. */
    static final class Rail extends View {
        private final PaletteColors palette;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final PodcastTimeline.State state;
        Rail(Context c,PaletteColors palette,PodcastTimeline.State state){super(c);this.palette=palette;this.state=state;setFocusable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas canvas){
            float d=getResources().getDisplayMetrics().density,cx=getWidth()/2f,cy=getHeight()/2f;
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*d);paint.setColor(palette.edge);canvas.drawLine(cx,0,cx,getHeight(),paint);
            if(state==null)return;
            paint.setStyle(Paint.Style.FILL);paint.setColor(palette.surface);canvas.drawCircle(cx,cy,7*d,paint);
            style(paint,state,palette);paint.setStrokeWidth(2*d);canvas.drawCircle(cx,cy,state==PodcastTimeline.State.PLAYING?7*d:6*d,paint);
        }
    }
}
