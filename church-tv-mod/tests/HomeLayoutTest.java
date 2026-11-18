package com.church.recordmod;

import java.util.Arrays;
import java.util.List;

public final class HomeLayoutTest {
    public static void main(String[] args) {
        List<HomeLayout.Card> cards = HomeLayout.read(null);
        if (!cards.containsAll(Arrays.asList(HomeLayout.Card.SEARCH, HomeLayout.Card.LIVE,
            HomeLayout.Card.BULLETIN, HomeLayout.Card.WORSHIP, HomeLayout.Card.NEWS, HomeLayout.Card.NEWSPAPER,
            HomeLayout.Card.CONDOLENCE, HomeLayout.Card.WEDDING, HomeLayout.Card.BIRTH, HomeLayout.Card.VIDEOS)))
            throw new AssertionError("Upgrade should keep the existing cards and introduce the topic cards");
        if (!HomeLayout.read("").isEmpty())
            throw new AssertionError("A user can hide every card");
        List<HomeLayout.Card> ordered = HomeLayout.read("WORSHIP,BULLETIN,UNKNOWN,WORSHIP,NEWS");
        if (!HomeLayout.write(ordered).equals("WORSHIP,BULLETIN,NEWS"))
            throw new AssertionError("Saved order and unique valid cards should survive read and write");
        if (!HomeLayout.addNewspaper(ordered) ||
            !HomeLayout.write(ordered).equals("WORSHIP,BULLETIN,NEWS,NEWSPAPER") ||
            HomeLayout.addNewspaper(ordered) || HomeLayout.addNewspaper(HomeLayout.read("")))
            throw new AssertionError("Add Yonsei News once after the last church guide card");
        if (!HomeLayout.move(ordered, HomeLayout.Card.WORSHIP, 2) ||
            !HomeLayout.write(ordered).equals("BULLETIN,NEWS,WORSHIP,NEWSPAPER") ||
            !HomeLayout.move(ordered, HomeLayout.Card.NEWSPAPER, 0) ||
            !HomeLayout.write(ordered).equals("NEWSPAPER,BULLETIN,NEWS,WORSHIP"))
            throw new AssertionError("Dragging inserts the card while keeping the other cards in order");
        if (HomeLayout.move(ordered, HomeLayout.Card.NEWSPAPER, 0) ||
            HomeLayout.move(ordered, HomeLayout.Card.LIVE, 0) ||
            HomeLayout.move(ordered, HomeLayout.Card.WORSHIP, 4))
            throw new AssertionError("Invalid or unchanged drop positions should be ignored");
        System.out.println("HOME_LAYOUT_PASS");
    }
}
