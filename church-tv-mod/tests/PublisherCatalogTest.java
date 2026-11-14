package com.church.recordmod;
import java.io.File;
import java.util.*;
public class PublisherCatalogTest {
  public static void main(String[] args)throws Exception{
    File dir=new File(System.getProperty("java.io.tmpdir"),"publisher-test-"+System.nanoTime());
    PublisherCatalog repo=new PublisherCatalog(dir);
    List<String> events=new ArrayList<>();
    PublisherCatalog.Loader loader=(url)->{
      if(url.endsWith("page=2"))return "<span class='item-name-text'><a href='item.php?id=2'>두 번째 설교</a></span>";
      return "<span class='item-name-text'><a href='item.php?id=1'>첫 번째 설교</a></span><a href='/shop/list.php?ca_id=3055&amp;page=2'>2</a>";
    };
    repo.update("영적생활",loader,(titles,state)->events.add(state+":"+titles.size()));
    if(!events.contains("loading:1")||!events.contains("done:2"))throw new AssertionError(events.toString());
    if(repo.read("영적생활").size()!=2)throw new AssertionError("cache");
    List<String> failure=new ArrayList<>();
    repo.update("영적생활",url->{throw new java.io.IOException("offline");},(titles,state)->failure.add(state+":"+titles.size()));
    if(!failure.contains("cached:2")||!failure.contains("failed:2"))throw new AssertionError(failure.toString());
    if(PublisherCatalog.lastPage("<a href='/shop/list.php?ca_id=9999&amp;page=99'>x</a>","3055")!=1)throw new AssertionError("wrong category");
    System.out.println("PUBLISHER_CATALOG_PASS");
  }
}
