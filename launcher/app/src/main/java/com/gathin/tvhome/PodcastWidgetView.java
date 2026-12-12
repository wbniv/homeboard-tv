package com.gathin.tvhome;

import android.content.Context;
import android.widget.*;
import android.view.*;
import android.os.*;
import androidx.media3.common.Player;

/** Disclose detail by measured space; never shrink transport targets to make it fit. */
final class PodcastWidgetView extends LinearLayout {
    private final TextView title,time,description,next;private final Button toggle,back,forward;
    private final int iconColor;private boolean showingPause;private final LinearLayout controls;private final ProgressBar progress;private PodcastConnection connection;private PodcastStore store;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
    PodcastWidgetView(Context c,PaletteColors palette,int opacity,Runnable expand){super(c);iconColor=palette.text;setOrientation(VERTICAL);int pad=dp(10);setPadding(pad,pad,pad,pad);
        UiBackgroundDrawable bg=new UiBackgroundDrawable(palette.surface);bg.setFillOpacity(opacity);bg.setCornerRadius(pad);setBackground(bg);
        title=text(palette,18,2);title.setText(R.string.hb_pc_title);title.setOnClickListener(v->expand.run());title.setFocusable(true);addView(title,new LayoutParams(-1,0,1));
        controls=new LinearLayout(c);controls.setOrientation(HORIZONTAL);controls.setGravity(Gravity.CENTER_VERTICAL);addView(controls,new LayoutParams(-1,dp(48)));
        back=button(R.string.hb_pc_back15,()->seek(-15000));icon(back,PodcastIcon.Kind.BACK,R.string.hb_pc_back15);controls.addView(back,new LayoutParams(dp(52),-1));
        toggle=button(R.string.hb_pc_play,()->{var p=connection==null?null:connection.player;if(p==null||p.getCurrentMediaItem()==null){expand.run();return;}PodcastConnection.toggle(p);});icon(toggle,PodcastIcon.Kind.PLAY,R.string.hb_pc_play);controls.addView(toggle,new LayoutParams(dp(52),-1));
        forward=button(R.string.hb_pc_forward30,()->seek(30000));icon(forward,PodcastIcon.Kind.FORWARD,R.string.hb_pc_forward30);controls.addView(forward,new LayoutParams(dp(52),-1));
        time=text(palette,14,1);addView(time,new LayoutParams(-1,dp(28)));
        progress=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);progress.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);addView(progress,new LayoutParams(-1,dp(8)));
        description=text(palette,16,3);addView(description,new LayoutParams(-1,dp(72)));
        next=text(palette,14,2);addView(next,new LayoutParams(-1,dp(48)));
    }
    private TextView text(PaletteColors p,int size,int lines){TextView t=new TextView(getContext());t.setTextColor(p.text);t.setTextSize(size);t.setMaxLines(lines);t.setEllipsize(android.text.TextUtils.TruncateAt.END);return t;}
    private Button button(int label,Runnable action){Button b=new Button(getContext());b.setText(label);b.setTextSize(14);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(4),0,dp(4),0);b.setMaxLines(2);b.setOnClickListener(v->action.run());return b;}
    private void icon(Button b,PodcastIcon.Kind kind,int label){int size=dp(32);PodcastIcon drawable=new PodcastIcon(kind,iconColor,size);b.setText("");b.setCompoundDrawables(null,null,null,null);b.setForeground(drawable);b.setForegroundGravity(Gravity.CENTER);b.setGravity(Gravity.CENTER);b.setContentDescription(getContext().getString(label));}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void seek(long delta){if(connection!=null&&connection.player!=null&&connection.player.getCurrentMediaItem()!=null)PodcastConnection.seek(connection.player,delta);}
    private static void text(TextView v,CharSequence s){if(!android.text.TextUtils.equals(v.getText(),s))v.setText(s);}
    private long attachedAt;
    private void update(){var p=connection==null?null:connection.player;
        // A card rebuilt a moment ago has no player yet: it keeps what the last card showed rather than flashing the empty library view until the player answers.
        if(p==null&&haveShown&&android.os.SystemClock.elapsedRealtime()-attachedAt<2500)return;
        boolean has=p!=null&&p.getCurrentMediaItem()!=null;
        String heading=getContext().getString(R.string.hb_pc_title);if(has){String show=store==null?"":store.showTitle(p.getCurrentMediaItem().mediaId);heading=(show.isEmpty()?heading:show)+" · "+p.getMediaMetadata().title;}
        text(title,heading);boolean pause=has&&PodcastConnection.wantsPause(p);if(pause!=showingPause){showingPause=pause;icon(toggle,pause?PodcastIcon.Kind.PAUSE:PodcastIcon.Kind.PLAY,pause?R.string.hb_pc_pause:R.string.hb_pc_play);}
        back.setEnabled(has);forward.setEnabled(has);
        String state=getContext().getString(!has?R.string.hb_pc_library:p.getPlayerError()!=null?R.string.hb_pc_error:p.getPlaybackState()==Player.STATE_BUFFERING?R.string.hb_pc_buffering:p.isPlaying()?R.string.hb_pc_playing:R.string.hb_pc_paused);
        text(time,state+(has?" · "+PodcastExpanded.clock(p.getCurrentPosition())+" / "+(p.getDuration()>0?PodcastExpanded.clock(p.getDuration()):"—"):""));time.setContentDescription(time.getText());
        progress.setProgress(has&&p.getDuration()>0?(int)Math.min(1000,p.getCurrentPosition()*1000/p.getDuration()):0);
        PodcastFeed.Episode episode=has&&store!=null?store.episode(p.getCurrentMediaItem().mediaId):null;
        text(description,episode==null?getContext().getString(R.string.hb_pc_card_hint):android.text.Html.fromHtml(episode.description(),0).toString());
        var queued=store==null?java.util.List.<String>of():store.queue();PodcastFeed.Episode upcoming=queued.isEmpty()?null:store.episode(queued.get(0));
        text(next,getContext().getString(R.string.hb_pc_queue)+" · "+(upcoming==null?getContext().getString(R.string.hb_pc_queue_empty):upcoming.title()));
        shown[0]=title.getText().toString();shown[1]=time.getText().toString();shown[2]=description.getText().toString();shown[3]=next.getText().toString();
        shownProgress=progress.getProgress();shownHas=has;shownPause=pause;haveShown=true;
    }
    /** What the last card showed. A card that is rebuilt (the Home screen is redrawn after a change from a phone) starts from this, not blank, until its player connection answers. */
    private static final String[] shown=new String[4];private static int shownProgress;private static boolean shownHas,shownPause,haveShown;
    private void showLast(){
        if(!haveShown)return;
        text(title,shown[0]);text(time,shown[1]);text(description,shown[2]);text(next,shown[3]);progress.setProgress(shownProgress);back.setEnabled(shownHas);forward.setEnabled(shownHas);
        if(shownPause!=showingPause){showingPause=shownPause;icon(toggle,shownPause?PodcastIcon.Kind.PAUSE:PodcastIcon.Kind.PLAY,shownPause?R.string.hb_pc_pause:R.string.hb_pc_play);}
    }
    protected void onMeasure(int widthSpec,int heightSpec){
        float scale=Math.max(1,getResources().getConfiguration().fontScale);int width=MeasureSpec.getSize(widthSpec),height=MeasureSpec.getSize(heightSpec);
        int target=Math.round(dp(48)*scale),usable=height-getPaddingTop()-getPaddingBottom();
        boolean transport=width>=dp(148)*scale&&usable>=target*2;
        controls.setVisibility(transport?VISIBLE:GONE);controls.getLayoutParams().height=target;
        boolean seeks=transport&&width-getPaddingLeft()-getPaddingRight()>=dp(320)*scale;back.setVisibility(seeks?VISIBLE:GONE);forward.setVisibility(seeks?VISIBLE:GONE);
        int remaining=usable-target-(transport?target:0);
        boolean timing=transport&&remaining>=dp(42)*scale;time.setVisibility(timing?VISIBLE:GONE);progress.setVisibility(timing?VISIBLE:GONE);time.getLayoutParams().height=Math.round(dp(30)*scale);if(timing)remaining-=Math.round(dp(42)*scale);
        boolean notes=timing&&remaining>=dp(76)*scale;description.setVisibility(notes?VISIBLE:GONE);description.getLayoutParams().height=Math.round(dp(76)*scale);if(notes)remaining-=Math.round(dp(76)*scale);
        next.setVisibility(notes&&remaining>=dp(50)*scale?VISIBLE:GONE);next.getLayoutParams().height=Math.round(dp(50)*scale);
        super.onMeasure(widthSpec,heightSpec);
    }
    protected void onAttachedToWindow(){super.onAttachedToWindow();attachedAt=android.os.SystemClock.elapsedRealtime();showLast();store=new PodcastStore(getContext());connection=new PodcastConnection(getContext(),this::update);handler.post(tick);}
    protected void onDetachedFromWindow(){handler.removeCallbacksAndMessages(null);if(connection!=null){connection.close();connection=null;}if(store!=null){store.close();store=null;}super.onDetachedFromWindow();}
}
