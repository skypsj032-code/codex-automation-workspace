package com.church.recordmod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class HomeLayout {
    static final String PREF = "home_cards";
    static final String LIVE_AND_NEWS_INTRODUCED = "home_live_and_news_introduced";

    enum Card {
        SEARCH("영상 검색"),
        LIVE("실시간 예배"),
        BULLETIN("교회주보"),
        WORSHIP("예배안내"),
        NEWS("교우소식 전체"),
        NEWSPAPER("연세뉴스"),
        CONDOLENCE("조의", ChurchGuideData.NewsTopic.CONDOLENCE),
        WEDDING("결혼", ChurchGuideData.NewsTopic.WEDDING),
        BIRTH("출산", ChurchGuideData.NewsTopic.BIRTH),
        BUSINESS("개업", ChurchGuideData.NewsTopic.BUSINESS),
        OTHER("기타 교우소식", ChurchGuideData.NewsTopic.OTHER),
        VIDEOS("최근 예배 · 찬양");

        final String title;
        final ChurchGuideData.NewsTopic topic;
        Card(String title) { this(title, null); }
        Card(String title, ChurchGuideData.NewsTopic topic) {
            this.title = title;
            this.topic = topic;
        }
        boolean isChurchGuide() { return this == BULLETIN || this == WORSHIP || this == NEWS || this == NEWSPAPER; }
    }

    private static final List<Card> DEFAULTS = Arrays.asList(
        Card.LIVE, Card.BULLETIN, Card.NEWS, Card.NEWSPAPER, Card.SEARCH, Card.WORSHIP,
        Card.CONDOLENCE, Card.WEDDING, Card.BIRTH, Card.VIDEOS);

    static List<Card> read(String saved) {
        List<Card> cards = new ArrayList<>();
        if (saved == null) return new ArrayList<>(DEFAULTS);
        for (String key : saved.split(",")) {
            for (Card card : Card.values()) {
                if (card.name().equals(key) && !cards.contains(card)) cards.add(card);
            }
        }
        return cards;
    }

    static String write(List<Card> cards) {
        StringBuilder encoded = new StringBuilder();
        for (Card card : cards) {
            if (encoded.length() > 0) encoded.append(',');
            encoded.append(card.name());
        }
        return encoded.toString();
    }

    static void addLiveAndNews(List<Card> cards) {
        if (!cards.contains(Card.LIVE)) cards.add(0, Card.LIVE);
        int afterLive = cards.indexOf(Card.LIVE) + 1;
        if (!cards.contains(Card.NEWS)) cards.add(afterLive, Card.NEWS);
        if (!cards.contains(Card.NEWSPAPER)) cards.add(cards.indexOf(Card.NEWS) + 1, Card.NEWSPAPER);
    }

    static boolean move(List<Card> cards, Card card, int position) {
        int from = cards.indexOf(card);
        if (from < 0 || from == position || position < 0 || position >= cards.size()) return false;
        cards.add(position, cards.remove(from));
        return true;
    }

    private HomeLayout() {}
}
