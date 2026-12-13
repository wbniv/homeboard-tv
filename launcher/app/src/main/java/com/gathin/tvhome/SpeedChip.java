package com.gathin.tvhome;

import android.graphics.*;
import android.view.*;
import android.widget.*;

/**
 * The transport row's speed control on a TV: a "Speed" label, the value and five notches with the current one lit.
 * OK steps to the next speed and wraps, as the old speed button did; no slider or menu, so Left and Right keep
 * moving focus along the row. While focused, {@code caption} says what the next press gives ("OK → 1.25×").
 */
final class SpeedChip extends LinearLayout {
    private final WidgetExpansion h;private final TextView value,caption;private final View notches;private float speed=1;
    SpeedChip(WidgetExpansion h,TextView caption,Runnable step){
        super(h.activity);this.h=h;this.caption=caption;setOrientation(VERTICAL);setGravity(Gravity.CENTER);
        setFocusable(true);setClickable(true);setBackground(h.background(false));setPadding(h.dp(6),h.dp(4),h.dp(6),h.dp(6));
        TextView label=h.text(h.activity.getString(R.string.hb_pc_speed_label),12);label.setTextColor(h.palette.muted);label.setGravity(Gravity.CENTER);addView(label,new LayoutParams(-2,-2));
        value=h.text("",20);value.setTypeface(null,Typeface.BOLD);value.setGravity(Gravity.CENTER);addView(value,new LayoutParams(-2,-2));
        notches=new View(h.activity){private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas){float d=getResources().getDisplayMetrics().density,r=3*d,gap=10*d,start=getWidth()/2f-gap*(PodcastTimeline.SPEEDS.length-1)/2f;int lit=PodcastTimeline.notch(speed);
                for(int i=0;i<PodcastTimeline.SPEEDS.length;i++){paint.setColor(i==lit?EpisodeTimelineStrip.BLUE:h.palette.edge);canvas.drawCircle(start+gap*i,getHeight()/2f,i==lit?r*1.2f:r,paint);}}};
        notches.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);addView(notches,new LayoutParams(-1,h.dp(10)));
        setOnClickListener(v->step.run());
        setOnFocusChangeListener((v,focused)->{setBackground(h.background(focused));caption();});
        speed(1);
    }
    float speed(){return speed;}
    void speed(float value){
        String text=h.activity.getString(R.string.hb_pc_speed_value,PodcastTimeline.speedLabel(value));
        if(value!=speed||!text.contentEquals(this.value.getText())){speed=value;this.value.setText(text);notches.invalidate();
            setContentDescription(h.activity.getString(R.string.hb_pc_speed_description,PodcastTimeline.speedLabel(value),PodcastTimeline.speedLabel(PodcastTimeline.nextSpeed(value))));caption();}
    }
    private void caption(){
        String next=h.activity.getString(R.string.hb_pc_speed_next,PodcastTimeline.speedLabel(PodcastTimeline.nextSpeed(speed)));
        if(!next.contentEquals(caption.getText()))caption.setText(next);caption.setVisibility(hasFocus()?VISIBLE:INVISIBLE);
    }
}
