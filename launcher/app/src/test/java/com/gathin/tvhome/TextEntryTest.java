package com.gathin.tvhome;

import android.app.Dialog;
import android.os.*;
import android.text.InputFilter;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/**
 * Every text field can be typed in with only a remote (docs/plans/2026-12-19-tv-text-entry.md). The 4K tests run the real activity, the
 * policy that embeds it and a real SurfaceControlViewHost. The two things Robolectric lacks are modelled on Android 14: the window
 * manager gives focus to the top window it knows about, which an embedded surface never is, and the input method manager refuses to
 * open the keyboard for a field whose window has no focus.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w960dp-h540dp-land-television-xhdpi",shadows={TextEntryTest.Panel.class,TextEntryTest.Keyboard.class})
public class TextEntryTest {
    private static Display.Mode output;private static View typing,refused;
    @Implements(Display.class) public static class Panel extends ShadowDisplay {
        @Implementation protected Display.Mode getMode(){return output;}
        @Implementation protected Display.Mode[] getSupportedModes(){return new Display.Mode[]{output};}
    }
    @Implements(InputMethodManager.class) public static class Keyboard extends ShadowInputMethodManager {
        @Implementation protected boolean showSoftInput(View v,int flags){boolean served=v.hasWindowFocus()&&v.isFocused();if(served)typing=v;else refused=v;return served;}
    }
    private static final String FEED="https://podcast.invalid/f";
    private org.robolectric.android.controller.ActivityController<MainActivity> controller;private MainActivity a;private NativeDashboardHost host;

    private void start(int width,int height){
        typing=refused=null;
        output=ReflectionHelpers.callConstructor(Display.Mode.class,ClassParameter.from(int.class,1),ClassParameter.from(int.class,width),ClassParameter.from(int.class,height),ClassParameter.from(float.class,60f));
        var app=RuntimeEnvironment.getApplication();shadowOf(app.getPackageManager()).setSystemFeature("android.software.leanback",true);
        shadowOf(app).declareComponentUnbindable(new android.content.ComponentName(app,PodcastService.class));
        app.deleteDatabase("podcasts.db");
        try(var store=new PodcastStore(app)){long now=System.currentTimeMillis();store.set("initialized","1");
            store.subscribe(new PodcastFeed.Feed(FEED,"Show",List.of(new PodcastFeed.Episode("e1","Zebrafish special","https://example.com/1.mp3","",now-3_600_000L,300_000))));store.fetched(FEED,now);store.select(HomeLayout.PODCAST,FEED);}
        controller=Robolectric.buildActivity(MainActivity.class).setup();a=controller.get();idle();
        host=ReflectionHelpers.getField(a,"nativeHost");assertEquals("the 4K policy decides",width>=3840,host!=null);
        if(host!=null){var surface=new SurfaceControlViewHost(a,a.getWindowManager().getDefaultDisplay(),new Binder());surface.setView(host.root(),3840,2160);ReflectionHelpers.setField(host,"host",surface);idle();   // what surfaceChanged does
            assertTrue(host.root().isAttachedToWindow());}
        focusTopWindow();
    }
    @After public void close(){if(controller!=null)controller.pause().stop().destroy();}
    /** Runs what is due, frames included: a view has no bounds, and gets no keys, before its first frame. The clock is Robolectric's, so nothing waits. */
    private static void idle(){shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));}
    /** The window manager's half: the top window of the app has focus, the others do not. An embedded hierarchy is not on this list. */
    private static void focusTopWindow(){
        idle();Object global=ReflectionHelpers.callStaticMethod(ReflectionHelpers.loadClass(TextEntryTest.class.getClassLoader(),"android.view.WindowManagerGlobal"),"getInstance");
        List<Object> roots=new ArrayList<>(ReflectionHelpers.<List<Object>>getField(global,"mRoots"));
        for(int i=0;i<roots.size();i++)ReflectionHelpers.callInstanceMethod(roots.get(i),"windowFocusChanged",ClassParameter.from(boolean.class,i==roots.size()-1));
        idle();
    }
    private static List<View> all(View v){List<View> out=new ArrayList<>();out.add(v);if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)out.addAll(all(g.getChildAt(i)));return out;}
    private View screen(){if(host!=null)return host.root();Dialog d=ShadowDialog.getLatestDialog();return d!=null&&d.isShowing()?d.getWindow().getDecorView():a.getWindow().getDecorView();}
    private EditText field(int name){String wanted=a.getString(name);return (EditText)all(screen()).stream().filter(v->v instanceof EditText&&(wanted.contentEquals(String.valueOf(v.getContentDescription()))||wanted.contentEquals(String.valueOf(((EditText)v).getHint())))).findFirst().orElseThrow(()->new AssertionError("no field "+wanted));}
    private Button button(View root,int text){return (Button)all(root).stream().filter(v->v instanceof Button b&&a.getString(text).contentEquals(b.getText())).findFirst().orElseThrow(()->new AssertionError("no button "+a.getString(text)));}
    private void press(int key){
        Dialog dialog=host==null?ShadowDialog.getLatestDialog():null;
        for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP}){KeyEvent e=new KeyEvent(action,key);if(dialog!=null&&dialog.isShowing())dialog.dispatchKeyEvent(e);else a.dispatchKeyEvent(e);}
        focusTopWindow();
    }
    private EditText openKeyboard(EditText field,int key){
        typing=refused=null;assertTrue(field.requestFocus());press(key);
        assertNotNull(refused==null?"OK asked for no keyboard":"Android refused the keyboard: the field's window has no focus",typing);return (EditText)typing;
    }
    private void type(EditText field,String text){
        EditText input=openKeyboard(field,KeyEvent.KEYCODE_DPAD_CENTER);input.setText(text);
        if(input!=field)button(input.getRootView(),(input.getImeOptions()&EditorInfo.IME_MASK_ACTION)==EditorInfo.IME_ACTION_SEARCH?R.string.hb_pc_search:R.string.hb_wc_done).performClick();
        focusTopWindow();
    }
    private void call(String name,Object... args){ClassParameter<?>[] p=new ClassParameter<?>[args.length];for(int i=0;i<args.length;i++)p[i]=args[i] instanceof ClassParameter<?> c?c:ClassParameter.from((Class)args[i].getClass(),args[i]);ReflectionHelpers.callInstanceMethod(a,name,p);focusTopWindow();}
    private void notices(){call("configureNotice",HomeLayout.NOTICE,ClassParameter.from(Bundle.class,null),ClassParameter.from(String.class,null));}
    private PodcastExpanded podcasts(String page){
        call("expandWidget",HomeLayout.PODCAST,ClassParameter.from(Bundle.class,null));WidgetExpansion x=ReflectionHelpers.getField(a,"expandedWidget");
        if(ReflectionHelpers.getField(x,"content")==null)ReflectionHelpers.callInstanceMethod(x,"mountContent");idle();
        PodcastExpanded content=ReflectionHelpers.getField(x,"content");ReflectionHelpers.setField(content,"screen",page);ReflectionHelpers.callInstanceMethod(content,"showScreen");idle();return content;
    }
    private void typed(int name,String text){EditText field=field(name);type(field,text);assertEquals(text,field.getText().toString());}

    // 4K: each of these failed before TextEntry, with the keyboard refused.
    @Test public void uhdPodcastFields(){start(3840,2160);podcasts("discover");EditText query=field(R.string.hb_pc_search_hint);EditText input=openKeyboard(query,KeyEvent.KEYCODE_DPAD_CENTER);assertTrue(input.hasWindowFocus());input.setText("history");assertEquals("nothing changes before Done","",query.getText().toString());
        button(input.getRootView(),R.string.hb_wc_done).performClick();focusTopWindow();assertEquals("history",query.getText().toString());}
    @Test public void uhdFeedAddress(){start(3840,2160);podcasts("feed");typed(R.string.hb_pc_address,"https://example.com/feed");}
    @Test public void uhdFindEpisodeFiltersAndGoesToTheFirstMatch(){start(3840,2160);PodcastExpanded p=podcasts("library");EditText find=field(R.string.hb_pc_find);type(find,"zebra");assertEquals("zebra",find.getText().toString());
        View focused=host.root().findFocus();assertEquals("ep:e1",focused==null?null:focused.getTag());}
    @Test public void uhdNoticeMessageAndBoard(){start(3840,2160);notices();button(screen(),R.string.hb_notice_add).performClick();idle();typed(R.string.hb_notice_message,"ช่างประปา\nFriday");
        button(screen(),R.string.hb_cancel).performClick();button(screen(),R.string.hb_notice_boards).performClick();button(screen(),R.string.hb_notice_new_board).performClick();idle();typed(R.string.hb_notice_board_name,"Kitchen");}
    @Test public void uhdGroceries(){start(3840,2160);call("configureGroceries",HomeLayout.GROCERY);button(screen(),R.string.hb_grocery_add).performClick();idle();for(int f:new int[]{R.string.hb_grocery_name,R.string.hb_grocery_quantity,R.string.hb_grocery_note})typed(f,"ไข่");}
    @Test public void uhdWorldClockSearch(){start(3840,2160);call("configureClock",HomeLayout.WORLD_CLOCK);WorldClockEditor e=ReflectionHelpers.getField(a,"clockEditor");ReflectionHelpers.callInstanceMethod(e,"search",ClassParameter.from(WorldClockSettings.Place.class,null));idle();typed(R.string.hb_wc_search,"Madrid");}
    @Test public void uhdAppearanceColour(){start(3840,2160);call("widgetAppearance",HomeLayout.NOTICE,ClassParameter.from(Bundle.class,null),ClassParameter.from(String.class,null));AppearanceEditor editor=ReflectionHelpers.getField(a,"appearanceEditor");((CheckBox)ReflectionHelpers.getField(editor,"inheritColor")).setChecked(false);idle();typed(R.string.hb_notice_color,"#112233");}
    @Test public void uhdTimer(){start(3840,2160);call("expandWidget",HomeLayout.TIMER,ClassParameter.from(Bundle.class,null));WidgetExpansion x=ReflectionHelpers.getField(a,"expandedWidget");if(ReflectionHelpers.getField(x,"content")==null)ReflectionHelpers.callInstanceMethod(x,"mountContent");idle();typed(R.string.hb_timer_name,"rice");typed(R.string.hb_timer_minutes,"12");}
    @Test public void uhdCalendarDaysRunsTheFieldsOwnDone(){start(3840,2160);int[] saved={0};call("calendarDayEditor",ClassParameter.from(int.class,7),ClassParameter.from(Consumer.class,(Consumer<Integer>)n->saved[0]=n));type(field(R.string.hb_cal_custom_hint),"21");assertEquals(21,saved[0]);}

    @Test public void uhdBackKeepsTheOldTextAndTheFieldKeepsFocus(){
        start(3840,2160);call("configureGroceries",HomeLayout.GROCERY);button(screen(),R.string.hb_grocery_add).performClick();idle();EditText name=field(R.string.hb_grocery_name);name.setText("eggs");
        EditText input=openKeyboard(name,KeyEvent.KEYCODE_DPAD_CENTER);assertEquals("eggs",input.getText().toString());input.setText("milk");
        Dialog window=ShadowDialog.getLatestDialog();for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})window.dispatchKeyEvent(new KeyEvent(action,KeyEvent.KEYCODE_BACK));
        focusTopWindow();assertFalse(window.isShowing());assertEquals("eggs",name.getText().toString());
        assertTrue("the dashboard behind must not take the focus back",name.isFocused());
    }
    @Test public void uhdTypingWindowKeepsTheFieldsRules(){
        start(3840,2160);call("configureGroceries",HomeLayout.GROCERY);EditText f=TextEntry.field(a,PaletteColors.from(0xff101a23),"PIN");
        f.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);f.setHint("4 digits");f.setImeOptions(EditorInfo.IME_ACTION_SEARCH);f.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        GroceryEditor editor=ReflectionHelpers.getField(a,"groceryEditor");((ViewGroup)ReflectionHelpers.getField(editor,"root")).addView(f,0);idle();
        EditText input=openKeyboard(f,KeyEvent.KEYCODE_DPAD_CENTER);input.setText("123456");
        assertEquals("1234",input.getText().toString());assertEquals(f.getInputType(),input.getInputType());assertEquals("4 digits",input.getHint().toString());assertTrue(input.getTransformationMethod() instanceof PasswordTransformationMethod);
        assertEquals(EditorInfo.IME_ACTION_SEARCH,input.getImeOptions()&EditorInfo.IME_MASK_ACTION);button(input.getRootView(),R.string.hb_pc_search);
        assertEquals("the window is sized for Android's screen, not the 4K surface",1920,input.getResources().getDisplayMetrics().widthPixels);
    }
    @Test public void uhdScreenReaderClickTypes(){
        start(3840,2160);notices();button(screen(),R.string.hb_notice_add).performClick();idle();EditText body=field(R.string.hb_notice_message);typing=null;
        AccessibilityNodeInfo info=AccessibilityNodeInfo.obtain();body.onInitializeAccessibilityNodeInfo(info);assertTrue(info.getActionList().stream().anyMatch(x->x.getId()==AccessibilityNodeInfo.ACTION_CLICK&&a.getString(R.string.hb_text_type).contentEquals(String.valueOf(x.getLabel()))));
        assertTrue(body.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,null));focusTopWindow();assertNotNull(typing);assertNotSame(body,typing);
    }
    /** Rain, air quality and temperature ask in an AlertDialog: an ordinary window even at 4K, so the keyboard opens on the field. */
    @Test public void uhdOrdinaryWindowTypesInPlace(){
        start(3840,2160);EditText f=TextEntry.field(a,PaletteColors.from(0xff101a23),"City");f.setSingleLine();new android.app.AlertDialog.Builder(a).setView(f).show();focusTopWindow();
        typing=null;f.requestFocus();Dialog d=ShadowDialog.getLatestDialog();for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})d.dispatchKeyEvent(new KeyEvent(action,KeyEvent.KEYCODE_DPAD_CENTER));idle();assertSame(f,typing);
    }
    // 1080p: OK already worked (Cast1, 2026-12-19). A remote that sends Enter for OK only moved to the next control.
    @Test public void hdOkTypesInPlace(){start(1920,1080);notices();button(screen(),R.string.hb_notice_add).performClick();idle();EditText body=field(R.string.hb_notice_message);assertSame(body,openKeyboard(body,KeyEvent.KEYCODE_DPAD_CENTER));}
    @Test public void hdEnterFromARemoteTypesInPlace(){start(1920,1080);call("configureGroceries",HomeLayout.GROCERY);button(screen(),R.string.hb_grocery_add).performClick();idle();EditText name=field(R.string.hb_grocery_name);assertSame(name,openKeyboard(name,KeyEvent.KEYCODE_ENTER));}
    @Test @Config(qualifiers="w390dp-h844dp-port-notnight-xhdpi") public void touchDevicesKeepAndroidsOwnField(){
        var phone=Robolectric.buildActivity(android.app.Activity.class).create();assertSame(EditText.class,TextEntry.field(phone.get(),PaletteColors.from(0xff101a23),"Name").getClass());phone.destroy();
    }
}
