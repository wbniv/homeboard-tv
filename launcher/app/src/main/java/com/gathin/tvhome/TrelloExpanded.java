package com.gathin.tvhome;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Board browsing content hosted in the shared restoration shell. */
final class TrelloExpanded implements WidgetExpansion.Content {
    private final WidgetExpansion host;
    private final LinearLayout root,lists,cards;
    private final TextView detail,statusText,leftMore,rightMore,upMore,downMore;
    private final HorizontalScrollView listsScroll;
    private final ScrollView cardScroll;
    private final Button refreshButton;
    private final java.util.Map<String,Button> listButtons=new java.util.LinkedHashMap<>();
    private String selectedList, selectedCard;
    private TrelloBoardSnapshot pendingBoard;private String pendingStatus;private boolean pending;
    TrelloExpanded(WidgetExpansion host,TrelloBoardSnapshot snapshot,String status,Runnable refresh,Bundle state) {
        this.host=host;selectedList=state.getString("list","");selectedCard=state.getString("card","");
        root=host.column();LinearLayout top=host.row();statusText=host.text(status,16);
        top.addView(statusText,new LinearLayout.LayoutParams(0,-2,1));refreshButton=host.button(R.string.hb_trello_refresh,refresh);top.addView(refreshButton);root.addView(top);
        LinearLayout strip=host.row();leftMore=host.text("‹",20);rightMore=host.text("›",20);strip.addView(leftMore);
        listsScroll=new HorizontalScrollView(host.activity);listsScroll.setHorizontalScrollBarEnabled(false);lists=host.row();listsScroll.addView(lists);
        strip.addView(listsScroll,new LinearLayout.LayoutParams(0,host.dp(52),1));strip.addView(rightMore);root.addView(strip);
        LinearLayout body=host.row();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout cardColumn=host.column();upMore=host.text("▲",12);downMore=host.text("▼",12);cardColumn.addView(upMore);
        cardScroll=new ScrollView(host.activity);cardScroll.setVerticalScrollBarEnabled(false);cards=host.column();cardScroll.addView(cards);
        cardColumn.addView(cardScroll,new LinearLayout.LayoutParams(-1,0,1));cardColumn.addView(downMore);
        body.addView(cardColumn,new LinearLayout.LayoutParams(0,-1,1));detail=host.detailPane(body,1);
        for(TextView indicator:new TextView[]{leftMore,rightMore,upMore,downMore})indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        listsScroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->overflow());cardScroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->overflow());
        listsScroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->overflow());cardScroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->overflow());
        update(snapshot,status,false);
    }
    void update(TrelloBoardSnapshot snapshot,String status,boolean defer){
        if(defer){pendingBoard=snapshot;pendingStatus=status;pending=true;return;}
        pending=false;
        View priorListFocus=lists.findFocus();String focusedList=priorListFocus==null?"":String.valueOf(priorListFocus.getTag());boolean cardHadFocus=cards.findFocus()!=null;statusText.setText(status);lists.removeAllViews();listButtons.clear();cards.removeAllViews();
        if(snapshot==null){detail.setText(status);if(cardHadFocus||priorListFocus!=null)refreshButton.requestFocus();overflow();return;}
        if(snapshot.lists.isEmpty()){detail.setText(snapshot.missingSelection?R.string.hb_notice_list_missing:R.string.hb_trello_empty);if(cardHadFocus||priorListFocus!=null)refreshButton.requestFocus();overflow();return;}
        TrelloBoardSnapshot.BoardList initial=snapshot.lists.get(0);
        for(TrelloBoardSnapshot.BoardList list:snapshot.lists)if(list.id.equals(selectedList))initial=list;
        if(!initial.id.equals(selectedList))selectedCard="";selectedList=initial.id;
        for(TrelloBoardSnapshot.BoardList list:snapshot.lists){
            Button button=host.button(list.name+" · "+list.cards.size(),()->showList(list,false));
            button.setTextSize(18);button.setTag(list.id);listButtons.put(list.id,button);
            button.setOnFocusChangeListener((v,focused)->button.setBackground(host.background(focused||button.isSelected())));
            lists.addView(button,new LinearLayout.LayoutParams(-2,host.dp(48)));if(list.id.equals(focusedList))button.requestFocus();
        }
        showList(initial,cardHadFocus);if(priorListFocus!=null&&lists.findFocus()==null&&!listButtons.isEmpty())listButtons.values().iterator().next().requestFocus();
        root.post(this::overflow);
    }
    private void overflow(){
        leftMore.setVisibility(listsScroll.canScrollHorizontally(-1)?View.VISIBLE:View.INVISIBLE);
        rightMore.setVisibility(listsScroll.canScrollHorizontally(1)?View.VISIBLE:View.INVISIBLE);
        upMore.setVisibility(cardScroll.canScrollVertically(-1)?View.VISIBLE:View.GONE);
        downMore.setVisibility(cardScroll.canScrollVertically(1)?View.VISIBLE:View.GONE);
    }
    private void showList(TrelloBoardSnapshot.BoardList list,boolean restoreFocus){
        if(!list.id.equals(selectedList))selectedCard="";selectedList=list.id;cards.removeAllViews();
        for(java.util.Map.Entry<String,Button> entry:listButtons.entrySet()){Button button=entry.getValue();button.setSelected(entry.getKey().equals(selectedList));button.setBackground(host.background(button.isSelected()||button.hasFocus()));}
        if(list.cards.isEmpty()){detail.setText(R.string.hb_trello_empty_list);if(restoreFocus){Button selected=listButtons.get(selectedList);if(selected!=null)selected.requestFocus();}root.post(this::overflow);return;}
        TrelloBoardSnapshot.Card chosen=list.cards.get(0);Button first=null,focus=null;
        for(TrelloBoardSnapshot.Card card:list.cards){
            Button button=host.button(card.name,()->host.details(card.name,describe(card)));
            button.setTextSize(18);if(first==null)first=button;
            if(card.id.equals(selectedCard)){chosen=card;focus=button;}
            button.setOnFocusChangeListener((view,focused)->{button.setBackground(host.background(focused));if(focused){selectedCard=card.id;detail.setText(describe(card));}});
            cards.addView(button,new LinearLayout.LayoutParams(-1,host.dp(55)));
        }
        selectedCard=chosen.id;detail.setText(describe(chosen));
        if(restoreFocus){Button target=focus==null?first:focus;if(target!=null)target.requestFocus();}root.post(this::overflow);
    }
    private String describe(TrelloBoardSnapshot.Card card){
        String description=card.description.isEmpty()?host.activity.getString(R.string.hb_trello_no_description):card.description;
        String due=card.due;
        if(!due.isEmpty())try{java.util.Date date=java.util.Date.from(java.time.Instant.parse(due));due=android.text.format.DateFormat.getDateFormat(host.activity).format(date)+" "+android.text.format.DateFormat.getTimeFormat(host.activity).format(date);}catch(java.time.DateTimeException ignored){}
        return card.name+"\n\n"+description+(due.isEmpty()?"":"\n\n"+host.activity.getString(R.string.hb_trello_due,due));
    }
    public void detailsClosed(){if(pending)update(pendingBoard,pendingStatus,false);}
    public View view(){return root;}
    public Bundle state(){Bundle state=new Bundle();state.putString("list",selectedList);state.putString("card",selectedCard);return state;}
}
