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
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
    PodcastExpanded(WidgetExpansion h,Bundle saved){this.h=h;store=new PodcastStore(h.activity);store.seed();selected=store.selection(h.widgetKey,saved.getString("show",""));
        root=h.column();root.setFocusableInTouchMode(true);root.requestFocus();status=h.text("",16);root.addView(status);now=h.text("",18);now.setMaxLines(3);root.addView(now);
        transport=h.column();root.addView(transport);buildTransport();
        ScrollView scroll=new ScrollView(h.activity);LinearLayout content=h.column();scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout panels=h.row(),left=h.column(),right=h.column();panels.setGravity(Gravity.TOP);boolean wide=h.activity.getResources().getConfiguration().screenWidthDp>=720;
        if(wide){content.addView(panels);panels.addView(left,new LinearLayout.LayoutParams(0,-2,1));panels.addView(right,new LinearLayout.LayoutParams(0,-2,2));}else{content.addView(left);content.addView(right);}
        query=new EditText(h.activity);query.setTextColor(h.palette.text);query.setSingleLine();query.setHint(R.string.hb_pc_search_hint);query.setContentDescription(h.activity.getString(R.string.hb_pc_search_hint));query.setText(saved.getString("query",""));query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});left.addView(query);left.addView(h.text(h.activity.getString(R.string.hb_pc_search_provider),14));left.addView(h.button(R.string.hb_pc_search,this::search));results=h.column();left.addView(results);
        address=new EditText(h.activity);address.setTextColor(h.palette.text);address.setSingleLine();address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setHint(R.string.hb_pc_address);address.setContentDescription(h.activity.getString(R.string.hb_pc_address));address.setText(saved.getString("address",""));address.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2048)});left.addView(address);
        left.addView(h.button(R.string.hb_pc_preview,()->fetch(address.getText().toString(),true)));
        library=h.column();left.addView(library);episodes=h.column();right.addView(episodes);queue=h.column();right.addView(queue);
        connection=new PodcastConnection(h.activity,this::update);render();
        if(!store.shows().isEmpty()){if(selected.isEmpty())selected=store.shows().keySet().iterator().next();render();fetch(selected,false);}
    }
    private void search(){if(busy)return;busy=true;message="";update();String text=query.getText().toString();worker.execute(()->{try{var shows=PodcastDirectory.shared().search(text,java.util.Locale.getDefault().getCountry());handler.post(()->{if(closed)return;busy=false;results.removeAllViews();if(shows.isEmpty())results.addView(h.text(h.activity.getString(R.string.hb_pc_no_results),16));for(var show:shows){results.addView(h.text(show.title()+" · "+show.author(),18));results.addView(h.button(R.string.hb_pc_preview,()->{address.setText(show.feed());fetch(show.feed(),true);}));}update();});}catch(Exception e){handler.post(()->{if(closed)return;busy=false;message=h.activity.getString(R.string.hb_pc_search_error)+" · "+e.getMessage();update();});}});}
    private void choose(String url){selected=url;store.select(h.widgetKey,url);}
    private void buildTransport(){LinearLayout row=h.row();row.addView(h.button(R.string.hb_pc_back15,()->{if(connection.player!=null)PodcastConnection.seek(connection.player,-15000);}));
        playPause=h.button(R.string.hb_pc_toggle,()->{if(connection.player!=null){PodcastConnection.toggle(connection.player);}});row.addView(playPause);
        row.addView(h.button(R.string.hb_pc_forward30,()->{if(connection.player!=null)PodcastConnection.seek(connection.player,30000);}));for(int i=0;i<row.getChildCount();i++){Button b=(Button)row.getChildAt(i);b.setMinWidth(0);b.setMinimumWidth(0);b.setMaxLines(2);b.setLayoutParams(new LinearLayout.LayoutParams(0,h.dp(64),1));}transport.addView(row);
        speedButton=h.button(R.string.hb_pc_speed,()->{if(connection.player!=null){float speed=connection.player.getPlaybackParameters().speed;connection.player.setPlaybackSpeed(speed>=2?1:speed+.25f);}});transport.addView(speedButton);
    }
    private void update(){if(closed)return;var p=connection==null?null:connection.player;
        String state=h.activity.getString(R.string.hb_pc_connecting);
        if(p!=null){state=h.activity.getString(p.getPlayerError()!=null?R.string.hb_pc_error:p.getPlaybackState()==Player.STATE_BUFFERING?R.string.hb_pc_buffering:p.isPlaying()?R.string.hb_pc_playing:R.string.hb_pc_paused);
            setText(playPause,h.activity.getString(p.getPlayerError()!=null?R.string.hb_pc_toggle:PodcastConnection.wantsPause(p)?R.string.hb_pc_pause:R.string.hb_pc_play));setText(speedButton,h.activity.getString(R.string.hb_pc_speed)+" · "+p.getPlaybackParameters().speed+"×");
            String title=p.getCurrentMediaItem()==null?"":String.valueOf(p.getMediaMetadata().title);setText(now,title+"\n"+state+" · "+clock(p.getCurrentPosition())+" / "+(p.getDuration()<0?"—":clock(p.getDuration()))+" · "+p.getPlaybackParameters().speed+"×");
        }else setText(now,state);
        setText(status,busy?h.activity.getString(R.string.hb_pc_loading):message);
        for(int i=0;i<transport.getChildCount();i++)enable(transport.getChildAt(i),p!=null&&p.getCurrentMediaItem()!=null);
    }
    private static void setText(TextView view,CharSequence value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private void enable(View v,boolean value){v.setEnabled(value);if(v instanceof android.view.ViewGroup g)for(int i=0;i<g.getChildCount();i++)enable(g.getChildAt(i),value);}
    static String clock(long ms){return String.format(java.util.Locale.ROOT,"%d:%02d",Math.max(0,ms)/60000,Math.max(0,ms)/1000%60);}
    private void fetch(String url,boolean draft){if(busy)return;busy=true;message="";update();worker.execute(()->{try{PodcastFeed.Feed f=PodcastFeed.fetch(url);handler.post(()->{if(closed)return;busy=false;if(draft)preview=f;else if(store.refresh(f)&&selected.equals(url)){selected=f.url();}render();});}catch(Exception e){handler.post(()->{if(closed)return;busy=false;message=h.activity.getString(R.string.hb_pc_fetch_error)+" · "+e.getMessage();update();});}});}
    private void play(PodcastFeed.Episode e){var p=connection.player;if(p==null)return;
        if(p.getCurrentMediaItem()!=null&&p.getCurrentMediaItem().mediaId.equals(e.id())){if(p.getPlaybackState()==Player.STATE_ENDED)p.seekTo(0);if(p.getPlaybackState()==Player.STATE_IDLE)p.prepare();p.play();return;}
        if(p.getCurrentMediaItem()!=null)store.position(p.getCurrentMediaItem().mediaId,p.getCurrentPosition());
        p.setMediaItem(PodcastService.item(e),store.position(e.id()));p.prepare();p.play();update();}
    private void render(){library.removeAllViews();episodes.removeAllViews();queue.removeAllViews();
        if(preview!=null){PodcastFeed.Feed f=preview;library.addView(h.text(f.title()+" · "+f.episodes().size(),20));library.addView(h.text(f.url(),14));for(PodcastFeed.Episode e:f.episodes().subList(0,Math.min(3,f.episodes().size())))library.addView(h.text(e.title(),16));library.addView(h.button(R.string.hb_pc_subscribe,()->{store.subscribe(f);choose(f.url());preview=null;render();}));library.addView(h.button(android.R.string.cancel,()->{preview=null;render();}));}
        library.addView(h.text(h.activity.getString(R.string.hb_pc_library),20));
        for(var show:store.shows().entrySet())library.addView(h.button(show.getValue(),()->{choose(show.getKey());render();if(store.episodes(selected).isEmpty())fetch(selected,false);}));
        if(store.shows().isEmpty())library.addView(h.text(h.activity.getString(R.string.hb_pc_empty),18));
        if(store.shows().containsKey(selected)){
            episodes.addView(h.text(store.shows().get(selected),22));episodes.addView(h.button(R.string.hb_pc_refresh,()->fetch(selected,false)));
            final String old=selected,title=store.shows().get(selected);episodes.addView(h.button(R.string.hb_pc_unsubscribe,()->{store.unsubscribe(old);choose(store.selection(h.widgetKey,""));message=h.activity.getString(R.string.hb_pc_unsubscribed);render();library.addView(h.button(R.string.hb_pc_undo,()->{store.subscribe(new PodcastFeed.Feed(old,title,java.util.List.of()));choose(old);render();}));}));
            for(PodcastFeed.Episode e:store.episodes(selected)){
                episodes.addView(h.text(e.title(),19));
                episodes.addView(h.button(R.string.hb_pc_play,()->play(e)));
                episodes.addView(h.button(R.string.hb_pc_details,()->h.details(e.title(),android.text.Html.fromHtml(e.description(),0).toString())));
                episodes.addView(h.button(R.string.hb_pc_enqueue,()->{store.enqueue(e.id());render();}));
            }
        }
        queue.addView(h.text(h.activity.getString(R.string.hb_pc_queue),20));
        for(String id:store.queue()){PodcastFeed.Episode e=store.episode(id);if(e!=null){queue.addView(h.text(e.title(),18));queue.addView(h.button(R.string.hb_pc_remove,()->{store.dequeue(id);render();}));}}
        update();
    }
    public View view(){return root;}public boolean configurable(){return false;}
    public Bundle state(){Bundle b=new Bundle();b.putString("show",selected);b.putString("address",address.getText().toString());b.putString("query",query.getText().toString());return b;}
    public void active(boolean active){handler.removeCallbacks(tick);if(active){selected=store.selection(h.widgetKey,selected);render();handler.post(tick);}}
    public void close(){closed=true;handler.removeCallbacksAndMessages(null);worker.shutdownNow();connection.close();store.close();}
}
