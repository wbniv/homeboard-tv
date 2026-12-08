package com.gathin.tvhome;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.json.*;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(org.robolectric.RobolectricTestRunner.class) @Config(sdk=34)
public class NoticeAppearanceTest {
    @Test public void overridesInheritIndependentlyAndNeverMultiplyAlpha()throws Exception{
        WidgetAppearance a=WidgetAppearance.parse(new JSONObject().put("opacity",50).put("icon","cup"));PaletteColors inherited=PaletteColors.from(0xff001122);assertSame(inherited,a.palette(inherited));assertEquals(50,a.opacity(20));assertEquals("cup",a.glyph(HomeLayout.NOTICE));assertEquals(50,WidgetAppearance.parse(a.json()).opacity(99));
        a.color=0xffffffff;assertEquals(0xffffffff,a.palette(inherited).surface);assertEquals(android.graphics.Color.rgb(24,26,28),a.palette(inherited).text);
        assertEquals("",WidgetAppearance.parse(new JSONObject().put("icon","none")).glyph(HomeLayout.NOTICE));assertEquals("",new WidgetAppearance().glyph(HomeLayout.HEADER_CLOCK));
    }
    @Test public void rejectsInvalidAppearanceRatherThanClamping()throws Exception{
        for(JSONObject j:List.of(new JSONObject().put("opacity",101),new JSONObject().put("opacity",12.5),new JSONObject().put("opacity","20"),new JSONObject().put("color","red"),new JSONObject().put("icon","http://example.com/icon")))assertThrows(Exception.class,()->WidgetAppearance.parse(j));
    }
    @Test public void notesShareContentButNotAppearanceAndRemovalRetainsArchive()throws Exception{
        HomeLayout l=new HomeLayout();l.addPanel(HomeLayout.NOTICE);l.addPanel(HomeLayout.NOTICE+":2");JSONObject board=l.noticeBoard(HomeLayout.NOTICE);String text="อาหารอยู่ในตู้เย็น\nDinner is in the fridge.";NoticeData.put(board,"n1",text,true,100);NoticeData.put(board,"n2","Plumber Friday",false,100);l.appearances.put(HomeLayout.NOTICE,WidgetAppearance.parse(new JSONObject().put("color","#123456").put("opacity",0)));
        HomeLayout restored=HomeLayout.parse(l.encode());assertEquals(text,NoticeData.visible(restored.noticeBoard(HomeLayout.NOTICE+":2"),false).get(0).getString("body"));assertNull(restored.appearance(HomeLayout.NOTICE+":2").color);assertEquals(Integer.valueOf(0),restored.appearance(HomeLayout.NOTICE).opacity);
        restored.delete(HomeLayout.NOTICE,true);assertFalse(restored.appearances.containsKey(HomeLayout.NOTICE));assertEquals(2,restored.noticeBoard(HomeLayout.NOTICE+":2").getJSONArray("notes").length());
        JSONObject n=NoticeData.note(restored.noticeBoard(HomeLayout.NOTICE+":2"),"n1");n.put("archived",true);assertEquals(1,NoticeData.visible(restored.noticeBoard(HomeLayout.NOTICE+":2"),true).size());assertEquals(text,n.getString("body"));
    }
    @Test public void reorderRespectsPinGroupsAndValidationPreservesExactText()throws Exception{
        JSONObject book=NoticeData.defaults(),b=book.getJSONObject(NoticeData.DEFAULT);NoticeData.put(b,"a","A",true,1);NoticeData.put(b,"b","B",false,1);NoticeData.put(b,"c","C",false,1);NoticeData.move(b,"c",-1);assertEquals("c",NoticeData.visible(b,false).get(1).getString("id"));NoticeData.move(b,"c",-1);assertEquals("a",NoticeData.visible(b,false).get(0).getString("id"));NoticeData.validate(book);NoticeData.note(b,"a").put("body","");assertThrows(Exception.class,()->NoticeData.validate(book));
    }
    @Test public void phoneSnapshotRoundTripRetainsSharedNotesStyleAndSource()throws Exception{
        HomeLayout l=new HomeLayout();l.addPanel(HomeLayout.NOTICE);l.addPanel(HomeLayout.TRELLO);JSONObject draft=PhoneConfiguration.snapshot(l,new JSONObject(),8,4);for(int i=0;i<draft.getJSONArray("widgets").length();i++){JSONObject w=draft.getJSONArray("widgets").getJSONObject(i);if(w.getString("key").equals(HomeLayout.NOTICE))w.put("appearance",new JSONObject().put("icon","pin").put("opacity",50));else w.getJSONObject("settings").put("listId","list-1");}
        HomeLayout next=PhoneConfiguration.validate(draft,l,new JSONObject(),Set.of()).layout;assertEquals("list-1",next.trelloList);assertEquals(Integer.valueOf(50),next.appearance(HomeLayout.NOTICE).opacity);assertNull(l.appearance(HomeLayout.NOTICE).opacity);
        draft.getJSONObject("noticeboards").getJSONObject(NoticeData.DEFAULT).put("notes",new JSONArray().put(new JSONObject().put("id","x").put("body"," ").put("pinned",false).put("archived",false).put("created",1).put("edited",1)));assertThrows(Exception.class,()->PhoneConfiguration.validate(draft,l,new JSONObject(),Set.of()));
    }
    @Test public void selectingMissingTrelloListDoesNotChooseAnother()throws Exception{
        JSONObject json=new JSONObject().put("id","board").put("name","Kitchen").put("lists",new JSONArray().put(new JSONObject().put("id","one").put("name","Shopping").put("pos",1).put("cards",new JSONArray())));
        TrelloBoardSnapshot b=TrelloBoardSnapshot.parse(json);assertSame(b,b.selectedList(""));assertEquals("one",b.selectedList("one").lists.get(0).id);assertTrue(b.selectedList("deleted").missingSelection);assertTrue(b.selectedList("deleted").lists.isEmpty());assertEquals(1,b.lists.size());
    }
}
