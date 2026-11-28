package com.church.recordmod;

import java.util.List;
import java.util.Iterator;
import java.util.Locale;
import java.util.regex.Pattern;

final class VideoSearch {
    private static final Pattern SPACE=Pattern.compile("[\\s\\p{Z}]+");

    static String clean(String value){return SPACE.matcher(value).replaceAll(" ").trim();}
    static String fold(String value){return SPACE.matcher(value).replaceAll("").toLowerCase(Locale.ROOT);}
    static boolean matches(String title,String query){
        String folded=fold(query);
        return !folded.isEmpty()&&fold(title).contains(folded);
    }

    static String anchor(String query){
        String compact=SPACE.matcher(query).replaceAll("");
        int count=compact.codePointCount(0,compact.length());
        if(count<2)return "";
        // ponytail: A single letter survives any spacing; filter the paged results locally.
        int middle=compact.offsetByCodePoints(0,(count-1)/2);
        int letter=compact.codePointAt(middle);
        return Character.isLetterOrDigit(letter)?new String(Character.toChars(letter)):"";
    }

    static void remember(List<String> history,String query){
        String display=clean(query);
        if(display.isEmpty())return;
        remove(history,display);
        history.add(0,display);
        if(history.size()>12)history.subList(12,history.size()).clear();
    }

    static void remove(List<String> history,String query){
        String folded=fold(query);
        Iterator<String> entries=history.iterator();
        while(entries.hasNext())if(fold(entries.next()).equals(folded))entries.remove();
    }
}
