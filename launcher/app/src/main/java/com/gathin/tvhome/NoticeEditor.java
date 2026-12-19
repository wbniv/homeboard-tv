package com.gathin.tvhome;

import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Local noticeboard draft. Rotation retains even unfinished message text. */
final class NoticeEditor extends DashboardDialog {
    private final Activity activity;private final PaletteColors palette;private final JSONObject book;private final BiConsumer<JSONObject,String> save;private final LinearLayout root;
    private String boardId,selected="",form="";private boolean archived;private EditText bodyInput,titleInput;private CheckBox pinInput;
    NoticeEditor(Activity a,JSONObject boards,String boardId,PaletteColors palette,Bundle state,BiConsumer<JSONObject,String> save){
        super(a);activity=a;this.palette=palette;this.save=save;this.boardId=boardId;
        try{book=new JSONObject(state==null?boards.toString():state.getString("book"));}catch(Exception e){throw new IllegalArgumentException(e);}
        requestWindowFeature(Window.FEATURE_NO_TITLE);root=column();root.setPadding(20,16,20,16);root.setBackgroundColor(palette.surface);setContentView(root);
        setOnKeyListener((d,k,e)->{if(k==KeyEvent.KEYCODE_BACK||k==KeyEvent.KEYCODE_ESCAPE){if(e.getAction()==KeyEvent.ACTION_UP){if(!form.isEmpty()){form="";main();}else dismiss();}return true;}return false;});
        if(state!=null){this.boardId=state.getString("boardId");selected=state.getString("selected","");archived=state.getBoolean("archived");form=state.getString("form","");}
        if(form.equals("message")){message(selected);bodyInput.setText(state.getString("text",""));pinInput.setChecked(state.getBoolean("pin"));}else if(form.equals("board")){newBoard();titleInput.setText(state.getString("title",""));}else main();
    }
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}private String t(int id){return activity.getString(id);}
    private LinearLayout column(){LinearLayout p=new LinearLayout(activity);p.setOrientation(LinearLayout.VERTICAL);return p;}
    private TextView text(String s){TextView v=new TextView(activity);v.setText(s);v.setTextSize(18);v.setTextColor(palette.text);return v;}
    private Button button(LinearLayout p,String title,Runnable run){Button b=new Button(activity);b.setText(title);b.setAllCaps(false);b.setMinimumHeight(dp(48));b.setOnClickListener(v->{try{run.run();}catch(Exception e){Toast.makeText(activity,e.getMessage(),Toast.LENGTH_LONG).show();}});p.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;}
    private LinearLayout screen(String title){root.removeAllViews();root.addView(text(title));ScrollView scroll=new ScrollView(activity);LinearLayout p=column();scroll.addView(p);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));return p;}
    private JSONObject board(){return book.optJSONObject(boardId);}
    private void mutate(Runnable run){try{run.run();NoticeData.validate(book);main();}catch(Exception e){Toast.makeText(activity,e.getMessage(),Toast.LENGTH_LONG).show();}}
    private void putFlag(JSONObject note,String name,boolean value){try{note.put(name,value);note.put("edited",Math.max(System.currentTimeMillis(),note.optLong("created")));}catch(JSONException e){throw new IllegalStateException(e);}}
    private void main(){form="";LinearLayout p=screen(t(R.string.hb_notice_title));JSONObject b=board();if(b==null){p.addView(text(t(R.string.hb_notice_unavailable)));}else{
        p.addView(text(b.optString("title")));p.addView(text(t(R.string.hb_notice_local)));button(p,t(R.string.hb_notice_add),()->message(""));button(p,t(archived?R.string.hb_notice_title:R.string.hb_notice_archived),()->{archived=!archived;main();});
        java.util.List<JSONObject> notes=NoticeData.visible(b,archived);if(notes.isEmpty())p.addView(text(t(R.string.hb_notice_empty)));
        for(JSONObject n:notes)button(p,(n.optBoolean("pinned")?"⌖ ":"")+n.optString("body"),()->actions(n));}
        button(p,t(R.string.hb_notice_boards),this::boards);
        LinearLayout bottom=column();button(bottom,t(R.string.hb_wc_save),()->{try{NoticeData.validate(book);save.accept(new JSONObject(book.toString()),boardId);dismiss();}catch(Exception e){Toast.makeText(activity,e.getMessage(),Toast.LENGTH_LONG).show();}});button(bottom,t(R.string.hb_cancel),this::dismiss);root.addView(bottom);
    }
    private void actions(JSONObject note){selected=note.optString("id");form="actions";LinearLayout p=screen(t(R.string.hb_notice_message));p.addView(text(note.optString("body")));button(p,t(R.string.hb_notice_edit),()->message(selected));
        if(!archived){button(p,t(R.string.hb_notice_pinned)+" · "+t(note.optBoolean("pinned")?R.string.hb_on:R.string.hb_off),()->mutate(()->putFlag(note,"pinned",!note.optBoolean("pinned"))));for(int delta:new int[]{-1,1})button(p,t(delta<0?R.string.hb_notice_up:R.string.hb_notice_down),()->mutate(()->{try{NoticeData.move(board(),selected,delta);}catch(JSONException e){throw new IllegalStateException(e);}}));}
        button(p,t(archived?R.string.hb_notice_restore:R.string.hb_notice_archive),()->mutate(()->putFlag(note,"archived",!archived)));button(p,t(R.string.hb_back),this::main);
    }
    private void message(String id){form="message";selected=id;JSONObject n=board()==null?null:NoticeData.note(board(),id);LinearLayout p=screen(t(R.string.hb_notice_message));bodyInput=TextEntry.field(activity,palette,t(R.string.hb_notice_message));bodyInput.setTextColor(palette.text);bodyInput.setContentDescription(t(R.string.hb_notice_message));bodyInput.setMinLines(3);bodyInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);bodyInput.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4000)});bodyInput.setText(n==null?"":n.optString("body"));p.addView(bodyInput);pinInput=new CheckBox(activity);pinInput.setText(t(R.string.hb_notice_pinned));pinInput.setTextColor(palette.text);pinInput.setChecked(n!=null&&n.optBoolean("pinned"));p.addView(pinInput);
        button(p,t(R.string.hb_wc_done),()->{try{String body=bodyInput.getText().toString();if(body.trim().isEmpty()){bodyInput.setError(t(R.string.hb_notice_message));return;}NoticeData.put(board(),id.isEmpty()?UUID.randomUUID().toString():id,body,pinInput.isChecked(),System.currentTimeMillis());NoticeData.validate(book);main();}catch(Exception e){bodyInput.setError(e.getMessage());}});button(p,t(R.string.hb_cancel),this::main);bodyInput.requestFocus();
    }
    private void boards(){form="boards";LinearLayout p=screen(t(R.string.hb_notice_boards));for(java.util.Iterator<String> i=book.keys();i.hasNext();){String id=i.next();button(p,book.optJSONObject(id).optString("title"),()->{boardId=id;archived=false;main();});}button(p,t(R.string.hb_notice_new_board),this::newBoard);button(p,t(R.string.hb_back),this::main);}
    private void newBoard(){form="board";LinearLayout p=screen(t(R.string.hb_notice_new_board));titleInput=TextEntry.field(activity,palette,t(R.string.hb_notice_board_name));titleInput.setSingleLine();titleInput.setTextColor(palette.text);titleInput.setContentDescription(t(R.string.hb_notice_board_name));titleInput.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});p.addView(titleInput);button(p,t(R.string.hb_wc_done),()->{try{if(titleInput.getText().toString().trim().isEmpty()){titleInput.setError(t(R.string.hb_notice_board_name));return;}if(book.length()>=64)throw new IllegalStateException(t(R.string.hb_notice_unavailable));String id=UUID.randomUUID().toString();book.put(id,NoticeData.board(titleInput.getText().toString()));boardId=id;archived=false;main();}catch(Exception e){titleInput.setError(e.getMessage());}});button(p,t(R.string.hb_cancel),this::boards);}
    Bundle draft(){Bundle b=new Bundle();b.putString("book",book.toString());b.putString("boardId",boardId);b.putString("selected",selected);b.putBoolean("archived",archived);b.putString("form",form);if(form.equals("message")){b.putString("text",bodyInput.getText().toString());b.putBoolean("pin",pinInput.isChecked());}if(form.equals("board"))b.putString("title",titleInput.getText().toString());return b;}
    void open(){show();setDashboardLayout(Math.max(dp(280),Math.min(dp(800),DashboardDialogs.width(activity)-dp(24))),DashboardDialogs.height(activity)-dp(24));}
}
