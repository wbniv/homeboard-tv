package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Rect;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;

/** An isolated draft. Drag by a handle; equivalents are available without dragging. */
final class TouchArrangement extends LinearLayout {
    private final PaletteColors palette;private final TouchLayout draft;private final Function<String,String> title;private final java.util.function.BiPredicate<String,Integer> allowed;
    private final ScrollView scroll;private final LinearLayout list;private final Map<String,View> cards=new LinkedHashMap<>();
    TouchArrangement(Context c,PaletteColors palette,TouchLayout draft,Function<String,String> title,Runnable done,Runnable cancel,BooleanSupplier dirty,java.util.function.BiPredicate<String,Integer> allowed){super(c);this.palette=palette;this.draft=draft;this.title=title;this.allowed=allowed;setOrientation(VERTICAL);
        LinearLayout header=new LinearLayout(c);header.setGravity(Gravity.CENTER_VERTICAL);header.addView(button(c.getString(R.string.hb_back),cancel));TextView heading=text(c.getString(R.string.hb_touch_arrange),20);androidx.core.view.ViewCompat.setAccessibilityHeading(heading,true);header.addView(heading,new LayoutParams(0,-2,1));addView(header);
        scroll=new ScrollView(c);list=new LinearLayout(c);list.setOrientation(VERTICAL);list.setPadding(dp(12),dp(8),dp(12),dp(8));scroll.addView(list);addView(scroll,new LayoutParams(-1,0,1));
        LinearLayout footer=new LinearLayout(c);footer.setPadding(dp(8),dp(8),dp(8),dp(8));footer.addView(button(c.getString(R.string.hb_cancel),cancel),new LayoutParams(0,-2,1));footer.addView(button(c.getString(R.string.hb_done),done),new LayoutParams(0,-2,1));addView(footer);populate();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView v=new TextView(getContext());v.setText(s);v.setTextSize(size);v.setTextColor(palette.text);v.setPadding(dp(8),dp(8),dp(8),dp(8));return v;}
    private Button button(String s,Runnable action){Button v=new Button(getContext());v.setAllCaps(false);v.setText(s);v.setTextSize(16);v.setTextColor(palette.text);v.setMinHeight(dp(48));v.setMinWidth(0);v.setMinimumWidth(0);v.setOnClickListener(w->action.run());return v;}
    private void populate(){int saved=scroll.getScrollY();list.removeAllViews();cards.clear();
        for(String key:new ArrayList<>(draft.order)){LinearLayout card=new LinearLayout(getContext());card.setOrientation(VERTICAL);card.setPadding(dp(8),dp(8),dp(8),dp(12));card.setBackgroundColor(palette.raised);cards.put(key,card);
            LinearLayout header=new LinearLayout(getContext());header.setGravity(Gravity.CENTER_VERTICAL);
            Button handle=button("⠿",()->moveMenu(key));handle.setContentDescription(getContext().getString(R.string.hb_touch_drag,title.apply(key)));header.addView(handle,new LayoutParams(dp(48),dp(48)));
            header.addView(text(title.apply(key),18),new LayoutParams(0,-2,1));Button menu=button("⋮",()->moveMenu(key));menu.setContentDescription(getContext().getString(R.string.hb_touch_widget_actions,title.apply(key)));header.addView(menu,new LayoutParams(dp(48),dp(48)));card.addView(header);
            handle.setOnTouchListener(new View.OnTouchListener(){float startY;boolean dragging;public boolean onTouch(View v,MotionEvent e){switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:startY=e.getRawY();dragging=false;scroll.requestDisallowInterceptTouchEvent(true);return true;
                case MotionEvent.ACTION_MOVE:dragging|=Math.abs(e.getRawY()-startY)>ViewConfiguration.get(getContext()).getScaledTouchSlop();card.setAlpha(.6f);Rect viewport=new Rect();scroll.getGlobalVisibleRect(viewport);if(e.getRawY()<viewport.top+dp(40))scroll.scrollBy(0,-dp(20));if(e.getRawY()>viewport.bottom-dp(40))scroll.scrollBy(0,dp(20));return true;
                case MotionEvent.ACTION_UP:scroll.requestDisallowInterceptTouchEvent(false);card.setAlpha(1);if(dragging){for(var entry:cards.entrySet()){Rect r=new Rect();entry.getValue().getGlobalVisibleRect(r);if(r.contains((int)e.getRawX(),(int)e.getRawY())){draft.move(key,draft.order.indexOf(entry.getKey()));break;}}populate();}else v.performClick();return true;
                case MotionEvent.ACTION_CANCEL:scroll.requestDisallowInterceptTouchEvent(false);card.setAlpha(1);return true;default:return true;}}});
            RadioGroup sizes=new RadioGroup(getContext());sizes.setOrientation(getResources().getConfiguration().screenWidthDp>480?HORIZONTAL:VERTICAL);String[] sizeNames={getContext().getString(R.string.hb_touch_small),getContext().getString(R.string.hb_touch_regular),getContext().getString(R.string.hb_touch_wide)};
            for(int i=0;i<3;i++){final int size=i;RadioButton b=new RadioButton(getContext());b.setText(sizeNames[i]);b.setTextColor(palette.text);b.setMinHeight(dp(48));b.setChecked(draft.size(key)==i);b.setEnabled(allowed.test(key,i));b.setOnClickListener(v->draft.sizes.put(key,size));sizes.addView(b);}card.addView(sizes);
            TextView resize=text(getContext().getString(R.string.hb_resize)+" ↔",14);resize.setContentDescription(getContext().getString(R.string.hb_resize));resize.setMinHeight(dp(48));resize.setOnTouchListener(new View.OnTouchListener(){float x;public boolean onTouch(View v,MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_DOWN){x=e.getX();scroll.requestDisallowInterceptTouchEvent(true);return true;}if(e.getActionMasked()==MotionEvent.ACTION_UP){scroll.requestDisallowInterceptTouchEvent(false);if(Math.abs(e.getX()-x)>dp(48)){int next=Math.max(0,Math.min(2,draft.size(key)+(e.getX()>x?1:-1)));if(allowed.test(key,next))draft.sizes.put(key,next);populate();}else v.performClick();return true;}if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)scroll.requestDisallowInterceptTouchEvent(false);return true;}});resize.setOnClickListener(v->sizes.requestFocus());card.addView(resize);
            LinearLayout page=new LinearLayout(getContext());page.setGravity(Gravity.CENTER_VERTICAL);page.addView(text(getContext().getString(R.string.hb_touch_destination),14));Spinner picker=new Spinner(getContext());List<String> labels=new ArrayList<>();int count=Math.min(100,draft.pageCount()+1);for(int i=0;i<count;i++)labels.add(getContext().getString(R.string.hb_touch_page,i+1,count));picker.setAdapter(new ArrayAdapter<>(getContext(),android.R.layout.simple_spinner_dropdown_item,labels));picker.setSelection(draft.page(key));picker.setContentDescription(getContext().getString(R.string.hb_touch_destination));picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int pos,long id){draft.pages.put(key,pos);}});page.addView(picker,new LayoutParams(0,dp(48),1));card.addView(page);
            LayoutParams lp=new LayoutParams(-1,-2);lp.bottomMargin=dp(12);list.addView(card,lp);
        }scroll.post(()->scroll.scrollTo(0,saved));
    }
    private void moveMenu(String key){String[] labels={getContext().getString(R.string.hb_touch_before),getContext().getString(R.string.hb_touch_after)};new android.app.AlertDialog.Builder(getContext()).setTitle(title.apply(key)).setItems(labels,(d,i)->{draft.move(key,draft.order.indexOf(key)+(i==0?-1:1));populate();}).show();}
}
