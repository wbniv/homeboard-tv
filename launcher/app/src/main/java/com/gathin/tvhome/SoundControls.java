package com.gathin.tvhome;

import android.app.AlertDialog;
import android.widget.*;

final class SoundControls {
    private static final double[][] PRESETS={{0,0,0,0,0,0,0,0,0,0},{-3,-2,-1,-1,0,1,2,1,0,-1},{0,1,2,1,0,0,-1,-1,-1,-2},{2,3,2,1,0,0,0,0,0,0},{0,0,0,0,0,0,-1,-2,-3,-3}};
    static AlertDialog show(WidgetExpansion host){
        if(AudioSignalHub.INSTANCE.source()!=AudioSignalHub.Source.HOMEBOARD)return null;
        SoundSettings settings=SoundSettings.get(host.activity);Object owner=new Object();SoundEq.Profile initial=settings.begin(owner);if(initial==null)return null;
        double[] gains=initial.gains.clone();boolean[] bypass={initial.bypass};boolean[] updating={false};
        WidgetExpansion.Controls prompt=host.prompt();
        LinearLayout body=prompt.column();ScrollView scroll=new ScrollView(prompt.context);scroll.addView(body);
        TextView status=prompt.text("",16);body.addView(status);
        Runnable describe=()->{double trim=settings.curve==null?1:settings.curve.trim;status.setText(host.activity.getString(settings.supported?R.string.hb_eq_preview:R.string.hb_eq_unavailable)+"\n"+host.activity.getString(R.string.hb_eq_levels,-20*Math.log10(trim),settings.reduction));};
        Runnable preview=()->{settings.preview(owner,new SoundEq.Profile(gains,bypass[0]));describe.run();};
        CheckBox check=new CheckBox(prompt.context);check.setText(R.string.hb_eq_bypass);check.setTextColor(host.palette.text);check.setChecked(bypass[0]);body.addView(check);check.setOnCheckedChangeListener((v,value)->{bypass[0]=value;if(!updating[0])preview.run();});
        SeekBar[] sliders=new SeekBar[10];TextView[] labels=new TextView[10];
        Runnable sync=()->{updating[0]=true;check.setChecked(bypass[0]);for(int i=0;i<10;i++){sliders[i].setProgress((int)(gains[i]*2+24));labels[i].setText(host.activity.getString(R.string.hb_eq_band,SoundEq.HZ[i],gains[i]));}updating[0]=false;describe.run();};
        Button presets=prompt.button(R.string.hb_eq_presets,()->new AlertDialog.Builder(prompt.context).setTitle(R.string.hb_eq_presets).setItems(R.array.hb_eq_presets,(d,which)->{System.arraycopy(PRESETS[which],0,gains,0,10);bypass[0]=false;sync.run();preview.run();}).show());body.addView(presets);
        for(int i=0;i<10;i++){final int band=i;TextView label=prompt.text("",16);labels[i]=label;body.addView(label);SeekBar slider=new SeekBar(prompt.context);sliders[i]=slider;slider.setMax(48);slider.setKeyProgressIncrement(1);slider.setMinimumHeight(prompt.dp(48));slider.setContentDescription(host.activity.getString(R.string.hb_eq_band,SoundEq.HZ[i],gains[i]));slider.setEnabled(settings.rate==0||SoundEq.HZ[i]<settings.rate*.45);body.addView(slider,new LinearLayout.LayoutParams(-1,prompt.dp(48)));slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar v){}public void onStopTrackingTouch(SeekBar v){}public void onProgressChanged(SeekBar v,int p,boolean user){gains[band]=(p-24)/2.0;String text=host.activity.getString(R.string.hb_eq_band,SoundEq.HZ[band],gains[band]);label.setText(text);v.setContentDescription(text);if(user&&!updating[0])preview.run();}});}
        Button undo=prompt.button(R.string.hb_eq_undo,()->{SoundEq.Profile p=settings.undo(owner);if(p!=null){System.arraycopy(p.gains,0,gains,0,10);bypass[0]=p.bypass;sync.run();}});undo.setEnabled(settings.canUndo());body.addView(undo);
        sync.run();
        AlertDialog dialog=new AlertDialog.Builder(prompt.context).setTitle(R.string.hb_eq_title).setView(scroll).setPositiveButton(R.string.hb_eq_save,(d,w)->settings.finish(owner,true)).setNegativeButton(R.string.hb_cancel,null).create();
        android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable tick=new Runnable(){public void run(){describe.run();for(int i=0;i<10;i++)sliders[i].setEnabled(settings.supported&&(settings.rate==0||SoundEq.HZ[i]<settings.rate*.45));handler.postDelayed(this,500);}};
        dialog.setOnDismissListener(d->{handler.removeCallbacksAndMessages(null);settings.finish(owner,false);});dialog.show();handler.post(tick);return dialog;
    }
}
