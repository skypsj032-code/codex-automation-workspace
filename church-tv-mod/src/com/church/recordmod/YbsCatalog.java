package com.church.recordmod;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Site category links and the public YBSTV catalog's video entries. */
final class YbsCatalog {
    private static final String BASE="https://www.ybstv.com";
    private static final Pattern ARTICLE=Pattern.compile("(?is)<article\\b([^>]*)>(.*?)</article\\s*>");
    private static final Pattern HEADING=Pattern.compile("(?is)<h3\\b[^>]*>\\s*<a\\b([^>]*)>(.*?)</a\\s*>");
    private static final Pattern PAGE_NAV=Pattern.compile("(?is)<div\\b(?=[^>]*\\bclass\\s*=\\s*['\"][^'\"]*\\bpage-nav\\b[^'\"]*['\"])[^>]*>(.*?)</div\\s*>");
    private static final Pattern LINK=Pattern.compile("(?is)<a\\b([^>]*)>(.*?)</a\\s*>");
    private static final Pattern IMG=Pattern.compile("(?is)<img\\b([^>]*)>");
    private static final Pattern DATE=Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b");
    private static final Pattern MEDIA=Pattern.compile("(?is)<(video|audio)\\b([^>]*)>(.*?)</\\1\\s*>");
    private static final Pattern SOURCE=Pattern.compile("(?is)<source\\b([^>]*)>");
    private static final Pattern AUDIO=Pattern.compile("(?is)<audio\\b");
    private static final Pattern SCRIPT=Pattern.compile("(?is)<script\\b[^>]*>(.*?)</script\\s*>");
    private static final Pattern AUDIO_ATTACH=Pattern.compile("(?is)\\.attachMedia\\s*\\(\\s*audio\\s*\\)");
    private static final Pattern HLS_SOURCE=Pattern.compile("(?is)\\.loadSource\\s*\\(\\s*([\"'])(.*?)\\1\\s*\\)");
    private static final Pattern ENTITY=Pattern.compile("&(#x[0-9a-fA-F]+|#[0-9]+|amp|quot|apos|lt|gt|nbsp);",Pattern.CASE_INSENSITIVE);

    static final class Section {
        final String title,code;
        Section(String title,String code){this.title=title;this.code=code;}
    }
    static final class Group {
        final String key,title,description;
        final List<Section> sections;
        Group(String key,String title,String description,Section... entries){
            this.key=key;this.title=title;this.description=description;
            sections=Collections.unmodifiableList(Arrays.asList(entries));
        }
    }
    static final class Video {
        final String title,pageUrl,thumbnail,date;
        Video(String title,String url,String thumbnail,String date){
            this.title=title;this.pageUrl=url;this.thumbnail=thumbnail;this.date=date;
        }
    }
    private static final List<Group> GROUPS=Collections.unmodifiableList(Arrays.asList(
        new Group("B139","예배","주일·삼일·금요철야·특별예배",
            new Section("주일 1부 예배","BS100"),new Section("주일 2부 예배","BS101"),
            new Section("주일 2부 전체실황","BS102"),new Section("주일 3부 청년연합예배","BS103"),
            new Section("주일 4부 주일밤예배","BS104"),new Section("주일 5부 감사찬양기도","BS111"),
            new Section("삼일예배","BS105"),new Section("금요철야예배","BS106"),
            new Section("수어예배","BS107"),new Section("외국어예배","BS108"),
            new Section("성회 · 세미나","BS109"),new Section("특별예배 · 새벽예배","BS110")),
        new Group("B140","찬양","금요찬양·찬양대·예배찬양·특송",
            new Section("금요찬양모임","BS200"),new Section("찬양대","BS201"),
            new Section("예배찬양","BS202"),new Section("예배특송 · 찬양","BS203"),
            new Section("예배특송 · 연주","BS204")),
        new Group("B141","뉴스","YBS 뉴스·선교·홍보영상",
            new Section("YBS 뉴스","BS300"),new Section("테마영상","BS301"),
            new Section("선교영상","BS302"),new Section("홍보영상","BS303")),
        new Group("B142","문화 · 행사","뮤지컬·콘서트·교회 행사",
            new Section("뮤지컬 · 성극","BS400"),new Section("음악회 · 콘서트","BS401"),
            new Section("워십 · CCD","BS402"),new Section("교회설립기념문화축제","BS403"),
            new Section("절기행사","BS404"),new Section("기관행사","BS405"),
            new Section("지난행사","BS406")),
        new Group("B143","기획 · 특집","다큐멘터리·간증·방송 프로그램",
            new Section("사랑하는 성도여","BS500"),new Section("날마다 주님과 함께 (2017)","BS506"),
            new Section("예수가 오시는 대로","BS502"),new Section("하나님을 만난 그 사람들","BS503"),
            new Section("YBS 다큐","BS504"),new Section("성서의 땅을 가다","BS505"),
            new Section("날마다 주님과 함께 (2009)","BS501")),
        new Group("B144","어린이","인형극·어린이 찬양·영어 영상",
            new Section("인형극","BS600"),new Section("영어인형극","BS603"),
            new Section("찬양 · 워십댄스","BS601"),new Section("달란트대회","BS604"),
            new Section("연세 잉글리시 키즈","BS605"))
    ));
    private YbsCatalog(){}
    static List<Group> groups(){return GROUPS;}
    static Group group(String key){
        for(Group group:GROUPS)if(group.key.equals(key))return group;
        return null;
    }
    static Section section(String code){
        for(Group group:GROUPS)for(Section section:group.sections)
            if(section.code.equals(code))return section;
        return null;
    }
    static String listUrl(Section section,int page){
        if(section==null||page<1)throw new IllegalArgumentException("Invalid category or page");
        // The site's A display mode uses the same accessible list layout for
        // every category, even those whose own menu defaults to a grid or table.
        return BASE+"/page/subp.html?cd="+section.code+"&pg=A&sw=&pno="+page;
    }
    static int lastPage(String html,String category){
        if(html==null||section(category)==null)return 0;
        Matcher nav=PAGE_NAV.matcher(html);
        while(nav.find()){
            Matcher links=LINK.matcher(nav.group(1));
            while(links.find()){
                String body=links.group(2);
                if(!body.contains("fa-angles-right")&&!body.contains("fa-angle-double-right"))continue;
                String href=attribute(links.group(1),"href");
                String url=href!=null&&href.startsWith("?")?BASE+"/page/subp.html"+href:resolve(href);
                if(!isOfficialUrl(url))continue;
                try{
                    URI uri=URI.create(url);
                    if(!"/page/subp.html".equals(uri.getPath())||uri.getRawQuery()==null)continue;
                    String code="";int page=0;
                    for(String part:uri.getRawQuery().split("&")){
                        int equals=part.indexOf('=');if(equals<0)continue;
                        String key=URLDecoder.decode(part.substring(0,equals),"UTF-8");
                        String value=URLDecoder.decode(part.substring(equals+1),"UTF-8");
                        if("cd".equals(key))code=value;
                        else if("pno".equals(key))page=Integer.parseInt(value);
                    }
                    if(category.equals(code)&&page>0&&page<=10000)return page;
                }catch(Exception ignored){}
            }
        }
        return 0;
    }
    static String searchUrl(String query,int page){
        if(query==null||query.trim().isEmpty()||page<1)throw new IllegalArgumentException("Invalid search");
        try{return BASE+"/page/subp.html?cd=ybssr&pg=A&sw="+URLEncoder.encode(query.trim(),"UTF-8")+"&pno="+page;}
        catch(java.io.UnsupportedEncodingException impossible){throw new IllegalStateException(impossible);}
    }
    static boolean isOfficialUrl(String value){
        if(value==null)return false;
        try{
            URI u=URI.create(value);
            String host=u.getHost();
            return "https".equalsIgnoreCase(u.getScheme())&&u.getUserInfo()==null&&
                (u.getPort()==-1||u.getPort()==443)&&
                ("www.ybstv.com".equalsIgnoreCase(host)||"ybstv.com".equalsIgnoreCase(host));
        }catch(IllegalArgumentException ignored){return false;}
    }
    static String sequence(String value){
        if(!isOfficialUrl(value))return "";
        try{
            String query=URI.create(value).getRawQuery();
            if(query==null)return "";
            for(String pair:query.split("&")){
                int eq=pair.indexOf('=');
                if(eq>0&&"seq".equals(pair.substring(0,eq))){
                    String id=URLDecoder.decode(pair.substring(eq+1),"UTF-8");
                    return id.matches("[0-9]+")?id:"";
                }
            }
        }catch(Exception ignored){}
        return "";
    }
    static Section worshipSectionForUrl(String value){
        if(!isOfficialUrl(value))return null;
        try{
            String query=URI.create(value).getRawQuery();if(query==null)return null;
            for(String pair:query.split("&")){
                int eq=pair.indexOf('=');
                if(eq>0&&"cd".equals(pair.substring(0,eq))){
                    String code=URLDecoder.decode(pair.substring(eq+1),"UTF-8");
                    Group worship=group("B139");
                    for(Section section:worship.sections)if(section.code.equals(code))return section;
                }
            }
        }catch(Exception ignored){}
        return null;
    }
    static List<Video> parseList(String html,String category){
        List<Video> result=new ArrayList<>();
        if(html==null||(category!=null&&section(category)==null))return result;
        Set<String> seen=new HashSet<>();
        Matcher articles=ARTICLE.matcher(html);
        while(articles.find()){
            String attrs=articles.group(1),body=articles.group(2);
            String classes=attribute(attrs,"class");
            if(classes==null||!Arrays.asList(classes.split("\\s+")).contains("post-tp-17"))continue;
            Matcher head=HEADING.matcher(body);
            if(!head.find())continue;
            String url=resolve(attribute(head.group(1),"href"));
            if(!isDetail(url,category)||!seen.add(url))continue;
            String title=cleanText(head.group(2));
            if(title.isEmpty())continue;
            Matcher image=IMG.matcher(body),date=DATE.matcher(body);
            String thumbnail=image.find()?resolve(attribute(image.group(1),"src")):"";
            result.add(new Video(title,url,thumbnail==null?"":thumbnail,date.find()?date.group():""));
        }
        return result;
    }
    static String streamUrl(String html){
        if(html==null)return null;
        Matcher media=MEDIA.matcher(html);
        while(media.find()){
            String src=resolve(attribute(media.group(2),"src"));
            if(src!=null)return src;
            Matcher sources=SOURCE.matcher(media.group(3));
            while(sources.find()){
                src=resolve(attribute(sources.group(1),"src"));
                if(src!=null)return src;
            }
        }
        if(AUDIO.matcher(html).find()){
            Matcher scripts=SCRIPT.matcher(html);
            while(scripts.find()){
                String body=scripts.group(1);
                if(!AUDIO_ATTACH.matcher(body).find())continue;
                Matcher source=HLS_SOURCE.matcher(body);
                if(source.find()){
                    String src=resolve(entities(source.group(2)));
                    if(src!=null)return src;
                }
            }
        }
        return null;
    }
    private static String attribute(String attrs,String name){
        if(attrs==null)return null;
        Matcher m=Pattern.compile("(?is)(?:^|\\s)"+Pattern.quote(name)+"\\s*=\\s*([\"'])(.*?)\\1").matcher(attrs);
        return m.find()?entities(m.group(2).trim()):null;
    }
    private static String resolve(String raw){
        if(raw==null||raw.isEmpty())return null;
        try{
            URI url=URI.create(BASE+"/").resolve(raw).normalize();
            String scheme=url.getScheme(),host=url.getHost();
            if(host==null||!("http".equalsIgnoreCase(scheme)||"https".equalsIgnoreCase(scheme))||
               url.getUserInfo()!=null)return null;
            return url.toASCIIString();
        }catch(IllegalArgumentException ignored){return null;}
    }
    private static boolean isDetail(String value,String category){
        if(!isOfficialUrl(value))return false;
        try{
            URI u=URI.create(value);
            if(!"www.ybstv.com".equalsIgnoreCase(u.getHost())&&!"ybstv.com".equalsIgnoreCase(u.getHost()))return false;
            if(!"/page/subp.html".equals(u.getPath())||u.getRawQuery()==null)return false;
            String code="",mode="",seq="";
            for(String pair:u.getRawQuery().split("&")){
                int equals=pair.indexOf('=');if(equals<0)continue;
                String name=URLDecoder.decode(pair.substring(0,equals),"UTF-8");
                String part=URLDecoder.decode(pair.substring(equals+1),"UTF-8");
                if("cd".equals(name))code=part;else if("mo".equals(name))mode=part;else if("seq".equals(name))seq=part;
            }
            return (category==null?code.matches("BS[0-9]{3}"):category.equals(code))&&
                "_view".equals(mode)&&seq.matches("[0-9]+");
        }catch(Exception ignored){return false;}
    }
    private static String cleanText(String text){
        return entities(text.replaceAll("(?is)<[^>]*>"," ")).replaceAll("\\s+"," ").trim();
    }
    private static String entities(String input){
        Matcher m=ENTITY.matcher(input);StringBuffer output=new StringBuffer();
        while(m.find()){
            String entity=m.group(1),decoded;
            try{
                if(entity.startsWith("#x")||entity.startsWith("#X"))
                    decoded=new String(Character.toChars(Integer.parseInt(entity.substring(2),16)));
                else if(entity.startsWith("#"))
                    decoded=new String(Character.toChars(Integer.parseInt(entity.substring(1))));
                else if("amp".equalsIgnoreCase(entity))decoded="&";
                else if("quot".equalsIgnoreCase(entity))decoded="\"";
                else if("apos".equalsIgnoreCase(entity))decoded="'";
                else if("lt".equalsIgnoreCase(entity))decoded="<";
                else if("gt".equalsIgnoreCase(entity))decoded=">";
                else decoded=" ";
            }catch(Exception ignored){decoded=m.group();}
            m.appendReplacement(output,Matcher.quoteReplacement(decoded));
        }
        m.appendTail(output);return output.toString();
    }
}
