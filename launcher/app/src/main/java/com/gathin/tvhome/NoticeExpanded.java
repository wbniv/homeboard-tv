package com.gathin.tvhome;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.function.Supplier;

/** Complete local messages and archive, beyond the compact summary. */
final class NoticeExpanded implements WidgetExpansion.Content {
    private final WidgetExpansion host;private final Supplier<JSONObject> source;private final LinearLayout root,rows;private final TextView detail;private boolean archived;private String selected="";
    NoticeExpanded(WidgetExpansion host,Supplier<JSONObject> source,Runnable edit,Bundle saved){this.host=host;this.source=source;archived=saved.getBoolean("archived");selected=saved.getString("selected","");root=host.column();LinearLayout actions=host.row();actions.addView(host.button(R.string.hb_notice_edit,edit));actions.addView(host.button(R.string.hb_notice_archived,()->{archived=!archived;refresh();}));root.addView(actions);ScrollView scroll=new ScrollView(host.activity);rows=host.column();scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));detail=host.text("",18);root.addView(detail);refresh();}
    private void refresh(){rows.removeAllViews();JSONObject board=source.get();detail.setText(host.activity.getString(board==null?R.string.hb_notice_unavailable:R.string.hb_notice_local));java.util.List<JSONObject> notes=NoticeData.visible(board,archived);if(notes.isEmpty())rows.addView(host.text(host.activity.getString(R.string.hb_notice_empty),20));for(JSONObject n:notes){String body=n.optString("body");Button b=host.button((n.optBoolean("pinned")?"⌖ ":"")+NoticeData.title(n),()->{selected=n.optString("id");host.details(NoticeData.title(n),body);});b.setTag(n.optString("id"));b.setOnFocusChangeListener((v,focused)->{b.setBackground(host.background(focused));if(focused)selected=n.optString("id");});b.setMaxLines(3);b.setEllipsize(android.text.TextUtils.TruncateAt.END);rows.addView(b,new LinearLayout.LayoutParams(-1,-2));}}
    public View view(){return root;}public Bundle state(){Bundle b=new Bundle();b.putBoolean("archived",archived);b.putString("selected",selected);return b;}
}
