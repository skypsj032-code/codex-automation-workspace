package com.church.recordmod;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Public product-title metadata only; no paid audio or account access. */
final class SermonPublisher {
    static final int PUBLISHER_TITLE=1,RELATED_TITLE=2;
    private static final Pattern ITEM=Pattern.compile("(?is)<span\\b[^>]*\\bclass\\s*=\\s*(['\"])[^'\"]*\\bitem-name-text\\b[^'\"]*\\1[^>]*>(.*?)</span\\s*>");
    private static final Pattern BRACKETS=Pattern.compile("\\[([^\\]]+)\\]");
    static List<String> parseTitles(String html){
        Set<String> unique=new LinkedHashSet<>();if(html==null)return new ArrayList<>(unique);
        Matcher items=ITEM.matcher(html);
        while(items.find()){
            String body=items.group(2);
            if(!body.toLowerCase(Locale.ROOT).contains("item.php"))continue;
            String title=entities(body.replaceAll("(?is)<[^>]*>"," ")).replaceAll("\\s+"," ").trim();
            if(!title.isEmpty()&&title.length()<=200)unique.add(title);
        }
        return new ArrayList<>(unique);
    }
    static String titleKey(String value){
        if(value==null)return "";
        Matcher matcher=BRACKETS.matcher(value);StringBuffer out=new StringBuffer();
        while(matcher.find()){
            String label=matcher.group(1);
            boolean decoration=label.contains("예배")||label.contains("목사")||label.contains("연세중앙교회")||label.equals("말씀");
            matcher.appendReplacement(out,decoration?" ":Matcher.quoteReplacement(matcher.group()));
        }
        matcher.appendTail(out);
        String key=out.toString().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
        return key.length()>=4?key:"";
    }
    static boolean sameTitle(String official,String video){
        String key=titleKey(official);return !key.isEmpty()&&key.equals(titleKey(video));
    }
    private static String entities(String value){
        String text=value.replace("&nbsp;"," ").replace("&amp;","&").replace("&quot;","\"")
            .replace("&#39;","'").replace("&lt;","<").replace("&gt;",">");
        Matcher m=Pattern.compile("&#(x[0-9a-fA-F]+|[0-9]+);").matcher(text);StringBuffer out=new StringBuffer();
        while(m.find()){
            try{
                String n=m.group(1);int point=n.charAt(0)=='x'?Integer.parseInt(n.substring(1),16):Integer.parseInt(n);
                m.appendReplacement(out,Matcher.quoteReplacement(new String(Character.toChars(point))));
            }catch(Exception invalid){m.appendReplacement(out,Matcher.quoteReplacement(m.group()));}
        }
        m.appendTail(out);return out.toString();
    }
}
