package com.gathin.tvhome;

import android.content.Context;
import android.widget.*;
import android.view.*;
import android.os.*;

/** Measured card: omit controls before reducing target size. */
final class PodcastWidgetView extends LinearLayout {
    private final TextView title;private final Button toggle;private PodcastConnection connection;
    PodcastWidgetView(Context c,PaletteColors palette,int opacity,Runnable expand){super(c);setOrientation(VERTICAL);int pad=dp(10);setPadding(pad,pad,pad,pad);
        UiBackgroundDrawable bg=new UiBackgroundDrawable(palette.surface);bg.setFillOpacity(opacity);bg.setCornerRadius(pad);setBackground(bg);
        title=new TextView(c);title.setTextColor(palette.text);title.setTextSize(18);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setText(R.string.hb_pc_title);title.setOnClickListener(v->expand.run());title.setFocusable(true);title.setMinHeight(dp(48));addView(title,new LayoutParams(-1,0,1));
        toggle=new Button(c);toggle.setMinHeight(dp(48));toggle.setOnClickListener(v->{var p=connection==null?null:connection.player;if(p==null||p.getCurrentMediaItem()==null){expand.run();return;}PodcastConnection.toggle(p);});addView(toggle,new LayoutParams(-1,dp(48)));}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void update(){var p=connection==null?null:connection.player;title.setText(p!=null&&p.getCurrentMediaItem()!=null?getContext().getString(R.string.hb_pc_title)+" · "+p.getMediaMetadata().title:getContext().getString(R.string.hb_pc_title));toggle.setText(p!=null&&PodcastConnection.wantsPause(p)?R.string.hb_pc_pause:R.string.hb_pc_play);}
    protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);toggle.setVisibility(w>=Math.round(148*getResources().getDisplayMetrics().scaledDensity)&&h>=Math.round(132*getResources().getDisplayMetrics().scaledDensity)?VISIBLE:GONE);}
    protected void onAttachedToWindow(){super.onAttachedToWindow();connection=new PodcastConnection(getContext(),this::update);update();}
    protected void onDetachedFromWindow(){if(connection!=null){connection.close();connection=null;}super.onDetachedFromWindow();}
}
