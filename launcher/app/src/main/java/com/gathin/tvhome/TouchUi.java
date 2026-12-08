package com.gathin.tvhome;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.util.function.*;

/** Presentation follows the device, never the most recently used input. */
final class TouchUi {
    static boolean television(Context c){return (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_TYPE_MASK)==Configuration.UI_MODE_TYPE_TELEVISION
        ||c.getPackageManager().hasSystemFeature("android.hardware.type.television")||c.getPackageManager().hasSystemFeature("android.software.leanback");}
    static void ownGesture(View view){view.setTag(R.id.touch_gesture_owner,Boolean.TRUE);}
    static boolean owns(View v){return Boolean.TRUE.equals(v.getTag(R.id.touch_gesture_owner))||v instanceof AbsSeekBar||v instanceof EditText
        ||v instanceof HorizontalScrollView||v instanceof android.webkit.WebView||v instanceof android.appwidget.AppWidgetHostView;}
    static boolean protectedAt(View v,float x,float y){if(owns(v))return true;
        if(v instanceof ViewGroup g)for(int i=g.getChildCount()-1;i>=0;i--){View child=g.getChildAt(i);if(child.getVisibility()!=View.VISIBLE)continue;
            float cx=x+v.getScrollX()-child.getLeft()-child.getTranslationX(),cy=y+v.getScrollY()-child.getTop()-child.getTranslationY();
            if(cx>=0&&cy>=0&&cx<child.getWidth()&&cy<child.getHeight()&&protectedAt(child,cx,cy))return true;
        }return false;}
    /** Direction lock cancels the original child's press; nested interactive content is excluded. */
    static final class Pager extends FrameLayout {
        private final IntConsumer change;private final BooleanSupplier enabled,motion;
        private final float slop,distance;private float x,y;private int axis;private boolean blocked;private VelocityTracker velocity;
        Pager(Context c,IntConsumer change,BooleanSupplier enabled,BooleanSupplier motion){super(c);this.change=change;this.enabled=enabled;this.motion=motion;
            slop=ViewConfiguration.get(c).getScaledTouchSlop();distance=48*c.getResources().getDisplayMetrics().density;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
        private void clear(){axis=0;blocked=false;if(velocity!=null){velocity.recycle();velocity=null;}if(getChildCount()>0)getChildAt(0).setTranslationX(0);}
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){clear();x=e.getX();y=e.getY();blocked=!enabled.getAsBoolean()||protectedAt(this,x,y);velocity=VelocityTracker.obtain();velocity.addMovement(e);}
            else if(e.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN){blocked=true;axis=2;}
            else if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&!blocked&&axis==0){float dx=Math.abs(e.getX()-x),dy=Math.abs(e.getY()-y);if(dy>slop&&dy>dx)axis=2;else if(dx>slop*2&&dx>dy*1.5f)axis=1;}
            if(e.getActionMasked()==MotionEvent.ACTION_CANCEL){clear();return false;}
            if(e.getActionMasked()==MotionEvent.ACTION_UP&&axis!=1){clear();return false;}
            return !blocked&&axis==1;}
        @Override public boolean onTouchEvent(MotionEvent e){
            // When no child consumes DOWN, ViewGroup dispatches subsequent events
            // directly here without calling onInterceptTouchEvent again.
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&!blocked&&axis==0){float dx=Math.abs(e.getX()-x),dy=Math.abs(e.getY()-y);if(dy>slop&&dy>dx)axis=2;else if(dx>slop*2&&dx>dy*1.5f)axis=1;}
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN)return true;
            if(velocity!=null)velocity.addMovement(e);
            if(e.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN){blocked=true;axis=2;}
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&axis==1&&!blocked&&motion.getAsBoolean()&&getChildCount()>0)getChildAt(0).setTranslationX((e.getX()-x)*.35f);
            if(e.getActionMasked()==MotionEvent.ACTION_UP){float dx=e.getX()-x,dy=e.getY()-y;float speed=0;if(velocity!=null){velocity.computeCurrentVelocity(1000);speed=velocity.getXVelocity();}
                boolean commit=axis==1&&!blocked&&enabled.getAsBoolean()&&Math.abs(dx)>slop*2&&Math.abs(dx)>Math.abs(dy)*1.5f&&(Math.abs(dx)>=distance||Math.abs(speed)>distance*12);
                clear();if(commit)change.accept(dx<0?1:-1);else performClick();
            }else if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)clear();return true;}
        @Override public boolean performClick(){super.performClick();return true;}
        @Override protected void onDetachedFromWindow(){clear();super.onDetachedFromWindow();}
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n){super.onInitializeAccessibilityNodeInfo(n);n.setScrollable(enabled.getAsBoolean());if(enabled.getAsBoolean()){n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);}}
        @Override public boolean performAccessibilityAction(int action,Bundle args){if(enabled.getAsBoolean()&&(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD||action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)){change.accept(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1:-1);return true;}return super.performAccessibilityAction(action,args);}
    }
}
