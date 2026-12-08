package com.gathin.tvhome;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.widget.Toast;

/** Consent is always attended and never persisted/replayed across process recreation. */
public final class ScopeCaptureConsent extends Activity {
    @Override public void onCreate(Bundle saved){super.onCreate(saved);
        if(Build.VERSION.SDK_INT<29){Toast.makeText(this,R.string.hb_scope_unavailable,Toast.LENGTH_LONG).show();finish();return;}
        if(saved!=null){finish();return;}
        new AlertDialog.Builder(this).setTitle(R.string.hb_scope_source).setMessage(R.string.hb_scope_consent)
            .setPositiveButton(R.string.hb_scope_enable,(d,w)->permission()).setNegativeButton(R.string.hb_cancel,(d,w)->finish()).setOnCancelListener(d->finish()).show();
    }
    private void permission(){if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},42);else projection();}
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){super.onRequestPermissionsResult(code,permissions,grants);if(code==42){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)projection();else finish();}}
    private void projection(){try{startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),43);}catch(RuntimeException e){Toast.makeText(this,R.string.hb_scope_unavailable,Toast.LENGTH_LONG).show();finish();}}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==43){if(result==RESULT_OK&&data!=null){try{startForegroundService(new Intent(this,ScopeCaptureService.class).putExtra("result",result).putExtra("consent",data));}catch(RuntimeException e){Toast.makeText(this,R.string.hb_scope_unavailable,Toast.LENGTH_LONG).show();}}finish();}}
}
