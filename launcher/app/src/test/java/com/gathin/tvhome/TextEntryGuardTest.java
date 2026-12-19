package com.gathin.tvhome;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * A text field made any other way than TextEntry.field cannot be typed in on a 4K TV, and looks fine on a phone and a 1080p TV
 * (Will, 2026-12-19: "'add podcast' section lacks a keyboard for/when remote control").
 */
public class TextEntryGuardTest {
    private static final String KIND="(?:[A-Za-z_.]*\\.)?(?:EditText|AppCompatEditText|TextInputEditText|AutoCompleteTextView|MultiAutoCompleteTextView|SearchView|ExtractEditText)";
    private static final Pattern JAVA=Pattern.compile("new\\s+"+KIND+"\\s*[({]|extends\\s+"+KIND+"\\b|"+KIND+"::new"),XML=Pattern.compile("<"+KIND+"\\b");
    static List<String> bypasses(Path main)throws Exception{
        List<String> found=new ArrayList<>();
        try(var files=Files.walk(main)){for(Path file:(Iterable<Path>)files.filter(Files::isRegularFile)::iterator){
            String name=file.getFileName().toString();boolean xml=name.endsWith(".xml");if(!xml&&!name.endsWith(".java")&&!name.endsWith(".kt")||name.equals("TextEntry.java"))continue;
            Matcher m=(xml?XML:JAVA).matcher(new String(Files.readAllBytes(file),java.nio.charset.StandardCharsets.UTF_8));while(m.find())found.add(main.relativize(file)+": "+m.group());
        }}return found;
    }
    @Test public void everyTextFieldComesFromTextEntry()throws Exception{
        List<String> found=bypasses(Path.of("src/main"));
        assertTrue("Make these with TextEntry.field(activity, palette, label), or nobody can type in them with a remote on a 4K TV: "+found,found.isEmpty());
    }
    @Test public void theGuardSeesEachWayToMakeOne()throws Exception{
        Path dir=Files.createTempDirectory("guard");
        for(String code:List.of("var a=new EditText(x);","new android.widget.EditText(this)","class A extends EditText{}","f(AutoCompleteTextView::new);","new android.widget.SearchView (c)")){
            Files.write(dir.resolve("A.java"),(code).getBytes());assertEquals(code,1,bypasses(dir).size());
        }
        Files.write(dir.resolve("A.java"),("EditText a=TextEntry.field(x,p,\"n\");").getBytes());assertTrue(bypasses(dir).isEmpty());
        Files.write(dir.resolve("a.xml"),("<LinearLayout><EditText android:id=\"@+id/a\"/></LinearLayout>").getBytes());assertEquals(1,bypasses(dir).size());
        Files.delete(dir.resolve("A.java"));Files.delete(dir.resolve("a.xml"));Files.delete(dir);
    }
}
