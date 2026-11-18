package com.church.recordmod;

import java.util.List;

public final class YbsCatalogTest {
    private static void check(boolean pass,String reason){
        if(!pass)throw new AssertionError(reason);
    }
    public static void main(String[] args){
        check(YbsCatalog.groups().size()==6,"all six site groups");
        int count=0;
        for(YbsCatalog.Group group:YbsCatalog.groups())count+=group.sections.size();
        check(count==40,"all forty site subcategories");
        String[][] codes={
            {"B139","BS100","BS101","BS102","BS103","BS104","BS111","BS105","BS106","BS107","BS108","BS109","BS110"},
            {"B140","BS200","BS201","BS202","BS203","BS204"},
            {"B141","BS300","BS301","BS302","BS303"},
            {"B142","BS400","BS401","BS402","BS403","BS404","BS405","BS406"},
            {"B143","BS500","BS506","BS502","BS503","BS504","BS505","BS501"},
            {"B144","BS600","BS603","BS601","BS604","BS605"}
        };
        java.util.Set<String> distinct=new java.util.HashSet<>();
        for(String[] row:codes){
            YbsCatalog.Group group=YbsCatalog.group(row[0]);
            check(group!=null&&group.sections.size()==row.length-1,"group contents "+row[0]);
            for(int i=1;i<row.length;i++){
                check(row[i].equals(group.sections.get(i-1).code),"website order "+row[i]);
                check(distinct.add(row[i]),"duplicate section "+row[i]);
            }
        }
        check("예배".equals(YbsCatalog.group("B139").title),"worship group");
        check("금요찬양모임".equals(YbsCatalog.section("BS200").title),"praise section");
        check(YbsCatalog.listUrl(YbsCatalog.section("BS102"),1).contains("pg=A"),"full service list layout");
        check(YbsCatalog.listUrl(YbsCatalog.section("BS501"),1).contains("pg=A"),"older program list layout");
        check(YbsCatalog.listUrl(YbsCatalog.section("BS200"),2)
            .equals("https://www.ybstv.com/page/subp.html?cd=BS200&pg=A&sw=&pno=2"),
            "category pagination");
        String navigation="<div class='page-nav '>"+
            "<a href='?pno=1&amp;cd=BS106&amp;pg=A'><i class='fa-solid fa-angles-left'></i></a>"+
            "<a href='?pno=5&amp;cd=BS106&amp;pg=A'>5</a>"+
            "<a href='?pno=28&amp;cd=BS106&amp;mo=&amp;sw=&amp;pg=A' class='pn-item mb-pt-hide'>"+
            "<i class='fa-solid fa-angles-right'></i></a></div>";
        check(YbsCatalog.lastPage(navigation,"BS106")==28,"last-page link gives the archive's real page count");
        check(YbsCatalog.lastPage(navigation,"BS101")==0,"another category's pagination cannot be used");
        check(YbsCatalog.lastPage("<div class='page-nav'><a href='https://evil.example/?pno=5&amp;cd=BS106'>"+
            "<i class='fa-angles-right'></i></a></div>","BS106")==0,"foreign pagination is rejected");
        check(YbsCatalog.lastPage("<div class='page-nav'><a href='?pno=5&amp;cd=BS106'>5</a></div>","BS106")==0,
            "a numbered page alone is not evidence of the last page");
        check(YbsCatalog.searchUrl("찬양 & 기도",2).equals(
            "https://www.ybstv.com/page/subp.html?cd=ybssr&pg=A&sw=%EC%B0%AC%EC%96%91+%26+%EA%B8%B0%EB%8F%84&pno=2"),
            "site-wide search and page encoding");
        check(YbsCatalog.isOfficialUrl("https://www.ybstv.com/page/subp.html?cd=BS200"),"official site accepted");
        check(!YbsCatalog.isOfficialUrl("https://www.ybstv.com.evil.example/"),"lookalike host rejected");
        check(!YbsCatalog.isOfficialUrl("https://evil.example@www.ybstv.com/"),"userinfo rejected");
        String html="<html><article class=\"post post-tp-17\">"+
            "<figure><a href=\"/page/subp.html?cd=BS200&amp;mo=_view&amp;seq=65902&amp;pno=1\">"+
            "<img src=\"https://cms.yonsei.or.kr/cover.jpg\" alt=\"image\"></a></figure>"+
            "<h3 class=\"title-5\"><a href=\"/page/subp.html?cd=BS200&amp;mo=_view&amp;seq=65902&amp;pno=1\">"+
            "온 세상 &amp; 위하여 &#39;사명&#39;</a></h3>"+
            "<div class=\"date\">2026-10-23<i>123</i></div></article>"+
            "<article class=\"post post-tp-17\"><h3><a href=\"https://evil.example/page?cd=BS200&amp;mo=_view&amp;seq=1\">bad</a></h3></article>"+
            "<article class=\"post post-tp-17\"><h3><a href=\"/page/subp.html?cd=BS203&amp;mo=_view&amp;seq=2\">different category</a></h3></article></html>";
        List<YbsCatalog.Video> videos=YbsCatalog.parseList(html,"BS200");
        check(videos.size()==1,"only matching official category videos");
        check(YbsCatalog.parseList(html,null).size()==2,"search may contain several categories");
        YbsCatalog.Video video=videos.get(0);
        check(video.title.equals("온 세상 & 위하여 '사명'"),"HTML title entities");
        check(video.pageUrl.equals("https://www.ybstv.com/page/subp.html?cd=BS200&mo=_view&seq=65902&pno=1"),"detail URL");
        check(YbsCatalog.sequence(video.pageUrl).equals("65902"),"shared video identity");
        check("주일 2부 예배".equals(YbsCatalog.sectionForUrl(
            "https://www.ybstv.com/page/subp.html?cd=BS101&mo=_view&seq=42").title),"search result worship category");
        check(YbsCatalog.group("B140").sections.contains(YbsCatalog.sectionForUrl(video.pageUrl)),"praise filter uses the official section");
        check(!YbsCatalog.group("B139").sections.contains(YbsCatalog.sectionForUrl(video.pageUrl)),"praise is distinct from worship");
        check(YbsCatalog.sectionForUrl("https://evil.example/page?cd=BS101&seq=42")==null,"untrusted search links are rejected");
        check(video.thumbnail.equals("https://cms.yonsei.or.kr/cover.jpg"),"thumbnail");
        check(video.date.equals("2026-10-23"),"video date");
        String detail="<video id='my-video'><source type='application/x-mpegURL' "+
            "src='https://ybsvod.vcast.im/vod/so.mp4/index.m3u8?x=1&amp;y=2'></video>";
        check("https://ybsvod.vcast.im/vod/so.mp4/index.m3u8?x=1&y=2".equals(YbsCatalog.streamUrl(detail)),
            "official video source");
        check(YbsCatalog.streamUrl("<video><source src='javascript:alert(1)'></video>")==null,"unsafe source rejected");
        check(YbsCatalog.streamUrl("<iframe src='https://example.com'></iframe>")==null,"unsupported video falls back");
        String audio="<audio preload='true' id='player'></audio><script>"+
            "var audio = document.querySelector('#player'); var hls = new Hls(); "+
            "hls.loadSource('https://ybsvod.vcast.im/aod/mp3:sample.mp3/playlist.m3u8');"+
            "hls.attachMedia(audio);</script>";
        check("https://ybsvod.vcast.im/aod/mp3:sample.mp3/playlist.m3u8".equals(YbsCatalog.streamUrl(audio)),
            "site audio HLS source");
        check("https://example.com/audio.mp3".equals(YbsCatalog.streamUrl("<audio src='https://example.com/audio.mp3'></audio>")),
            "direct audio source");
        System.out.println("YBSTV_CATALOG_PASS");
    }
}
