package com.gathin.tvhome;

import org.xmlpull.v1.*;
import java.io.*;
import java.net.*;
import java.util.*;

/** Bounded public RSS/Atom metadata. No HTML execution or external entities. */
final class PodcastFeed {
    static final int MAX_BYTES=8*1024*1024;
    record Episode(String id,String title,String url,String description) {}
    record Feed(String url,String title,List<Episode> episodes) {}
    static String https(String value) {
        try { URI u=new URI(value.trim()).normalize();
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)throw new IllegalArgumentException();
            return u.toASCIIString();
        }catch(Exception e){throw new IllegalArgumentException("Use a public HTTPS feed address");}
    }
    static Feed fetch(String address) throws Exception {
        String identity=https(address),current=identity;
        for(int redirect=0;redirect<6;redirect++){
            HttpURLConnection c=(HttpURLConnection)new URL(current).openConnection();
            c.setConnectTimeout(12000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent","Homeboard-Podcasts/1");
            try {
                int code=c.getResponseCode();
                if(code>=300&&code<400){current=https(new URL(new URL(current),c.getHeaderField("Location")).toString());continue;}
                if(code!=200)throw new IOException("HTTP "+code);
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];
                try(InputStream in=c.getInputStream()){int n;while((n=in.read(b))!=-1){if(out.size()+n>MAX_BYTES)throw new IOException("Feed exceeds 8 MiB");out.write(b,0,n);}}
                Feed parsed=parse(current,out.toByteArray());
                List<Episode> stable=new ArrayList<>();for(Episode e:parsed.episodes())stable.add(new Episode(identity+e.id().substring(current.length()),e.title(),e.url(),e.description()));
                return new Feed(identity,parsed.title(),List.copyOf(stable));
            }finally{c.disconnect();}
        }throw new IOException("Too many redirects");
    }
    static Feed parse(String address,byte[] data) throws Exception {
        if(data.length>MAX_BYTES)throw new IOException("Feed too large");
        XmlPullParser p=XmlPullParserFactory.newInstance().newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
        p.setInput(new ByteArrayInputStream(data),null);
        String title="",id="",name="",audio="",description="",capture="";
        StringBuilder text=new StringBuilder();boolean entry=false;int entryDepth=0;
        List<Episode> episodes=new ArrayList<>();Set<String> seen=new HashSet<>();boolean feed=false;
        for(int event=p.getEventType();event!=XmlPullParser.END_DOCUMENT;event=p.nextToken()){
            if(event==XmlPullParser.DOCDECL)throw new IOException("Entities are unsupported");
            if(p.getDepth()>32)throw new IOException("Feed nesting too deep");
            if(event==XmlPullParser.START_TAG){String tag=p.getName();
                if(tag.equals("rss")||tag.equals("feed"))feed=true;
                if(tag.equals("item")||tag.equals("entry")){entry=true;entryDepth=p.getDepth();id="";name="";audio="";description="";}
                if(entry&&(tag.equals("enclosure")||tag.equals("link")&&"enclosure".equals(p.getAttributeValue(null,"rel")))){
                    String url=p.getAttributeValue(null,tag.equals("enclosure")?"url":"href");
                    if(url!=null)try{audio=https(new URL(new URL(address),url).toString());}catch(IllegalArgumentException ignored){}
                }
                if(tag.equals("title")||entry&&(tag.equals("guid")||tag.equals("id")||tag.equals("description")||tag.equals("summary")||tag.equals("encoded"))){capture=tag;text.setLength(0);}
            }else if(event==XmlPullParser.TEXT||event==XmlPullParser.CDSECT||event==XmlPullParser.ENTITY_REF){if(!capture.isEmpty()&&text.length()<16000)text.append(p.getText());}
            else if(event==XmlPullParser.END_TAG){String tag=p.getName();
                if(tag.equals(capture)){String value=text.toString().trim();
                    if(tag.equals("title")){if(entry)name=value;else if(title.isEmpty())title=value;}
                    else if(tag.equals("guid")||tag.equals("id"))id=value;else description=value;
                    capture="";
                }
                if(entry&&p.getDepth()==entryDepth){if(!audio.isEmpty()&&episodes.size()<200){String key=id.isEmpty()?audio:id;if(seen.add(key))episodes.add(new Episode(address+"#"+key,name.isEmpty()?audio:name,audio,description));}entry=false;}
            }
        }
        if(!feed||title.isEmpty())throw new IOException("This address is not a podcast feed");
        return new Feed(address,title,List.copyOf(episodes));
    }
}
