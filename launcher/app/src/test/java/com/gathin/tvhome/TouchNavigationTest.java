package com.gathin.tvhome;

import android.app.Activity;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import java.util.*;
import java.util.function.IntConsumer;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w390dp-h844dp")
public class TouchNavigationTest {
    public static class Home extends MainActivity {@Override protected boolean automaticNativeDashboard(){return false;}}
    private org.robolectric.android.controller.ActivityController<Home> controller;private Home activity;
    @Before public void open(){
        var app=RuntimeEnvironment.getApplication();var prefs=app.getSharedPreferences("widget-home",0);prefs.edit().clear().commit();
        HomeLayout layout=new HomeLayout();layout.widgets.clear();layout.widgets.add(HomeLayout.GROCERY);layout.widgets.add(HomeLayout.GROCERY+":2");
        layout.homePositions.put(HomeLayout.GROCERY,new HomeLayout.HomePosition(0,0,0));layout.homePositions.put(HomeLayout.GROCERY+":2",new HomeLayout.HomePosition(1,0,0));
        prefs.edit().putString("layout",layout.encode()).putBoolean("single-screen-default-v1",true).commit();
        controller=Robolectric.buildActivity(Home.class).setup();activity=controller.get();idle();
    }
    @After public void close(){if(controller!=null)controller.pause().stop().destroy();}
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private View root(){return ReflectionHelpers.getField(activity,"root");}
    private void call(String method){ReflectionHelpers.callInstanceMethod(activity,method);idle();}
    private List<View> views(View root){List<View> all=new ArrayList<>();all.add(root);if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)all.addAll(views(g.getChildAt(i)));return all;}
    private View button(int string){String title=activity.getString(string);return views(root()).stream().filter(v->v instanceof android.widget.Button&&((TextView)v).getText().toString().equals(title)&&v.isShown()).findFirst().orElseThrow(()->new AssertionError("Missing "+title));}
    @Test public void visibleDestinationsAndPageControlsRestoreHome(){
        assertFalse(TouchUi.television(activity));assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,activity.getRequestedOrientation());
        assertFalse(button(R.string.hb_previous).isEnabled());button(R.string.hb_next).performClick();idle();assertEquals(1,(int)ReflectionHelpers.getField(activity,"homePage"));assertFalse(button(R.string.hb_next).isEnabled());
        button(R.string.hb_all_apps).performClick();idle();assertTrue((boolean)ReflectionHelpers.getField(activity,"allApps"));assertTrue(views(root()).stream().anyMatch(v->v instanceof EditText));
        button(R.string.hb_touch_home).performClick();idle();assertFalse((boolean)ReflectionHelpers.getField(activity,"allApps"));assertEquals(1,(int)ReflectionHelpers.getField(activity,"homePage"));
    }
    @Test public void settingsHaveAllRootRowsAndBackDoesNotCycleOptionPages(){
        button(R.string.hb_touch_settings).performClick();idle();assertTrue(views(root()).stream().noneMatch(v->v instanceof PieMenuView));
        assertNotNull(button(R.string.hb_cleanup_title));button(R.string.hb_appearance).performClick();idle();
        button(R.string.hb_back).performClick();idle();assertNotNull(button(R.string.hb_cleanup_title));button(R.string.hb_touch_close_settings).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));
    }
    @Test public void settingsCloseRestoresAppsAndSystemBackUsesTheSameParent(){
        button(R.string.hb_all_apps).performClick();idle();button(R.string.hb_touch_settings).performClick();idle();button(R.string.hb_appearance).performClick();idle();activity.onBackPressed();idle();assertNotNull(button(R.string.hb_cleanup_title));
        button(R.string.hb_touch_close_settings).performClick();idle();assertTrue((boolean)ReflectionHelpers.getField(activity,"allApps"));assertNull(ReflectionHelpers.getField(activity,"overlay"));
    }
    @Test public void closingAdjustmentCancelsPreviewAndDoesNotCommit(){
        int[] preview={70},commits={0};IntConsumer show=n->preview[0]=n,commit=n->commits[0]++;
        ReflectionHelpers.callInstanceMethod(activity,"startAdjustment",ReflectionHelpers.ClassParameter.from(String.class,activity.getString(R.string.hb_ui_opacity_70)),ReflectionHelpers.ClassParameter.from(int.class,70),ReflectionHelpers.ClassParameter.from(IntConsumer.class,show),ReflectionHelpers.ClassParameter.from(IntConsumer.class,commit));idle();
        SeekBar slider=(SeekBar)views(root()).stream().filter(v->v instanceof SeekBar).findFirst().orElseThrow();assertNotNull(slider);assertTrue(views(root()).stream().noneMatch(v->v instanceof PieMenuView));
        button(R.string.hb_touch_close_settings).performClick();idle();assertEquals(70,preview[0]);assertEquals(0,commits[0]);assertNull(ReflectionHelpers.getField(activity,"adjustmentCancel"));assertNull(ReflectionHelpers.getField(activity,"overlay"));
    }
    @Test @Config(qualifiers="w1000dp-h800dp") public void wideSettingsRetainCategoriesBesideTheSection(){button(R.string.hb_touch_settings).performClick();idle();button(R.string.hb_appearance).performClick();idle();assertNotNull(button(R.string.hb_cleanup_title));assertTrue(views(root()).stream().filter(v->v instanceof ScrollView).count()>=2);button(R.string.hb_touch_close_settings).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test @Config(qualifiers="w960dp-h540dp-television") public void televisionKeepsItsRemotePie(){assertTrue(TouchUi.television(activity));call("homeSettings");assertTrue(views(root()).stream().anyMatch(v->v instanceof PieMenuView));}
    @Test public void backgroundAndResumeKeepTheSettingsSection(){button(R.string.hb_touch_settings).performClick();idle();button(R.string.hb_appearance).performClick();idle();Object section=ReflectionHelpers.getField(activity,"activeMenu");controller.pause().stop().start().resume();idle();assertSame(section,ReflectionHelpers.getField(activity,"activeMenu"));button(R.string.hb_touch_close_settings).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test public void systemBackCancelsResizeWithoutSaving(){String before=activity.getSharedPreferences("widget-home",0).getString("layout","");ReflectionHelpers.callInstanceMethod(activity,"startResize",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.GROCERY));ReflectionHelpers.callInstanceMethod(activity,"changeResize",ReflectionHelpers.ClassParameter.from(int.class,KeyEvent.KEYCODE_DPAD_RIGHT));activity.onBackPressed();idle();assertFalse((boolean)ReflectionHelpers.getField(activity,"resizing"));assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));}
    @Test public void scaleCloseCancelsAndGridBackLeavesNoSelector(){String before=activity.getSharedPreferences("widget-home",0).getString("layout","");call("homeSettings");call("dashboardScaleSettings");assertTrue(views(root()).stream().anyMatch(v->v instanceof RadioButton));assertTrue(views(root()).stream().noneMatch(v->v instanceof PieMenuView));button(R.string.hb_touch_close_settings).performClick();idle();assertEquals(0,(int)ReflectionHelpers.getField(activity,"scalePreview"));assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));ReflectionHelpers.callInstanceMethod(activity,"showGridSelector",ReflectionHelpers.ClassParameter.from(boolean.class,true));idle();button(R.string.hb_back).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"gridSelector"));assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));}
    @Test public void leavingSettingsWithBackDoesNotAttachLaterWidgetMenus(){call("homeSettings");activity.onBackPressed();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));assertNull(ReflectionHelpers.getField(activity,"touchSettingsRoot"));call("touchWidgetActions");activity.onBackPressed();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test @Config(qualifiers="w500dp-h320dp") public void smallWindowEditorKeepsExitOutsideItsScrollableContent(){call("homeSettings");call("dashboardScaleSettings");View r=root();r.measure(View.MeasureSpec.makeMeasureSpec(500,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY));r.layout(0,0,500,320);View close=button(R.string.hb_touch_close_settings);for(android.view.ViewParent p=close.getParent();p!=null;p=p.getParent())assertFalse(p instanceof ScrollView);View save=button(R.string.hb_dashboard_scale_save);boolean scrollable=false;for(android.view.ViewParent p=save.getParent();p!=null;p=p.getParent())if(p instanceof ScrollView)scrollable=true;assertTrue(scrollable);button(R.string.hb_touch_close_settings).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test public void readOnlyDashboardCannotBeChangedThroughTouchShortcuts(){ReflectionHelpers.setField(activity,"layoutReadOnly",true);HomeLayout layout=ReflectionHelpers.getField(activity,"layout");layout.widgets.clear();ReflectionHelpers.callInstanceMethod(activity,"render",ReflectionHelpers.ClassParameter.from(int.class,0));idle();assertFalse(button(R.string.hb_touch_widgets).isEnabled());assertTrue(views(root()).stream().noneMatch(v->v instanceof Button&&((Button)v).getText().toString().equals(activity.getString(R.string.hb_add_widget))));call("touchWidgetActions");assertNull(ReflectionHelpers.getField(activity,"overlay"));call("homeSettings");assertNotNull(button(R.string.hb_device_settings));assertTrue(views(root()).stream().noneMatch(v->v instanceof Button&&((Button)v).getText().toString().equals(activity.getString(R.string.hb_appearance))));}
    @Test public void largeTextKeepsVisibleCloseAndNavigationTargets(){var resources=activity.getResources();var config=new android.content.res.Configuration(resources.getConfiguration());config.fontScale=2;resources.updateConfiguration(config,resources.getDisplayMetrics());ReflectionHelpers.callInstanceMethod(activity,"render",ReflectionHelpers.ClassParameter.from(int.class,0));idle();View r=root();r.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));r.layout(0,0,390,844);idle();button(R.string.hb_touch_settings).performClick();idle();r.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));r.layout(0,0,390,844);View close=button(R.string.hb_touch_close_settings);assertTrue(close.getHeight()>=48);assertTrue(close.getWidth()>=48);button(R.string.hb_touch_close_settings).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test public void swipeCommitsAtMostOnePageAndRejectsVerticalAndCanceledGestures(){
        int[] changes={0};View band=new View(activity);band.setOnTouchListener(new TouchUi.PageSwipe(activity,n->changes[0]+=n));
        swipe(band,240,30,20,31,MotionEvent.ACTION_UP);assertEquals(1,changes[0]);swipe(band,240,30,20,31,MotionEvent.ACTION_CANCEL);assertEquals(1,changes[0]);swipe(band,240,30,230,220,MotionEvent.ACTION_UP);assertEquals(1,changes[0]);
    }
    @Test public void widgetChildKeepsItsGestureInsteadOfPaging(){
        int[] changes={0},actions={0};LinearLayout parent=new LinearLayout(activity);parent.setOnTouchListener(new TouchUi.PageSwipe(activity,n->changes[0]+=n));Button child=new Button(activity);child.setOnClickListener(v->actions[0]++);parent.addView(child,new LinearLayout.LayoutParams(300,100));
        activity.setContentView(parent);parent.measure(View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(200,View.MeasureSpec.EXACTLY));parent.layout(0,0,300,200);
        swipe(parent,240,30,20,31,MotionEvent.ACTION_UP);assertEquals(0,changes[0]);
    }
    private void swipe(View v,float x,float y,float endX,float endY,int end){long now=SystemClock.uptimeMillis();for(MotionEvent e:new MotionEvent[]{MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,x,y,0),MotionEvent.obtain(now,now+100,MotionEvent.ACTION_MOVE,endX,endY,0),MotionEvent.obtain(now,now+200,end,endX,endY,0)}){v.dispatchTouchEvent(e);e.recycle();}}
}
