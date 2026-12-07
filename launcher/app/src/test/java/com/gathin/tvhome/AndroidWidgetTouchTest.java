package com.gathin.tvhome;

import android.app.Activity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class AndroidWidgetTouchTest {
    @Test public void providerActionDoesNotExpandAndHostKeyboardClickStillWorks() {
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        AndroidWidgetTile tile=new AndroidWidgetTile(activity);tile.providerLive=true;
        tile.setOrientation(LinearLayout.VERTICAL);
        int[] actions={0,0};tile.setOnClickListener(v->actions[0]++);
        Button child=new Button(activity);child.setOnClickListener(v->actions[1]++);
        tile.addView(child,new LinearLayout.LayoutParams(300,100));activity.setContentView(tile);
        tile.measure(View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY));tile.layout(0,0,300,300);
        gesture(tile,50,50,MotionEvent.ACTION_UP);
        assertEquals(1,actions[1]);assertEquals(0,actions[0]);
        tile.performClick();assertEquals(1,actions[0]);
        child.setEnabled(false);gesture(tile,50,50,MotionEvent.ACTION_UP);
        assertEquals(1,actions[1]);assertEquals(1,actions[0]);
        gesture(tile,50,250,MotionEvent.ACTION_UP);
        assertEquals(1,actions[0]);
        child.setEnabled(true);gesture(tile,50,50,MotionEvent.ACTION_CANCEL);
        assertEquals(1,actions[1]);assertEquals(1,actions[0]);
    }
    private void gesture(View view,float x,float y,int end) {
        MotionEvent down=MotionEvent.obtain(100,100,MotionEvent.ACTION_DOWN,x,y,0);
        MotionEvent up=MotionEvent.obtain(100,180,end,x,y,0);
        view.dispatchTouchEvent(down);view.dispatchTouchEvent(up);down.recycle();up.recycle();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }
}
