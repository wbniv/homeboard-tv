package com.gathin.tvhome;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class TouchLayoutTest {
    private List<HomeLayout.Cell> base(){return List.of(new HomeLayout.Cell("a",0,0,0,4,2),new HomeLayout.Cell("b",1,0,0,4,2));}
    @Test public void draftHasNoEffectUntilSerializedAndNeverChangesBase(){TouchLayout initial=new TouchLayout().resolved(base());TouchLayout draft=new TouchLayout(initial.encode());draft.move("b",0);draft.pages.put("b",2);draft.sizes.put("b",2);assertEquals(List.of("a","b"),initial.order);assertEquals(1,initial.page("b"));TouchLayout saved=new TouchLayout(draft.encode()).resolved(base());assertEquals(List.of("b","a"),saved.order);assertEquals(2,saved.page("b"));assertEquals(1,base().get(1).page);}
    @Test public void deletedWidgetsArePrunedAndNewWidgetsFollowSavedPage(){TouchLayout saved=new TouchLayout().resolved(base());saved.pages.put("a",2);TouchLayout next=saved.resolved(List.of(base().get(1),new HomeLayout.Cell("c",3,0,0,1,1)));assertFalse(next.order.contains("a"));assertFalse(next.pages.containsKey("a"));assertEquals(3,next.page("c"));assertEquals(List.of("b","c"),next.order);}
    @Test public void baseRowOrderIsStableWithoutMutatingTheTvCells(){var cells=new ArrayList<>(base());Collections.reverse(cells);assertEquals(List.of("a","b"),new TouchLayout().resolved(cells).order);assertEquals("b",cells.get(0).key);}
    @Test public void invalidStateIsRefusedInsteadOfSilentlyOverwritten(){assertThrows(IllegalArgumentException.class,()->new TouchLayout("garbage"));assertThrows(IllegalArgumentException.class,()->new TouchLayout("{\"order\":[\"a\"],\"pages\":{\"a\":-1},\"sizes\":{}}"));}
}
