package com.gathin.tvhome;

import android.os.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.json.*;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w390dp-h844dp")
public class NoticeAppearanceUiTest {
    public static class Home extends MainActivity {FrameLayout testPlane;@Override protected boolean automaticNativeDashboard(){return false;}@Override protected FrameLayout dashboardOverlayRoot(){return testPlane;}}
    private org.robolectric.android.controller.ActivityController<Home> controller;private Home activity;
    @Before public void start()throws Exception{HomeLayout l=new HomeLayout();l.homeColumns=8;l.homeRows=4;l.favoritesContainer=true;l.addPanel(HomeLayout.NOTICE);l.addPanel(HomeLayout.NOTICE+":2");l.homePositions.put(HomeLayout.NOTICE,new HomeLayout.HomePosition(0,0,5));l.homePositions.put(HomeLayout.NOTICE+":2",new HomeLayout.HomePosition(1,0,0));NoticeData.put(l.noticeBoard(HomeLayout.NOTICE),"one","อาหารในตู้เย็น\nDinner in the fridge",true,1);RuntimeEnvironment.getApplication().getSharedPreferences("widget-home",0).edit().clear().putString("layout",l.encode()).putBoolean("single-screen-default-v1",true).commit();controller=Robolectric.buildActivity(Home.class).setup();activity=controller.get();idle();}
    @After public void close(){if(controller!=null)controller.pause().stop().destroy();}
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private HomeLayout layout(){return ReflectionHelpers.getField(activity,"layout");}
    private String saved(){return activity.getSharedPreferences("widget-home",0).getString("layout","");}
    private void call(String name){ReflectionHelpers.callInstanceMethod(activity,name);idle();}
    private void keyCall(String name,int key){ReflectionHelpers.callInstanceMethod(activity,name,ReflectionHelpers.ClassParameter.from(int.class,key));idle();}
    private void stringCall(String name,String key){ReflectionHelpers.callInstanceMethod(activity,name,ReflectionHelpers.ClassParameter.from(String.class,key));idle();}
    private List<View> views(View root){List<View> out=new ArrayList<>();out.add(root);if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)out.addAll(views(g.getChildAt(i)));return out;}
    private View button(View root,int text){return views(root).stream().filter(v->v instanceof Button&&((Button)v).getText().toString().equals(activity.getString(text))).findFirst().orElseThrow();}
    private AppearanceEditor appearance(){ReflectionHelpers.callInstanceMethod(activity,"widgetAppearance",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.NOTICE),ReflectionHelpers.ClassParameter.from(Bundle.class,null),ReflectionHelpers.ClassParameter.from(String.class,null));idle();return ReflectionHelpers.getField(activity,"appearanceEditor");}
    @Test public void appearanceCancelAndSaveAreDistinctAndUndoRestoresInheritance()throws Exception{
        String original=saved();AppearanceEditor editor=appearance();View root=ReflectionHelpers.getField(editor,"preview");assertEquals(1f,root.getAlpha(),0f);
        CheckBox inherit=ReflectionHelpers.getField(editor,"inheritOpacity");inherit.setChecked(false);SeekBar slider=ReflectionHelpers.getField(editor,"opacity");slider.setProgress(0);assertEquals(original,saved());editor.dismiss();idle();assertEquals(original,saved());
        editor=appearance();((CheckBox)ReflectionHelpers.getField(editor,"inheritOpacity")).setChecked(false);((SeekBar)ReflectionHelpers.getField(editor,"opacity")).setProgress(50);View editorRoot=ReflectionHelpers.getField(editor,"preview");assertEquals(1f,editorRoot.getAlpha(),0f);View container=editorRoot;while(container.getParent() instanceof View)container=(View)container.getParent();button(container,R.string.hb_wc_save).performClick();idle();
        assertEquals(Integer.valueOf(50),layout().appearance(HomeLayout.NOTICE).opacity);assertNull(layout().appearance(HomeLayout.NOTICE+":2").opacity);
        keyCall("undoThrough",0);assertNull(layout().appearance(HomeLayout.NOTICE).opacity);
    }
    @Test public void unfinishedMessageSurvivesRecreationAndCancelKeepsStoredNotes()throws Exception{
        String original=saved();ReflectionHelpers.callInstanceMethod(activity,"configureNotice",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.NOTICE),ReflectionHelpers.ClassParameter.from(Bundle.class,null),ReflectionHelpers.ClassParameter.from(String.class,null));idle();NoticeEditor editor=ReflectionHelpers.getField(activity,"noticeEditor");View root=ReflectionHelpers.getField(editor,"root");button(root,R.string.hb_notice_add).performClick();EditText input=ReflectionHelpers.getField(editor,"bodyInput");input.setText("กรุณาปิดไฟ\nPlease turn off lights");Bundle state=new Bundle();controller.saveInstanceState(state);controller.pause().stop().destroy();controller=Robolectric.buildActivity(Home.class).create(state).start().restoreInstanceState(state).resume().visible();activity=controller.get();idle();editor=ReflectionHelpers.getField(activity,"noticeEditor");assertNotNull(editor);input=ReflectionHelpers.getField(editor,"bodyInput");assertEquals("กรุณาปิดไฟ\nPlease turn off lights",input.getText().toString());editor.dismiss();idle();assertEquals(original,saved());
    }
    @Test public void noticeSaveUpdatesSharedBoardAndFullScreenRestoresOrigin()throws Exception{
        ReflectionHelpers.callInstanceMethod(activity,"configureNotice",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.NOTICE),ReflectionHelpers.ClassParameter.from(Bundle.class,null),ReflectionHelpers.ClassParameter.from(String.class,null));NoticeEditor editor=ReflectionHelpers.getField(activity,"noticeEditor");View root=ReflectionHelpers.getField(editor,"root");button(root,R.string.hb_notice_add).performClick();((EditText)ReflectionHelpers.getField(editor,"bodyInput")).setText("Plumber Friday");button(root,R.string.hb_wc_done).performClick();button(root,R.string.hb_wc_save).performClick();idle();assertEquals(2,NoticeData.visible(layout().noticeBoard(HomeLayout.NOTICE+":2"),false).size());
        ReflectionHelpers.setField(activity,"homePage",1);ReflectionHelpers.callInstanceMethod(activity,"expandWidget",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.NOTICE+":2"),ReflectionHelpers.ClassParameter.from(Bundle.class,null));WidgetExpansion expanded=ReflectionHelpers.getField(activity,"expandedWidget");ReflectionHelpers.callInstanceMethod(expanded,"mountContent");idle();WidgetExpansion.Content content=ReflectionHelpers.getField(expanded,"content");assertNotNull(content);assertTrue(views(content.view()).stream().anyMatch(v->v instanceof Button&&((Button)v).getText().toString().contains("Plumber Friday")));expanded.onBackPressed();idle();assertEquals(1,(int)ReflectionHelpers.getField(activity,"homePage"));assertEquals(HomeLayout.NOTICE+":2",ReflectionHelpers.getField(activity,"focused"));
    }
    @Test public void invalidAppearanceAndStaleEditorDoNotOverwriteSavedState(){
        String original=saved();AppearanceEditor editor=appearance();((CheckBox)ReflectionHelpers.getField(editor,"inheritColor")).setChecked(false);EditText color=ReflectionHelpers.getField(editor,"color");color.setText("broken");View preview=ReflectionHelpers.getField(editor,"preview");View root=preview;while(root.getParent() instanceof View)root=(View)root.getParent();button(root,R.string.hb_wc_save).performClick();idle();assertTrue(editor.isShowing());assertEquals(original,saved());color.setText("#FFFFFF");assertEquals(android.graphics.Color.rgb(24,26,28),((TextView)preview).getCurrentTextColor());layout().palette="forest";button(root,R.string.hb_wc_save).performClick();idle();assertTrue(editor.isShowing());assertEquals(original,saved());TextView error=ReflectionHelpers.getField(editor,"error");assertEquals(activity.getString(R.string.hb_notice_conflict),error.getText().toString());editor.dismiss();idle();
    }
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void renderActualNoticeAndAppearanceAtPhoneTabletAndTvSizes()throws Exception{
        WidgetAppearance style=WidgetAppearance.parse(new JSONObject().put("icon","cup").put("color","#FFFFFF").put("opacity",50));layout().appearances.put(HomeLayout.NOTICE,style);keyCall("render",0);View root=ReflectionHelpers.getField(activity,"root");if(root.getParent() instanceof ViewGroup parent)parent.removeView(root);java.nio.file.Path out=java.nio.file.Path.of("build/reports/notice-appearance");java.nio.file.Files.createDirectories(out);
        String actions=activity.getString(R.string.hb_touch_widget_actions,layout().noticeBoard(HomeLayout.NOTICE).optString("title"));
        for(int[] size:new int[][]{{390,844},{844,390},{1000,800}}){
            root.measure(View.MeasureSpec.makeMeasureSpec(size[0],View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(size[1],View.MeasureSpec.EXACTLY));root.layout(0,0,size[0],size[1]);
            android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(size[0],size[1],android.graphics.Bitmap.Config.ARGB_8888);root.draw(new android.graphics.Canvas(bitmap));
            try(var stream=java.nio.file.Files.newOutputStream(out.resolve(size[0]+"x"+size[1]+".png"))){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream);}bitmap.recycle();
            assertTrue(views(root).stream().anyMatch(v->v.getContentDescription()!=null&&actions.contentEquals(v.getContentDescription())));
        }
    }
    @Test public void compactNoticeShowsCountInsteadOfClippedMessage(){
        NoticeWidgetView view=new NoticeWidgetView(activity,layout().noticeBoard(HomeLayout.NOTICE),PaletteColors.from(0xff112233),50,false);view.measure(View.MeasureSpec.makeMeasureSpec(120,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(56,View.MeasureSpec.EXACTLY));view.layout(0,0,120,56);assertTrue(views(view).stream().anyMatch(v->v instanceof TextView&&((TextView)v).getText().toString().equals("1 message")&&v.getVisibility()==View.VISIBLE));assertTrue(views(view).stream().filter(v->v instanceof TextView&&((TextView)v).getText().toString().contains("Local messages")).allMatch(v->v.getVisibility()==View.GONE));assertEquals(1f,view.getAlpha(),0f);
    }
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void fixedClockHonorsChosenHeaderIconWithoutFadingTheWholeView()throws Exception{
        layout().appearances.put(HomeLayout.HEADER_CLOCK,WidgetAppearance.parse(new JSONObject().put("icon","cup").put("color","#FFFFFF").put("opacity",50)));View clock=ReflectionHelpers.callInstanceMethod(activity,"clockTile",ReflectionHelpers.ClassParameter.from(String.class,HomeLayout.HEADER_CLOCK));clock.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(80,View.MeasureSpec.EXACTLY));clock.layout(0,0,390,80);android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(390,80,android.graphics.Bitmap.Config.ARGB_8888);clock.draw(new android.graphics.Canvas(bitmap));assertEquals(0x80ffffff,bitmap.getPixel(1,5));assertEquals(1f,clock.getAlpha(),0f);bitmap.recycle();
    }
    @Test public void nativeOverlayHideReleasesInputAndAccessibilityUntilShownAgain(){
        activity.testPlane=new FrameLayout(activity);View sibling=new View(activity);sibling.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);activity.testPlane.addView(sibling);DashboardDialog dialog=new DashboardDialog(activity);dialog.setContentView(new TextView(activity));dialog.show();assertTrue(dialog.isShowing());assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,sibling.getImportantForAccessibility());dialog.hide();assertFalse(dialog.isShowing());assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES,sibling.getImportantForAccessibility());dialog.show();assertTrue(dialog.isShowing());dialog.dismiss();assertEquals(1,activity.testPlane.getChildCount());assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES,sibling.getImportantForAccessibility());activity.testPlane=null;
    }
    @Test @Config(qualifiers="w960dp-h540dp-television") public void edgeMovePreviewsAdjacentPageCancelSaveAndUndo()throws Exception{
        String original=saved();stringCall("startMove",HomeLayout.NOTICE);keyCall("moveHomePreview",KeyEvent.KEYCODE_DPAD_RIGHT);assertEquals(1,(int)ReflectionHelpers.getField(activity,"homePage"));assertEquals(original,saved());call("cancelMove");assertEquals(original,saved());assertEquals(0,(int)ReflectionHelpers.getField(activity,"homePage"));
        stringCall("startMove",HomeLayout.NOTICE);keyCall("moveHomePreview",KeyEvent.KEYCODE_DPAD_RIGHT);call("commitMove");assertEquals(1,layout().homePositions.get(HomeLayout.NOTICE).page);assertEquals(2,layout().widgets.size());assertEquals(3,layout().panelSpan(HomeLayout.NOTICE).width);keyCall("undoThrough",0);assertEquals(0,layout().homePositions.get(HomeLayout.NOTICE).page);
    }
    @Test @Config(qualifiers="w960dp-h540dp-television") public void fullWidthMoveRequiresReleaseBeforeSecondPageCrossing(){
        layout().setPanelSpan(HomeLayout.NOTICE,8,2);layout().homePositions.put(HomeLayout.NOTICE,new HomeLayout.HomePosition(0,0,0));stringCall("startMove",HomeLayout.NOTICE);long now=SystemClock.uptimeMillis();activity.dispatchKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT,0));idle();assertEquals(1,(int)ReflectionHelpers.getField(activity,"homePage"));activity.dispatchKeyEvent(new KeyEvent(now,now+100,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT,1));idle();assertEquals(1,(int)ReflectionHelpers.getField(activity,"homePage"));activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_RIGHT));activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT));idle();assertEquals(2,(int)ReflectionHelpers.getField(activity,"homePage"));assertFalse((boolean)ReflectionHelpers.getField(activity,"allApps"));call("cancelMove");
    }
}
