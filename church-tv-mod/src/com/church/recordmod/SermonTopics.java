package com.church.recordmod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Publisher-inspired subject names; matches are suggestions based on video titles. */
final class SermonTopics {
    private static final class Topic {
        final String label,code;final String[] words;
        Topic(String label,String code,String... words){this.label=label;this.code=code;this.words=words;}
    }
    private static final Topic[] TOPICS={
        new Topic("기도","3025","기도","간구","중보"),
        new Topic("믿음","3030","믿음","믿는","믿으","신앙"),
        new Topic("회개","3085","회개","죄사함","죄 사함","회심"),
        new Topic("성령","3050","성령","성신","방언"),
        new Topic("영적생활","3055","영적","신앙생활","신앙 생활","영혼"),
        new Topic("가정","3005","가정","가족","부부","결혼","자녀"),
        new Topic("고난·부활","3015","고난","부활","수난","십자가"),
        new Topic("관계","3020","관계","이웃","화목","용서"),
        new Topic("말세","3035","말세","재림","심판","종말"),
        new Topic("문제해결·질병치료","3040","문제 해결","문제해결","질병","치료","치유","병 고침","병고침"),
        new Topic("비전","3045","비전","소망","꿈"),
        new Topic("예수","3060","예수","그리스도","보혈"),
        new Topic("은혜","3063","은혜","은총"),
        new Topic("예물","3065","예물","헌금","십일조"),
        new Topic("전도","3070","전도","복음 전파","복음전파","영혼 구원","영혼구원"),
        new Topic("직분","3075","직분","직임","사명"),
        new Topic("축복","3080","축복","복받","복 받","복된","복을"),
        new Topic("회복","3090","회복","되찾"),
        new Topic("강해설교","3010","강해")
    };
    private static final String PUBLISHER="https://www.yonseibooks.com/shop/list.php?ca_id=";
    private static final Pattern PRAYER=Pattern.compile("(?<![가-힣A-Za-z0-9])기도|(?:금요|새벽|철야|중보|통성|합심|주일)기도");
    static List<String> labels(){
        List<String> labels=new ArrayList<>();for(Topic topic:TOPICS)labels.add(topic.label);
        return Collections.unmodifiableList(labels);
    }
    static boolean matches(String topic,String title){
        if(topic==null||topic.isEmpty())return true;
        if(title==null||title.isEmpty())return false;
        String text=title.toLowerCase(Locale.ROOT);
        for(Topic item:TOPICS)if(item.label.equals(topic)){
            for(String word:item.words){
                if("기도".equals(item.label)&&"기도".equals(word)){
                    if(PRAYER.matcher(text).find())return true;
                }else if(text.contains(word))return true;
            }
            return false;
        }
        return false;
    }
    static String publisherUrl(String topic){
        for(Topic item:TOPICS)if(item.label.equals(topic))return PUBLISHER+item.code;
        return PUBLISHER+"30";
    }
}
