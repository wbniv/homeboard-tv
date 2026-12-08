package com.gathin.tvhome;

import android.content.Context;
import android.content.res.Configuration;
import android.view.*;

/** Presentation follows the device, never the most recently used input. */
final class TouchUi {
    static boolean television(Context c){return (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_TYPE_MASK)==Configuration.UI_MODE_TYPE_TELEVISION
        ||c.getPackageManager().hasSystemFeature("android.hardware.type.television")||c.getPackageManager().hasSystemFeature("android.software.leanback");}
    /** Install only on a page band or blank parent. A child consuming DOWN owns its entire gesture. */
    static final class PageSwipe implements View.OnTouchListener {
        private final java.util.function.IntConsumer page;private final float slop;private float x,y;private boolean tracking;
        PageSwipe(Context c,java.util.function.IntConsumer page){this.page=page;slop=ViewConfiguration.get(c).getScaledTouchSlop();}
        public boolean onTouch(View v,MotionEvent e){switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:x=e.getX();y=e.getY();tracking=true;return true;
            case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_CANCEL:tracking=false;return true;
            case MotionEvent.ACTION_UP:if(tracking){float dx=e.getX()-x,dy=e.getY()-y;if(Math.abs(dx)>Math.max(slop*3,48*v.getResources().getDisplayMetrics().density)&&Math.abs(dx)>Math.abs(dy)*1.5f)page.accept(dx<0?1:-1);else v.performClick();}tracking=false;return true;
            default:return tracking;
        }}
    }
}
