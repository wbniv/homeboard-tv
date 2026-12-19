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
        typing=refused=null;ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16));   // a TV's frame, not Robolectric's millisecond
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
    // Found on Cast1 on 2026-12-19 with the 4K path forced: the keyboard opened, and these kept a person from using it.
    /** Every screen with a field, by the name a failure gives it. */
    private final Map<String,Runnable> screens=new LinkedHashMap<>();
    {
        screens.put("podcast search",()->podcasts("discover"));screens.put("feed address",()->podcasts("feed"));screens.put("find episode",()->podcasts("library"));
        screens.put("timer",()->expand(HomeLayout.TIMER));
        screens.put("event alarm",()->{KitchenTimerExpanded t=(KitchenTimerExpanded)expand(HomeLayout.TIMER);((Button)ReflectionHelpers.getField(t,"modeButton")).performClick();idle();});
        screens.put("notice",()->{notices();button(screen(),R.string.hb_notice_add).performClick();idle();});
        screens.put("noticeboard name",()->{notices();button(screen(),R.string.hb_notice_boards).performClick();button(screen(),R.string.hb_notice_new_board).performClick();idle();});
        screens.put("grocery item",()->{call("configureGroceries",HomeLayout.GROCERY);button(screen(),R.string.hb_grocery_add).performClick();idle();});
        screens.put("clock place",()->{call("configureClock",HomeLayout.WORLD_CLOCK);ReflectionHelpers.callInstanceMethod(ReflectionHelpers.getField(a,"clockEditor"),"search",ClassParameter.from(WorldClockSettings.Place.class,null));idle();});
        screens.put("clock title",()->{call("configureClock",HomeLayout.WORLD_CLOCK);button(screen(),R.string.hb_wc_display).performClick();idle();all(screen()).stream().filter(v->v instanceof Button b&&b.getText().toString().startsWith(a.getString(R.string.hb_wc_title)+" ·")).findFirst().get().performClick();idle();});
        screens.put("widget colour",()->{call("widgetAppearance",HomeLayout.NOTICE,ClassParameter.from(Bundle.class,null),ClassParameter.from(String.class,null));((CheckBox)ReflectionHelpers.getField(ReflectionHelpers.getField(a,"appearanceEditor"),"inheritColor")).setChecked(false);idle();});
        screens.put("calendar days",()->{call("calendarDayEditor",ClassParameter.from(int.class,7),ClassParameter.from(Consumer.class,(Consumer<Integer>)n->{}));idle();});
    }
    private WidgetExpansion.Content expand(String key){
        call("expandWidget",key,ClassParameter.from(Bundle.class,null));WidgetExpansion x=ReflectionHelpers.getField(a,"expandedWidget");
        if(ReflectionHelpers.getField(x,"content")==null)ReflectionHelpers.callInstanceMethod(x,"mountContent");idle();return ReflectionHelpers.getField(x,"content");
    }
    /** The screen a person sees: the open dialog without the dashboard behind it. */
    private View open(){if(host==null)return screen();Dialog d=a.nativeDashboardDialog();return d==null?host.root():ReflectionHelpers.getField(d,"modal");}
    private static android.graphics.Rect at(View v){int[] p=new int[2];v.getLocationInWindow(p);return new android.graphics.Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());}
    private static boolean beside(android.graphics.Rect a,android.graphics.Rect b){return a.top<b.bottom&&b.top<a.bottom;}
    private static String name(View v){return v==null?"nothing":v.getClass().getSimpleName()+" '"+(v instanceof TextView t&&t.length()>0?t.getText():String.valueOf(v.getContentDescription()))+"'";}
    private View focused(){return open().findFocus();}
    /** One arrow press: what the screen leaves alone, Android's own window moves at 1080p and Homeboard's dialog at 4K. */
    private void arrow(int key,int direction){
        if(host!=null){for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})a.dispatchKeyEvent(new KeyEvent(action,key));idle();return;}
        Dialog d=ShadowDialog.getLatestDialog();boolean used=d.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,key));d.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,key));
        if(!used){View next=focused()==null?null:focused().focusSearch(direction);if(next!=null)next.requestFocus(direction);}idle();
    }
    /** From every control in the row next to a field, one press must land in the field's own row; and some control must lead straight to the field. */
    private void arrowsReachEveryField(int width,int height){
        List<String> wrong=new ArrayList<>();int fields=0;
        for(var place:screens.entrySet()){
            start(width,height);place.getValue().run();
            List<View> controls=all(open()).stream().filter(v->v.isFocusable()&&v.isEnabled()&&v.isShown()&&v.getWidth()>0&&v.getHeight()>0&&!(v instanceof ScrollView)&&!(v instanceof HorizontalScrollView)&&v!=open()).toList();
            for(View field:controls){if(!(field instanceof EditText f))continue;fields++;if(f.length()==0&&(f.getInputType()&InputType.TYPE_MASK_CLASS)==InputType.TYPE_CLASS_TEXT)f.setText("abc");idle();var here=at(f);
                boolean direct=false,neighbours=false;
                for(boolean down:new boolean[]{true,false}){
                    var side=controls.stream().filter(v->{var r=at(v);return (down?r.bottom<=here.top+2:r.top>=here.bottom-2)&&r.left<here.right&&here.left<r.right;}).toList();
                    if(side.isEmpty())continue;
                    View nearest=side.stream().min(Comparator.comparingInt(v->down?-at(v).bottom:at(v).top)).get();
                    for(View from:side){if(!beside(at(from),at(nearest)))continue;neighbours=true;from.requestFocus();if(!from.isFocused())continue;if(from instanceof EditText e)e.setSelection(e.length());
                        arrow(down?KeyEvent.KEYCODE_DPAD_DOWN:KeyEvent.KEYCODE_DPAD_UP,down?View.FOCUS_DOWN:View.FOCUS_UP);View now=focused();
                        if(now==f)direct=true;if(now==null||!beside(at(now),here))wrong.add(place.getKey()+" "+(down?"Down":"Up")+" from "+name(from)+" missed "+name(f)+" and went to "+name(now));}
                }
                if(!place.getKey().equals("calendar days"))for(boolean down:new boolean[]{true,false}){   // that one is an overlay: the dashboard's cards behind it are no way out
                    var side=controls.stream().filter(v->{var r=at(v);return v.isShown()&&v.isFocusable()&&(down?r.top>=here.bottom-2:r.bottom<=here.top+2)&&r.left<here.right&&here.left<r.right;}).toList();
                    if(side.isEmpty())continue;
                    View nearest=side.stream().min(Comparator.comparingInt(v->down?at(v).top:-at(v).bottom)).get();
                    for(boolean end:new boolean[]{true,false}){f.requestFocus();f.setSelection(end?f.length():0);arrow(down?KeyEvent.KEYCODE_DPAD_DOWN:KeyEvent.KEYCODE_DPAD_UP,down?View.FOCUS_DOWN:View.FOCUS_UP);View now=focused();
                        if(now==null||!beside(at(now),at(nearest)))wrong.add(place.getKey()+" "+(down?"Down":"Up")+" from "+name(f)+" passed "+name(nearest)+" and went to "+name(now));}
                }
                if(neighbours&&!direct){boolean sideways=false;for(View v:controls)if(v!=f&&beside(at(v),here))for(int d:new int[]{KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_RIGHT}){v.requestFocus();for(int i=0;i<20&&focused()==v;i++)arrow(d,d==KeyEvent.KEYCODE_DPAD_LEFT?View.FOCUS_LEFT:View.FOCUS_RIGHT);sideways|=focused()==f;}
                    if(!sideways)wrong.add(place.getKey()+": no arrow leads to "+name(f));}
            }
            close();controller=null;
        }
        assertTrue("fields seen: "+fields,fields>=15);assertEquals("",String.join("\n",wrong));
    }
    /** Android scores the next control by the distance between centres, so a field across the whole screen lost to a small button beyond it (seen on Cast1). */
    @Test public void arrowsVisitAWideFieldBetweenSmallButtons(){
        start(1920,1080);Dialog d=new Dialog(a);LinearLayout column=new LinearLayout(a);column.setOrientation(LinearLayout.VERTICAL);List<View> order=new ArrayList<>();
        for(int i=0;i<6;i++){boolean field=i==1||i==2;TextView v=field?TextEntry.field(a,PaletteColors.from(0xff101a23),"field "+i):new Button(a);v.setText("row "+i);if(field)v.setSingleLine();v.setFocusableInTouchMode(true);order.add(v);column.addView(v,new LinearLayout.LayoutParams(field||i==4?-1:160,90));}
        d.setContentView(column,new ViewGroup.LayoutParams(1800,-1));d.show();idle();List<String> wrong=new ArrayList<>();
        for(int i=0;i<order.size();i++)for(int step:new int[]{1,-1}){if(i+step<0||i+step>=order.size()||i+step!=1&&i+step!=2)continue;   // into a field
            order.get(i).requestFocus();arrow(step>0?KeyEvent.KEYCODE_DPAD_DOWN:KeyEvent.KEYCODE_DPAD_UP,step>0?View.FOCUS_DOWN:View.FOCUS_UP);View now=column.findFocus();
            if(now!=order.get(i+step))wrong.add((step>0?"Down":"Up")+" from row "+i+" went to "+name(now));}
        d.dismiss();assertEquals("",String.join("\n",wrong));
    }
    @Test public void uhdArrowsReachEveryField(){arrowsReachEveryField(3840,2160);}
    @Test public void hdArrowsReachEveryField(){arrowsReachEveryField(1920,1080);}

    /** New data (the list of apps, a package change) redraws the dashboard behind the dialog, which shares its window at 4K. */
    @Test public void uhdRedrawLeavesTheOpenScreenItsFocus(){
        List<String> lost=new ArrayList<>();
        for(var place:screens.entrySet()){
            start(3840,2160);place.getValue().run();
            int buttons=0;for(View v:all(open())){if(!(v instanceof EditText)&&!(v instanceof Button&&buttons<1)||!v.isShown()||v.getWidth()==0||!v.requestFocus()||!v.isFocused())continue;
                if(!(v instanceof EditText))buttons++;ReflectionHelpers.callInstanceMethod(a,"render",ClassParameter.from(int.class,0));idle();if(!v.isFocused())lost.add(place.getKey()+": "+name(v)+" lost the focus to "+name(host.root().findFocus()));}
            if(a.nativeDashboardDialog()==null){close();controller=null;continue;}   // the calendar's editor is part of the dashboard's own overlay
            while(a.nativeDashboardDialog()!=null)a.nativeDashboardDialog().cancel();idle();
            View after=host.root().findFocus();if(after==null||!after.isShown())lost.add(place.getKey()+": closing it left the focus on "+name(after));
            close();controller=null;
        }
        assertEquals("",String.join("\n",lost));
    }
    /** A screen may open the next one and then close itself; the dashboard must be reachable again after the last one closes. */
    @Test public void uhdDialogsMayCloseInAnyOrder(){
        start(3840,2160);DashboardDialog first=new DashboardDialog(a),second=new DashboardDialog(a);Button one=new Button(a),two=new Button(a);first.setContentView(one);second.setContentView(two);
        first.show();second.show();idle();assertTrue(two.isFocused());first.dismiss();idle();assertTrue("the open one keeps the focus",two.isFocused());
        second.dismiss();idle();View after=host.root().findFocus();assertNotNull(after);assertTrue(after.isShown());
        first.show();idle();assertTrue(one.isFocused());first.hide();idle();assertFalse(one.isFocused());assertNotNull(host.root().findFocus());first.show();idle();assertTrue(one.isFocused());first.dismiss();
    }
    @Test public void uhdRedrawWhileTypingKeepsTheText(){
        start(3840,2160);screens.get("grocery item").run();EditText field=field(R.string.hb_grocery_name);field.setText("eggs");
        EditText input=openKeyboard(field,KeyEvent.KEYCODE_DPAD_CENTER);input.setText("milk");Dialog window=ShadowDialog.getLatestDialog();
        call("render",ClassParameter.from(int.class,0));focusTopWindow();
        assertTrue(window.isShowing());assertEquals("milk",input.getText().toString());assertTrue(input.isFocused());
        window.cancel();focusTopWindow();assertEquals("eggs",field.getText().toString());assertTrue(field.isFocused());
        input=openKeyboard(field,KeyEvent.KEYCODE_DPAD_CENTER);input.setText("milk");call("render",ClassParameter.from(int.class,0));focusTopWindow();
        button(input.getRootView(),R.string.hb_wc_done).performClick();focusTopWindow();assertEquals("milk",field.getText().toString());assertTrue("focus stays on this screen",open().hasFocus());
    }
    /** Android's own dialog on top, if one is open; Homeboard's dialogs are windows too at 1080p. */
    private Dialog prompt(){Dialog d=ShadowDialog.getLatestDialog();return d!=null&&d.isShowing()&&!(d instanceof DashboardDialog)?d:null;}
    /** What a person with a remote sees of the focus: a control that shows it, or the reason why there is none. */
    private String lostFocus(){
        View focus=screen().findFocus(),shown=open();
        if(focus==null)return "nothing has the focus";if(!focus.isShown())return "the focus is on a hidden "+name(focus);if(shown.findFocus()!=focus)return "the focus is behind the screen, on "+name(focus);
        if(focus==shown||focus instanceof ViewGroup g&&!g.isClickable()&&g.getOnFocusChangeListener()==null&&all(g).stream().anyMatch(v->v!=g&&v.isFocusable()&&v.isShown()&&v.isEnabled()))return "the focus is on a frame, "+name(focus);
        return null;
    }
    /** A screen that replaces its contents must not take the focus with it: opens every dialog, presses every button on it, then Back. */
    private void everyScreenChangeKeepsAFocus(int width,int height){
        Map<String,Runnable> dialogs=new LinkedHashMap<>();
        for(String key:new String[]{HomeLayout.PODCAST,HomeLayout.TIMER,HomeLayout.AIR,HomeLayout.RAIN,HomeLayout.TEMPERATURE,HomeLayout.CALENDAR,HomeLayout.WORLD_CLOCK,HomeLayout.GROCERY,HomeLayout.NOTICE,HomeLayout.FAVORITES})dialogs.put("expanded "+key,()->expand(key));
        dialogs.put("podcast setup",()->podcasts("add"));dialogs.put("podcast queue",()->podcasts("queue"));
        dialogs.put("notice editor",this::notices);dialogs.put("grocery editor",()->call("configureGroceries",HomeLayout.GROCERY));dialogs.put("clock editor",()->call("configureClock",HomeLayout.WORLD_CLOCK));
        dialogs.put("appearance editor",()->call("widgetAppearance",HomeLayout.NOTICE,ClassParameter.from(Bundle.class,null),ClassParameter.from(String.class,null)));
        Set<String> lost=new LinkedHashSet<>();int presses=0;
        for(var dialog:dialogs.entrySet()){
            start(width,height);ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(50));
            for(int i=0,count=1;i<count;i++){
                dialog.getValue().run();focusTopWindow();String why=lostFocus();if(why!=null)lost.add(dialog.getKey()+" opened: "+why);
                Map<ViewParent,Integer> row=new HashMap<>();   // two of a row of presets are enough
                List<View> buttons=all(open()).stream().filter(v->v instanceof Button&&v.isShown()&&v.isEnabled()&&row.merge(v.getParent(),1,Integer::sum)<=(v.getParent() instanceof LinearLayout l&&l.getOrientation()==LinearLayout.VERTICAL?12:2)).toList();count=buttons.size();
                if(i<count){View b=buttons.get(i);String step=dialog.getKey()+", "+name(b);b.requestFocus();
                    if(b.isFocused()){b.performClick();presses++;focusTopWindow();for(Dialog d;(d=prompt())!=null;){d.dismiss();focusTopWindow();if(prompt()==d)break;}
                        if((why=lostFocus())!=null)lost.add(step+": "+why);
                        press(KeyEvent.KEYCODE_BACK);if((why=lostFocus())!=null)lost.add(step+", then Back: "+why);}}
                for(int left=0;left<6;left++){Dialog d=host!=null?a.nativeDashboardDialog():ShadowDialog.getLatestDialog();if(d==null||!d.isShowing())break;d.dismiss();focusTopWindow();}
            }
            close();controller=null;
        }
        assertTrue("buttons pressed: "+presses,presses>=60);assertEquals("",String.join("\n",lost));
    }
    @Test public void uhdEveryScreenChangeKeepsAFocus(){everyScreenChangeKeepsAFocus(3840,2160);}
    @Test public void hdEveryScreenChangeKeepsAFocus(){everyScreenChangeKeepsAFocus(1920,1080);}
    /** The podcast notification and the screensaver's timers open their screen above an editor that is still open. */
    @Test public void uhdClosingAScreenAboveAnotherGivesTheArrowsBack(){
        start(3840,2160);notices();View add=button(open(),R.string.hb_notice_add);add.requestFocus();View editor=open();
        a.onNewIntent(new android.content.Intent("homeboard.OPEN_PODCAST"));focusTopWindow();assertNotSame("podcasts open above the editor",editor,open());
        WidgetExpansion x=ReflectionHelpers.getField(a,"expandedWidget");x.dismiss();focusTopWindow();assertSame(editor,open());assertNull(lostFocus());
        arrow(KeyEvent.KEYCODE_DPAD_DOWN,View.FOCUS_DOWN);View below=focused();assertNotNull(below);assertNotSame(add,below);arrow(KeyEvent.KEYCODE_DPAD_UP,View.FOCUS_UP);assertSame(add,focused());
    }
    /** A remote that presents itself as a keyboard, and a keyboard: up and down leave a line of text at once, left and right stay in it. */
    @Test public void arrowsInsideTheText(){
        for(int[] size:new int[][]{{3840,2160},{1920,1080}}){
            for(int device:new int[]{0,KeyCharacterMap.VIRTUAL_KEYBOARD}){
                start(size[0],size[1]);screens.get("grocery item").run();EditText f=field(R.string.hb_grocery_quantity);f.setText("abc");f.requestFocus();f.setSelection(1);idle();
                key(device,KeyEvent.KEYCODE_DPAD_RIGHT);assertTrue("right stays with the text",f.isFocused());
                for(boolean down:new boolean[]{true,false}){f.requestFocus();f.setSelection(1);assertFalse("one press must leave "+(down?"down":"up"),f.onKeyDown(down?KeyEvent.KEYCODE_DPAD_DOWN:KeyEvent.KEYCODE_DPAD_UP,event(device,KeyEvent.ACTION_DOWN,down?KeyEvent.KEYCODE_DPAD_DOWN:KeyEvent.KEYCODE_DPAD_UP)));assertEquals(1,f.getSelectionStart());}
                close();controller=null;
                start(size[0],size[1]);screens.get("notice").run();EditText n=field(R.string.hb_notice_message);n.setText("one\ntwo\nthree");n.requestFocus();n.setSelection(1);idle();
                assertEquals(3,n.getLayout().getLineCount());   // "one", "two", "three": the cursor's line decides
                for(int[] place:new int[][]{{1,KeyEvent.KEYCODE_DPAD_DOWN,1},{1,KeyEvent.KEYCODE_DPAD_UP,0},{5,KeyEvent.KEYCODE_DPAD_DOWN,1},{5,KeyEvent.KEYCODE_DPAD_UP,1},{9,KeyEvent.KEYCODE_DPAD_UP,1},{9,KeyEvent.KEYCODE_DPAD_DOWN,0}}){
                    n.requestFocus();n.setSelection(place[0]);assertEquals("cursor at "+place[0]+", key "+place[1],place[2]==1,n.onKeyDown(place[1],event(device,KeyEvent.ACTION_DOWN,place[1])));}
                close();controller=null;
            }
        }
    }
    private static KeyEvent event(int device,int action,int key){return new KeyEvent(0,0,action,key,0,0,device,0);}
    private void key(int device,int key){Dialog d=host==null?ShadowDialog.getLatestDialog():null;for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP}){if(d!=null)d.dispatchKeyEvent(event(device,action,key));else a.dispatchKeyEvent(event(device,action,key));}idle();}
    /** The calendar selects its number so that typing replaces it; a cursor placed in the middle stays there. */
    @Test public void uhdTypingWindowKeepsTheSelection(){
        start(3840,2160);screens.get("calendar days").run();EditText days=field(R.string.hb_cal_custom_hint);EditText input=openKeyboard(days,KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("all of it is selected",List.of(0,input.length()),List.of(input.getSelectionStart(),input.getSelectionEnd()));assertEquals("7",input.getText().toString());input.getText().replace(input.getSelectionStart(),input.getSelectionEnd(),"1");assertEquals("1",input.getText().toString());
        ShadowDialog.getLatestDialog().cancel();focusTopWindow();close();controller=null;
        start(3840,2160);screens.get("grocery item").run();EditText name=field(R.string.hb_grocery_name);name.setText("eggs");
        name.setSelection(2);input=openKeyboard(name,KeyEvent.KEYCODE_DPAD_CENTER);assertEquals(List.of(2,2),List.of(input.getSelectionStart(),input.getSelectionEnd()));ShadowDialog.getLatestDialog().cancel();focusTopWindow();
        name.setSelection(0);input=openKeyboard(name,KeyEvent.KEYCODE_DPAD_CENTER);assertEquals("a cursor nobody placed goes to the end",List.of(4,4),List.of(input.getSelectionStart(),input.getSelectionEnd()));
    }
    /** The preview button hides the keyboard first; with a remote that must not throw the focus away. */
    private void failedPreviewKeepsTheFocus(int width,int height) throws Exception {
        start(width,height);PodcastExpanded p=podcasts("feed");Button preview=button(open(),R.string.hb_pc_preview);preview.requestFocus();press(KeyEvent.KEYCODE_DPAD_CENTER);
        java.util.concurrent.ExecutorService worker=ReflectionHelpers.getField(p,"worker");worker.submit(()->{}).get();idle();
        assertTrue("the preview failed",ReflectionHelpers.<String>getField(p,"message").length()>0);assertEquals(name(preview),name(screen().findFocus()));
    }
    @Test public void uhdFailedPreviewKeepsTheFocus() throws Exception {failedPreviewKeepsTheFocus(3840,2160);}
    @Test public void hdFailedPreviewKeepsTheFocus() throws Exception {failedPreviewKeepsTheFocus(1920,1080);}

    /** The embedded surface has four times the pixels, so every control must have twice the size it has at 1080p. */
    @Test public void uhdControlsAreTwiceTheirHdSize(){
        Map<String,Runnable> every=new LinkedHashMap<>(screens);every.put("dashboard",()->{});every.put("settings menu",()->{call("homeSettings");idle();});
        for(String key:new String[]{HomeLayout.AIR,HomeLayout.RAIN,HomeLayout.TEMPERATURE,HomeLayout.CALENDAR,HomeLayout.WORLD_CLOCK,HomeLayout.GROCERY,HomeLayout.NOTICE,HomeLayout.FAVORITES})every.put("expanded "+key,()->expand(key));
        List<String> wrong=new ArrayList<>();
        for(var place:every.entrySet()){
            Map<String,float[]> hd=new HashMap<>();   // by name: a list shows more rows on one output than on the other
            try{start(1920,1080);place.getValue().run();for(View v:all(open()))if(v instanceof TextView t&&v.isShown()&&(t.length()>0||t.getContentDescription()!=null))hd.put(name(v),size(t));}finally{close();controller=null;}
            int compared=0;try{start(3840,2160);place.getValue().run();for(View v:all(open()))if(v instanceof TextView t&&v.isShown()&&(t.length()>0||t.getContentDescription()!=null)&&hd.containsKey(name(v))){compared++;
                float[] was=hd.get(name(v)),now=size(t);for(int k=0;k<was.length;k++)if(Math.abs(now[k]-2*was[k])>3){wrong.add(place.getKey()+": "+name(v)+" "+new String[]{"text","minimum height","top padding","left padding"}[k]+" is "+now[k]+", at 1080p "+was[k]);}}}finally{close();controller=null;}
            if(compared<Math.min(3,hd.size()))wrong.add(place.getKey()+": only "+compared+" of "+hd.size()+" controls found at 4K");
        }
        assertEquals("",String.join("\n",wrong));
    }
    /** Android's own dialogs are ordinary windows at either output, so at 4K they keep the size they have at 1080p. */
    @Test public void uhdPromptsKeepTheirHdSize(){
        Map<String,Runnable> prompts=new LinkedHashMap<>();
        prompts.put("rain coordinates",()->ReflectionHelpers.callInstanceMethod(first("rainWidgets"),"coordinates"));
        prompts.put("rain city",()->ReflectionHelpers.callInstanceMethod(first("rainWidgets"),"input",ClassParameter.from(String.class,a.getString(R.string.hb_rain_city)),ClassParameter.from(String.class,""),ClassParameter.from(Consumer.class,(Consumer<String>)n->{})));
        prompts.put("air coordinates",()->ReflectionHelpers.callInstanceMethod(first("airWidgets"),"enterCoordinates"));
        prompts.put("temperature place",()->ReflectionHelpers.callInstanceMethod(expand(HomeLayout.TEMPERATURE),"configure"));
        List<String> wrong=new ArrayList<>();
        for(var prompt:prompts.entrySet()){
            List<String> names=new ArrayList<>();List<float[]> hd=new ArrayList<>();
            for(boolean uhd:new boolean[]{false,true}){
                start(uhd?3840:1920,uhd?2160:1080);prompt.getValue().run();focusTopWindow();int i=0;
                for(View v:all(ShadowDialog.getLatestDialog().getWindow().getDecorView()))if(v instanceof TextView t&&v.isShown()){if(!uhd){names.add(name(v));hd.add(size(t));continue;}
                    float[] was=hd.get(i),now=size(t);assertEquals(names.get(i++),name(v));for(int k=0;k<was.length;k++)if(Math.abs(now[k]-was[k])>2){wrong.add(prompt.getKey()+": "+name(v)+" "+new String[]{"text","minimum height","top padding","left padding"}[k]+" is "+now[k]+", at 1080p "+was[k]);}}
                close();controller=null;
            }
        }
        assertEquals("",String.join("\n",wrong));
    }
    private Object first(String widgets){return ((Map<String,?>)ReflectionHelpers.getField(a,widgets)).values().iterator().next();}
    private static float[] size(TextView t){return new float[]{t.getTextSize(),Math.max(t.getMinHeight(),t.getMinimumHeight()),t.getPaddingTop(),t.getPaddingLeft()};}

    // 1080p: OK already worked (Cast1, 2026-12-19). A remote that sends Enter for OK only moved to the next control.
    @Test public void hdOkTypesInPlace(){start(1920,1080);notices();button(screen(),R.string.hb_notice_add).performClick();idle();EditText body=field(R.string.hb_notice_message);assertSame(body,openKeyboard(body,KeyEvent.KEYCODE_DPAD_CENTER));}
    @Test public void hdEnterFromARemoteTypesInPlace(){start(1920,1080);call("configureGroceries",HomeLayout.GROCERY);button(screen(),R.string.hb_grocery_add).performClick();idle();EditText name=field(R.string.hb_grocery_name);assertSame(name,openKeyboard(name,KeyEvent.KEYCODE_ENTER));}
    @Test @Config(qualifiers="w390dp-h844dp-port-notnight-xhdpi") public void touchDevicesKeepAndroidsOwnField(){
        var phone=Robolectric.buildActivity(android.app.Activity.class).create();assertSame(EditText.class,TextEntry.field(phone.get(),PaletteColors.from(0xff101a23),"Name").getClass());phone.destroy();
    }
}
