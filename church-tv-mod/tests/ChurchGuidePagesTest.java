package com.church.recordmod;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class ChurchGuidePagesTest {
    public static void main(String[] args) throws IOException {
        ChurchGuideData.Archive news = new ChurchGuideData.Archive(page ->
            page == 1 ? source(1, 30, true) : source(30, 38, false));
        check(news.read(0, 10), 1, 10, true);
        check(news.read(1, 10), 11, 20, true);
        check(news.read(2, 10), 21, 30, true);
        check(news.read(3, 10), 31, 38, false);
        check(news.read(1, 10), 11, 20, true);
        check(news.read(0, 15), 1, 15, true);
        check(news.read(1, 15), 16, 30, true);
        check(news.read(2, 15), 31, 38, false);
        check(news.read(1, 5), 6, 10, true);

        boolean[] unavailable = {true};
        ChurchGuideData.Archive retryingNews = new ChurchGuideData.Archive(page -> {
            if (page == 1) return source(1, 12, true);
            if (page != 2) throw new AssertionError("Cannot fetch beyond the final source page");
            if (unavailable[0]) throw new IOException("Temporary connection failure");
            return source(12, 18, false);
        });
        check(retryingNews.read(0, 10), 1, 10, true);
        try {
            retryingNews.read(1, 10);
            throw new AssertionError("Report an interrupted load so the user can retry");
        } catch (IOException expected) {
            unavailable[0] = false;
        }
        check(retryingNews.read(0, 10), 1, 10, true);
        check(retryingNews.read(1, 10), 11, 18, false);
        check(retryingNews.read(2, 10), 21, 20, false);

        ChurchGuideData.Archive bulletins = new ChurchGuideData.Archive(page ->
            page == 1 ? source(1, 1, true) : source(2, 3, false));
        check(bulletins.read(0, 1), 1, 1, true);
        check(bulletins.read(1, 1), 2, 2, true);
        check(bulletins.read(2, 1), 3, 3, false);
        check(bulletins.read(0, 1), 1, 1, true);
        if (!ChurchGuideData.bulletinHeading("2026년 11월 15일 교회 주보").equals("2026년 11월 15일"))
            throw new AssertionError("Use the issue date from the title, which can differ from the upload date");
        if (!ChurchGuideData.bulletinHeading("2026년\u00a011월 15일 교회 주보").equals("2026년 11월 15일"))
            throw new AssertionError("Treat nonbreaking spaces in an official title as ordinary spaces");
        if (!ChurchGuideData.bulletinHeading("2026년 성탄 예배 특별 주보").equals("2026년 성탄 예배 특별 주보"))
            throw new AssertionError("Preserve a special issue's title");
        ChurchGuideData.Entry bulletin = new ChurchGuideData.Entry("1", "2026년 11월 15일 교회 주보", "2026-11-13", "");
        if (!ChurchGuideData.bulletinIssueDate(bulletin.title).equals("2026년 11월 15일"))
            throw new AssertionError("Show the issue date regardless of the posting date");
        if (!ChurchGuideData.bulletinIssueDate("2026년 성탄 예배 특별 주보").isEmpty())
            throw new AssertionError("Do not invent a date for an issue without a dated title");
        String excerpt = ChurchGuideData.newsExcerpt("12. 교우소식", "교우소식\n\n 첫 번째 문장\n두 번째 문장");
        if (!excerpt.equals("첫 번째 문장 두 번째 문장"))
            throw new AssertionError("A home excerpt should start with the published body");
        String article = ChurchGuideData.newspaperExcerpt("기사 제목",
            "<div id='before'>메뉴</div><div id = \"news-ct\"><p>\uFFFC&lt;사진설명&gt; 행사 사진</p>" +
            "<div>첫 문장</div></div><p>기자 이름</p>");
        if (!"첫 문장".equals(article))
            throw new AssertionError("The newspaper preview must come from the article body: " + article);
        if (!ChurchGuideData.newsExcerpt("12. 교우소식", "교우소식").isEmpty())
            throw new AssertionError("A title-only source should not duplicate the title");
        if (!ChurchGuideData.newsExcerpt("12.\t 교우\u00a0소식", "교우 소식\n** 소식을 전합니다. **\n둘째 줄").equals("소식을 전합니다. 둘째 줄"))
            throw new AssertionError("A preview should read cleanly when the source includes tab padding and emphasis");
        if (ChurchGuideData.newsExcerpt("소식", repeat("가", 160)).length() != 121)
            throw new AssertionError("Long bodies should have a bounded preview");
        checkTopic("교우 가족 소식", "조의를 표합니다.\n고인: ○○○ 님\n빈소: ○○ 장례식장", ChurchGuideData.NewsTopic.CONDOLENCE);
        checkTopic("교우 가족 소식", "결혼을 축하드립니다.\n예식: 11월 22일", ChurchGuideData.NewsTopic.WEDDING);
        checkTopic("교우 가정 득남", "축하합니다.", ChurchGuideData.NewsTopic.BIRTH);
        checkTopic("교우 소식", "개업예배를 안내합니다.", ChurchGuideData.NewsTopic.BUSINESS);
        checkTopic("교우 근황", "함께 기도해 주셔서 감사합니다.", ChurchGuideData.NewsTopic.OTHER);
        String condolence = ChurchGuideData.homeNewsExcerpt("부고",
            "조의를 표합니다.\n**빈소**: 서울 장례식장\n\n발인： 11월 19일", ChurchGuideData.NewsTopic.CONDOLENCE);
        if (!condolence.equals("빈소 서울 장례식장\n발인 11월 19일"))
            throw new AssertionError(condolence);
        String wedding = ChurchGuideData.homeNewsExcerpt("결혼", "예식 장소: 안디옥성전\n예식 일시: 토요일 오후 1시",
            ChurchGuideData.NewsTopic.WEDDING);
        if (!wedding.equals("예식 일시 토요일 오후 1시\n예식 장소 안디옥성전"))
            throw new AssertionError(wedding);
        if (!ChurchGuideData.homeNewsExcerpt("부고","안내문",ChurchGuideData.NewsTopic.CONDOLENCE).equals("안내문"))
            throw new AssertionError("Use the published excerpt when fields are absent");
        System.out.println("CHURCH_GUIDE_PAGES_PASS");
    }

    private static void checkTopic(String title, String body, ChurchGuideData.NewsTopic expected) {
        if (ChurchGuideData.newsTopic(title, body) != expected)
            throw new AssertionError("Unexpected topic for " + title + ": " + expected);
    }

    private static String repeat(String value, int times) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < times; i++) result.append(value);
        return result.toString();
    }

    private static ChurchGuideData.EntryPage source(int first, int last, boolean hasMore) {
        List<ChurchGuideData.Entry> entries = new ArrayList<>();
        for (int id = first; id <= last; id++)
            entries.add(new ChurchGuideData.Entry(Integer.toString(id), "", "", ""));
        return new ChurchGuideData.EntryPage(entries, hasMore);
    }

    private static void check(ChurchGuideData.EntryPage page, int first, int last, boolean hasMore) {
        if (page.entries.size() != last - first + 1 || page.hasMore != hasMore)
            throw new AssertionError("Wrong page size or end of list");
        for (int index = 0; index < page.entries.size(); index++) {
            if (!page.entries.get(index).id.equals(Integer.toString(first + index)))
                throw new AssertionError("An entry was repeated or skipped");
        }
    }
}
