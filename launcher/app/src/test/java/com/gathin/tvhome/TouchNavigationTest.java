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
    private View button(int string){String title=activity.getString(string);return views(root()).stream().filter(v->((v instanceof android.widget.Button&&((TextView)v).getText().toString().replace("   ›","").equals(title))||title.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))&&v.isShown()).findFirst().orElseThrow(()->new AssertionError("Missing "+title));}
    @Test @Config(qualifiers="sw600dp-w1000dp-h800dp") public void tabletShowsPairingAndProvidesTouchArrangementToPhone() throws Exception {
        assertTrue(views(root()).stream().anyMatch(v->v instanceof PhoneQrTileView&&v.isShown()));
        org.json.JSONObject draft=activity.phoneState().getJSONObject("draft"),touch=draft.getJSONObject("touchLayout");
        assertEquals(2,touch.getJSONArray("order").length());
        assertEquals(1,touch.getJSONObject("pages").getInt(HomeLayout.GROCERY+":2"));
        String grid=activity.getSharedPreferences("widget-home",0).getString("layout","");
        org.json.JSONObject changed=new org.json.JSONObject(touch.toString());changed.getJSONObject("sizes").put(HomeLayout.GROCERY,2);
        org.json.JSONObject op=new org.json.JSONObject().put("op","set").put("path",new org.json.JSONArray().put("touchLayout")).put("value",changed).put("expect",touch);
        org.json.JSONObject body=new org.json.JSONObject().put("operation","tabletchange00001").put("ops",new org.json.JSONArray().put(op));
        assertTrue(activity.phoneOps(body).getBoolean("changed"));
        assertEquals(2,new TouchLayout(activity.getSharedPreferences("widget-home",0).getString(TouchLayout.KEY,"")).size(HomeLayout.GROCERY));
        assertEquals(grid,activity.getSharedPreferences("widget-home",0).getString("layout",""));
        assertThrows(PhoneConfiguration.Invalid.class,()->activity.phoneOps(new org.json.JSONObject().put("operation","tabletchange00002").put("ops",new org.json.JSONArray().put(op))));
        activity.phoneLiveUndo(new org.json.JSONObject().put("operation","tabletundo000001"));
        assertEquals(1,new TouchLayout(activity.getSharedPreferences("widget-home",0).getString(TouchLayout.KEY,"")).size(HomeLayout.GROCERY));
    }
    @Test public void visibleDestinationsAndPageControlsRestoreHome(){
        assertFalse(TouchUi.television(activity));assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,activity.getRequestedOrientation());
        assertTrue(views(root()).stream().noneMatch(v->v instanceof Button&&((Button)v).getText().toString().equals(activity.getString(R.string.hb_previous))));ReflectionHelpers.callInstanceMethod(activity,"touchPage",ReflectionHelpers.ClassParameter.from(int.class,1));idle();assertEquals(1,(int)ReflectionHelpers.getField(activity,"homePage"));
        button(R.string.hb_all_apps).performClick();idle();assertTrue((boolean)ReflectionHelpers.getField(activity,"allApps"));assertTrue(views(root()).stream().anyMatch(v->v instanceof EditText));
        button(R.string.hb_touch_home).performClick();idle();assertFalse((boolean)ReflectionHelpers.getField(activity,"allApps"));assertEquals(1,(int)ReflectionHelpers.getField(activity,"homePage"));
    }
    @Test public void settingsHaveAllRootRowsAndBackDoesNotCycleOptionPages(){
        button(R.string.hb_touch_settings).performClick();idle();assertTrue(views(root()).stream().noneMatch(v->v instanceof PieMenuView));
        assertNotNull(button(R.string.hb_touch_system));button(R.string.hb_appearance).performClick();idle();
        button(R.string.hb_back).performClick();idle();assertNotNull(button(R.string.hb_touch_system));button(R.string.hb_touch_close_settings).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));
    }
    @Test public void settingsCloseRestoresAppsAndSystemBackUsesTheSameParent(){
        button(R.string.hb_all_apps).performClick();idle();button(R.string.hb_touch_settings).performClick();idle();button(R.string.hb_appearance).performClick();idle();activity.onBackPressed();idle();assertNotNull(button(R.string.hb_touch_system));
        button(R.string.hb_touch_close_settings).performClick();idle();assertTrue((boolean)ReflectionHelpers.getField(activity,"allApps"));assertNull(ReflectionHelpers.getField(activity,"overlay"));
    }
    @Test public void closingAdjustmentCancelsPreviewAndDoesNotCommit(){
        int[] preview={70},commits={0};IntConsumer show=n->preview[0]=n,commit=n->commits[0]++;
        ReflectionHelpers.callInstanceMethod(activity,"startAdjustment",ReflectionHelpers.ClassParameter.from(String.class,activity.getString(R.string.hb_ui_opacity_70)),ReflectionHelpers.ClassParameter.from(int.class,70),ReflectionHelpers.ClassParameter.from(IntConsumer.class,show),ReflectionHelpers.ClassParameter.from(IntConsumer.class,commit));idle();
        SeekBar slider=(SeekBar)views(root()).stream().filter(v->v instanceof SeekBar).findFirst().orElseThrow();assertNotNull(slider);assertTrue(views(root()).stream().noneMatch(v->v instanceof PieMenuView));
        button(R.string.hb_touch_close).performClick();idle();assertEquals(70,preview[0]);assertEquals(0,commits[0]);assertNull(ReflectionHelpers.getField(activity,"adjustmentCancel"));assertNull(ReflectionHelpers.getField(activity,"overlay"));
    }
    @Test @Config(qualifiers="w1000dp-h800dp") public void wideSettingsRetainCategoriesBesideTheSection(){button(R.string.hb_touch_settings).performClick();idle();button(R.string.hb_appearance).performClick();idle();Object appearance=ReflectionHelpers.getField(activity,"activeMenu");assertEquals(activity.getString(R.string.hb_appearance),ReflectionHelpers.getField(appearance,"title"));assertTrue(views(root()).stream().anyMatch(v->v instanceof Switch));button(R.string.hb_touch_system).performClick();idle();Object system=ReflectionHelpers.getField(activity,"activeMenu");assertEquals(activity.getString(R.string.hb_touch_system),ReflectionHelpers.getField(system,"title"));assertNotNull(button(R.string.hb_cleanup_title));activity.onBackPressed();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test @Config(qualifiers="w1000dp-h800dp") public void recreationRestoresTheSemanticCategory(){button(R.string.hb_touch_settings).performClick();idle();button(R.string.hb_appearance).performClick();idle();Bundle saved=new Bundle();controller.saveInstanceState(saved);controller.pause().stop().destroy();controller=Robolectric.buildActivity(Home.class).create(saved).start().restoreInstanceState(saved).resume().visible();activity=controller.get();idle();Object section=ReflectionHelpers.getField(activity,"activeMenu");assertEquals(activity.getString(R.string.hb_appearance),ReflectionHelpers.getField(section,"title"));}

    @Test @Config(qualifiers="w960dp-h540dp-television") public void televisionKeepsItsRemotePie(){assertTrue(TouchUi.television(activity));call("homeSettings");assertTrue(views(root()).stream().anyMatch(v->v instanceof PieMenuView));}
    @Test public void backgroundAndResumeKeepTheSettingsSection(){button(R.string.hb_touch_settings).performClick();idle();button(R.string.hb_appearance).performClick();idle();Object section=ReflectionHelpers.getField(activity,"activeMenu");controller.pause().stop().start().resume();idle();assertSame(section,ReflectionHelpers.getField(activity,"activeMenu"));button(R.string.hb_touch_close_settings).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test @Config(qualifiers="w960dp-h540dp-television") public void systemBackCancelsResizeWithoutSaving(){String before=activity.getSharedPreferences("widget-home",0).getString("layout","");ReflectionHelpers.callInstanceMethod(activity,"startResize",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.GROCERY));ReflectionHelpers.callInstanceMethod(activity,"changeResize",ReflectionHelpers.ClassParameter.from(int.class,KeyEvent.KEYCODE_DPAD_RIGHT));activity.onBackPressed();idle();assertFalse((boolean)ReflectionHelpers.getField(activity,"resizing"));assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));}
    @Test public void scaleCloseCancelsAndGridBackLeavesNoSelector(){String before=activity.getSharedPreferences("widget-home",0).getString("layout","");call("homeSettings");call("dashboardScaleSettings");assertTrue(views(root()).stream().anyMatch(v->v instanceof RadioButton));assertTrue(views(root()).stream().noneMatch(v->v instanceof PieMenuView));button(R.string.hb_touch_close_settings).performClick();idle();assertEquals(0,(int)ReflectionHelpers.getField(activity,"scalePreview"));assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));ReflectionHelpers.callInstanceMethod(activity,"showGridSelector",ReflectionHelpers.ClassParameter.from(boolean.class,true));idle();button(R.string.hb_back).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"gridSelector"));assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));}
    @Test public void leavingSettingsWithBackDoesNotAttachLaterWidgetMenus(){call("homeSettings");activity.onBackPressed();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));assertNull(ReflectionHelpers.getField(activity,"touchSettingsRoot"));call("touchWidgetActions");activity.onBackPressed();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test @Config(qualifiers="w500dp-h320dp") public void smallWindowEditorKeepsExitOutsideItsScrollableContent(){call("homeSettings");call("dashboardScaleSettings");View r=root();r.measure(View.MeasureSpec.makeMeasureSpec(500,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY));r.layout(0,0,500,320);View close=button(R.string.hb_touch_close_settings);for(android.view.ViewParent p=close.getParent();p!=null;p=p.getParent())assertFalse(p instanceof ScrollView);View save=button(R.string.hb_dashboard_scale_save);boolean scrollable=false;for(android.view.ViewParent p=save.getParent();p!=null;p=p.getParent())if(p instanceof ScrollView)scrollable=true;assertTrue(scrollable);button(R.string.hb_touch_close_settings).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test public void readOnlyDashboardCannotBeChangedThroughTouchShortcuts(){ReflectionHelpers.setField(activity,"layoutReadOnly",true);HomeLayout layout=ReflectionHelpers.getField(activity,"layout");layout.widgets.clear();ReflectionHelpers.callInstanceMethod(activity,"render",ReflectionHelpers.ClassParameter.from(int.class,0));idle();assertTrue(views(root()).stream().noneMatch(v->v instanceof Button&&((Button)v).getText().toString().equals(activity.getString(R.string.hb_add_widget))));call("touchWidgetActions");assertNull(ReflectionHelpers.getField(activity,"overlay"));call("homeSettings");assertNotNull(button(R.string.hb_device_settings));assertTrue(views(root()).stream().noneMatch(v->v instanceof Button&&((Button)v).getText().toString().equals(activity.getString(R.string.hb_appearance))));}
    @Test public void largeTextKeepsVisibleCloseAndNavigationTargets(){var resources=activity.getResources();var config=new android.content.res.Configuration(resources.getConfiguration());config.fontScale=2;resources.updateConfiguration(config,resources.getDisplayMetrics());ReflectionHelpers.callInstanceMethod(activity,"render",ReflectionHelpers.ClassParameter.from(int.class,0));idle();View r=root();r.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));r.layout(0,0,390,844);idle();button(R.string.hb_touch_settings).performClick();idle();r.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY));r.layout(0,0,390,844);View close=button(R.string.hb_touch_close_settings);assertTrue(close.getHeight()>=48);assertTrue(close.getWidth()>=48);button(R.string.hb_touch_close_settings).performClick();idle();assertNull(ReflectionHelpers.getField(activity,"overlay"));}
    @Test public void swipeCommitsOnePageAndCancelsNativeButtonPress(){
        int[] pages={0},clicks={0};TouchUi.Pager pager=new TouchUi.Pager(activity,n->pages[0]+=n,()->true,()->false);
        Button child=new Button(activity);child.setOnClickListener(v->clicks[0]++);pager.addView(child,new FrameLayout.LayoutParams(-1,-1));mount(pager);
        swipe(pager,260,30,20,31,MotionEvent.ACTION_UP);assertEquals(1,pages[0]);assertEquals(0,clicks[0]);
        swipe(pager,260,30,20,31,MotionEvent.ACTION_CANCEL);assertEquals(1,pages[0]);
        swipe(pager,260,30,250,180,MotionEvent.ACTION_UP);assertEquals(1,pages[0]);
    }
    @Test public void blankSurfaceSwipePagesWithoutAChildTouchTarget(){
        int[] pages={0};TouchUi.Pager pager=new TouchUi.Pager(activity,n->pages[0]+=n,()->true,()->false);
        pager.addView(new View(activity),new FrameLayout.LayoutParams(-1,-1));mount(pager);
        swipe(pager,260,80,20,81,MotionEvent.ACTION_UP);assertEquals(1,pages[0]);
        swipe(pager,20,80,260,81,MotionEvent.ACTION_UP);assertEquals(0,pages[0]);
        swipe(pager,260,80,20,81,MotionEvent.ACTION_CANCEL);assertEquals(0,pages[0]);
    }
    @Test public void swipePastLastHomePageOpensAppsAndReturnsToSavedPage(){
        ReflectionHelpers.callInstanceMethod(activity,"touchPage",ReflectionHelpers.ClassParameter.from(int.class,1));idle();
        ReflectionHelpers.callInstanceMethod(activity,"touchPage",ReflectionHelpers.ClassParameter.from(int.class,1));idle();assertTrue((boolean)ReflectionHelpers.getField(activity,"allApps"));
        TouchUi.Pager pager=(TouchUi.Pager)views(root()).stream().filter(v->v instanceof TouchUi.Pager).findFirst().orElseThrow();
        assertTrue(pager.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,null));idle();
        assertFalse((boolean)ReflectionHelpers.getField(activity,"allApps"));assertEquals(1,(int)ReflectionHelpers.getField(activity,"homePage"));
    }
    @Test public void pagingUsesTouchPagesBeyondTheTvGrid(){
        TouchLayout touch=new TouchLayout();touch.order.add(HomeLayout.GROCERY);touch.pages.put(HomeLayout.GROCERY,3);
        activity.getSharedPreferences("widget-home",0).edit().putString(TouchLayout.KEY,touch.encode()).commit();
        for(int i=1;i<=3;i++){ReflectionHelpers.callInstanceMethod(activity,"touchPage",ReflectionHelpers.ClassParameter.from(int.class,1));idle();assertEquals(i,(int)ReflectionHelpers.getField(activity,"homePage"));}
    }
    @Test public void providerAndSliderGesturesDoNotPage(){
        for(boolean provider:new boolean[]{false,true}){int[] pages={0};TouchUi.Pager pager=new TouchUi.Pager(activity,n->pages[0]+=n,()->true,()->false);View child=provider?new Button(activity):new SeekBar(activity);if(provider)TouchUi.ownGesture(child);pager.addView(child,new FrameLayout.LayoutParams(-1,-1));mount(pager);swipe(pager,260,30,20,31,MotionEvent.ACTION_UP);assertEquals(0,pages[0]);}
    }
    @Test public void backgroundKeepsUncommittedTouchPreviewUntilExplicitCancel(){int[] preview={70},commits={0};ReflectionHelpers.callInstanceMethod(activity,"startAdjustment",ReflectionHelpers.ClassParameter.from(String.class,activity.getString(R.string.hb_ui_opacity_70)),ReflectionHelpers.ClassParameter.from(int.class,70),ReflectionHelpers.ClassParameter.from(IntConsumer.class,n->preview[0]=n),ReflectionHelpers.ClassParameter.from(IntConsumer.class,n->commits[0]++));idle();SeekBar slider=(SeekBar)views(root()).stream().filter(v->v instanceof SeekBar).findFirst().orElseThrow();slider.setProgress(60);controller.pause().stop().start().resume();idle();assertNotNull(ReflectionHelpers.getField(activity,"adjustmentCancel"));assertEquals(0,commits[0]);button(R.string.hb_touch_close).performClick();idle();assertEquals(70,preview[0]);assertEquals(0,commits[0]);}
    @Test public void assistivePagingWorksWithoutGesture(){int[] pages={0};TouchUi.Pager pager=new TouchUi.Pager(activity,n->pages[0]+=n,()->true,()->false);assertTrue(pager.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,null));assertEquals(1,pages[0]);}
    @Test public void arrangementCancelDoesNotRewriteTvGridAndDoneHasUndo(){
        String grid=activity.getSharedPreferences("widget-home",0).getString("layout","");ReflectionHelpers.callInstanceMethod(activity,"startTouchArrangement",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.GROCERY));idle();
        TouchLayout draft=ReflectionHelpers.getField(activity,"touchDraft");draft.pages.put(HomeLayout.GROCERY,2);draft.sizes.put(HomeLayout.GROCERY,2);
        ReflectionHelpers.callInstanceMethod(activity,"finishTouchArrangement",ReflectionHelpers.ClassParameter.from(boolean.class,false));assertEquals("",activity.getSharedPreferences("widget-home",0).getString(TouchLayout.KEY,""));assertEquals(grid,activity.getSharedPreferences("widget-home",0).getString("layout",""));
        ReflectionHelpers.callInstanceMethod(activity,"startTouchArrangement",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.GROCERY));draft=ReflectionHelpers.getField(activity,"touchDraft");draft.pages.put(HomeLayout.GROCERY,2);ReflectionHelpers.callInstanceMethod(activity,"finishTouchArrangement",ReflectionHelpers.ClassParameter.from(boolean.class,true));assertEquals(2,new TouchLayout(activity.getSharedPreferences("widget-home",0).getString(TouchLayout.KEY,"")).page(HomeLayout.GROCERY));assertEquals(grid,activity.getSharedPreferences("widget-home",0).getString("layout",""));
        ReflectionHelpers.callInstanceMethod(activity,"undoThrough",ReflectionHelpers.ClassParameter.from(int.class,0));assertEquals("",activity.getSharedPreferences("widget-home",0).getString(TouchLayout.KEY,""));
    }
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void renderedTouchSurfacesKeepReadableCardsAndExitTargets() throws Exception {
        java.io.File dir=new java.io.File("build/reports/touch-redesign");dir.mkdirs();
        View fixtureRoot=root();((ViewGroup)fixtureRoot.getParent()).removeView(fixtureRoot);
        for(int[] window:new int[][]{{390,844},{844,390},{1000,800},{700,1000}}){
            RuntimeEnvironment.setQualifiers("w"+window[0]+"dp-h"+window[1]+"dp");View root=root();
            for(int pass=0;pass<3;pass++){root.measure(View.MeasureSpec.makeMeasureSpec(window[0],View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(window[1],View.MeasureSpec.EXACTLY));root.layout(0,0,window[0],window[1]);if(pass==0)ReflectionHelpers.callInstanceMethod(activity,"render",ReflectionHelpers.ClassParameter.from(int.class,0));}
            assertEquals(window[0],root.getWidth());assertEquals(window[1],root.getHeight());
            android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(window[0],window[1],android.graphics.Bitmap.Config.ARGB_8888);root.draw(new android.graphics.Canvas(bitmap));try(var out=new java.io.FileOutputStream(new java.io.File(dir,window[0]+"x"+window[1]+".png"))){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
            assertTrue(views(root).stream().anyMatch(v->v instanceof TouchUi.Pager));assertTrue(views(root).stream().anyMatch(v->activity.getString(R.string.hb_touch_settings).contentEquals(v.getContentDescription()==null?"":v.getContentDescription())||v instanceof Button&&activity.getString(R.string.hb_touch_settings).contentEquals(((Button)v).getText())));
        }
    }
    private void mount(View view){activity.setContentView(view);view.measure(View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(220,View.MeasureSpec.EXACTLY));view.layout(0,0,300,220);}
    private void swipe(View v,float x,float y,float endX,float endY,int end){long now=SystemClock.uptimeMillis();for(MotionEvent e:new MotionEvent[]{MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,x,y,0),MotionEvent.obtain(now,now+100,MotionEvent.ACTION_MOVE,endX,endY,0),MotionEvent.obtain(now,now+200,end,endX,endY,0)}){v.dispatchTouchEvent(e);e.recycle();}}
    @Test public void sharedResizeUsesTouchDraftAndSavesOnlyTouchSize(){
        String before=activity.getSharedPreferences("widget-home",0).getString("layout","");
        ReflectionHelpers.callInstanceMethod(activity,"startResize",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.GROCERY));idle();
        assertFalse((boolean)ReflectionHelpers.getField(activity,"resizing"));
        assertNotNull(ReflectionHelpers.getField(activity,"touchDraft"));
        assertTrue(views(root()).stream().anyMatch(v->v instanceof TouchArrangement));
        RadioButton wide=(RadioButton)views(root()).stream().filter(v->v instanceof RadioButton&&activity.getString(R.string.hb_touch_wide).contentEquals(((RadioButton)v).getText())).findFirst().orElseThrow();wide.performClick();
        assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));
        ReflectionHelpers.callInstanceMethod(activity,"finishTouchArrangement",ReflectionHelpers.ClassParameter.from(boolean.class,true));idle();
        assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));
        TouchLayout saved=new TouchLayout(activity.getSharedPreferences("widget-home",0).getString(TouchLayout.KEY,""));assertEquals(2,saved.size(HomeLayout.GROCERY));
        ReflectionHelpers.callInstanceMethod(activity,"undoThrough",ReflectionHelpers.ClassParameter.from(int.class,0));assertEquals("",activity.getSharedPreferences("widget-home",0).getString(TouchLayout.KEY,""));assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));
    }
    @Test public void rainSizeOpensTouchArrangementWithoutRemotePresets(){
        String before=activity.getSharedPreferences("widget-home",0).getString("layout","");
        ReflectionHelpers.callInstanceMethod(activity,"rainSize",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.GROCERY));idle();
        assertFalse((boolean)ReflectionHelpers.getField(activity,"resizing"));
        assertTrue(views(root()).stream().anyMatch(v->v instanceof TouchArrangement));
        assertTrue(views(root()).stream().noneMatch(v->v instanceof TextView&&activity.getString(R.string.hb_rain_directional).contentEquals(((TextView)v).getText())));
        call("cancelTouchArrangement");assertNull(ReflectionHelpers.getField(activity,"touchDraft"));
        assertEquals(before,activity.getSharedPreferences("widget-home",0).getString("layout",""));
    }
}
