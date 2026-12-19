package com.gathin.tvhome;

import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;
import org.json.*;

/** One explicit draft, shared by widget kinds; no source fetch or playback side effects. */
final class AppearanceEditor extends DashboardDialog {
    private final Activity activity;private final String key;private final PaletteColors palette;private final int inheritedOpacity;private final Consumer<WidgetAppearance> save;
    private final CheckBox inheritColor,inheritOpacity;private final EditText color;private final SeekBar opacity;private final Spinner icons;private final TextView preview,error;
    private final String[] iconValues={"auto","none","pin","home","cup","star","list"};
    AppearanceEditor(Activity activity,String key,String title,WidgetAppearance appearance,PaletteColors palette,int inheritedOpacity,Bundle state,Consumer<WidgetAppearance> save){
        super(activity);this.activity=activity;this.key=key;this.palette=palette;this.inheritedOpacity=inheritedOpacity;this.save=save;
        requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout root=column();root.setBackgroundColor(palette.surface);root.setPadding(20,16,20,16);setContentView(root);
        root.addView(text(activity.getString(R.string.hb_notice_appearance)+" · "+title));ScrollView scroll=new ScrollView(activity);LinearLayout fields=column();scroll.addView(fields);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        preview=text(activity.getString(R.string.hb_notice_preview));preview.setMinHeight(dp(80));preview.setPadding(dp(6),dp(6),dp(6),dp(6));fields.addView(preview);
        fields.addView(text(activity.getString(R.string.hb_notice_icon)));icons=new Spinner(activity);String[] names={t(R.string.hb_notice_automatic),t(R.string.hb_notice_none),t(R.string.hb_notice_pin),t(R.string.hb_notice_home),t(R.string.hb_notice_cup),t(R.string.hb_notice_star),t(R.string.hb_notice_list)};icons.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,names));icons.setContentDescription(t(R.string.hb_notice_icon));fields.addView(icons);for(int i=0;i<iconValues.length;i++)if(iconValues[i].equals(appearance.icon))icons.setSelection(i);
        inheritColor=new CheckBox(activity);inheritColor.setText(t(R.string.hb_notice_inherit_color));inheritColor.setTextColor(palette.text);inheritColor.setChecked(appearance.color==null);fields.addView(inheritColor);
        fields.addView(text(t(R.string.hb_notice_color)));color=TextEntry.field(activity,palette,t(R.string.hb_notice_color));color.setSingleLine();color.setTextColor(palette.text);color.setContentDescription(t(R.string.hb_notice_color));color.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(7)});color.setText(String.format(java.util.Locale.ROOT,"#%06X",(appearance.color==null?palette.surface:appearance.color)&0xffffff));fields.addView(color);
        inheritOpacity=new CheckBox(activity);inheritOpacity.setText(t(R.string.hb_notice_inherit_opacity));inheritOpacity.setTextColor(palette.text);inheritOpacity.setChecked(appearance.opacity==null);fields.addView(inheritOpacity);fields.addView(text(t(R.string.hb_notice_opacity)));opacity=new SeekBar(activity);opacity.setMax(100);opacity.setProgress(appearance.opacity(inheritedOpacity));opacity.setContentDescription(t(R.string.hb_notice_opacity));opacity.setMinimumHeight(dp(48));fields.addView(opacity);
        if(AndroidWidgetSpec.key(key))fields.addView(text(t(R.string.hb_notice_provider_limit)));error=text("");fields.addView(error);
        LinearLayout actions=new LinearLayout(activity);actions.addView(button(t(R.string.hb_wc_save),()->{try{save.accept(candidate());dismiss();}catch(Exception e){error.setText(e.getMessage());}}));actions.addView(button(t(R.string.hb_cancel),this::dismiss));actions.addView(button(t(R.string.hb_notice_defaults),()->{icons.setSelection(0);inheritColor.setChecked(true);inheritOpacity.setChecked(true);update();}));root.addView(actions);
        inheritColor.setOnCheckedChangeListener((b,c)->update());inheritOpacity.setOnCheckedChangeListener((b,c)->update());opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){update();}});
        color.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int n){}public void onTextChanged(CharSequence s,int a,int b,int c){update();}public void afterTextChanged(android.text.Editable e){}});
        icons.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> p){}public void onItemSelected(android.widget.AdapterView<?> p,View v,int n,long id){update();}});
        if(state!=null){icons.setSelection(state.getInt("icon"));color.setText(state.getString("color"));inheritColor.setChecked(state.getBoolean("inheritColor"));inheritOpacity.setChecked(state.getBoolean("inheritOpacity"));opacity.setProgress(state.getInt("opacity"));}update();
    }
    private String t(int id){return activity.getString(id);}private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout p=new LinearLayout(activity);p.setOrientation(LinearLayout.VERTICAL);return p;}
    private TextView text(String s){TextView t=new TextView(activity);t.setText(s);t.setTextSize(18);t.setTextColor(palette.text);return t;}
    private Button button(String s,Runnable run){Button b=new Button(activity);b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->run.run());return b;}
    private WidgetAppearance candidate()throws JSONException{JSONObject j=new JSONObject().put("icon",iconValues[icons.getSelectedItemPosition()]);if(!inheritColor.isChecked())j.put("color",color.getText().toString());if(!inheritOpacity.isChecked())j.put("opacity",opacity.getProgress());return WidgetAppearance.parse(j);}
    private void update(){if(color==null||opacity==null||preview==null)return;color.setEnabled(!inheritColor.isChecked());opacity.setEnabled(!inheritOpacity.isChecked());try{WidgetAppearance a=candidate();PaletteColors p=a.palette(palette);UiBackgroundDrawable fill=new UiBackgroundDrawable(p.surface);fill.setFillOpacity(a.opacity(inheritedOpacity));fill.setCornerRadius(dp(12));preview.setBackground(fill);preview.setTextColor(p.text);preview.setText(t(R.string.hb_notice_preview)+" · "+a.opacity(inheritedOpacity)+"%");String glyph=a.glyph(key);TouchIcon icon=glyph.isEmpty()?null:new TouchIcon(glyph,p.text);if(icon!=null)icon.setBounds(0,0,dp(24),dp(24));preview.setCompoundDrawables(icon,null,null,null);error.setText("");}catch(Exception ignored){error.setText(t(R.string.hb_notice_color));}}
    Bundle draft(){Bundle b=new Bundle();b.putInt("icon",icons.getSelectedItemPosition());b.putString("color",color.getText().toString());b.putBoolean("inheritColor",inheritColor.isChecked());b.putBoolean("inheritOpacity",inheritOpacity.isChecked());b.putInt("opacity",opacity.getProgress());return b;}
    void open(){show();setDashboardLayout(Math.max(dp(280),Math.min(dp(720),DashboardDialogs.width(activity)-dp(24))),DashboardDialogs.height(activity)-dp(24));}
}
