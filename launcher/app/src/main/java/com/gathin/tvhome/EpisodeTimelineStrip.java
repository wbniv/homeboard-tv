package com.gathin.tvhome;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.*;

/**
 * The Podcasts full screen's overview of episodes in time (Variant B): one tick per episode on a day axis, blue when
 * new, hollow when played, teal while playing, with a white outline on the focused episode and day labels under it.
 * As a date picker (plan item 8) it highlights one day with its episode count, and arrows at the ends say the axis
 * scrolls by a week; the caller moves the day on Left and Right. During a search (item 10) the axis spans the whole
 * feed and only matches keep a bright tick.
 */
final class EpisodeTimelineStrip extends View {
    static final int BLUE=0xff6ea8fe,TEAL=0xff70edcc;
    record Tick(String id,float x,PodcastTimeline.State state,boolean dim){
        Tick(String id,float x,PodcastTimeline.State state){this(id,x,state,false);}
    }
    private final PaletteColors palette;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final UiBackgroundDrawable fill;
    private List<Tick> ticks=List.of();private String[] labels=new String[0];private String focused,pickLabel;
    private boolean olderArrow,newerArrow;private int picked=-1;
    EpisodeTimelineStrip(Context c,PaletteColors palette){
        super(c);this.palette=palette;setFocusable(false);
        fill=new UiBackgroundDrawable(palette.raised);fill.setCornerRadius(dp(10));fill.setStroke(Math.round(dp(1)),palette.edge);setBackground(fill);
        setContentDescription(c.getString(R.string.hb_pc_strip_description));
    }
    private float dp(float n){return n*getResources().getDisplayMetrics().density;}
    /** The ticks, one label per equal column, and which ends show a "scrolls by a week" arrow. */
    void set(List<Tick> ticks,String[] labels,boolean olderArrow,boolean newerArrow){this.ticks=List.copyOf(ticks);this.labels=labels.clone();this.olderArrow=olderArrow;this.newerArrow=newerArrow;invalidate();}
    void set(List<Tick> ticks,String[] labels){set(ticks,labels,false,false);}
    /** Highlights one column with a label such as "Dec 8 · 1 episode"; -1 for none. */
    void pick(int column,String label){if(column!=picked||!Objects.equals(label,pickLabel)){picked=column;pickLabel=label;if(label!=null&&isFocused())setContentDescription(label);invalidate();}}
    void focus(String id){if(!Objects.equals(id,focused)){focused=id;invalidate();}}
    List<Tick> ticks(){return ticks;}
    String focused(){return focused;}
    int picked(){return picked;}
    String pickLabel(){return pickLabel;}
    boolean olderArrow(){return olderArrow;}
    boolean newerArrow(){return newerArrow;}
    @Override protected void onFocusChanged(boolean gained,int direction,Rect previous){
        super.onFocusChanged(gained,direction,previous);fill.setStroke(Math.round(dp(gained?2:1)),gained?palette.text:palette.edge);
        setContentDescription(gained&&pickLabel!=null?pickLabel:getContext().getString(isFocusable()?R.string.hb_pc_strip_pick_description:R.string.hb_pc_strip_description));invalidate();
    }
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
        super.onDraw(canvas);
        float arrow=dp(18),left=dp(14)+(olderArrow||newerArrow?arrow:0),w=getWidth()-2*left;if(w<=0)return;
        float textSize=dp(12)*getResources().getConfiguration().fontScale,top=dp(18),labelY=getHeight()-dp(8),axisY=top+(getHeight()-top-textSize-dp(10))/2f,tickW=dp(7),tickH=dp(24);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(palette.edge);canvas.drawLine(left,axisY,left+w,axisY,paint);
        if(picked>=0&&labels.length>0){
            RectF band=new RectF(left+w*picked/labels.length,axisY-tickH/2-dp(4),left+w*(picked+1)/labels.length,axisY+tickH/2+dp(4));
            paint.setStyle(Paint.Style.FILL);paint.setColor(0x336ea8fe);canvas.drawRoundRect(band,dp(4),dp(4),paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.5f));paint.setColor(BLUE);canvas.drawRoundRect(band,dp(4),dp(4),paint);
            if(pickLabel!=null){paint.setStyle(Paint.Style.FILL);paint.setTextSize(textSize*.95f);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextAlign(Paint.Align.LEFT);
                float tw=paint.measureText(pickLabel),x=Math.max(dp(4),Math.min(band.left,getWidth()-tw-dp(12)));
                paint.setColor(BLUE);canvas.drawRoundRect(x,dp(2),x+tw+dp(8),dp(2)+textSize+dp(4),dp(3),dp(3),paint);paint.setColor(0xff101a23);canvas.drawText(pickLabel,x+dp(4),dp(2)+textSize,paint);paint.setTypeface(Typeface.DEFAULT);}
        }
        paint.setStyle(Paint.Style.FILL);paint.setColor(palette.muted);paint.setTextSize(textSize);paint.setTextAlign(Paint.Align.CENTER);
        for(int i=0;i<labels.length;i++)canvas.drawText(labels[i],left+w*(i+.5f)/labels.length,labelY,paint);
        if(olderArrow)triangle(canvas,dp(14)+arrow*.35f,axisY,-1);
        if(newerArrow)triangle(canvas,getWidth()-dp(14)-arrow*.35f,axisY,1);
        List<Tick> sorted=new ArrayList<>(ticks);sorted.sort(Comparator.comparingDouble(Tick::x));
        float previous=-Float.MAX_VALUE;RectF r=new RectF();
        for(Tick t:sorted){
            if(t.dim()){float x=left+w*t.x();paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.5f));paint.setColor(palette.edge);canvas.drawLine(x,axisY-tickH/4,x,axisY+tickH/4,paint);continue;}
            // Episodes hours apart would overlap: each tick keeps at least its own width from the one before.
            float cx=Math.max(left+tickW/2,left+w*t.x());if(cx<previous+tickW+dp(3))cx=previous+tickW+dp(3);previous=cx;
            r.set(cx-tickW/2,axisY-tickH/2,cx+tickW/2,axisY+tickH/2);
            style(paint,t.state(),palette);paint.setStrokeWidth(dp(2));canvas.drawRoundRect(r,dp(2),dp(2),paint);
            if(t.id().equals(focused)){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setColor(palette.text);r.inset(-dp(3),-dp(3));canvas.drawRoundRect(r,dp(3),dp(3),paint);}
        }
    }
    private void triangle(Canvas canvas,float cx,float cy,int direction){
        float s=dp(5);Path p=new Path();p.moveTo(cx+direction*s,cy);p.lineTo(cx-direction*s,cy-s);p.lineTo(cx-direction*s,cy+s);p.close();
        paint.setStyle(Paint.Style.FILL);paint.setColor(palette.text);canvas.drawPath(p,paint);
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
