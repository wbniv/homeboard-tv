package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.util.function.Consumer;

final class ScopeExpanded implements WidgetExpansion.Content {
    private final LinearLayout root;
    final ScopeWidgetView plot;
    private final WidgetExpansion host;
    private AlertDialog soundDialog;
    ScopeExpanded(WidgetExpansion host,ScopeSettings settings,boolean reduced,Consumer<ScopeSettings> save){
        this(host,settings,reduced,save,false);
    }
    ScopeExpanded(WidgetExpansion host,ScopeSettings settings,boolean reduced,Consumer<ScopeSettings> save,boolean analyzer){
        this.host=host;root=host.column();
        ScrollView scroll=new ScrollView(host.activity);LinearLayout body=host.column();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        plot=new ScopeWidgetView(host.activity,host.palette,host.opacity,reduced,true,settings,analyzer);body.addView(plot,new LinearLayout.LayoutParams(-1,host.dp(320)));
        TextView details=host.text("",17);body.addView(details);plot.changed=()->details.setText(plot.details());details.setText(plot.details());
        if(analyzer){Button tap=host.button(AudioSignalHub.INSTANCE.beforeEq?R.string.hb_eq_before:R.string.hb_eq_after,()->{});tap.setOnClickListener(v->{AudioSignalHub.INSTANCE.beforeEq(!AudioSignalHub.INSTANCE.beforeEq);tap.setText(AudioSignalHub.INSTANCE.beforeEq?R.string.hb_eq_before:R.string.hb_eq_after);});body.addView(tap);Button sound=host.button(R.string.hb_eq_title,()->{soundDialog=SoundControls.show(host);});body.addView(sound);plot.changed=()->{details.setText(plot.details()+"\n"+host.activity.getString(AudioSignalHub.INSTANCE.source()==AudioSignalHub.Source.HOMEBOARD?(AudioSignalHub.INSTANCE.beforeEq?R.string.hb_eq_before:R.string.hb_eq_after):R.string.hb_eq_external));tap.setEnabled(AudioSignalHub.INSTANCE.source()==AudioSignalHub.Source.HOMEBOARD);sound.setEnabled(AudioSignalHub.INSTANCE.source()==AudioSignalHub.Source.HOMEBOARD);};plot.changed.run();}
        Button freeze=host.button(R.string.hb_scope_freeze,()->{});
        freeze.setOnClickListener(v->{plot.freeze();freeze.setText(plot.frozen()?R.string.hb_scope_resume:R.string.hb_scope_freeze);details.setText(plot.details());});body.addView(freeze);
        if(reduced)body.addView(host.button(R.string.hb_scope_refresh,plot::refresh));
        Button window=host.button(host.activity.getString(R.string.hb_scope_window,settings.millis),()->{});
        window.setOnClickListener(v->{int ms=plot.settings.millis;plot.settings=new ScopeSettings(ms==20?50:ms==50?100:20,plot.settings.gain);save.accept(plot.settings);window.setText(host.activity.getString(R.string.hb_scope_window,plot.settings.millis));plot.refresh();});if(!analyzer)body.addView(window);
        Button gain=host.button(host.activity.getString(R.string.hb_scope_gain,settings.gain),()->{});
        gain.setOnClickListener(v->{int g=plot.settings.gain;plot.settings=new ScopeSettings(plot.settings.millis,g==1?2:g==2?4:1);save.accept(plot.settings);gain.setText(host.activity.getString(R.string.hb_scope_gain,plot.settings.gain));plot.invalidate();});if(!analyzer)body.addView(gain);
        body.addView(host.button(R.string.hb_scope_source,()->new AlertDialog.Builder(DashboardDialogs.window(host.activity)).setTitle(R.string.hb_scope_source).setMessage(R.string.hb_scope_shared)
            .setPositiveButton(R.string.hb_scope_homeboard,(d,w)->{ScopeCaptureService.stop(host.activity);AudioSignalHub.INSTANCE.select(AudioSignalHub.Source.HOMEBOARD);})
            .setNeutralButton(R.string.hb_scope_system,(d,w)->host.activity.startActivity(new Intent(host.activity,ScopeCaptureConsent.class)))
            .setNegativeButton(R.string.hb_cancel,null).show()));
    }
    public View view(){return root;}
    public Bundle state(){return new Bundle();}
    public boolean configurable(){return false;}
    public void active(boolean value){plot.active(value);if(!value&&soundDialog!=null){soundDialog.dismiss();soundDialog=null;}}
}
