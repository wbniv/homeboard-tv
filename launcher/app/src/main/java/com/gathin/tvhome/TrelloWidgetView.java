package com.gathin.tvhome;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Compact read-only board glance; its container owns focus and activation. */
final class TrelloWidgetView extends LinearLayout {
    private final TextView heading,content;
    TrelloWidgetView(Context context,TrelloBoardSnapshot board,String status,PaletteColors palette,int opacity){
        super(context);setOrientation(VERTICAL);int pad=Math.round(10*context.getResources().getDisplayMetrics().density);
        setPadding(pad,pad,pad,pad);UiBackgroundDrawable background=new UiBackgroundDrawable(palette.surface);
        background.setFillOpacity(opacity);background.setCornerRadius(pad);setBackground(background);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        heading=new TextView(context);heading.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);heading.setTextColor(palette.text);heading.setTextSize(20);heading.setSingleLine(true);addView(heading);
        content=new TextView(context);content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);content.setTextColor(palette.text);content.setTextSize(17);
        content.setEllipsize(android.text.TextUtils.TruncateAt.END);addView(content,new LayoutParams(-1,0,1));
        update(board,status);
    }
    void update(TrelloBoardSnapshot board,String status){
        String title=board==null?getContext().getString(R.string.hb_trello_title):board.name;heading.setText(title);
        StringBuilder text=new StringBuilder(status);
        if(board!=null){
            if(board.lists.isEmpty())text.append("\n").append(getContext().getString(board.missingSelection?R.string.hb_notice_list_missing:R.string.hb_trello_empty));
            else {
                text.append("\n");
                for(int i=0;i<Math.min(4,board.lists.size());i++){if(i>0)text.append("  ·  ");TrelloBoardSnapshot.BoardList list=board.lists.get(i);text.append(list.name).append(" ").append(list.cards.size());}
                if(board.lists.size()>4)text.append("  ·  ").append(getContext().getString(R.string.hb_trello_more,board.lists.size()-4));
                java.util.List<TrelloBoardSnapshot.Card> cards=board.lists.get(0).cards;
                for(int i=0;i<Math.min(3,cards.size());i++)text.append("\n").append(cards.get(i).name);
                if(cards.size()>3)text.append("\n").append(getContext().getString(R.string.hb_trello_more,cards.size()-3));
            }
        }
        content.setText(text);setContentDescription(title+" · "+text);
    }
}
