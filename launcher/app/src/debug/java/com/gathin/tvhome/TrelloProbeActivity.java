package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import org.json.JSONObject;

/** Fixture-only TV proof; no household preferences or Trello connection are accessed. */
public final class TrelloProbeActivity extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        try{
            TrelloBoardSnapshot board=TrelloBoardSnapshot.parse(new JSONObject("{\"id\":\"fixture\",\"name\":\"Example board\",\"lists\":[{\"id\":\"now\",\"name\":\"Now\",\"pos\":1,\"cards\":[{\"id\":\"one\",\"name\":\"Improve onboarding\",\"desc\":\"Make the first-run steps clearer.\",\"due\":\"2026-11-28T10:00:00Z\",\"pos\":1},{\"id\":\"two\",\"name\":\"Fix search\",\"desc\":\"Verify the search results.\",\"pos\":2}]},{\"id\":\"next\",\"name\":\"Next\",\"pos\":2,\"cards\":[{\"id\":\"three\",\"name\":\"Add reporting\",\"desc\":\"Review the summary.\",\"pos\":1}]}]}"));
            PaletteColors palette=PaletteColors.from(Color.rgb(20,34,54));FrameLayout root=new FrameLayout(this);root.setBackgroundColor(palette.surface);
            TrelloWidgetView tile=new TrelloWidgetView(this,board,"Fixture · updated now",palette,100);tile.setFocusable(true);
            int density=Math.round(getResources().getDisplayMetrics().density);
            FrameLayout.LayoutParams placement=new FrameLayout.LayoutParams(Math.min(480*density,getResources().getDisplayMetrics().widthPixels-48*density),Math.min(250*density,getResources().getDisplayMetrics().heightPixels-48*density),Gravity.CENTER);root.addView(tile,placement);setContentView(root);
            tile.setOnClickListener(view->{
                WidgetExpansion.Factory factory=(host,saved)->new TrelloExpanded(host,board,"Fixture · updated now",()->{},saved);
                WidgetExpansion expanded=new WidgetExpansion(this,HomeLayout.TRELLO,"Example board",palette,100,0,null,factory,()->{},tile::requestFocus);
                expanded.open(tile,true);
            });
            tile.requestFocus();
        }catch(Exception invalid){throw new IllegalStateException("Invalid Trello fixture",invalid);}
    }
}
