package com.gathin.tvhome;

import android.content.Context;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;

/** A count for small slots; readable previews when space permits. */
final class NoticeWidgetView extends LinearLayout {
    private final TextView summary,footer;private final String previews,count,title;private final boolean missing;
    NoticeWidgetView(Context c,JSONObject board,PaletteColors palette,int opacity,boolean heading){
        super(c);setOrientation(VERTICAL);missing=board==null;title=missing?c.getString(R.string.hb_notice_title):board.optString("title");java.util.List<JSONObject> notes=NoticeData.visible(board,false);count=c.getResources().getQuantityString(R.plurals.hb_notice_count,notes.size(),notes.size());
        if(heading){TextView label=text(title,18,palette.text);label.setSingleLine();label.setEllipsize(android.text.TextUtils.TruncateAt.END);addView(label);}
        StringBuilder lines=new StringBuilder();for(int i=0;i<Math.min(4,notes.size());i++){JSONObject n=notes.get(i);if(i>0)lines.append("\n\n");lines.append(n.optBoolean("pinned")?"⌖ ":"").append(n.optString("body"));}previews=lines.length()==0?c.getString(missing?R.string.hb_notice_unavailable:R.string.hb_notice_empty):lines.toString();
        summary=text(previews,17,palette.text);summary.setEllipsize(android.text.TextUtils.TruncateAt.END);addView(summary,new LayoutParams(-1,0,1));footer=text(c.getString(R.string.hb_notice_local),12,palette.muted);addView(footer);
        setContentDescription(title+" · "+count);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);UiBackgroundDrawable fill=new UiBackgroundDrawable(palette.surface);fill.setFillOpacity(opacity);fill.setCornerRadius(12*c.getResources().getDisplayMetrics().density);setBackground(fill);
    }
    private TextView text(String s,int size,int color){TextView t=new TextView(getContext());t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return t;}
    @Override protected void onMeasure(int w,int h){float d=getResources().getDisplayMetrics().density,scale=getResources().getConfiguration().fontScale;int height=MeasureSpec.getSize(h);boolean compact=height>0&&height<100*d*scale;String value=compact?(missing?getContext().getString(R.string.hb_notice_unavailable):count):previews;if(!value.contentEquals(summary.getText()))summary.setText(value);summary.setTextSize(compact?16:17);int lines=compact?1:Math.max(1,Math.min(12,(int)(height/Math.max(1,24*d*scale))));if(summary.getMaxLines()!=lines)summary.setMaxLines(lines);footer.setVisibility(compact?View.GONE:View.VISIBLE);super.onMeasure(w,h);}
}
