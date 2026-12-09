package com.gathin.tvhome;

import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import java.util.concurrent.*;

/** Native subscription and listening controls, with the shared visible dashboard exit. */
final class PodcastExpanded implements WidgetExpansion.Content {
    private final WidgetExpansion h;private final LinearLayout root,library,episodes,queue,transport,results;
    private Button playPause,speedButton;private final TextView status,now;private final EditText address,query;private final PodcastStore store;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private PodcastConnection connection;private String selected="",message="";private PodcastFeed.Feed preview;private boolean closed,busy;
    private View optionsAnchor;private LinearLayout setup,libraryPanels,searchPane,feedPane;private ScrollView browseScroll,showScroll,episodeScroll;private boolean restoringScroll;private String screen="library";private int episodeOffset;
    private boolean touch(){return !TouchUi.television(h.activity);}
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
    PodcastExpanded(WidgetExpansion h,Bundle saved){this.h=h;store=new PodcastStore(h.activity);store.seed();selected=store.selection(h.widgetKey,saved.getString("show",""));
        root=h.column();root.setFocusableInTouchMode(true);root.requestFocus();status=h.text("",16);root.addView(status);now=h.text("",18);now.setMaxLines(3);root.addView(now);
        transport=h.column();root.addView(transport);buildTransport();
        screen=saved.getString("screen","library");try{episodeOffset=saved.getInt("episodeScroll",Integer.parseInt(store.setting("browse-scroll:"+h.widgetKey+":"+selected,"0")));}catch(NumberFormatException invalid){episodeOffset=0;}
        LinearLayout tools=h.row();tools.addView(h.button(R.string.hb_touch_add_podcast,()->{screen="add";showScreen();}));tools.addView(h.button(R.string.hb_pc_queue,()->{screen="queue";showScreen();}));tools.addView(h.button(R.string.hb_touch_show_options,this::showOptions));optionsAnchor=tools.getChildAt(2);for(int i=0;i<tools.getChildCount();i++){Button b=(Button)tools.getChildAt(i);b.setMaxLines(2);b.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}root.addView(tools);
        LinearLayout content=h.column();ScrollView scroll=new ScrollView(h.activity);browseScroll=scroll;scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout panels=h.row(),left=h.column(),right=h.column();panels.setGravity(Gravity.TOP);libraryPanels=panels;
        boolean wide=h.activity.getResources().getConfiguration().screenWidthDp>=720*Math.max(1,h.activity.getResources().getConfiguration().fontScale);
        content.addView(panels);if(!wide)panels.setOrientation(LinearLayout.VERTICAL);
        if(wide){showScroll=new ScrollView(h.activity);showScroll.addView(left);episodeScroll=new ScrollView(h.activity);episodeScroll.addView(right);panels.addView(showScroll,new LinearLayout.LayoutParams(0,-1,1));panels.addView(episodeScroll,new LinearLayout.LayoutParams(0,-1,2));browseScroll=episodeScroll;
            scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{int height=b-t;if(height>0&&panels.getLayoutParams().height!=height){panels.getLayoutParams().height=height;panels.requestLayout();}});
        }else{panels.addView(left,new LinearLayout.LayoutParams(-1,-2));panels.addView(right,new LinearLayout.LayoutParams(-1,-2));}
        setup=h.column();content.addView(setup);LinearLayout choices=h.row();choices.addView(h.button(R.string.hb_touch_discover,()->{screen="discover";showScreen();}));choices.addView(h.button(R.string.hb_touch_feed,()->{screen="feed";showScreen();}));for(int i=0;i<choices.getChildCount();i++)choices.getChildAt(i).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));setup.addView(choices);searchPane=h.column();setup.addView(searchPane);feedPane=h.column();setup.addView(feedPane);
        query=new EditText(h.activity);query.setTextColor(h.palette.text);query.setSingleLine();query.setHint(R.string.hb_pc_search_hint);query.setContentDescription(h.activity.getString(R.string.hb_pc_search_hint));query.setText(saved.getString("query",""));query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});searchPane.addView(query);searchPane.addView(h.text(h.activity.getString(R.string.hb_pc_search_provider),14));searchPane.addView(h.button(R.string.hb_pc_search,this::search));results=h.column();searchPane.addView(results);
        address=new EditText(h.activity);address.setTextColor(h.palette.text);address.setSingleLine();address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setHint(R.string.hb_pc_address);address.setContentDescription(h.activity.getString(R.string.hb_pc_address));address.setText(saved.getString("address",""));address.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2048)});feedPane.addView(address);
        feedPane.addView(h.button(R.string.hb_pc_preview,()->{previewError=null;fetch(address.getText().toString(),true);}));
        setup.addView(h.button(R.string.hb_touch_library_back,()->{preview=null;screen="library";render();}));
        library=h.column();left.addView(library);episodes=h.column();right.addView(episodes);queue=h.column();content.addView(queue);
        if(touch()){root.removeView(transport);root.removeView(now);LinearLayout mini=h.row();mini.setPadding(0,h.dp(4),0,h.dp(20));mini.addView(now,new LinearLayout.LayoutParams(0,-2,1));mini.addView(transport,new LinearLayout.LayoutParams(h.dp(132),-2));root.addView(mini);}
        browseScroll.post(()->browseScroll.scrollTo(0,episodeOffset));browseScroll.setOnScrollChangeListener((v,x,y,ox,oy)->{if(screen.equals("library")&&!restoringScroll)episodeOffset=y;});
        connection=new PodcastConnection(h.activity,this::update);render();
        if(!store.shows().isEmpty()){if(selected.isEmpty())selected=store.shows().keySet().iterator().next();render();fetch(selected,false);}
    }
    private void search(){if(busy)return;previewError=null;hideKeyboard();busy=true;message="";update();String text=query.getText().toString();worker.execute(()->{try{var shows=PodcastDirectory.shared().search(text,java.util.Locale.getDefault().getCountry());handler.post(()->{if(closed)return;busy=false;results.removeAllViews();if(shows.isEmpty())results.addView(h.text(h.activity.getString(R.string.hb_pc_no_results),16));for(var show:shows){addSearchResult(show);}update();});}catch(Exception e){handler.post(()->{if(closed)return;busy=false;message=h.activity.getString(R.string.hb_pc_search_error)+" · "+e.getMessage();update();});}});}
    private TextView previewError;
    private void hideKeyboard(){View focus=h.activity.getCurrentFocus();if(focus!=null){android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)h.activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);if(ime!=null)ime.hideSoftInputFromWindow(focus.getWindowToken(),0);focus.clearFocus();}}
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
            boolean pausedIcon=PodcastConnection.wantsPause(p);if(pausedIcon!=iconPause){iconPause=pausedIcon;transportIcon(playPause,pausedIcon?PodcastIcon.Kind.PAUSE:PodcastIcon.Kind.PLAY,pausedIcon?R.string.hb_pc_pause:R.string.hb_pc_play);}setText(speedButton,h.activity.getString(R.string.hb_pc_speed)+" · "+p.getPlaybackParameters().speed+"×");syncRows();
            String title=p.getCurrentMediaItem()==null?"":String.valueOf(p.getMediaMetadata().title);setText(now,title+"\n"+state+" · "+clock(p.getCurrentPosition())+" / "+(p.getDuration()<0?"—":clock(p.getDuration()))+" · "+p.getPlaybackParameters().speed+"×");
        }else setText(now,state);
        setText(status,busy?h.activity.getString(R.string.hb_pc_loading):message);
        for(int i=0;i<transport.getChildCount();i++)enable(transport.getChildAt(i),p!=null&&p.getCurrentMediaItem()!=null);
    }
    private static void setText(TextView view,CharSequence value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private void enable(View v,boolean value){v.setEnabled(value);if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++)enable(g.getChildAt(i),value);}
    static String clock(long ms){return String.format(java.util.Locale.ROOT,"%d:%02d",Math.max(0,ms)/60000,Math.max(0,ms)/1000%60);}
    private void fetch(String url,boolean draft){if(busy)return;hideKeyboard();busy=true;message="";update();worker.execute(()->{try{PodcastFeed.Feed f=PodcastFeed.fetch(url);handler.post(()->{if(closed)return;busy=false;if(draft){preview=f;screen="preview";}else if(store.refresh(f)&&selected.equals(url)){selected=f.url();}render();});}catch(Exception e){handler.post(()->{if(closed)return;busy=false;message=h.activity.getString(R.string.hb_pc_fetch_error)+" · "+e.getMessage();if(draft&&previewError!=null){previewError.setText(message);previewError.setVisibility(View.VISIBLE);message="";}update();});}});}
    private void play(PodcastFeed.Episode e){var p=connection.player;if(p==null)return;
        if(p.getCurrentMediaItem()!=null&&p.getCurrentMediaItem().mediaId.equals(e.id())){if(p.getPlaybackState()==Player.STATE_ENDED)p.seekTo(0);if(p.getPlaybackState()==Player.STATE_IDLE)p.prepare();p.play();return;}
        if(p.getCurrentMediaItem()!=null)store.position(p.getCurrentMediaItem().mediaId,p.getCurrentPosition());
        p.setMediaItem(PodcastService.item(e),store.position(e.id()));p.prepare();p.play();update();}
    private void render(){restoringScroll=true;int offset=episodeOffset;browseScroll.post(()->{if(!closed){browseScroll.scrollTo(0,offset);restoringScroll=false;}});library.removeAllViews();episodes.removeAllViews();queue.removeAllViews();rowPlay.clear();rowTitle.clear();showScreen();
        if(preview!=null){screen="preview";showScreen();PodcastFeed.Feed f=preview;library.addView(h.text(f.title()+" · "+f.episodes().size(),20));library.addView(h.text(f.url(),14));for(PodcastFeed.Episode e:f.episodes().subList(0,Math.min(3,f.episodes().size())))library.addView(h.text(e.title(),16));library.addView(h.button(R.string.hb_pc_subscribe,()->{store.subscribe(f);choose(f.url());preview=null;screen="library";render();}));library.addView(h.button(android.R.string.cancel,()->{preview=null;screen="discover";render();}));update();return;}
        library.addView(h.text(h.activity.getString(R.string.hb_pc_library),20));
        if(touch()&&h.activity.getResources().getConfiguration().screenWidthDp<720){Spinner shows=new Spinner(h.activity);var urls=new java.util.ArrayList<>(store.shows().keySet());var titles=new java.util.ArrayList<>(store.shows().values());shows.setAdapter(new ArrayAdapter<>(h.activity,android.R.layout.simple_spinner_dropdown_item,titles));shows.setContentDescription(h.activity.getString(R.string.hb_pc_library));shows.setSelection(Math.max(0,urls.indexOf(selected)));shows.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){String next=urls.get(position);if(!next.equals(selected)){choose(next);render();if(store.episodes(selected).isEmpty())fetch(selected,false);}}});library.addView(shows,new LinearLayout.LayoutParams(-1,h.dp(48)));}
        else for(var show:store.shows().entrySet()){Button b=h.button(show.getValue(),()->{choose(show.getKey());render();if(store.episodes(selected).isEmpty())fetch(selected,false);});b.setSelected(show.getKey().equals(selected));library.addView(b);}
        if(store.shows().isEmpty())library.addView(h.text(h.activity.getString(R.string.hb_pc_empty),18));
        if(store.shows().containsKey(selected)){
            episodes.addView(h.text(store.shows().get(selected),22));if(!touch())episodes.addView(h.button(R.string.hb_pc_refresh,()->fetch(selected,false)));
            final String old=selected,title=store.shows().get(selected);if(!touch())episodes.addView(h.button(R.string.hb_pc_unsubscribe,()->{store.unsubscribe(old);choose(store.selection(h.widgetKey,""));message=h.activity.getString(R.string.hb_pc_unsubscribed);render();library.addView(h.button(R.string.hb_pc_undo,()->{store.subscribe(new PodcastFeed.Feed(old,title,java.util.List.of()));choose(old);render();}));}));
            for(PodcastFeed.Episode e:store.episodes(selected)){
                if(touch()){LinearLayout row=h.row();Button episodeTitle=h.button(e.title(),()->h.details(e.title(),android.text.Html.fromHtml(e.description(),0).toString()));episodeTitle.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);row.addView(episodeTitle,new LinearLayout.LayoutParams(0,-2,1));Button play=h.button(R.string.hb_pc_play,()->toggleRow(e));transportIcon(play,PodcastIcon.Kind.PLAY,R.string.hb_pc_play);play.setContentDescription(h.activity.getString(R.string.hb_pc_play)+" · "+e.title());rowPlay.put(e.id(),play);rowTitle.put(e.id(),e.title());row.addView(play,new LinearLayout.LayoutParams(h.dp(56),h.dp(48)));Button more=h.button("⋮",()->{});more.setOnClickListener(v->{PopupMenu menu=new PopupMenu(h.activity,v);menu.getMenu().add(R.string.hb_pc_enqueue).setOnMenuItemClickListener(item->{store.enqueue(e.id());render();return true;});menu.getMenu().add(R.string.hb_pc_details).setOnMenuItemClickListener(item->{h.details(e.title(),android.text.Html.fromHtml(e.description(),0).toString());return true;});menu.show();});more.setContentDescription(h.activity.getString(R.string.hb_touch_widget_actions,e.title()));row.addView(more);episodes.addView(row);}
                else{episodes.addView(h.text(e.title(),19));episodes.addView(h.button(R.string.hb_pc_play,()->play(e)));episodes.addView(h.button(R.string.hb_pc_details,()->h.details(e.title(),android.text.Html.fromHtml(e.description(),0).toString())));episodes.addView(h.button(R.string.hb_pc_enqueue,()->{store.enqueue(e.id());render();}));}
            }
        }
        if(!touch()||!screen.equals("queue"))queue.addView(h.text(h.activity.getString(R.string.hb_pc_queue),20));
        if(!touch()||!screen.equals("queue"))for(String id:store.queue()){PodcastFeed.Episode e=store.episode(id);if(e!=null){queue.addView(h.text(e.title(),18));queue.addView(h.button(R.string.hb_pc_remove,()->{store.dequeue(id);render();}));}}
        update();
    }
    private void showScreen(){if(setup==null)return;searchPane.setVisibility(screen.equals("discover")?View.VISIBLE:View.GONE);feedPane.setVisibility(screen.equals("feed")?View.VISIBLE:View.GONE);boolean browsing=screen.equals("library"),previewing=screen.equals("preview");setup.setVisibility(browsing||previewing||screen.equals("queue")?View.GONE:View.VISIBLE);libraryPanels.setVisibility(browsing||previewing?View.VISIBLE:View.GONE);episodes.setVisibility(browsing?View.VISIBLE:View.GONE);libraryPanels.getChildAt(1).setVisibility(browsing?View.VISIBLE:View.GONE);queue.setVisibility(screen.equals("queue")||!touch()?View.VISIBLE:View.GONE);if(screen.equals("queue")){queue.removeAllViews();queue.addView(h.button(R.string.hb_touch_library_back,()->{screen="library";render();}));for(String id:store.queue()){var e=store.episode(id);if(e!=null)queue.addView(h.button(e.title()+" · "+h.activity.getString(R.string.hb_pc_remove),()->{store.dequeue(id);showScreen();}));}}}
    private void showOptions(){PopupMenu options=new PopupMenu(h.activity,optionsAnchor);options.getMenu().add(R.string.hb_pc_refresh).setOnMenuItemClickListener(item->{if(!selected.isEmpty())fetch(selected,false);return true;});options.getMenu().add(R.string.hb_touch_feed).setOnMenuItemClickListener(item->{screen="feed";showScreen();address.requestFocus();return true;});options.getMenu().add(R.string.hb_pc_unsubscribe).setOnMenuItemClickListener(item->{String old=selected,title=store.shows().get(old);if(title==null)return true;store.unsubscribe(old);choose(store.selection(h.widgetKey,""));screen="library";render();library.addView(h.button(R.string.hb_pc_undo,()->{store.subscribe(new PodcastFeed.Feed(old,title,java.util.List.of()));choose(old);render();}));return true;});options.getMenu().add(R.string.hb_pc_back15).setOnMenuItemClickListener(item->{if(connection.player!=null)PodcastConnection.seek(connection.player,-15000);return true;});options.getMenu().add(R.string.hb_pc_forward30).setOnMenuItemClickListener(item->{if(connection.player!=null)PodcastConnection.seek(connection.player,30000);return true;});options.getMenu().add(R.string.hb_pc_speed).setOnMenuItemClickListener(item->{speedButton.performClick();return true;});options.show();}
    public boolean back(){if(!screen.equals("library")){preview=null;screen="library";render();return true;}return false;}
    public View view(){return root;}public boolean configurable(){return false;}
    public Bundle state(){Bundle b=new Bundle();b.putString("show",selected);b.putString("address",address.getText().toString());b.putString("query",query.getText().toString());b.putString("screen",screen);b.putInt("episodeScroll",episodeOffset);return b;}
    public void active(boolean active){handler.removeCallbacks(tick);if(active){selected=store.selection(h.widgetKey,selected);render();handler.post(tick);}}
    public void close(){store.set("browse-scroll:"+h.widgetKey+":"+selected,Integer.toString(episodeOffset));closed=true;handler.removeCallbacksAndMessages(null);worker.shutdownNow();connection.close();store.close();}
}
