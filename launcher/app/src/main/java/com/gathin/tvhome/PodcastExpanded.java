package com.gathin.tvhome;

import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import java.util.concurrent.*;

/**
 * Native subscription and listening controls, with the shared visible dashboard exit. On a TV the page is two columns
 * (docs/plans/2026-12-13-podcast-oscilloscope.md): now playing with a mono scope on the left, show chips and episodes
 * on the right, either on a timeline (Variant B) or as plain rows (Variant A, {@link PodcastTimeline#TIMELINE} false).
 * Phones and tablets keep their own layout and mini player.
 */
final class PodcastExpanded implements WidgetExpansion.Content {
    private final WidgetExpansion h;private final LinearLayout root,transport;private LinearLayout library,episodes,queue,results;
    private Button playPause,speedButton;private final TextView status,now;private EditText address,query;private final PodcastStore store;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private PodcastConnection connection;private String selected="",message="";private PodcastFeed.Feed preview;private boolean closed,busy;
    private View optionsAnchor;private LinearLayout setup,libraryPanels,searchPane,feedPane;private ScrollView browseScroll,showScroll,episodeScroll;private boolean restoringScroll;private String screen="library";private int episodeOffset;
    private final boolean reducedMotion;
    /** TV layout only: the now-playing card, the speed chip, the strip and the rows that follow focus. */
    private TextView nowShow,elapsed,remaining,updated,speedCaption;private ProgressBar progress;private ScopeWidgetView scope;private SpeedChip speedChip;private EpisodeTimelineStrip strip;private ScrollView setupScroll;
    private record TvRow(String id,LinearLayout box,View open,View actions,Button action,TextView position,long saved,long day){}
    /** Finding earlier episodes (plan items 8 to 10): the search box, the strip's picked day, the axis and how far back the list reaches. UNDATED means the default (today, the last 7 days). */
    private EditText find;private TextView episodesTitle,matches,findHelp;private Button clearFind;
    private long axisEnd=PodcastTimeline.UNDATED,pickedDay=PodcastTimeline.UNDATED,listFrom=PodcastTimeline.UNDATED,shownAxisEnd,shownFrom,pendingDay=PodcastTimeline.UNDATED;private long[] episodeDays=new long[0];
    private final java.util.List<TvRow> tvRows=new java.util.ArrayList<>();
    private String renderedPlaying="",nowShowId="",nowShowTitle="";private boolean renderedPause,openedFocus;private long fetchedAt;
    private boolean touch(){return !TouchUi.television(h.activity);}
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
    PodcastExpanded(WidgetExpansion h,Bundle saved,boolean reducedMotion){this.h=h;this.reducedMotion=reducedMotion;store=new PodcastStore(h.activity);store.seed();selected=store.selection(h.widgetKey,saved.getString("show",""));
        root=h.column();root.setFocusableInTouchMode(true);root.requestFocus();status=h.text("",16);now=h.text("",18);now.setMaxLines(3);transport=h.column();
        screen=saved.getString("screen","library");try{episodeOffset=saved.getInt("episodeScroll",Integer.parseInt(store.setting("browse-scroll:"+h.widgetKey+":"+selected,"0")));}catch(NumberFormatException invalid){episodeOffset=0;}
        if(touch())buildTouch(saved);else buildTelevision(saved);
        browseScroll.post(()->browseScroll.scrollTo(0,episodeOffset));browseScroll.setOnScrollChangeListener((v,x,y,ox,oy)->{if(screen.equals("library")&&!restoringScroll)episodeOffset=y;});
        connection=new PodcastConnection(h.activity,this::update);render();
        if(!store.shows().isEmpty()){if(selected.isEmpty())selected=store.shows().keySet().iterator().next();render();refreshIfStale();}
    }
    private void buildTouch(Bundle saved){
        root.addView(status);root.addView(now);root.addView(transport);buildTransport();
        LinearLayout tools=h.row();tools.addView(h.button(R.string.hb_touch_add_podcast,()->{screen="add";showScreen();}));tools.addView(h.button(R.string.hb_pc_queue,()->{screen="queue";showScreen();}));tools.addView(h.button(R.string.hb_touch_show_options,this::showOptions));optionsAnchor=tools.getChildAt(2);for(int i=0;i<tools.getChildCount();i++){Button b=(Button)tools.getChildAt(i);b.setMaxLines(2);b.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}root.addView(tools);
        LinearLayout content=h.column();ScrollView scroll=new ScrollView(h.activity);browseScroll=scroll;scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout panels=h.row(),left=h.column(),right=h.column();panels.setGravity(Gravity.TOP);libraryPanels=panels;
        boolean wide=h.activity.getResources().getConfiguration().screenWidthDp>=720*Math.max(1,h.activity.getResources().getConfiguration().fontScale);
        content.addView(panels);if(!wide)panels.setOrientation(LinearLayout.VERTICAL);
        if(wide){showScroll=new ScrollView(h.activity);showScroll.addView(left);episodeScroll=new ScrollView(h.activity);episodeScroll.addView(right);panels.addView(showScroll,new LinearLayout.LayoutParams(0,-1,1));panels.addView(episodeScroll,new LinearLayout.LayoutParams(0,-1,2));browseScroll=episodeScroll;
            scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{int height=b-t;if(height>0&&panels.getLayoutParams().height!=height){panels.getLayoutParams().height=height;panels.requestLayout();}});
        }else{panels.addView(left,new LinearLayout.LayoutParams(-1,-2));panels.addView(right,new LinearLayout.LayoutParams(-1,-2));}
        buildSetup(content,saved);
        library=h.column();left.addView(library);episodes=h.column();right.addView(episodes);queue=h.column();content.addView(queue);
        root.removeView(transport);root.removeView(now);LinearLayout mini=h.row();mini.setPadding(0,h.dp(4),0,h.dp(20));mini.addView(now,new LinearLayout.LayoutParams(0,-2,1));mini.addView(transport,new LinearLayout.LayoutParams(h.dp(132),-2));root.addView(mini);
    }
    /** Add podcast's choices, search and feed address: the same views on every screen size. */
    private void buildSetup(LinearLayout content,Bundle saved){
        setup=h.column();content.addView(setup);LinearLayout choices=h.row();choices.addView(h.button(R.string.hb_touch_discover,()->{screen="discover";showScreen();}));choices.addView(h.button(R.string.hb_touch_feed,()->{screen="feed";showScreen();}));for(int i=0;i<choices.getChildCount();i++)choices.getChildAt(i).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));setup.addView(choices);searchPane=h.column();setup.addView(searchPane);feedPane=h.column();setup.addView(feedPane);
        query=TextEntry.field(h.activity,h.palette,h.activity.getString(R.string.hb_pc_search_hint));query.setTextColor(h.palette.text);query.setSingleLine();query.setHint(R.string.hb_pc_search_hint);query.setContentDescription(h.activity.getString(R.string.hb_pc_search_hint));query.setText(saved.getString("query",""));query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});searchPane.addView(query);searchPane.addView(h.text(h.activity.getString(R.string.hb_pc_search_provider),14));searchPane.addView(h.button(R.string.hb_pc_search,this::search));results=h.column();searchPane.addView(results);
        address=TextEntry.field(h.activity,h.palette,h.activity.getString(R.string.hb_pc_address));address.setTextColor(h.palette.text);address.setSingleLine();address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setHint(R.string.hb_pc_address);address.setContentDescription(h.activity.getString(R.string.hb_pc_address));address.setText(saved.getString("address",""));address.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2048)});feedPane.addView(address);
        feedPane.addView(h.button(R.string.hb_pc_preview,()->{previewError=null;fetch(address.getText().toString(),true);}));
        setup.addView(h.button(R.string.hb_touch_library_back,()->{preview=null;screen="library";render();}));
    }
    /**
     * TV: the title row holds the rarely used buttons; below it, the now-playing card (show, episode, scope, progress,
     * transport) on the left and the show chips, episode header, strip and rows on the right.
     */
    private void buildTelevision(Bundle saved){
        LinearLayout tools=h.row();status.setTextColor(h.palette.muted);status.setSingleLine();status.setEllipsize(android.text.TextUtils.TruncateAt.END);updated=h.text("",14);updated.setTextColor(h.palette.muted);LinearLayout notes=h.column();notes.addView(status);notes.addView(updated);tools.addView(notes,new LinearLayout.LayoutParams(0,-2,1));
        Button add=h.button(R.string.hb_touch_add_podcast,()->{screen="add";showScreen();}),upNext=h.button(R.string.hb_pc_queue,()->{screen="queue";showScreen();}),options=h.button(R.string.hb_touch_show_options,this::showOptions);optionsAnchor=options;
        for(Button b:new Button[]{add,upNext,options}){b.setSingleLine();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.leftMargin=h.dp(10);tools.addView(b,lp);}
        root.addView(tools,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout body=h.row();body.setGravity(Gravity.TOP);body.setBaselineAligned(false);LinearLayout.LayoutParams bodyLp=new LinearLayout.LayoutParams(-1,0,1);bodyLp.topMargin=h.dp(8);root.addView(body,bodyLp);
        LinearLayout card=h.column();card.setPadding(h.dp(18),h.dp(12),h.dp(18),h.dp(12));card.setBackground(h.background(false));LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(0,-1,2);cardLp.rightMargin=h.dp(16);body.addView(card,cardLp);
        nowShow=h.text("",15);nowShow.setTextColor(h.palette.muted);nowShow.setSingleLine();nowShow.setEllipsize(android.text.TextUtils.TruncateAt.END);card.addView(nowShow);
        now.setTextSize(22);now.setTypeface(null,android.graphics.Typeface.BOLD);now.setMaxLines(2);now.setEllipsize(android.text.TextUtils.TruncateAt.END);card.addView(now);
        scope=new ScopeWidgetView(h.activity,h.palette,reducedMotion,new ScopeSettings());UiBackgroundDrawable inset=new UiBackgroundDrawable(h.palette.background);inset.setCornerRadius(h.dp(8));scope.setBackground(inset);
        // About 150 dp: it takes what the card has left, so the transport row never gets pushed off a short screen.
        LinearLayout.LayoutParams scopeLp=new LinearLayout.LayoutParams(-1,h.dp(150),1);scopeLp.topMargin=h.dp(8);card.addView(scope,scopeLp);
        progress=new ProgressBar(h.activity,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);progress.setFocusable(false);progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(EpisodeTimelineStrip.BLUE));progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(h.palette.edge));
        LinearLayout.LayoutParams progressLp=new LinearLayout.LayoutParams(-1,h.dp(6));progressLp.topMargin=h.dp(12);card.addView(progress,progressLp);
        LinearLayout times=h.row();elapsed=h.text("",14);elapsed.setTextColor(h.palette.muted);remaining=h.text("",14);remaining.setTextColor(h.palette.muted);remaining.setGravity(Gravity.END);times.addView(elapsed,new LinearLayout.LayoutParams(0,-2,1));times.addView(remaining,new LinearLayout.LayoutParams(0,-2,1));card.addView(times);
        card.addView(transport,new LinearLayout.LayoutParams(-1,-2));buildTelevisionTransport();
        LinearLayout right=h.column();body.addView(right,new LinearLayout.LayoutParams(0,-1,3));
        libraryPanels=h.column();right.addView(libraryPanels,new LinearLayout.LayoutParams(-1,0,1));
        library=h.column();libraryPanels.addView(library,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout pane=h.column();libraryPanels.addView(pane,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout header=h.row();episodesTitle=h.text(h.activity.getString(PodcastTimeline.TIMELINE?R.string.hb_pc_episodes_week:R.string.hb_pc_episodes),20);episodesTitle.setTypeface(null,android.graphics.Typeface.BOLD);episodesTitle.setSingleLine();episodesTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);header.addView(episodesTitle,new LinearLayout.LayoutParams(0,-2,1));
        if(PodcastTimeline.TIMELINE)header.addView(buildFind(saved),new LinearLayout.LayoutParams(h.dp(300),-2));
        LinearLayout.LayoutParams headerLp=new LinearLayout.LayoutParams(-1,-2);headerLp.topMargin=h.dp(6);pane.addView(header,headerLp);
        if(PodcastTimeline.TIMELINE){strip=new EpisodeTimelineStrip(h.activity,h.palette);strip.setTag("strip");strip.setOnKeyListener(this::stripKey);strip.setOnFocusChangeListener((v,f)->{if(f)startPicking();});pane.addView(strip,new LinearLayout.LayoutParams(-1,h.dp(84)));
            findHelp=h.text(h.activity.getString(R.string.hb_pc_find_help),13);findHelp.setTextColor(h.palette.muted);findHelp.setVisibility(View.GONE);pane.addView(findHelp);}
        episodeScroll=new ScrollView(h.activity);episodes=h.column();episodeScroll.addView(episodes);LinearLayout.LayoutParams listLp=new LinearLayout.LayoutParams(-1,0,1);listLp.topMargin=h.dp(6);pane.addView(episodeScroll,listLp);browseScroll=episodeScroll;
        setupScroll=new ScrollView(h.activity);LinearLayout content=h.column();setupScroll.addView(content);right.addView(setupScroll,new LinearLayout.LayoutParams(-1,0,1));
        buildSetup(content,saved);queue=h.column();content.addView(queue);
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((was,is)->followFocus());
        episodeScroll.getViewTreeObserver().addOnGlobalLayoutListener(this::scrollToPendingDay);
    }
    /** Back 15, pause (the largest, focused on opening), forward 30 and the speed chip, in one row. */
    private void buildTelevisionTransport(){
        Button back=h.button(R.string.hb_pc_back15,()->{if(connection.player!=null)PodcastConnection.seek(connection.player,-15000);});transportIcon(back,PodcastIcon.Kind.BACK,R.string.hb_pc_back15);
        playPause=h.button(R.string.hb_pc_toggle,()->{if(connection.player!=null){PodcastConnection.toggle(connection.player);}});transportIcon(playPause,PodcastIcon.Kind.PLAY,R.string.hb_pc_play);
        Button forward=h.button(R.string.hb_pc_forward30,()->{if(connection.player!=null)PodcastConnection.seek(connection.player,30000);});transportIcon(forward,PodcastIcon.Kind.FORWARD,R.string.hb_pc_forward30);
        speedCaption=h.text("",13);speedCaption.setTextColor(h.palette.muted);speedCaption.setGravity(Gravity.END);speedCaption.setVisibility(View.INVISIBLE);
        speedChip=new SpeedChip(h,speedCaption,this::stepSpeed);speedChip.setId(View.generateViewId());
        LinearLayout row=h.row();View[] controls={back,playPause,forward,speedChip};float[] weights={1,1.6f,1,1};
        for(int i=0;i<controls.length;i++){if(controls[i] instanceof Button b){b.setMinWidth(0);b.setMinimumWidth(0);}LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,h.dp(72),weights[i]);if(i>0)lp.leftMargin=h.dp(10);row.addView(controls[i],lp);}
        LinearLayout.LayoutParams rowLp=new LinearLayout.LayoutParams(-1,-2);rowLp.topMargin=h.dp(10);transport.addView(row,rowLp);transport.addView(speedCaption,new LinearLayout.LayoutParams(-1,-2));
    }
    private void stepSpeed(){if(connection.player!=null){connection.player.setPlaybackSpeed(PodcastTimeline.nextSpeed(connection.player.getPlaybackParameters().speed));update();}}
    /** Fetches the selected feed when it was never fetched or the last fetch is older than 30 minutes. */
    private void refreshIfStale(){if(!selected.isEmpty()&&store.shows().containsKey(selected)&&PodcastTimeline.stale(store.fetched(selected),System.currentTimeMillis()))fetch(selected,false);}
    private void search(){if(busy)return;previewError=null;hideKeyboard();busy=true;message="";update();String text=query.getText().toString();worker.execute(()->{try{var shows=PodcastDirectory.shared().search(text,java.util.Locale.getDefault().getCountry());handler.post(()->{if(closed)return;busy=false;results.removeAllViews();if(shows.isEmpty())results.addView(h.text(h.activity.getString(R.string.hb_pc_no_results),16));for(var show:shows){addSearchResult(show);}update();});}catch(Exception e){handler.post(()->{if(closed)return;busy=false;message=h.activity.getString(R.string.hb_pc_search_error)+" · "+e.getMessage();update();});}});}
    private TextView previewError;
    private View waiting;
    /** Until the player has connected, Play is off: the first episode holds the focus, and update() then moves it to Play. */
    @Override public View firstFocus(){return openedFocus||tvRows.isEmpty()?null:(waiting=tvRows.get(0).open());}
    private void hideKeyboard(){View focus=h.activity.getCurrentFocus();if(focus!=null){android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)h.activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);if(ime!=null)ime.hideSoftInputFromWindow(focus.getWindowToken(),0);if(touch())focus.clearFocus();}}
    private void addSearchResult(PodcastDirectory.Show show){
        LinearLayout card=h.column();card.setPadding(h.dp(12),h.dp(10),h.dp(12),h.dp(10));
        UiBackgroundDrawable bg=new UiBackgroundDrawable(h.palette.surface);bg.setCornerRadius(h.dp(10));card.setBackground(bg);
        LinearLayout.LayoutParams outer=new LinearLayout.LayoutParams(-1,-2);outer.bottomMargin=h.dp(10);results.addView(card,outer);
        LinearLayout row=h.row();boolean wide=h.activity.getResources().getConfiguration().screenWidthDp>=600;row.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);row.setGravity(android.view.Gravity.CENTER_VERTICAL);card.addView(row);
        TextView label=h.text(show.title()+"\n"+show.author(),18);row.addView(label,wide?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
        TextView error=h.text("",14);error.setVisibility(View.GONE);
        Button action=h.button(R.string.hb_pc_preview,()->{if(busy)return;hideKeyboard();if(previewError!=null)previewError.setVisibility(View.GONE);previewError=error;address.setText(show.feed());fetch(show.feed(),true);});
        action.setContentDescription(h.activity.getString(R.string.hb_pc_preview)+" · "+show.title());row.addView(action,new LinearLayout.LayoutParams(-2,-2));card.addView(error);
    }
    private void choose(String url){store.set("browse-scroll:"+h.widgetKey+":"+selected,Integer.toString(episodeOffset));selected=url;store.select(h.widgetKey,url);try{episodeOffset=Integer.parseInt(store.setting("browse-scroll:"+h.widgetKey+":"+selected,"0"));}catch(NumberFormatException invalid){episodeOffset=0;}}
    private void buildTransport(){LinearLayout row=h.row();Button back=h.button(R.string.hb_pc_back15,()->{if(connection.player!=null)PodcastConnection.seek(connection.player,-15000);});transportIcon(back,PodcastIcon.Kind.BACK,R.string.hb_pc_back15);row.addView(back);
        playPause=h.button(R.string.hb_pc_toggle,()->{if(connection.player!=null){PodcastConnection.toggle(connection.player);}});transportIcon(playPause,PodcastIcon.Kind.PLAY,R.string.hb_pc_play);row.addView(playPause);
        Button forward=h.button(R.string.hb_pc_forward30,()->{if(connection.player!=null)PodcastConnection.seek(connection.player,30000);});transportIcon(forward,PodcastIcon.Kind.FORWARD,R.string.hb_pc_forward30);row.addView(forward);for(int i=0;i<row.getChildCount();i++){Button b=(Button)row.getChildAt(i);b.setMinWidth(0);b.setMinimumWidth(0);b.setMaxLines(2);b.setLayoutParams(new LinearLayout.LayoutParams(0,h.dp(64),1));}transport.addView(row);
        if(touch()){row.removeAllViews();row.addView(playPause,new LinearLayout.LayoutParams(-1,h.dp(56)));}
        speedButton=h.button(R.string.hb_pc_speed,()->{if(connection.player!=null){float speed=connection.player.getPlaybackParameters().speed;connection.player.setPlaybackSpeed(speed>=2?1:speed+.25f);}});if(!touch())transport.addView(speedButton);
    }
    private boolean iconPause;
    /** Touch episode rows by episode id, so the row that is playing can show and act as Pause. */
    private final java.util.Map<String,Button> rowPlay=new java.util.LinkedHashMap<>();private final java.util.Map<String,String> rowTitle=new java.util.HashMap<>();
    /** Test seam: a player to drive the row controls without a bound MediaController. */
    Player rowPlayer;
    private Player rowsPlayer(){return rowPlayer!=null?rowPlayer:connection==null?null:connection.player;}
    private boolean playingNow(String id){var p=rowsPlayer();return p!=null&&p.getCurrentMediaItem()!=null&&p.getCurrentMediaItem().mediaId.equals(id)&&PodcastConnection.wantsPause(p);}
    private void toggleRow(PodcastFeed.Episode e){var p=rowsPlayer();if(p==null)return;if(playingNow(e.id())){p.pause();syncRows();update();return;}play(e);}
    private void syncRows(){for(var row:rowPlay.entrySet()){boolean on=playingNow(row.getKey());Button b=row.getValue();if(!Boolean.valueOf(on).equals(b.getTag())){b.setTag(on);transportIcon(b,on?PodcastIcon.Kind.PAUSE:PodcastIcon.Kind.PLAY,on?R.string.hb_pc_pause:R.string.hb_pc_play);b.setContentDescription(h.activity.getString(on?R.string.hb_pc_pause:R.string.hb_pc_play)+" · "+rowTitle.get(row.getKey()));}}}
    private void transportIcon(Button b,PodcastIcon.Kind kind,int description){int size=h.dp(32);PodcastIcon icon=new PodcastIcon(kind,h.palette.text,size);b.setText("");b.setCompoundDrawables(null,null,null,null);b.setForeground(icon);b.setForegroundGravity(Gravity.CENTER);b.setGravity(Gravity.CENTER);b.setContentDescription(h.activity.getString(description));}
    private void update(){if(closed)return;var p=connection==null?null:connection.player;
        String state=h.activity.getString(R.string.hb_pc_connecting);
        if(p!=null){state=h.activity.getString(p.getPlayerError()!=null?R.string.hb_pc_error:p.getPlaybackState()==Player.STATE_BUFFERING?R.string.hb_pc_buffering:p.isPlaying()?R.string.hb_pc_playing:R.string.hb_pc_paused);
            boolean pausedIcon=PodcastConnection.wantsPause(p);if(pausedIcon!=iconPause){iconPause=pausedIcon;transportIcon(playPause,pausedIcon?PodcastIcon.Kind.PAUSE:PodcastIcon.Kind.PLAY,pausedIcon?R.string.hb_pc_pause:R.string.hb_pc_play);}if(speedButton!=null)setText(speedButton,h.activity.getString(R.string.hb_pc_speed)+" · "+p.getPlaybackParameters().speed+"×");syncRows();
            if(touch()){String title=p.getCurrentMediaItem()==null?"":String.valueOf(p.getMediaMetadata().title);setText(now,title+"\n"+state+" · "+clock(p.getCurrentPosition())+" / "+(p.getDuration()<0?"—":clock(p.getDuration()))+" · "+p.getPlaybackParameters().speed+"×");}
        }else if(touch())setText(now,state);
        setText(status,busy?h.activity.getString(R.string.hb_pc_loading):message);
        for(int i=0;i<transport.getChildCount();i++)enable(transport.getChildAt(i),p!=null&&p.getCurrentMediaItem()!=null);
        if(!touch())updateTelevision(p,state);
    }
    private void updateTelevision(Player p,String state){
        String id=p!=null&&p.getCurrentMediaItem()!=null?p.getCurrentMediaItem().mediaId:"";
        if(!id.equals(nowShowId)){nowShowId=id;nowShowTitle=id.isEmpty()?"":store.showTitle(id);}
        setText(nowShow,nowShowTitle.isEmpty()?state:h.activity.getString(R.string.hb_pc_now_show,nowShowTitle,state));
        setText(now,id.isEmpty()?h.activity.getString(R.string.hb_pc_nothing_playing):String.valueOf(p.getMediaMetadata().title));
        long position=id.isEmpty()?0:Math.max(0,p.getCurrentPosition()),duration=id.isEmpty()?-1:p.getDuration();
        int level=duration>0?(int)Math.min(1000,1000*position/duration):0;if(progress.getProgress()!=level)progress.setProgress(level);
        setText(elapsed,id.isEmpty()?"":clock(position));setText(remaining,duration>0?h.activity.getString(R.string.hb_pc_remaining,clock(duration-position)):"");
        if(p!=null)speedChip.speed(p.getPlaybackParameters().speed);
        setText(updated,updatedText());
        boolean pause=p!=null&&PodcastConnection.wantsPause(p);
        if(p!=null&&screen.equals("library")&&preview==null&&!id.equals(renderedPlaying)){render();return;}
        if(pause!=renderedPause){renderedPause=pause;for(TvRow r:tvRows)setText(r.action(),actionLabel(r.id(),r.saved()));}
        for(TvRow r:tvRows)if(r.position()!=null)setText(r.position(),h.activity.getString(R.string.hb_pc_position,clock(position),duration>0?clock(duration):"—"));
        if(!openedFocus&&p!=null){View f=root.findFocus();if(f==null||f==root||f==waiting){if(playPause.isEnabled())playPause.requestFocus();else if(!tvRows.isEmpty())tvRows.get(0).open().requestFocus();}openedFocus=true;}
    }
    /** "Updated 4 min ago", from the stored fetch time of the selected show. */
    private String updatedText(){
        if(busy)return h.activity.getString(R.string.hb_pc_loading);
        var ago=PodcastTimeline.ago(fetchedAt,System.currentTimeMillis());var r=h.activity.getResources();int n=(int)Math.min(Integer.MAX_VALUE,ago.value());
        return switch(ago.unit()){case NEVER->r.getString(R.string.hb_pc_updated_never);case NOW->r.getString(R.string.hb_pc_updated_now);case MINUTES->r.getQuantityString(R.plurals.hb_pc_updated_minutes,n,n);case HOURS->r.getQuantityString(R.plurals.hb_pc_updated_hours,n,n);case DAYS->r.getQuantityString(R.plurals.hb_pc_updated_days,n,n);};
    }
    private static void setText(TextView view,CharSequence value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private void enable(View v,boolean value){v.setEnabled(value);if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++)enable(g.getChildAt(i),value);}
    static String clock(long ms){return String.format(java.util.Locale.ROOT,"%d:%02d",Math.max(0,ms)/60000,Math.max(0,ms)/1000%60);}
    private void fetch(String url,boolean draft){if(busy)return;hideKeyboard();busy=true;message="";update();worker.execute(()->{try{PodcastFeed.Feed f=PodcastFeed.fetch(url);handler.post(()->{if(closed)return;busy=false;if(draft){preview=f;screen="preview";}else{long at=System.currentTimeMillis();store.fetched(url,at);store.fetched(f.url(),at);if(store.refresh(f)&&selected.equals(url)){selected=f.url();}}render();});}catch(Exception e){handler.post(()->{if(closed)return;busy=false;message=h.activity.getString(R.string.hb_pc_fetch_error)+" · "+e.getMessage();if(draft&&previewError!=null){previewError.setText(message);previewError.setVisibility(View.VISIBLE);message="";}update();});}});}
    private void play(PodcastFeed.Episode e){var p=connection.player;if(p==null)return;
        if(p.getCurrentMediaItem()!=null&&p.getCurrentMediaItem().mediaId.equals(e.id())){if(p.getPlaybackState()==Player.STATE_ENDED)p.seekTo(0);if(p.getPlaybackState()==Player.STATE_IDLE)p.prepare();p.play();return;}
        if(p.getCurrentMediaItem()!=null)store.position(p.getCurrentMediaItem().mediaId,p.getCurrentPosition());
        p.setMediaItem(PodcastService.item(e),store.position(e.id()));p.prepare();p.play();update();}
    private void render(){String focusKey=touch()?null:focusKey();tvRows.clear();
        restoringScroll=true;int offset=episodeOffset;browseScroll.post(()->{if(!closed){if(pendingDay==PodcastTimeline.UNDATED)browseScroll.scrollTo(0,offset);restoringScroll=false;}});library.removeAllViews();episodes.removeAllViews();queue.removeAllViews();rowPlay.clear();rowTitle.clear();showScreen();
        if(preview!=null){screen="preview";showScreen();PodcastFeed.Feed f=preview;library.addView(h.text(f.title()+" · "+f.episodes().size(),20));library.addView(h.text(f.url(),14));for(PodcastFeed.Episode e:f.episodes().subList(0,Math.min(3,f.episodes().size())))library.addView(h.text(e.title(),16));library.addView(h.button(R.string.hb_pc_subscribe,()->{store.subscribe(f);store.fetched(f.url(),System.currentTimeMillis());choose(f.url());preview=null;screen="library";render();}));library.addView(h.button(android.R.string.cancel,()->{preview=null;screen="discover";render();}));update();return;}
        if(touch())library.addView(h.text(h.activity.getString(R.string.hb_pc_library),20));
        if(touch()&&h.activity.getResources().getConfiguration().screenWidthDp<720){Spinner shows=new Spinner(h.activity);var urls=new java.util.ArrayList<>(store.shows().keySet());var titles=new java.util.ArrayList<>(store.shows().values());shows.setAdapter(new ArrayAdapter<>(h.activity,android.R.layout.simple_spinner_dropdown_item,titles));shows.setContentDescription(h.activity.getString(R.string.hb_pc_library));shows.setSelection(Math.max(0,urls.indexOf(selected)));shows.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){String next=urls.get(position);if(!next.equals(selected)){choose(next);render();if(store.episodes(selected).isEmpty())fetch(selected,false);}}});library.addView(shows,new LinearLayout.LayoutParams(-1,h.dp(48)));}
        else if(touch())for(var show:store.shows().entrySet()){Button b=h.button(show.getValue(),()->{choose(show.getKey());render();if(store.episodes(selected).isEmpty())fetch(selected,false);});b.setSelected(show.getKey().equals(selected));library.addView(b);}
        else renderChips();
        if(store.shows().isEmpty())library.addView(h.text(h.activity.getString(R.string.hb_pc_empty),18));
        if(store.shows().containsKey(selected)){
            if(touch()){episodes.addView(h.text(store.shows().get(selected),22));
                for(PodcastFeed.Episode e:store.episodes(selected)){LinearLayout row=h.row();Button episodeTitle=h.button(e.title(),()->h.details(e.title(),android.text.Html.fromHtml(e.description(),0).toString()));episodeTitle.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);row.addView(episodeTitle,new LinearLayout.LayoutParams(0,-2,1));Button play=h.button(R.string.hb_pc_play,()->toggleRow(e));transportIcon(play,PodcastIcon.Kind.PLAY,R.string.hb_pc_play);play.setContentDescription(h.activity.getString(R.string.hb_pc_play)+" · "+e.title());rowPlay.put(e.id(),play);rowTitle.put(e.id(),e.title());row.addView(play,new LinearLayout.LayoutParams(h.dp(56),h.dp(48)));Button more=h.button("⋮",()->{});more.setOnClickListener(v->{PopupMenu menu=new PopupMenu(h.activity,v);menu.getMenu().add(R.string.hb_pc_enqueue).setOnMenuItemClickListener(item->{store.enqueue(e.id());render();return true;});menu.getMenu().add(R.string.hb_pc_details).setOnMenuItemClickListener(item->{h.details(e.title(),android.text.Html.fromHtml(e.description(),0).toString());return true;});menu.show();});more.setContentDescription(h.activity.getString(R.string.hb_touch_widget_actions,e.title()));row.addView(more);episodes.addView(row);}
            }else renderTelevisionEpisodes();
        }else if(!touch()){renderedPlaying=currentId();if(strip!=null)strip.set(java.util.List.of(),stripLabels(PodcastTimeline.epochDay(System.currentTimeMillis(),java.time.ZoneId.systemDefault())));}
        if(!screen.equals("queue"))queue.addView(h.text(h.activity.getString(R.string.hb_pc_queue),20));
        if(!screen.equals("queue"))for(String id:store.queue()){PodcastFeed.Episode e=store.episode(id);if(e!=null){queue.addView(h.text(e.title(),18));queue.addView(h.button(R.string.hb_pc_remove,()->{store.dequeue(id);render();}));}}
        update();
        if(focusKey!=null)restoreFocus(focusKey);
    }
    private void renderChips(){
        HorizontalScrollView scroller=new HorizontalScrollView(h.activity);scroller.setHorizontalScrollBarEnabled(false);LinearLayout chips=h.row();scroller.addView(chips);library.addView(scroller,new LinearLayout.LayoutParams(-1,-2));
        for(var show:store.shows().entrySet()){boolean on=show.getKey().equals(selected);
            Button b=h.button(show.getValue(),()->{choose(show.getKey());pickedDay=axisEnd=listFrom=PodcastTimeline.UNDATED;render();if(store.episodes(selected).isEmpty())fetch(selected,false);else refreshIfStale();});
            b.setSelected(on);b.setSingleLine();b.setTag("show:"+show.getKey());if(on)b.setTypeface(null,android.graphics.Typeface.BOLD);else b.setTextColor(h.palette.muted);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.rightMargin=h.dp(10);chips.addView(b,lp);}
    }
    private String currentId(){var p=rowsPlayer();return p!=null&&p.getCurrentMediaItem()!=null?p.getCurrentMediaItem().mediaId:"";}
    private PodcastTimeline.State stateOf(PodcastFeed.Episode e,java.util.Map<String,PodcastStore.Progress> progress,String current){var saved=progress.get(e.id());return PodcastTimeline.state(saved==null?0:saved.position(),saved!=null&&saved.played(),e.id().equals(current));}
    /** The episode rows on a TV: on a rail grouped by day with gap markers (Variant B), or plain rows (Variant A). */
    private void renderTelevisionEpisodes(){
        var list=store.episodes(selected);var progress=store.progress(selected);String current=currentId();var p=rowsPlayer();
        renderedPlaying=current;renderedPause=p!=null&&PodcastConnection.wantsPause(p);fetchedAt=store.fetched(selected);
        if(strip==null){for(var e:list){var saved=progress.get(e.id());addTvRow(e,stateOf(e,progress,current),saved==null?0:saved.position(),null,false,PodcastTimeline.UNDATED,null);}return;}
        long nowMs=System.currentTimeMillis();java.time.ZoneId zone=java.time.ZoneId.systemDefault();var format=dayFormat();var ticks=new java.util.ArrayList<EpisodeTimelineStrip.Tick>();
        long today=PodcastTimeline.epochDay(nowMs,zone);int week=PodcastTimeline.STRIP_DAYS-1;
        episodeDays=list.stream().filter(e->e.published()>0).mapToLong(e->PodcastTimeline.epochDay(e.published(),zone)).toArray();
        String query=find.getText().toString();
        if(!PodcastTimeline.terms(query).isEmpty()){renderSearch(list,progress,current,query,today,zone,format);return;}
        matches.setVisibility(View.GONE);clearFind.setVisibility(View.GONE);findHelp.setVisibility(View.GONE);strip.setFocusable(true);
        long end=axisEnd==PodcastTimeline.UNDATED?today:Math.min(axisEnd,today),from=Math.min(listFrom==PodcastTimeline.UNDATED?today-week:listFrom,end-week);
        shownAxisEnd=end;shownFrom=from;
        var earlier=PodcastTimeline.earlier(episodeDays,from);var shown=new java.util.ArrayList<PodcastFeed.Episode>();
        for(var e:list)if(e.published()>0?PodcastTimeline.epochDay(e.published(),zone)>=from:earlier==null)shown.add(e);
        for(var day:PodcastTimeline.byDay(shown,PodcastFeed.Episode::published,zone)){
            if(day.quietDaysBefore()>0)addGap(day.quietDaysBefore());
            String label=day.dated()?format.format(java.time.LocalDate.ofEpochDay(day.epochDay())):"";
            for(int i=0;i<day.items().size();i++){var e=day.items().get(i);var saved=progress.get(e.id());addTvRow(e,stateOf(e,progress,current),saved==null?0:saved.position(),i==0?label:"",true,day.epochDay(),null);}
        }
        if(earlier!=null)addEarlier(earlier,format);
        for(var e:list){float x=PodcastTimeline.position(e.published(),end-week,end,zone);if(x>=0)ticks.add(new EpisodeTimelineStrip.Tick(e.id(),x,stateOf(e,progress,current)));}
        long oldest=end;for(long d:episodeDays)oldest=Math.min(oldest,d);
        strip.set(ticks,stripLabels(end),oldest<end-week,end<today);showPick(format);
        setText(episodesTitle,from==today-week?h.activity.getString(R.string.hb_pc_episodes_week):h.activity.getString(R.string.hb_pc_episodes_range,format.format(java.time.LocalDate.ofEpochDay(from)),format.format(java.time.LocalDate.ofEpochDay(today))));
    }
    /** Find episode: every stored episode whose title or written-out date holds each word, the strip zoomed out to the whole feed with only matches bright. */
    private void renderSearch(java.util.List<PodcastFeed.Episode> list,java.util.Map<String,PodcastStore.Progress> progress,String current,String query,long today,java.time.ZoneId zone,java.time.format.DateTimeFormatter format){
        long first=today-(PodcastTimeline.STRIP_DAYS-1);for(long d:episodeDays)first=Math.min(first,d);
        var written=java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL).withLocale(java.util.Locale.getDefault());
        var found=new java.util.ArrayList<PodcastFeed.Episode>();var ticks=new java.util.ArrayList<EpisodeTimelineStrip.Tick>();
        for(var e:list){String date="";if(e.published()>0){var d=java.time.LocalDate.ofEpochDay(PodcastTimeline.epochDay(e.published(),zone));date=written.format(d)+" "+format.format(d);}
            boolean hit=PodcastTimeline.matches(query,e.title(),date);if(hit)found.add(e);
            float x=PodcastTimeline.position(e.published(),first,today,zone);if(x>=0)ticks.add(new EpisodeTimelineStrip.Tick(e.id(),x,stateOf(e,progress,current),!hit));}
        for(var day:PodcastTimeline.byDay(found,PodcastFeed.Episode::published,zone)){
            String label=day.dated()?format.format(java.time.LocalDate.ofEpochDay(day.epochDay())):"";
            for(int i=0;i<day.items().size();i++){var e=day.items().get(i);var saved=progress.get(e.id());addTvRow(e,stateOf(e,progress,current),saved==null?0:saved.position(),i==0?label:"",true,day.epochDay(),PodcastTimeline.highlights(query,e.title()));}
        }
        if(!tvRows.isEmpty())tvRows.get(0).open().setNextFocusUpId(find.getId());
        String[] labels=new String[5];for(int i=0;i<labels.length;i++)labels[i]=format.format(java.time.LocalDate.ofEpochDay(first+(long)Math.floor((today-first+1)*(i+.5)/labels.length)));
        if(strip.isFocused())find.requestFocus();
        strip.setFocusable(false);strip.set(ticks,labels);strip.pick(-1,null);
        setText(episodesTitle,h.activity.getResources().getQuantityString(R.plurals.hb_pc_episodes_all,list.size(),list.size()));
        setText(matches,h.activity.getResources().getQuantityString(R.plurals.hb_pc_matches,found.size(),found.size()));matches.setVisibility(View.VISIBLE);clearFind.setVisibility(View.VISIBLE);findHelp.setVisibility(View.VISIBLE);
    }
    private View buildFind(Bundle saved){
        LinearLayout box=h.row();box.setBackground(h.background(false));box.setPadding(h.dp(6),0,h.dp(4),0);
        find=TextEntry.field(h.activity,h.palette,h.activity.getString(R.string.hb_pc_find));find.setId(View.generateViewId());find.setTextColor(h.palette.text);find.setHintTextColor(h.palette.muted);find.setTextSize(15);find.setSingleLine();find.setBackground(null);
        find.setHint(R.string.hb_pc_find);find.setContentDescription(h.activity.getString(R.string.hb_pc_find));find.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);find.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        find.setText(saved.getString("find",""));find.setOnFocusChangeListener((v,f)->box.setBackground(h.background(f)));
        find.setOnEditorActionListener((v,action,event)->{var ime=(android.view.inputmethod.InputMethodManager)h.activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);if(ime!=null)ime.hideSoftInputFromWindow(find.getWindowToken(),0);if(!tvRows.isEmpty())tvRows.get(0).open().requestFocus();return true;});
        box.addView(find,new LinearLayout.LayoutParams(0,-2,1));
        matches=h.text("",12);matches.setTextColor(h.palette.muted);matches.setSingleLine();matches.setVisibility(View.GONE);box.addView(matches);
        clearFind=h.button(R.string.hb_pc_find_clear,()->{find.setText("");find.requestFocus();});clearFind.setTextSize(12);clearFind.setMinHeight(h.dp(36));clearFind.setSingleLine();clearFind.setVisibility(View.GONE);box.addView(clearFind,new LinearLayout.LayoutParams(-2,h.dp(36)));
        find.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence t,int a,int b,int c){}public void onTextChanged(CharSequence t,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable t){if(!closed&&episodes!=null){pickedDay=PodcastTimeline.UNDATED;render();}}});
        return box;
    }
    /** The Earlier row ends the list: one press adds the previous week that has episodes (plan item 9). */
    private void addEarlier(PodcastTimeline.Window w,java.time.format.DateTimeFormatter format){
        Button b=h.button(h.activity.getResources().getQuantityString(R.plurals.hb_pc_earlier,w.count(),format.format(java.time.LocalDate.ofEpochDay(w.first())),format.format(java.time.LocalDate.ofEpochDay(w.last())),w.count()),()->{
            listFrom=w.first();axisEnd=w.last();pickedDay=PodcastTimeline.UNDATED;render();TvRow row=rowFor(w.last());if(row!=null){row.open().requestFocus();scrollTo(w.last());}});
        b.setTag("earlier");b.setSingleLine();b.setNextFocusLeftId(speedChip.getId());
        LinearLayout line=h.row();line.addView(new View(h.activity),new LinearLayout.LayoutParams(h.dp(100),1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.topMargin=h.dp(6);line.addView(b,lp);
        episodes.addView(line,new LinearLayout.LayoutParams(-1,-2));
    }
    /** The first row on or before a day (rows run newest first), else the last row. */
    private TvRow rowFor(long day){if(tvRows.isEmpty())return null;for(TvRow r:tvRows)if(r.day()<=day)return r;return tvRows.get(tvRows.size()-1);}
    private void startPicking(){if(pickedDay==PodcastTimeline.UNDATED){pickedDay=PodcastTimeline.firstPick(episodeDays,shownAxisEnd);showPick(dayFormat());scrollTo(pickedDay);}}
    private void showPick(java.time.format.DateTimeFormatter format){
        if(pickedDay==PodcastTimeline.UNDATED){strip.pick(-1,null);return;}
        int n=PodcastTimeline.countOn(episodeDays,pickedDay);String day=format.format(java.time.LocalDate.ofEpochDay(pickedDay));long column=pickedDay-(shownAxisEnd-(PodcastTimeline.STRIP_DAYS-1));
        strip.pick(column>=0&&column<PodcastTimeline.STRIP_DAYS?(int)column:-1,n==0?h.activity.getString(R.string.hb_pc_day_none,day):h.activity.getResources().getQuantityString(R.plurals.hb_pc_day_count,n,day,n));
    }
    /** Left and Right move the picked day, scrolling the axis by a week past either end; Down or OK goes to that day's first row. */
    private boolean stripKey(View v,int code,KeyEvent event){
        if(code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_DPAD_RIGHT){if(event.getAction()==KeyEvent.ACTION_DOWN)movePick(code==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);return true;}
        if(code==KeyEvent.KEYCODE_DPAD_DOWN||code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER){if(event.getAction()!=KeyEvent.ACTION_DOWN)return code!=KeyEvent.KEYCODE_DPAD_DOWN;TvRow r=rowFor(pickedDay==PodcastTimeline.UNDATED?shownAxisEnd:pickedDay);if(r==null)return false;r.open().requestFocus();return true;}
        return false;
    }
    private void movePick(int delta){
        long today=PodcastTimeline.epochDay(System.currentTimeMillis(),java.time.ZoneId.systemDefault());
        if(pickedDay==PodcastTimeline.UNDATED)pickedDay=PodcastTimeline.firstPick(episodeDays,shownAxisEnd);
        pickedDay=PodcastTimeline.movePick(pickedDay,delta,episodeDays,today);
        long end=PodcastTimeline.axisEnd(shownAxisEnd,pickedDay,today);
        if(end!=shownAxisEnd||pickedDay<shownFrom){axisEnd=end;listFrom=Math.min(shownFrom,end-(PodcastTimeline.STRIP_DAYS-1));render();}else showPick(dayFormat());
        scrollTo(pickedDay);
    }
    /** The list jumps to a day once it is laid out. */
    private void scrollTo(long day){pendingDay=day;episodeScroll.requestLayout();}
    private void scrollToPendingDay(){
        if(pendingDay==PodcastTimeline.UNDATED||closed)return;TvRow r=rowFor(pendingDay);if(r==null){pendingDay=PodcastTimeline.UNDATED;return;}
        View line=(View)r.box().getParent();if(!line.isLaidOut())return;
        pendingDay=PodcastTimeline.UNDATED;int y=line.getTop();episodeScroll.post(()->{if(!closed)episodeScroll.scrollTo(0,y);});
    }
    private java.time.format.DateTimeFormatter dayFormat(){java.util.Locale locale=java.util.Locale.getDefault();try{return java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale,"MMMd"),locale);}catch(IllegalArgumentException icuOnly){return java.time.format.DateTimeFormatter.ofPattern("d MMM",locale);}}
    private String[] stripLabels(long end){var format=dayFormat();long[] days=new long[PodcastTimeline.STRIP_DAYS];for(int i=0;i<days.length;i++)days[i]=end-(days.length-1)+i;String[] labels=new String[days.length];for(int i=0;i<days.length;i++)labels[i]=format.format(java.time.LocalDate.ofEpochDay(days[i]));return labels;}
    private void addGap(int days){
        LinearLayout line=h.row();line.addView(new View(h.activity),new LinearLayout.LayoutParams(h.dp(76),1));line.addView(new EpisodeTimelineStrip.Rail(h.activity,h.palette,null),new LinearLayout.LayoutParams(h.dp(24),-1));
        TextView text=h.text(h.activity.getResources().getQuantityString(R.plurals.hb_pc_gap,days,days),14);text.setTextColor(h.palette.muted);text.setTypeface(null,android.graphics.Typeface.ITALIC);line.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        episodes.addView(line,new LinearLayout.LayoutParams(-1,-2));
    }
    private String stateText(PodcastTimeline.State state,long saved){return switch(state){case NEW->h.activity.getString(R.string.hb_pc_state_new);case STARTED->h.activity.getString(R.string.hb_pc_state_started,clock(saved));case PLAYING->h.activity.getString(R.string.hb_pc_state_playing);case PLAYED->h.activity.getString(R.string.hb_pc_state_played);};}
    /** Pause on the row that is playing, Resume with the position where there is one, otherwise Play. */
    private String actionLabel(String id,long saved){
        if(playingNow(id))return h.activity.getString(R.string.hb_pc_pause);
        var p=rowsPlayer();long at=p!=null&&p.getCurrentMediaItem()!=null&&p.getCurrentMediaItem().mediaId.equals(id)?p.getCurrentPosition():saved;
        return at>0?h.activity.getString(R.string.hb_pc_row_resume,clock(at)):h.activity.getString(R.string.hb_pc_row_play);
    }
    /** One episode row. OK on the row opens the details; its Play or Resume and Add to queue show while the row has focus. */
    private void addTvRow(PodcastFeed.Episode e,PodcastTimeline.State state,long saved,String day,boolean rail,long epochDay,java.util.List<int[]> marks){
        LinearLayout line=h.row();
        if(rail){TextView label=h.text(day==null?"":day,14);label.setTextColor(h.palette.muted);label.setSingleLine();line.addView(label,new LinearLayout.LayoutParams(h.dp(76),-2));line.addView(new EpisodeTimelineStrip.Rail(h.activity,h.palette,state),new LinearLayout.LayoutParams(h.dp(24),-1));}
        LinearLayout box=h.row();box.setBackground(h.background(false));box.setPadding(h.dp(4),h.dp(2),h.dp(8),h.dp(2));
        LinearLayout open=h.column();open.setFocusable(true);open.setClickable(true);open.setTag("ep:"+e.id());open.setNextFocusLeftId(speedChip.getId());// Left goes to the transport; by geometry alone the show chips above-left would win past the day labels.
        open.setPadding(h.dp(8),h.dp(4),h.dp(6),h.dp(4));
        TextView title=h.text(e.title(),17);if(marks!=null&&!marks.isEmpty()){android.text.SpannableString marked=new android.text.SpannableString(e.title());for(int[] m:marks)marked.setSpan(new android.text.style.BackgroundColorSpan(0x66c9a227),m[0],m[1],android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);title.setText(marked);}title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);if(state==PodcastTimeline.State.PLAYED)title.setTextColor(h.palette.muted);open.addView(title);
        String summary=e.duration()>0?h.activity.getString(R.string.hb_pc_episode_meta,clock(e.duration()),stateText(state,saved)):stateText(state,saved);
        TextView meta=h.text(summary,13);meta.setTextColor(state==PodcastTimeline.State.PLAYING?EpisodeTimelineStrip.TEAL:h.palette.muted);meta.setSingleLine();open.addView(meta);
        open.setContentDescription(h.activity.getString(R.string.hb_pc_episode_meta,e.title(),summary));
        open.setOnClickListener(v->h.details(e.title(),android.text.Html.fromHtml(e.description(),0).toString()));
        box.addView(open,new LinearLayout.LayoutParams(0,-2,1));
        TextView position=null;if(state==PodcastTimeline.State.PLAYING){position=h.text("",15);position.setTextColor(EpisodeTimelineStrip.TEAL);position.setTypeface(null,android.graphics.Typeface.BOLD);box.addView(position);}
        LinearLayout actions=h.row();actions.setVisibility(View.GONE);
        Button action=h.button(actionLabel(e.id(),saved),()->toggleRow(e));action.setTag("play:"+e.id());action.setSingleLine();
        Button enqueue=h.button(R.string.hb_pc_enqueue,()->{store.enqueue(e.id());render();});enqueue.setTag("queue:"+e.id());enqueue.setSingleLine();enqueue.setContentDescription(h.activity.getString(R.string.hb_pc_enqueue)+" · "+e.title());
        actions.addView(action,new LinearLayout.LayoutParams(-2,h.dp(44)));LinearLayout.LayoutParams queueLp=new LinearLayout.LayoutParams(-2,h.dp(44));queueLp.leftMargin=h.dp(6);actions.addView(enqueue,queueLp);box.addView(actions);
        LinearLayout.LayoutParams boxLp=new LinearLayout.LayoutParams(0,-2,1);boxLp.topMargin=h.dp(3);boxLp.bottomMargin=h.dp(3);line.addView(box,boxLp);
        episodes.addView(line,new LinearLayout.LayoutParams(-1,-2));tvRows.add(new TvRow(e.id(),box,open,actions,action,position,saved,epochDay));
    }
    /** The focused row is outlined and shows its actions; the playing row shows its position otherwise; the strip outlines the same episode. */
    private void followFocus(){if(closed)return;String focused=null;
        for(TvRow r:tvRows){boolean in=r.box().hasFocus();if(in)focused=r.id();if(in!=r.box().isActivated()){r.box().setActivated(in);r.box().setBackground(h.background(in));}r.actions().setVisibility(in?View.VISIBLE:View.GONE);if(r.position()!=null)r.position().setVisibility(in?View.GONE:View.VISIBLE);}
        if(strip!=null)strip.focus(focused);}
    private String focusKey(){View f=root.findFocus();return f!=null&&f.getTag() instanceof String key?key:null;}
    /** After a re-render (a refresh, a new show, Add to queue), focus returns to the same row, button or chip. */
    private void restoreFocus(String key){
        View target=root.findViewWithTag(key);
        if(target==null&&!key.startsWith("show:")&&!tvRows.isEmpty())target=tvRows.get(0).open();
        if(target==null)return;
        for(TvRow r:tvRows)if(target.getParent()==r.actions())r.actions().setVisibility(View.VISIBLE);
        target.requestFocus();
    }
    private void showScreen(){if(setup==null)return;searchPane.setVisibility(screen.equals("discover")?View.VISIBLE:View.GONE);feedPane.setVisibility(screen.equals("feed")?View.VISIBLE:View.GONE);boolean browsing=screen.equals("library"),previewing=screen.equals("preview");setup.setVisibility(browsing||previewing||screen.equals("queue")?View.GONE:View.VISIBLE);libraryPanels.setVisibility(browsing||previewing?View.VISIBLE:View.GONE);episodes.setVisibility(browsing?View.VISIBLE:View.GONE);libraryPanels.getChildAt(1).setVisibility(browsing?View.VISIBLE:View.GONE);queue.setVisibility(screen.equals("queue")?View.VISIBLE:View.GONE);if(setupScroll!=null)setupScroll.setVisibility(browsing||previewing?View.GONE:View.VISIBLE);if(screen.equals("queue")){queue.removeAllViews();queue.addView(h.button(R.string.hb_touch_library_back,()->{screen="library";render();}));for(String id:store.queue()){var e=store.episode(id);if(e!=null)queue.addView(h.button(e.title()+" · "+h.activity.getString(R.string.hb_pc_remove),()->{store.dequeue(id);showScreen();}));}}}
    private void showOptions(){PopupMenu options=new PopupMenu(h.activity,optionsAnchor);options.getMenu().add(R.string.hb_pc_refresh).setOnMenuItemClickListener(item->{if(!selected.isEmpty())fetch(selected,false);return true;});options.getMenu().add(R.string.hb_touch_feed).setOnMenuItemClickListener(item->{screen="feed";showScreen();address.requestFocus();return true;});options.getMenu().add(R.string.hb_pc_unsubscribe).setOnMenuItemClickListener(item->{String old=selected,title=store.shows().get(old);if(title==null)return true;store.unsubscribe(old);choose(store.selection(h.widgetKey,""));screen="library";render();library.addView(h.button(R.string.hb_pc_undo,()->{store.subscribe(new PodcastFeed.Feed(old,title,java.util.List.of()));choose(old);render();}));return true;});options.getMenu().add(R.string.hb_pc_back15).setOnMenuItemClickListener(item->{if(connection.player!=null)PodcastConnection.seek(connection.player,-15000);return true;});options.getMenu().add(R.string.hb_pc_forward30).setOnMenuItemClickListener(item->{if(connection.player!=null)PodcastConnection.seek(connection.player,30000);return true;});options.getMenu().add(R.string.hb_pc_speed).setOnMenuItemClickListener(item->{if(speedButton!=null)speedButton.performClick();else stepSpeed();return true;});options.show();}
    /** Back leaves a setup screen, then clears a search, then returns a picked day or an earlier week to the last 7 days. */
    public boolean back(){if(!screen.equals("library")){preview=null;screen="library";render();return true;}
        if(find!=null&&find.length()>0){find.setText("");find.requestFocus();return true;}
        if(strip!=null&&(pickedDay!=PodcastTimeline.UNDATED||axisEnd!=PodcastTimeline.UNDATED||listFrom!=PodcastTimeline.UNDATED)){pickedDay=axisEnd=listFrom=PodcastTimeline.UNDATED;render();return true;}
        return false;}
    public View view(){return root;}public boolean configurable(){return false;}
    public Bundle state(){Bundle b=new Bundle();b.putString("show",selected);b.putString("address",address.getText().toString());b.putString("query",query.getText().toString());b.putString("screen",screen);b.putInt("episodeScroll",episodeOffset);if(find!=null)b.putString("find",find.getText().toString());return b;}
    public void active(boolean active){handler.removeCallbacks(tick);if(scope!=null)scope.active(active);if(active){selected=store.selection(h.widgetKey,selected);render();handler.post(tick);refreshIfStale();}}
    public void close(){if(scope!=null)scope.active(false);store.set("browse-scroll:"+h.widgetKey+":"+selected,Integer.toString(episodeOffset));closed=true;handler.removeCallbacksAndMessages(null);worker.shutdownNow();connection.close();store.close();}
}
