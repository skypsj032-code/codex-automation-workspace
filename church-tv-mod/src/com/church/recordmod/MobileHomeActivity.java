package com.church.recordmod;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.TypedValue;
import android.util.Rational;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.drawable.GradientDrawable;
import android.util.LruCache;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.Serializable;
import java.lang.reflect.Field;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Touch-first portrait home and live navigation, backed by the official APIs
 * used by the stock Yonsei Church TV app.
 * The original TV screen and original PlaybackActivity remain available.
 */
public final class MobileHomeActivity extends Activity {
    private boolean renderedDark;
    private static final String HOME_NEWS_OPTION="home_news_preview";
    private static final int[] HOME_NEWS_COUNTS={0,3,5,10,15,20};
    private static final int HOME_EDIT_HOLD_MS=3000;

    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService workers=Executors.newFixedThreadPool(3);
    private final ExecutorService imageWorkers=Executors.newFixedThreadPool(3);
    private final ExecutorService savedLookup=Executors.newSingleThreadExecutor();
    private final LruCache<String,Bitmap> imageCache=new LruCache<String,Bitmap>(16);
    private LinearLayout page;
    private LinearLayout tabs;
    private LinearLayout bottomTabs;
    private FrameLayout contentStage;
    private LinearLayout appFrame,appHeader;
    private FrameLayout wideRoot;
    private View navDivider;
    private MiniPlaybackBar miniPlayer;
    private boolean inMiniPip,miniPipExitPending,internalNavigation,keepAudioFromPip;
    private boolean firstScene=true;
    private int transitionTicket;
    private static volatile java.lang.ref.WeakReference<MobileHomeActivity> visibleHome=
        new java.lang.ref.WeakReference<MobileHomeActivity>(null);
    private static final class ResumeChipData {
        final String content,alternate,url,date,name;
        ResumeChipData(String content,String alternate,String url,String date,String name){
            this.content=content;this.alternate=alternate;this.url=url;this.date=date;this.name=name;
        }
    }
    /** Used by the legacy splash guard. A paused Home is still a valid
     * application destination behind Settings, Library, or the player.
     */
    public static boolean hasActiveHome(){
        MobileHomeActivity home=visibleHome.get();
        return home!=null&&!home.isFinishing()&&
            (android.os.Build.VERSION.SDK_INT<17||!home.isDestroyed());
    }
    private LinearLayout contentTarget;
    private HorizontalScrollView categoryScroll;
    private ScrollView scroll;
    private String current="home";
    private RecordingLibraryScreen libraryScreen;
    private Bundle libraryState;
    private String libraryBack="home";
    private String currentKey="";
    private String selectedCategoryTitle;
    private String ybsSection="";
    private String ybsSearchQuery="";
    private boolean ybsOpening;
    private int currentPage=1;
    private volatile int generation=0;
    private volatile int homeNewsRequest=0;
    private final android.util.LruCache<String,HomeNewsSummary> homeNewsSummaries=new android.util.LruCache<>(90);
    private java.util.List<HomeLayout.Card> homeCards;
    private LinearLayout homeSearchBar,homeSearchHistory;
    private EditText homeSearchField;
    private LinearLayout searchRecentPanel;
    private EditText searchRecentField;
    private boolean imeKeyboardVisible;
    private Button homeEdit;
    private TextView appTitle;
    private android.widget.ImageView appLogo;
    private boolean homeEditing;
    private final java.util.Map<HomeLayout.Card,HomeTile> homeTiles=new java.util.EnumMap<>(HomeLayout.Card.class);
    private boolean homeContentReady;
    private ScrollView cachedHomeScroll;
    private LinearLayout cachedHomePage;
    private int cachedHomeScrollY;
    private Button addHomeCard;
    private View homeSettings;
    private HomeCardDrag homeDrag;
    private HomeTile draggedTile;
    private TextView dragLabel;
    private View dropLine;
    private final int[] homeScreenLocation=new int[2];
    private float dragStartY,dragY;
    private boolean homeDragMoved;
    private final Runnable scrollHomeDrag=this::scrollDuringHomeDrag;
    private int sermonYear=0,sermonVisibleLimit=20;
    private String sermonQuery="",sermonCategory="",sermonTopic="";
    private String publisherTopic="",publisherState="";
    private java.util.Set<String> publisherTitles=java.util.Collections.emptySet();
    private java.util.Map<String,Integer> sermonTopicKinds=java.util.Collections.emptyMap();
    private long publisherVersion=0;
    private long publisherRequest=0;
    private final java.util.concurrent.ExecutorService publisherWorker=java.util.concurrent.Executors.newFixedThreadPool(2);
    private java.util.concurrent.Future<?> publisherTask;
    private TextView publisherHint;
    private Button publisherRetry;
    private boolean sermonLoading;
    private java.util.List<MergedSermons.Entry> sermonResults=java.util.Collections.emptyList();
    private java.util.List<Integer> sermonYears=java.util.Collections.emptyList();
    private SermonCatalog.Snapshot sermonPendingSnapshot;
    private long sermonShownRevision=-1;
    private volatile SermonCatalogSync sermonCatalogSync;
    private boolean catalogInitFailed;
    private static final java.util.Map<String,SermonCatalogSync> CATALOG_SESSIONS=new java.util.HashMap<>();
    private LinearLayout sermonItems,sermonYearRow;
    private TextView sermonStatus,sermonTailStatus;
    private Button sermonMore,sermonRefresh;
    private Button sermonRetry,sermonTailRetry;
    private long lastSermonExpand;
    private boolean sermonExpandPosted;
    private final Runnable sermonCatalogPoll=new Runnable(){
        @Override public void run(){
            if(!foreground)return;
            SermonCatalogSync sync=sermonCatalogSync;
            if(sync!=null){
                if("sermons".equals(current)||"worship".equals(current)||"home".equals(current))sync.startIfDue();
                if("sermons".equals(current)){
                    updateSermonStatus();
                    if(!sermonLoading&&sync.catalog().revision()!=sermonShownRevision)refreshSermonCatalog(false);
                }
            }
            handler.postDelayed(this,UiPolling.SERMON_CATALOG_MS);
        }
    };
    private static final class DownloadBinding {
        final Button button;final String title,date,url,content,alternate;
        final boolean audio;
        DownloadBinding(Button button,String title,String date,String url,String content,String alternate,boolean audio){
            this.button=button;this.title=title;this.date=date;this.url=url;this.content=content;this.alternate=alternate;
            this.audio=audio;
        }
    }
    private final java.util.List<DownloadBinding> downloadButtons=new java.util.ArrayList<>();
    private boolean downloadRefreshPending;
    private final Runnable refreshDownloadLabels=()->refreshDownloadButtons();
    private MergedSermons globalFeed;
    private String globalQuery="";
    private String globalGroup="";
    private boolean globalLoading,globalMore;
    private final java.util.Map<String,View> globalResults=new java.util.HashMap<>();
    private static final String VIDEO_SEARCH_HISTORY="video_search_history";
    private LinearLayout globalItems;
    private TextView globalStatus;
    private Button globalNext;
    private boolean shareSearch;
    private LinearLayout trendsList;
    private EditText trendsField;
    private final Runnable searchTrendsPoll=this::refreshSearchTrends;
    private String browseBack="more";
    private long lastHomeBackAt=0L;
    private boolean foreground=false;
    private final Runnable miniPlayerPoll=new Runnable(){
        @Override public void run(){
            if(!foreground)return;
            if(miniPlayer!=null){
                miniPlayer.refresh();refreshMiniPipParams();
            }
            handler.postDelayed(this,UiPolling.MINI_PLAYER_MS);
        }
    };
    private boolean liveOpened=false;
    private boolean liveFetching=false;
    private String lastLiveState="";
    private TextView quickRecordStatus;
    private LinearLayout quickRecordFinish;
    private Button quickRecordStop,quickRecordDiscard;
    private boolean quickRecordChecking;
    private final Runnable recordingStatusPoll=new Runnable(){
        @Override public void run(){
            if(!foreground||!"home".equals(current))return;
            if(quickRecordStatus!=null){
                String state=RecordingService.publicStatus();
                boolean active=RecordingService.activeNow;
                if(quickRecordStop!=null){
                    quickRecordFinish.setVisibility(active?View.VISIBLE:View.GONE);
                    boolean saving=active&&RecordingService.finishingNow;
                    quickRecordStop.setEnabled(active&&!saving);
                    quickRecordStop.setText(saving?RecordingService.finishingLabel():"중지·저장");
                    quickRecordDiscard.setVisibility(saving?View.GONE:View.VISIBLE);
                }
                boolean pending=!active&&RecordingNames.hasPending(MobileHomeActivity.this);
                if(pending&&!quickRecordChecking){
                    quickRecordStatus.setText("");
                }else{
                    if(state!=null && !state.isEmpty()){
                        quickRecordStatus.setText((active?"":"최근 저장 상태 · ")+state);
                        quickRecordStatus.setTextColor(active?AppleStyle.ACCENT:AppleStyle.SECONDARY);
                    }else if(!quickRecordChecking){
                        quickRecordStatus.setText("");
                    }
                }
                quickRecordStatus.setVisibility(quickRecordStatus.length()>0?View.VISIBLE:View.GONE);
            }
            refreshDownloadButtons();
            refreshResumeChips();
            handler.postDelayed(this,UiPolling.RECORDING_STATUS_MS);
        }
    };
    private String userId="";
    private HomeLivePreview homeLivePreview;
    private LiveBroadcastApi.LiveInfo homeLiveInfo;
    private Runnable homeLiveCheck;
    private boolean homeLiveChecking;
    private final Rect homeLiveVisibleArea=new Rect();
    private final Runnable homeLiveAfterScroll=this::syncHomeLivePreview;
    private boolean homeNeedsReconnect,homeNetworkRegistered;
    private final BroadcastReceiver homeNetworkChange=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){ refreshHomeOnReconnect(); }
    };
    private final Runnable liveTimer=new Runnable(){
        @Override public void run(){
            if(!foreground || !"live".equals(current) || liveOpened)return;
            if(!AppSettings.enabled(MobileHomeActivity.this,AppSettings.LIVE_WAIT))return;
            fetchLive();
        }
    };

    @Override public void onCreate(Bundle state){
        renderedDark=AppleStyle.prepare(this);
        super.onCreate(state);
        if(CoverDisplayRouting.redirectIfNeeded(this))return;
        if(RequiredSetup.shouldShow(this)){
            LogosMotion.start(this,new android.content.Intent(this,SetupGuideActivity.class));
            finish();
            return;
        }
        visibleHome=new java.lang.ref.WeakReference<MobileHomeActivity>(this);
        AppleStyle.window(this);
        if(Build.VERSION.SDK_INT>=31){
            int splashBg=SplashAppearance.background(AppleStyle.usesDarkMode(this));
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(splashBg));
        }
        AppSettings.base(this);
        userId=getSavedUserId();
        android.content.SharedPreferences options=AppSettings.prefs(this);
        String savedLayout=options.getString(HomeLayout.PREF,null);
        homeCards=HomeLayout.read(savedLayout);
        if(!options.getBoolean(HomeLayout.LIVE_AND_NEWS_INTRODUCED,false)){
            android.content.SharedPreferences.Editor migration=options.edit()
                .putBoolean(HomeLayout.LIVE_AND_NEWS_INTRODUCED,true);
            if(savedLayout!=null){
                HomeLayout.addLiveAndNews(homeCards);
                migration.putString(HomeLayout.PREF,HomeLayout.write(homeCards));
            }
            if(options.getInt(HOME_NEWS_OPTION,3)==0) migration.putInt(HOME_NEWS_OPTION,3);
            migration.apply();
        }
        initializeCatalog();
        buildFrame();
        homeDrag=new HomeCardDrag(this,new HomeCardDrag.Host(){
            @Override public HomeLayout.Card cardAt(float x,float y){return homeCardAt(x,y);}
            @Override public boolean emptyHomeAt(float x,float y){
                return homeCards.isEmpty()&&!homeEditing&&isHomeTouch(x,y);
            }
            @Override public int pressDelayMillis(){
                return homeEditing?android.view.ViewConfiguration.getLongPressTimeout():HOME_EDIT_HOLD_MS;
            }
            @Override public void showHold(HomeLayout.Card card,int remainingMillis){
                HomeTile tile=homeTiles.get(card);
                if(!homeEditing&&tile!=null)tile.showHold(remainingMillis);
            }
            @Override public void clearHold(HomeLayout.Card card){
                HomeTile tile=homeTiles.get(card);
                if(tile!=null)tile.clearHold();
            }
            @Override public void begin(HomeLayout.Card card,MotionEvent cancel){beginHomeDrag(card,cancel);}
            @Override public void update(HomeLayout.Card card,float x,float y){updateHomeDrag(y);}
            @Override public void end(HomeLayout.Card card,float x,float y,boolean commit){endHomeDrag(card,y,commit);}
        });
        String initial=state==null?getIntent().getStringExtra("open_tab"):
            state.getString("theme_home_tab",getIntent().getStringExtra("open_tab"));
        if(state!=null&&"sermons".equals(initial)){
            sermonYear=state.getInt("sermon_year",0);
            sermonQuery=state.getString("sermon_query","");
            sermonCategory=state.getString("sermon_category","");
            sermonTopic=state.getString("sermon_topic","");
            choose("sermons");
        }else if(state!=null&&"search".equals(initial)){
            globalQuery=state.getString("video_query","");
            globalGroup=state.getString("video_group","");
            choose("search");
        }else if(state!=null&&"ybs_search".equals(initial)){
            showYbsSearch(state.getString("ybs_search_query",""));
        }else if(state!=null&&"ybs_group".equals(initial)){
            showYbsGroup(state.getString("theme_home_key",""));
        }else if(state!=null&&"ybs_list".equals(initial)){
            showYbsSection(state.getString("theme_home_key",""),state.getString("ybs_section",""));
        }else if(state!=null&&"category".equals(initial)){
            String key=state.getString("theme_home_key","");
            String name=state.getString("theme_home_category_title",categoryTitle(key));
            if(name!=null)loadCategory(name,key,false);
            else choose("home");
        }else if("library".equals(initial)){
            libraryState=state;
            choose("library");
            if(state!=null){
                libraryBack=state.getString("library_back","home");
                currentKey=state.getString("theme_home_key","");
                selectedCategoryTitle=state.getString("theme_home_category_title",categoryTitle(currentKey));
                ybsSection=state.getString("ybs_section","");
                ybsSearchQuery=state.getString("ybs_search_query","");
                browseBack=state.getString("theme_home_parent","more");
            }
        }else if("live".equals(initial)||"more".equals(initial)||"video_menu".equals(initial)||
                 "audio_tools".equals(initial)||isBrowseMode(initial))choose(initial);
        else choose("home");
        if(state!=null&&isBrowseMode(current)){
            browseBack=state.getString("theme_home_parent","more");
            rebuildTabs();
        }
    }
    private void initializeCatalog(){
        catalogInitFailed=false;
        final String catalogAccount=userId;final File catalogFiles=getFilesDir(),catalogCache=getCacheDir();
        workers.execute(()->{
            try{
                SermonCatalogSync sync=obtainCatalog(catalogFiles,catalogCache,catalogAccount);
                sync.startIfDue();
                handler.post(()->{
                    if(isFinishing()||(Build.VERSION.SDK_INT>=17&&isDestroyed()))return;
                    sermonCatalogSync=sync;
                    if("sermons".equals(current))refreshSermonCatalog(false);
                });
            }catch(Exception error){handler.post(()->{catalogInitFailed=true;if("sermons".equals(current))updateSermonStatus();});}
        });
    }

    @Override protected void onSaveInstanceState(Bundle out){
        out.putString("theme_home_tab",current);
        out.putString("theme_home_key",currentKey);
        out.putString("theme_home_category_title",selectedCategoryTitle);
        out.putString("theme_home_parent",browseBack);
        out.putString("ybs_section",ybsSection);
        out.putString("ybs_search_query",ybsSearchQuery);
        out.putString("video_query",globalQuery);
        out.putString("video_group",globalGroup);
        out.putInt("sermon_year",sermonYear);
        out.putString("sermon_query",sermonQuery);
        out.putString("sermon_category",sermonCategory);
        out.putString("sermon_topic",sermonTopic);
        if(libraryScreen!=null){
            libraryScreen.saveState(out);
            out.putString("library_back",libraryBack);
        }
        super.onSaveInstanceState(out);
    }
    @Override public void onConfigurationChanged(Configuration configuration){
        super.onConfigurationChanged(configuration);
        if(FoldableCoverScreen.isCover(configuration.screenWidthDp,configuration.screenHeightDp,
            configuration.smallestScreenWidthDp)){CoverDisplayRouting.redirectIfNeeded(this);return;}
        if(appFrame!=null)FoldableLayout.relayoutShell(this,appFrame);
    }
    private static String categoryTitle(String key){
        if("B139".equals(key))return "예배";
        if("B140".equals(key))return "찬양";
        if("B141".equals(key))return "뉴스";
        if("B142".equals(key))return "문화·행사";
        if("B143".equals(key))return "기획·특집";
        if("B144".equals(key))return "어린이";
        if("P000".equals(key))return "기도음악";
        return null;
    }

    /** One Back returns to the parent tab, never exits the app.
     *  A second, deliberate Back within 2.2 seconds from Home backgrounds it.
     */
    @Override public void onBackPressed(){
        if(homeEditing){setHomeEditing(false);return;}
        if("ybs_list".equals(current)){showYbsGroup(currentKey);return;}
        if("ybs_group".equals(current)){choose("ybstv",true);return;}
        if("ybs_search".equals(current)){choose("ybstv",true);return;}
        if("library".equals(current)){choose(libraryBack,true);return;}
        if("video_menu".equals(current)||"audio_tools".equals(current)){choose("more",true);return;}
        if(!"home".equals(current)){
            choose(isBrowseMode(current)?browseBack:"home",true);
            return;
        }
        long now=android.os.SystemClock.elapsedRealtime();
        if(now-lastHomeBackAt>2200L){
            lastHomeBackAt=now;
            Toast.makeText(this,"뒤로 가기를 한 번 더 누르면 앱을 나가요",
                Toast.LENGTH_SHORT).show();
            return;
        }
        lastHomeBackAt=0;
        if(!PlaybackSessionService.hasSession()){
            moveTaskToBack(true);
            return;
        }
        new android.app.AlertDialog.Builder(this).setTitle("앱을 나갈까요?")
            .setMessage("재생을 계속 들으며 나가거나 재생을 종료할 수 있어요. 진행 중인 녹화는 계속돼요.")
            .setNegativeButton("계속 듣기",(d,w)->moveTaskToBack(true))
            .setNeutralButton("취소",null)
            .setPositiveButton("재생 종료 후 나가기",(d,w)->{
                PlaybackSessionService.command(this,PlaybackSessionService.ACTION_STOP);
                stopService(new Intent(this,BackgroundAudioService.class));
                moveTaskToBack(true);
            }).show();
    }
    private static boolean isBrowseMode(String mode){
        return "category".equals(mode)||"worship".equals(mode)||
            "praise".equals(mode)||"prayer".equals(mode)||
            "replay".equals(mode)||"news".equals(mode)||
            "culture".equals(mode)||"special".equals(mode)||
            "kids".equals(mode)||"search".equals(mode)||
            "ybstv".equals(mode)||"ybs_group".equals(mode)||"ybs_list".equals(mode)||
            "ybs_search".equals(mode)||"sermons".equals(mode);
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        if(intent!=null){
            String tab=intent.getStringExtra("open_tab");
            if("home".equals(tab)||"live".equals(tab)||"more".equals(tab))
                choose(tab,false,intent.getBooleanExtra(LogosNavigation.EXTRA_BOTTOM_TAB,false));
        }
    }
    @Override public void onResume(){
        super.onResume();
        if(AppleStyle.refreshIfChanged(this,renderedDark))return;
        refreshHeaderLogo();
        if(miniPlayer!=null)miniPlayer.resetAfterOpen();
        handler.post(this::refreshResumeChips);
        foreground=true;internalNavigation=false;miniPipExitPending=false;
        if(libraryScreen!=null)libraryScreen.resume();
        AppSettings.applyOrientation(this);
        IntentFilter connection=new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(homeNetworkChange,connection,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(homeNetworkChange,connection);
        homeNetworkRegistered=true;
        refreshHomeOnReconnect();
        if("live".equals(current) && !liveOpened && !liveFetching)fetchLive();
        resumeHomeLive();
        scheduleRecordingStatus();
        handler.removeCallbacks(miniPlayerPoll);handler.post(miniPlayerPoll);
        handler.removeCallbacks(sermonCatalogPoll);handler.post(sermonCatalogPoll);
        handler.removeCallbacks(searchTrendsPoll);handler.post(searchTrendsPoll);
    }
    private void scheduleRecordingStatus(){
        handler.removeCallbacks(recordingStatusPoll);
        if(foreground&&"home".equals(current))handler.post(recordingStatusPoll);
    }
    @Override public void onPause(){
        if(homeDrag!=null)homeDrag.cancel();
        foreground=false;
        if(libraryScreen!=null)libraryScreen.pause();
        if(homeNetworkRegistered){
            unregisterReceiver(homeNetworkChange);
            homeNetworkRegistered=false;
        }
        pauseHomeLive();
        handler.removeCallbacks(liveTimer);
        handler.removeCallbacks(recordingStatusPoll);
        handler.removeCallbacks(miniPlayerPoll);
        handler.removeCallbacks(sermonCatalogPoll);
        handler.removeCallbacks(searchTrendsPoll);
        super.onPause();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(libraryScreen!=null)libraryScreen.activityResult(request,result);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        return homeDrag!=null&&homeDrag.onTouchEvent(event)||super.dispatchTouchEvent(event);
    }
    private boolean hasNetwork(){
        ConnectivityManager connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo network=connectivity==null?null:connectivity.getActiveNetworkInfo();
        return network!=null&&network.isConnected();
    }
    private void refreshHomeOnReconnect(){
        if(!foreground||!"home".equals(current))return;
        if(!hasNetwork()){homeNeedsReconnect=true;return;}
        homeNeedsReconnect=false;
    }
    private void invalidateHomeCache(){
        homeContentReady=false;
        cachedHomeScroll=null;
        cachedHomePage=null;
        cachedHomeScrollY=0;
    }
    private void cacheHomeIfLeaving(){
        if(!"home".equals(current)||scroll==null||!homeContentReady)return;
        cachedHomeScrollY=scroll.getScrollY();
        cachedHomePage=page;
        cachedHomeScroll=scroll;
        scroll.animate().cancel();
        if(scroll.getParent()==contentStage)contentStage.removeView(scroll);
    }
    private void refreshHomeContent(){
        if(!"home".equals(current))return;
        generation++;
        invalidateHomeCache();
        homeTiles.clear();
        if(homeSearchHistory!=null)homeSearchHistory.removeAllViews();
        loadHome();
        homeContentReady=true;
        cachedHomeScroll=scroll;
        cachedHomePage=page;
        cachedHomeScrollY=scroll.getScrollY();
        syncSearchHistoryPanels();
    }
    @Override public void onDestroy(){
        if(visibleHome.get()==this)visibleHome.clear();
        clearHomeLive();
        generation++;
        workers.shutdownNow();
        imageWorkers.shutdownNow();savedLookup.shutdownNow();
        if(publisherTask!=null)publisherTask.cancel(true);
        publisherWorker.shutdownNow();
        if(globalFeed!=null)globalFeed.close();
        handler.removeCallbacks(liveTimer);
        handler.removeCallbacks(recordingStatusPoll);
        handler.removeCallbacks(miniPlayerPoll);
        handler.removeCallbacks(sermonCatalogPoll);
        if(miniPlayer!=null)miniPlayer.releaseSurface();
        imageCache.evictAll();
        super.onDestroy();
    }
    /** Temporarily suppress automatic PiP for navigation within Logosbox. */
    void prepareInternalNavigation(){
        internalNavigation=true;
        if(Build.VERSION.SDK_INT>=31)try{setPictureInPictureParams(miniPipParams(false));}
        catch(Exception ignored){}
    }
    void cancelInternalNavigation(){
        internalNavigation=false;
        refreshMiniPipParams();
    }
    private PendingIntent miniCommand(String action,int request){
        Intent intent=new Intent(this,PlaybackSessionService.class);intent.setAction(action);
        int flags=PendingIntent.FLAG_UPDATE_CURRENT;
        if(Build.VERSION.SDK_INT>=23)flags|=PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getService(this,request,intent,flags);
    }
    private PictureInPictureParams miniPipParams(boolean automatic){
        PictureInPictureParams.Builder params=new PictureInPictureParams.Builder().setAspectRatio(new Rational(16,9));
        RemoteAction toggle=new RemoteAction(Icon.createWithResource(this,android.R.drawable.ic_media_play),
            "재생·일시정지","재생·일시정지",miniCommand(PlaybackSessionService.ACTION_TOGGLE,9841));
        RemoteAction stop=new RemoteAction(Icon.createWithResource(this,android.R.drawable.ic_menu_close_clear_cancel),
            "재생 종료","재생 종료",miniCommand(PlaybackSessionService.ACTION_STOP,9842));
        RemoteAction listen=new RemoteAction(Icon.createWithResource(this,android.R.drawable.ic_lock_silent_mode_off),
            "듣기 모드","작은 화면을 닫고 듣기 모드로 전환",miniCommand(PlaybackSessionService.ACTION_PIP_LISTEN,9844));
        params.setActions(java.util.Arrays.asList(toggle,listen,stop));
        if(miniPlayer!=null){
            Rect rect=new Rect();
            if(miniPlayer.videoView().getGlobalVisibleRect(rect)&&rect.width()>0&&rect.height()>0)
                params.setSourceRectHint(rect);
        }
        if(Build.VERSION.SDK_INT>=31){params.setSeamlessResizeEnabled(true);params.setAutoEnterEnabled(automatic);}
        if(Build.VERSION.SDK_INT>=33){
            Intent close=new Intent(this,PipCloseReceiver.class).setAction("com.church.recordmod.CLOSE_PIP");
            PendingIntent action=PendingIntent.getBroadcast(this,9843,close,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            params.setCloseAction(new RemoteAction(Icon.createWithResource(this,android.R.drawable.ic_menu_close_clear_cancel),
                "작은 화면 닫기","작은 화면을 닫고 재생을 종료해요",action));
        }
        return params.build();
    }
    void refreshMiniPipParams(){
        if(Build.VERSION.SDK_INT<26||isFinishing())return;
        PlaybackSessionService session=PlaybackSessionService.get();
        boolean automatic=!internalNavigation&&!MobilePlayerActivity.hasActivePip()&&
            session!=null&&session.isPlaying()&&!session.isListeningMode()&&
            AppSettings.enabled(this,AppSettings.PIP_HOME)&&miniPlayer!=null&&
            miniPlayer.getVisibility()==View.VISIBLE;
        try{setPictureInPictureParams(miniPipParams(automatic));}catch(Exception ignored){}
    }
    @Override protected void onUserLeaveHint(){
        super.onUserLeaveHint();
        PlaybackSessionService session=PlaybackSessionService.get();
        if(internalNavigation||inMiniPip||MobilePlayerActivity.hasActivePip()||
            session==null||!session.isPlaying()||session.isListeningMode()||
            !AppSettings.enabled(this,AppSettings.PIP_HOME))return;
        if(Build.VERSION.SDK_INT>=31){refreshMiniPipParams();return;}
        if(Build.VERSION.SDK_INT>=26&&miniPlayer!=null&&miniPlayer.getVisibility()==View.VISIBLE)
            try{enterPictureInPictureMode(miniPipParams(false));}catch(Exception ignored){}
    }
    @Override public void onPictureInPictureModeChanged(boolean pip,Configuration configuration){
        super.onPictureInPictureModeChanged(pip,configuration);
        if(inMiniPip&&!pip&&!keepAudioFromPip)miniPipExitPending=true;
        inMiniPip=pip;
        if(appHeader!=null)appHeader.setVisibility(pip?View.GONE:View.VISIBLE);
        if(contentStage!=null)contentStage.setVisibility(pip?View.GONE:View.VISIBLE);
        if(navDivider!=null)navDivider.setVisibility(pip?View.GONE:View.VISIBLE);
        if(bottomTabs!=null)bottomTabs.setVisibility(pip?View.GONE:View.VISIBLE);
        if(categoryScroll!=null)categoryScroll.setVisibility(View.GONE);
        if(miniPlayer!=null){
            miniPlayer.setPipLayout(pip);
            miniPlayer.setLayoutParams(new LinearLayout.LayoutParams(-1,pip?-1:-2));
            if(!pip){miniPlayer.refresh();rebuildTabs();}
        }
    }
    @Override protected void onStop(){
        if(internalNavigation&&miniPlayer!=null)miniPlayer.releaseSurface();
        if(miniPipExitPending&&!keepAudioFromPip&&!foreground&&!isChangingConfigurations()){
            miniPipExitPending=false;
            PlaybackSessionService.command(this,PlaybackSessionService.ACTION_STOP);
        }
        super.onStop();
    }
    static void closeMiniPipFromAction(){
        MobileHomeActivity home=visibleHome.get();
        if(home!=null&&Build.VERSION.SDK_INT>=26&&home.isInPictureInPictureMode())
            home.runOnUiThread(home::finish);
    }
    static void listenFromPip(){
        MobileHomeActivity home=visibleHome.get();
        if(home==null)return;
        home.runOnUiThread(()->{
            if(!(home.inMiniPip || (Build.VERSION.SDK_INT>=26&&home.isInPictureInPictureMode())))return;
            home.keepAudioFromPip=true;
            home.miniPipExitPending=false;
            if(home.miniPlayer!=null)home.miniPlayer.releaseSurface();
            home.finish();
        });
    }
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private TextView text(String msg,int sp,int color,boolean strong){
        TextView t=new TextView(this);
        t.setText(msg);t.setTextSize(sp);t.setTextColor(color);
        if(strong)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private LinearLayout row(){
        LinearLayout l=new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }
    private GradientDrawable bg(int color,int radius){
        return AppleStyle.rounded(this,color,radius);
    }
    private Button button(String title){
        return AppleStyle.button(this,title,false);
    }
    private LinearLayout.LayoutParams verticalSpace(int top,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(top);p.bottomMargin=dp(bottom);
        return p;
    }
    private void buildFrame(){
        AppleStyle.window(this);
        LinearLayout all=column();
        appFrame=all;
        all.setBackgroundColor(AppleStyle.CANVAS);
        LinearLayout head=row();
        appHeader=head;
        head.setPadding(dp(19),dp(6),dp(12),dp(3));
        android.widget.ImageView logo=new android.widget.ImageView(this);
        appLogo=logo;
        logo.setContentDescription("연세중앙교회");
        logo.setAdjustViewBounds(true);
        logo.setScaleType(android.widget.ImageView.ScaleType.FIT_START);
        refreshHeaderLogo();
        if(Build.VERSION.SDK_INT>=28)logo.setAccessibilityHeading(true);
        logo.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View view,
                android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(view,info);
                if("home".equals(current)&&!homeEditing)
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK,"홈 편집"));
            }
            @Override public boolean performAccessibilityAction(View view,int action,Bundle args){
                if(action==android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK&&
                    "home".equals(current)&&!homeEditing){
                    setHomeEditing(true);
                    return true;
                }
                return super.performAccessibilityAction(view,action,args);
            }
        });
        LinearLayout.LayoutParams logoParams=new LinearLayout.LayoutParams(0,-2,1);
        logoParams.height=dp(40);
        head.addView(logo,logoParams);
        appTitle=text("홈 편집",24,AppleStyle.INK,true);
        appTitle.setVisibility(View.GONE);
        head.addView(appTitle,new LinearLayout.LayoutParams(0,-2,1));
        homeEdit=AppleStyle.button(this,"완료",true);
        homeEdit.setTextSize(13);
        homeEdit.setMinimumHeight(dp(48));
        homeEdit.setOnClickListener(v->setHomeEditing(false));
        addHomeCard=AppleStyle.button(this,"카드 추가",false);
        AppleStyle.quietAction(addHomeCard,false);
        addHomeCard.setTextSize(13);
        addHomeCard.setMinimumHeight(dp(48));
        addHomeCard.setOnClickListener(v->showHomeCardChoices());
        head.addView(addHomeCard,new LinearLayout.LayoutParams(-2,-2));
        head.addView(homeEdit,new LinearLayout.LayoutParams(-2,-2));
        // Reservation belongs in tools, not in a second oversized header action.
        // Keep a single, predictable settings shortcut here.
        android.widget.ImageButton settings=LogosIcons.button(this,LogosIcons.Icon.SETTINGS,"설정 열기");
        homeSettings=settings;
        AppleStyle.quietAction(settings,false);
        settings.setOnClickListener(v->LogosMotion.start(this,new Intent(this,SettingsActivity.class)));
        LinearLayout.LayoutParams settingsP=new LinearLayout.LayoutParams(dp(48),dp(48));
        settingsP.leftMargin=dp(8);
        head.addView(settings,settingsP);
        head.setMinimumHeight(dp(60));
        all.addView(head,new LinearLayout.LayoutParams(-1,-2));
        HorizontalScrollView hscroll=new HorizontalScrollView(this);
        categoryScroll=hscroll;
        hscroll.setHorizontalScrollBarEnabled(false);
        hscroll.setFillViewport(false);
        tabs=row();
        tabs.setPadding(dp(12),0,dp(12),dp(8));
        hscroll.addView(tabs,new HorizontalScrollView.LayoutParams(-2,dp(54)));
        all.addView(hscroll,new LinearLayout.LayoutParams(-1,dp(54)));

        scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        attachSermonScroll(scroll);
        page=column();
        page.setPadding(dp(16),dp(8),dp(16),dp(28));
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        // Both old and new pages remain in this stage during 240ms navigation
        // transitions. The persistent app header and tabs never flash.
        contentStage=new FrameLayout(this);
        contentStage.setBackgroundColor(AppleStyle.CANVAS);
        contentStage.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        all.addView(contentStage,new LinearLayout.LayoutParams(-1,0,1));

        miniPlayer=new MiniPlaybackBar(this);
        all.addView(miniPlayer,new LinearLayout.LayoutParams(-1,-2));

        View divider=new View(this);
        navDivider=divider;
        divider.setBackgroundColor(AppleStyle.SEPARATOR);
        all.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        bottomTabs=row();
        bottomTabs.setBackgroundColor(AppleStyle.SURFACE);
        all.addView(bottomTabs,new LinearLayout.LayoutParams(-1,-2));
        rebuildTabs();
        wideRoot=FoldableLayout.attach(this,all);
        setContentView(wideRoot);
        if(Build.VERSION.SDK_INT>=31){
            handler.post(()->{
                getWindow().setBackgroundDrawable(null);
                if(wideRoot!=null)wideRoot.setBackgroundColor(AppleStyle.CANVAS);
            });
        }
        ImeChrome.install(this,bottomTabs,navDivider,()->inMiniPip,
            visible->{
                if(imeKeyboardVisible!=visible){
                    imeKeyboardVisible=visible;
                    miniPlayer.setImeHidden(visible);
                    refreshMiniPipParams();
                }
                if(!visible){
                    if(searchRecentField!=null&&searchRecentField.isFocused())
                        searchRecentField.clearFocus();
                    if(homeSearchField!=null&&homeSearchField.isFocused())
                        homeSearchField.clearFocus();
                }
                syncSearchHistoryPanels();
            });
    }
    private void syncSearchHistoryPanels(){
        if("home".equals(current))
            applySearchHistoryPanel(homeSearchHistory,homeSearchField,"home");
        if("search".equals(current))
            applySearchHistoryPanel(searchRecentPanel,searchRecentField,"search");
    }
    private void applySearchHistoryPanel(LinearLayout panel,EditText field,String which){
        if(panel==null||field==null||!panel.isAttachedToWindow())return;
        if(!SearchRecentHistory.shouldShow(imeKeyboardVisible,field.hasFocus())){
            if(panel.getVisibility()==View.VISIBLE){
                hideSearchHistoryPanel(panel);
                SearchRecentDebug.logPanel(which,panel,field,imeKeyboardVisible,false,recentSearches().size());
            }
            return;
        }
        if(panel.getVisibility()==View.VISIBLE&&panel.getChildCount()>0)return;
        renderRecentSearches(panel,field);
        if(panel.getChildCount()==0)return;
        panel.setVisibility(View.VISIBLE);
        panel.post(()->{
            if(!panel.isShown()||!field.hasFocus())return;
            // ponytail: Bring the field and first history row into view; the rest can scroll.
            panel.requestRectangleOnScreen(new Rect(0,-field.getHeight(),panel.getWidth(),
                Math.min(panel.getHeight(),dp(100))),true);
        });
        Runnable reportVisible=()->{
            if(!panel.isShown())return;
            android.util.Log.i("LogosboxRecent",which+" fadeEnd alpha="+panel.getAlpha());
            SearchRecentDebug.logPanel(which,panel,field,imeKeyboardVisible,true,recentSearches().size());
        };
        if(motionEnabled()){
            panel.setAlpha(0f);
            panel.animate().alpha(1f).setDuration(150).withEndAction(reportVisible).start();
        }else{
            panel.setAlpha(1f);
            panel.post(reportVisible);
        }
    }
    private void hideSearchHistoryPanel(LinearLayout panel){
        panel.animate().cancel();
        panel.setVisibility(View.GONE);
        panel.setAlpha(1f);
    }
    private boolean motionEnabled(){
        return Build.VERSION.SDK_INT<26||android.animation.ValueAnimator.areAnimatorsEnabled();
    }
    private String bottomNavTab(){
        if("home".equals(current))return "home";
        if("live".equals(current))return "live";
        if("library".equals(current))return "library";
        if(isBrowseMode(current)&&("home".equals(browseBack)||"live".equals(browseBack)))return browseBack;
        return "more";
    }
    private void rebuildTabs(){
        updateHomeEditHeader();
        appHeader.setVisibility("library".equals(current)?View.GONE:View.VISIBLE);
        // Category shortcuts are only needed while browsing video lists.
        if(categoryScroll!=null){
            boolean showCategories=isBrowseMode(current)&&!"search".equals(current)&&!"sermons".equals(current)&&
                !"ybstv".equals(current)&&!"ybs_search".equals(current);
            categoryScroll.setVisibility(showCategories?View.VISIBLE:View.GONE);
        }
        tabs.removeAllViews();
        addTab("worship","예배");
        addTab("praise","찬양");
        addTab("prayer","기도음악");
        addTab("replay","다시보기");
        addTab("news","뉴스");
        addTab("culture","문화·행사");
        addTab("special","기획·특집");
        addTab("kids","어린이");
        addTab("search","검색");

        LogosNavigation.fill(this,bottomTabs,bottomNavTab(),tab->choose(tab,false,true));
    }
    private boolean categorySelected(String code){
        return ("worship".equals(code)&&"sermons".equals(current))||code.equals(current)||(("category".equals(current)||
            "ybs_group".equals(current)||"ybs_list".equals(current))&&
            (("B139".equals(currentKey)&&"worship".equals(code))||
            ("B140".equals(currentKey)&&"praise".equals(code))||
            ("B141".equals(currentKey)&&"news".equals(code))||
            ("B142".equals(currentKey)&&"culture".equals(code))||
            ("B143".equals(currentKey)&&"special".equals(code))||
            ("B144".equals(currentKey)&&"kids".equals(code))||
            ("P000".equals(currentKey)&&"prayer".equals(code))));
    }
    private void addTab(String code,String title){
        boolean selected=categorySelected(code);
        Button b=AppleStyle.button(this,title,selected);
        b.setTextSize(13);
        b.setContentDescription(title+(selected?" 선택됨":"")+" 상단 메뉴");
        if(!selected)b.setBackground(bg(AppleStyle.SURFACE,19));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(46));
        p.leftMargin=dp(4);p.rightMargin=dp(4);
        tabs.addView(b,p);
        b.setOnClickListener(v->choose(code));
    }
    private void bottom(String code,String symbol,String label){
        boolean selected=code.equals(current)||
            ("more".equals(code)&&(
                "category".equals(current)||"worship".equals(current)||
                "praise".equals(current)||"prayer".equals(current)||
                "replay".equals(current)||"news".equals(current)||
                "culture".equals(current)||"special".equals(current)||
                "kids".equals(current)||"search".equals(current)));
        LinearLayout item=column();
        item.setGravity(Gravity.CENTER);
        item.setContentDescription(label+(selected?" 선택됨":"")+" 하단 탭");
        item.setClickable(true);
        item.setFocusable(true);
        item.setBackground(bg(selected?AppleStyle.SOFT_RED:AppleStyle.SURFACE,14));
        TextView icon=text(symbol,20,selected?AppleStyle.ACCENT:AppleStyle.TERTIARY,true);
        icon.setGravity(Gravity.CENTER);
        item.addView(icon);
        TextView caption=text(label,11,selected?AppleStyle.ACCENT:AppleStyle.SECONDARY,selected);
        caption.setGravity(Gravity.CENTER);
        item.addView(caption);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(50),1);
        p.leftMargin=dp(3);p.rightMargin=dp(3);
        bottomTabs.addView(item,p);
        item.setOnClickListener(v->{
            if("library".equals(code)){
                LogosMotion.start(this,new Intent(this,RecordingLibraryActivity.class));
                return;
            }
            choose(code);
        });
    }
    /** Transition between living ScrollViews rather than clearing the same
     *  view on every tab press. Old page stays visible until the new frame is
     *  ready; no black/empty frame or Activity recreation.
     */
    private boolean scrollHasVisibleContent(ScrollView candidate){
        if(candidate==null||candidate.getChildCount()==0)return false;
        View inner=candidate.getChildAt(0);
        return inner instanceof ViewGroup&&((ViewGroup)inner).getChildCount()>0;
    }
    private ScrollView findBackdropScroll(){
        for(int i=contentStage.getChildCount()-1;i>=0;i--){
            View child=contentStage.getChildAt(i);
            if(child instanceof ScrollView&&scrollHasVisibleContent((ScrollView)child))
                return (ScrollView)child;
        }
        return null;
    }
    private void transitionContent(boolean forward){
        transitionContent(forward,null,false);
    }
    private void transitionContent(boolean forward,ScrollView reuse,boolean bottomTab){
        if(contentStage==null)return;
        downloadButtons.clear();
        transitionTicket++;
        final int ticket=transitionTicket;
        for(int i=0;i<contentStage.getChildCount();i++){
            View child=contentStage.getChildAt(i);
            child.animate().cancel();
            child.setAlpha(1f);
            child.setTranslationX(0f);
        }
        if(firstScene){
            android.util.Log.i("LogosboxMotion","TAB_FIRST_SCENE");
            firstScene=false;
            page.removeAllViews();
            scroll.scrollTo(0,0);
            return;
        }
        ScrollView outgoing=scroll;
        if(!scrollHasVisibleContent(outgoing)){
            if(outgoing.getParent()==contentStage)contentStage.removeView(outgoing);
            outgoing=findBackdropScroll();
        }
        for(int i=contentStage.getChildCount()-1;i>=0;i--){
            View child=contentStage.getChildAt(i);
            if(child==outgoing)continue;
            child.animate().cancel();
            if(child instanceof ScrollView&&!scrollHasVisibleContent((ScrollView)child))
                contentStage.removeView(child);
            else if(child!=outgoing)contentStage.removeView(child);
        }
        if(reuse!=null){
            scroll=reuse;
            page=cachedHomePage;
        }else{
            scroll=new ScrollView(this);
            scroll.setBackgroundColor(AppleStyle.CANVAS);
            scroll.setFillViewport(true);
            scroll.setVerticalScrollBarEnabled(false);
            attachSermonScroll(scroll);
            page=column();
            page.setPadding(dp(16),dp(14),dp(16),dp(28));
            scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        }
        contentStage.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        if(bottomTab){
            // ponytail: Swap in the same draw as the header and tab selection.
            if(outgoing!=null)contentStage.removeView(outgoing);
            android.util.Log.i("LogosboxMotion","BOTTOM_TAB_SWAP");
            return;
        }
        android.util.Log.i("LogosboxMotion","TAB_CROSS_SLIDE 220ms forward="+forward);
        final float direction=forward?1f:-1f;
        final float offset=dp(26)*direction;
        scroll.setAlpha(1f);
        scroll.setTranslationX(offset);
        scroll.animate().translationX(0f)
            .setDuration(220)
            .setInterpolator(new android.view.animation.DecelerateInterpolator(1.35f))
            .start();
        if(outgoing==null)return;
        final ScrollView previous=outgoing;
        previous.animate().cancel();
        previous.setAlpha(1f);
        previous.setTranslationX(0f);
        previous.animate().translationX(-offset*0.35f)
            .setDuration(220)
            .setInterpolator(new android.view.animation.DecelerateInterpolator())
            .withEndAction(()->{
                if(ticket!=transitionTicket)return;
                if(previous.getParent()==contentStage)contentStage.removeView(previous);
                previous.setAlpha(1f);
                previous.setTranslationX(0f);
            }).start();
    }
    private int tabOrder(String m){
        if("home".equals(m))return 0;
        if("live".equals(m))return 1;
        if("library".equals(m))return 2;
        if("more".equals(m))return 100;
        if("worship".equals(m)||"sermons".equals(m))return 10;
        if("praise".equals(m))return 11;
        if("prayer".equals(m))return 12;
        if("replay".equals(m))return 13;
        if("news".equals(m))return 14;
        if("culture".equals(m))return 15;
        if("special".equals(m))return 16;
        if("kids".equals(m))return 17;
        if("search".equals(m))return 18;
        if("ybstv".equals(m)||"ybs_group".equals(m)||"ybs_list".equals(m)||"ybs_search".equals(m))return 25;
        if("video_menu".equals(m)||"audio_tools".equals(m)||"category".equals(m))return 30;
        return 50;
    }
    private LinearLayout resultsParent(){
        return contentTarget==null?page:contentTarget;
    }
    private void choose(String mode){
        choose(mode,false);
    }
    /** @param backward true when returning toward a parent tab (system Back). */
    private void choose(String mode,boolean backward){
        choose(mode,backward,false);
    }
    private void choose(String mode,boolean backward,boolean bottomTab){
        if(bottomTab&&mode.equals(current))return;
        if(homeDrag!=null)homeDrag.cancel();
        if("home".equals(current)&&!"home".equals(mode))pauseHomeLive();
        homeEditing=false;
        if("worship".equals(mode))mode="sermons";
        mode=validatedYbsMode(mode);
        if("library".equals(mode)&&!"library".equals(current))libraryBack=current;
        if(libraryScreen!=null){libraryScreen.pause();libraryScreen=null;}
        // Keep the browse entry point across category changes and YBSTV screens.
        if(isBrowseMode(mode)&&!isBrowseMode(current)&&!backward)
            browseBack="home".equals(current)||"live".equals(current)||"video_menu".equals(current)?current:"more";
        lastHomeBackAt=0L;
        boolean forward=!backward && tabOrder(mode)>tabOrder(current);
        boolean restoreHome="home".equals(mode)&&homeContentReady&&cachedHomeScroll!=null;
        cacheHomeIfLeaving();
        generation++;
        if(globalFeed!=null){globalFeed.close();globalFeed=null;}
        current=mode;
        currentPage=1;
        liveOpened=false;
        liveFetching=false;
        lastLiveState="";
        handler.removeCallbacks(liveTimer);
        transitionContent(forward,restoreHome?cachedHomeScroll:null,bottomTab);
        loadCurrentMode(restoreHome);
        if(bottomTab){
            rebuildTabs();
            return;
        }
        final int job=generation;
        handler.post(()->{
            if(job!=generation||isFinishing())return;
            rebuildTabs();
        });
    }
    private void loadCurrentMode(boolean restoreHome){
        if("home".equals(current)){
            if(restoreHome){
                scroll=cachedHomeScroll;
                page=cachedHomePage;
                scroll.scrollTo(0,cachedHomeScrollY);
                scroll.post(this::syncHomeLivePreview);
                resumeHomeLive();
            }else{
                loadHome();
                homeContentReady=true;
                cachedHomeScroll=scroll;
                cachedHomePage=page;
                cachedHomeScrollY=scroll.getScrollY();
            }
            syncSearchHistoryPanels();
            scheduleRecordingStatus();
            return;
        }
        else if("praise".equals(current))loadCategory("찬양","B140",false);
        else if("replay".equals(current))loadReplay();
        else if("news".equals(current))loadCategory("뉴스","B141",false);
        else if("culture".equals(current))loadCategory("문화·행사","B142",false);
        else if("special".equals(current))loadCategory("기획·특집","B143",false);
        else if("kids".equals(current))loadCategory("어린이","B144",false);
        else if("prayer".equals(current))loadCategory("기도음악","P000",false);
        else if("category".equals(current)){
            if(selectedCategoryTitle==null)choose("home",true);
            else fetchCategory(selectedCategoryTitle,currentKey,1,false);
        }
        else if("live".equals(current))renderLiveWelcome();
        else if("library".equals(current)){
            // Keep the existing shell and video surface attached across all four tabs.
            libraryScreen=new RecordingLibraryScreen(this,scroll,page,false,()->{},libraryState);
            libraryState=null;
            libraryScreen.show();
            if(foreground)libraryScreen.resume();
        }
        else if("search".equals(current)){
            if(globalQuery.isEmpty())renderSearch();else searchResults(globalQuery);
        }
        else if("sermons".equals(current))renderSermons();
        else if("ybstv".equals(current))renderYbsIndex();
        else if("ybs_group".equals(current)||"ybs_list".equals(current)||"ybs_search".equals(current))
            renderYbsDetail();
        else if("video_menu".equals(current))renderVideoMenu();
        else if("audio_tools".equals(current))renderAudioTools();
        else if("more".equals(current))renderMore();
    }
    private void renderMore(){
        pageHeading("교회 안내",null);
        LinearLayout church=menuGroup();
        addMenuAction(church,"교회주보",LogosIcons.Icon.DOCUMENT,()->openChurchGuide(ChurchGuideActivity.BULLETINS));
        addMenuAction(church,"교우소식",LogosIcons.Icon.NEWS,()->openChurchGuide(ChurchGuideActivity.NEWS));
        addMenuAction(church,"예배안내",LogosIcons.Icon.CALENDAR,()->openChurchGuide(ChurchGuideActivity.WORSHIP));
        addMenuAction(church,"연세뉴스",LogosIcons.Icon.NEWS,()->openChurchGuide(ChurchGuideActivity.NEWSPAPER));

        pageHeading("영상",null);
        LinearLayout videos=menuGroup();
        addMenuAction(videos,"영상 검색",LogosIcons.Icon.SEARCH,()->choose("search"));
        addMenuAction(videos,"영상 둘러보기",LogosIcons.Icon.PLAY,()->choose("video_menu"));

        pageHeading("녹음·녹화",null);
        LinearLayout tools=menuGroup();
        addMenuActivity(tools,"녹화·녹음 예약",LogosIcons.Icon.CALENDAR,RecordingScheduleActivity.class);
        addMenuAction(tools,"음성 편집·말씀 정리",LogosIcons.Icon.EDIT,()->choose("audio_tools"));
    }
    private void renderVideoMenu(){
        page.addView(AppleStyle.screenHeader(this,"영상 둘러보기"),verticalSpace(0,6));
        pageHeading("예배·찬양",null);
        LinearLayout worship=menuGroup();
        addMenuAction(worship,"예배 · 연도별 보기",()->choose("sermons"));
        addMenuAction(worship,"찬양",()->choose("praise"));
        addMenuAction(worship,"기도음악",()->choose("prayer"));
        addMenuAction(worship,"다시보기",()->choose("replay"));
        pageHeading("방송 프로그램",null);
        LinearLayout programs=menuGroup();
        addMenuAction(programs,"YBSTV 뉴스 영상",()->choose("news"));
        addMenuAction(programs,"문화·행사",()->choose("culture"));
        addMenuAction(programs,"기획·특집",()->choose("special"));
        addMenuAction(programs,"어린이",()->choose("kids"));
        addMenuAction(programs,"YBSTV 세부 분류",()->choose("ybstv"));
    }
    private void renderAudioTools(){
        page.addView(AppleStyle.screenHeader(this,"음성 편집·말씀 정리"),verticalSpace(0,6));
        LinearLayout tools=menuGroup();
        addMenuActivity(tools,"음성·음악 편집",LogosIcons.Icon.EDIT,AudioEditorActivity.class);
        addMenuActivity(tools,"NotebookLM으로 말씀 정리",LogosIcons.Icon.DOCUMENT,NotebookShareActivity.class);
    }
    private void openChurchGuide(String screen){
        prepareInternalNavigation();
        LogosMotion.start(this,new Intent(this,ChurchGuideActivity.class)
            .putExtra(ChurchGuideActivity.EXTRA_SCREEN,screen));
    }
    private void renderSermons(){
        downloadButtons.clear();
        sermonLoading=false;sermonVisibleLimit=20;sermonShownRevision=-1;lastSermonExpand=0;sermonExpandPosted=false;
        sermonResults=java.util.Collections.emptyList();sermonYears=java.util.Collections.emptyList();
        sermonPendingSnapshot=null;
        page.removeAllViews();
        page.addView(AppleStyle.screenHeader(this,"예배 다시보기"),verticalSpace(0,10));
        LinearLayout searchRow=row();
        EditText search=new EditText(this);
        search.setSingleLine(true);search.setTextSize(16);search.setTextColor(AppleStyle.INK);
        search.setHintTextColor(AppleStyle.SECONDARY);search.setHint("말씀 제목 검색");
        search.setText(sermonQuery);search.setPadding(dp(12),0,dp(12),0);
        search.setBackground(bg(AppleStyle.SURFACE,10));search.setImeOptions(3);
        searchRow.addView(search,new LinearLayout.LayoutParams(0,dp(50),1));
        Button submit=button("검색");
        LinearLayout.LayoutParams submitSize=new LinearLayout.LayoutParams(dp(76),dp(50));
        submitSize.leftMargin=dp(7);searchRow.addView(submit,submitSize);
        Runnable doSearch=()->{
            String value=search.getText().toString().trim();
            ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
            if(!value.equals(sermonQuery)){sermonQuery=value;generation++;renderSermons();}
        };
        submit.setOnClickListener(v->doSearch.run());
        search.setOnEditorActionListener((v,action,event)->{doSearch.run();return true;});
        page.addView(searchRow,verticalSpace(0,13));
        LinearLayout filters=row();
        String year=sermonYear==0?"전체 연도":sermonYear+"년";
        Button yearButton=AppleStyle.button(this,year,false);
        LogosIcons.end(yearButton,LogosIcons.Icon.DOWN);
        yearButton.setTextSize(14);
        yearButton.setMinHeight(dp(46));
        yearButton.setPadding(dp(12),0,dp(36),0);
        yearButton.setContentDescription("예배 연도 선택, 현재 "+year);
        yearButton.setOnClickListener(v->pickSermonYear());
        int applied=(sermonTopic.isEmpty()?0:1)+(sermonCategory.isEmpty()?0:1);
        Button filterButton=AppleStyle.button(this,applied==0?"필터":"필터 · "+applied,false);
        LogosIcons.end(filterButton,LogosIcons.Icon.DOWN);
        filterButton.setTextSize(14);
        filterButton.setMinHeight(dp(46));
        filterButton.setPadding(dp(12),0,dp(36),0);
        filterButton.setContentDescription("말씀 주제와 예배 종류 필터");
        filterButton.setOnClickListener(v->pickSermonFilters());
        LinearLayout.LayoutParams yearSize=new LinearLayout.LayoutParams(0,dp(46),1);
        yearSize.setMarginEnd(dp(8));
        filters.addView(yearButton,yearSize);
        filters.addView(filterButton,new LinearLayout.LayoutParams(0,dp(46),1));
        page.addView(filters,verticalSpace(0,8));
        if(applied>0){
            String selected=sermonTopic+(applied==2?" · ":"")+sermonCategory;
            page.addView(text(selected,13,AppleStyle.SECONDARY,false),verticalSpace(0,7));
        }
        publisherHint=null;publisherRetry=null;
        if(!sermonTopic.isEmpty()){
            publisherHint=text("말씀사 주제를 확인하고 있어요…",12,AppleStyle.SECONDARY,false);
            publisherHint.setPadding(dp(3),dp(2),dp(3),dp(6));page.addView(publisherHint);
            publisherRetry=button("말씀사 주제 다시 확인");publisherRetry.setVisibility(View.GONE);
            publisherRetry.setOnClickListener(v->startPublisherLookup(true));page.addView(publisherRetry,verticalSpace(0,6));
            startPublisherLookup(false);updatePublisherHint();
        }else if(!publisherTopic.isEmpty()){
            if(publisherTask!=null)publisherTask.cancel(true);publisherTopic="";publisherTitles=java.util.Collections.emptySet();publisherVersion++;
        }
        sermonStatus=text("예배 목록을 준비하고 있어요…",13,AppleStyle.SECONDARY,false);
        sermonStatus.setPadding(dp(3),dp(2),dp(3),dp(9));
        page.addView(sermonStatus);
        sermonRetry=button("목록 다시 확인");
        sermonRetry.setVisibility(View.GONE);
        sermonRetry.setOnClickListener(v->{
            SermonCatalogSync sync=sermonCatalogSync;
            if(sync==null)initializeCatalog();else sync.retry();
            updateSermonStatus();
        });
        page.addView(sermonRetry,verticalSpace(0,8));
        sermonRefresh=button("새 말씀 확인 · 최신순 보기");sermonRefresh.setVisibility(View.GONE);
        sermonRefresh.setOnClickListener(v->{if(sermonPendingSnapshot!=null){sermonVisibleLimit=20;applySermonSnapshot(sermonPendingSnapshot,true);}});
        page.addView(sermonRefresh,verticalSpace(0,8));
        sermonItems=column();page.addView(sermonItems,verticalSpace(0,4));
        sermonTailStatus=text("",13,AppleStyle.SECONDARY,false);
        sermonTailStatus.setPadding(dp(3),dp(8),dp(3),dp(8));
        sermonTailStatus.setGravity(Gravity.CENTER);sermonTailStatus.setVisibility(View.GONE);
        page.addView(sermonTailStatus,verticalSpace(0,4));
        sermonTailRetry=button("목록 다시 확인");sermonTailRetry.setVisibility(View.GONE);
        sermonTailRetry.setOnClickListener(v->{
            SermonCatalogSync sync=sermonCatalogSync;
            if(sync==null)initializeCatalog();else sync.retry();
            updateSermonStatus();
        });
        page.addView(sermonTailRetry,verticalSpace(0,8));
        sermonMore=button("말씀 더 보기");sermonMore.setVisibility(View.GONE);
        sermonMore.setOnClickListener(v->showMoreSermons());
        page.addView(sermonMore,verticalSpace(5,8));
        updateSermonStatus();refreshSermonCatalog(true);
    }
    private void updateSermonYearRow(java.util.List<Integer> years){
        sermonYears=new java.util.ArrayList<>(years);
    }
    private void startPublisherLookup(boolean retry){
        if(sermonTopic.isEmpty()||(!retry&&sermonTopic.equals(publisherTopic)))return;
        if(publisherTask!=null)publisherTask.cancel(true);
        final String topic=sermonTopic;final long request=++publisherRequest;
        publisherTopic=topic;publisherState="loading";
        publisherTitles=java.util.Collections.emptySet();publisherVersion++;
        updatePublisherHint();
        publisherTask=publisherWorker.submit(()->{
            PublisherCatalog catalog=new PublisherCatalog(new java.io.File(getFilesDir(),"publisher_topics"));
            catalog.update(topic,PublisherCatalog::request,(titles,state)->handler.post(()->{
                if(request!=publisherRequest||isFinishing()||!topic.equals(sermonTopic))return;
                publisherTitles=titles;publisherState=state;publisherVersion++;updatePublisherHint();
                if("sermons".equals(current)&&!sermonLoading)refreshSermonCatalog(false);
            }));
        });
    }
    private void updatePublisherHint(){
        if(publisherHint==null)return;
        String prefix="제목이 같은 영상과 주제에 맞는 영상을 보여드려요.";
        if("loading".equals(publisherState)||"cached".equals(publisherState))prefix+="\n말씀사 분류를 확인 중이에요.";
        else if("partial".equals(publisherState))prefix+="\n일부 영상만 확인했어요.";
        else if("failed".equals(publisherState))prefix+=publisherTitles.isEmpty()?
            "\n말씀사 분류를 확인하지 못해 제목 관련 결과를 보여드려요.":"\n연결하지 못해 확인된 분류를 사용하고 있어요.";
        publisherHint.setText(prefix);
        if(publisherRetry!=null)publisherRetry.setVisibility("failed".equals(publisherState)?View.VISIBLE:View.GONE);
    }
    private void addSermonYearChip(LinearLayout row,int year,String label){
        Button chip=AppleStyle.button(this,label,year==sermonYear);
        chip.setTextSize(13);chip.setContentDescription("예배 연도 "+label+(year==sermonYear?" 선택됨":""));
        chip.setOnClickListener(v->{if(year!=sermonYear){sermonYear=year;generation++;renderSermons();}});
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(48));
        p.rightMargin=dp(5);row.addView(chip,p);
    }
    private void pickSermonTopic(){
        java.util.List<String> topics=SermonTopics.labels();
        String[] labels=new String[topics.size()+1];labels[0]="전체 주제";
        int selected=0;
        for(int i=0;i<topics.size();i++){
            labels[i+1]=topics.get(i);
            if(labels[i+1].equals(sermonTopic))selected=i+1;
        }
        new android.app.AlertDialog.Builder(this).setTitle("말씀 주제 선택")
            .setSingleChoiceItems(labels,selected,(dialog,which)->{
                String chosen=which==0?"":labels[which];dialog.dismiss();
                if(!chosen.equals(sermonTopic)){sermonTopic=chosen;generation++;renderSermons();}
            })
            .setNeutralButton("연세말씀사에서 보기",(dialog,which)->openSermonPublisher())
            .setNegativeButton("뒤로",(dialog,which)->pickSermonFilters())
            .setOnCancelListener(dialog->pickSermonFilters()).show();
    }
    private void pickSermonFilters(){
        String[] labels={
            "말씀 주제 · "+(sermonTopic.isEmpty()?"전체":sermonTopic),
            "예배 종류 · "+(sermonCategory.isEmpty()?"전체":sermonCategory)
        };
        android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(this).setTitle("예배 필터")
            .setItems(labels,(d,index)->{
                if(index==0)pickSermonTopic();else pickSermonCategory();
            }).setNegativeButton("닫기",null);
        if(!sermonQuery.isEmpty()||!sermonTopic.isEmpty()||!sermonCategory.isEmpty()||sermonYear!=0)
            dialog.setNeutralButton("조건 초기화",(d,index)->{
                sermonQuery="";sermonTopic="";sermonCategory="";sermonYear=0;generation++;renderSermons();
            });
        dialog.show();
    }
    private void openSermonPublisher(){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(SermonTopics.publisherUrl(sermonTopic))));}
        catch(Exception ignored){Toast.makeText(this,"연세말씀사 페이지를 열 수 없어요.",Toast.LENGTH_SHORT).show();}
    }
    private void pickSermonCategory(){
        java.util.List<YbsCatalog.Section> sections=YbsCatalog.group("B139").sections;
        String[] labels=new String[sections.size()+1];labels[0]="전체 예배";
        int selected=0;
        for(int i=0;i<sections.size();i++){
            labels[i+1]=sections.get(i).title;
            if(labels[i+1].equals(sermonCategory))selected=i+1;
        }
        new android.app.AlertDialog.Builder(this).setTitle("예배 종류 선택")
            .setSingleChoiceItems(labels,selected,(dialog,which)->{
                String chosen=which==0?"":labels[which];dialog.dismiss();
                if(!chosen.equals(sermonCategory)){sermonCategory=chosen;generation++;renderSermons();}
            }).setNegativeButton("뒤로",(dialog,which)->pickSermonFilters())
            .setOnCancelListener(dialog->pickSermonFilters()).show();
    }
    private void pickSermonYear(){
        if(sermonYears.isEmpty()){Toast.makeText(this,"확인된 연도가 아직 없어요. 목록을 확인하고 있어요.",Toast.LENGTH_SHORT).show();return;}
        final java.util.List<Integer> available=new java.util.ArrayList<>(sermonYears);
        String[] labels=new String[available.size()+1];labels[0]="전체 연도";
        for(int i=0;i<available.size();i++)labels[i+1]=available.get(i)+"년";
        int current=sermonYear==0?0:available.indexOf(sermonYear)+1;
        if(current<0||current>=labels.length)current=0;
        new android.app.AlertDialog.Builder(this).setTitle("예배가 있는 연도")
            .setSingleChoiceItems(labels,current,(dialog,which)->{
                int chosen=which==0?0:available.get(which-1);
                dialog.dismiss();
                if(chosen!=sermonYear){sermonYear=chosen;generation++;renderSermons();}
            }).setNegativeButton("닫기",null).show();
    }
    private void refreshSermonCatalog(boolean force){
        SermonCatalogSync sync=sermonCatalogSync;
        if(sync==null||sermonLoading||!"sermons".equals(current)){updateSermonStatus();return;}
        sermonLoading=true;
        final int job=generation,year=sermonYear;
        final String query=sermonQuery,category=sermonCategory,topic=sermonTopic;
        final java.util.Set<String> titles=new java.util.HashSet<>(publisherTitles);
        final long topicVersion=publisherVersion;
        final java.util.List<MergedSermons.Entry> previous=sermonResults;
        final int previousVisible=sermonItems==null?0:sermonItems.getChildCount();
        final boolean keepPosition=!force&&previousVisible>0&&scroll.getScrollY()>dp(250);
        workers.execute(()->{
            SermonCatalog.Snapshot result=null;
            try{result=sync.catalog().snapshot(query,category,year,topic,titles);}
            catch(Exception error){android.util.Log.w("LogosboxSermons","Cannot read catalog",error);}
            final SermonCatalog.Snapshot snapshot=result;
            final java.util.List<MergedSermons.Entry> stable=keepPosition&&snapshot!=null?
                SermonResults.keepVisiblePrefix(previous,previousVisible,snapshot.entries):null;
            handler.post(()->{
                if(job!=generation||isFinishing()||!"sermons".equals(current))return;
                sermonLoading=false;
                if(snapshot==null){catalogInitFailed=true;updateSermonStatus();return;}
                if(topicVersion!=publisherVersion){refreshSermonCatalog(force);return;}
                updateSermonYearRow(snapshot.years);
                if(!force&&scroll.getScrollY()>dp(250)&&sermonItems.getChildCount()>0&&sermonVisibleChanged(snapshot)){
                    int visible=sermonItems.getChildCount();
                    sermonTopicKinds=snapshot.topicKinds;
                    sermonResults=stable!=null&&sermonResults==previous&&visible==previousVisible?stable:
                        SermonResults.keepVisiblePrefix(sermonResults,visible,snapshot.entries);
                    sermonPendingSnapshot=snapshot;sermonShownRevision=snapshot.revision;
                    sermonRefresh.setVisibility(View.VISIBLE);updateSermonMore();updateSermonStatus();
                    final ScrollView target=scroll;target.post(()->maybeExpandSermons(target));return;
                }
                applySermonSnapshot(snapshot,false);
            });
        });
    }
    private boolean sermonVisibleChanged(SermonCatalog.Snapshot snapshot){
        int visible=sermonItems.getChildCount(),desired=Math.min(sermonVisibleLimit,snapshot.entries.size());
        if(visible!=desired||sermonResults.size()<visible)return true;
        for(int i=0;i<visible;i++)if(!MergedSermons.sameEntry(sermonResults.get(i),snapshot.entries.get(i)))return true;
        return false;
    }
    private void applySermonSnapshot(SermonCatalog.Snapshot snapshot,boolean returnToTop){
        if(snapshot==null||sermonItems==null)return;
        boolean changed=sermonVisibleChanged(snapshot);
        if(changed){
            for(int i=0;i<sermonItems.getChildCount();i++)removeDownloadBindings(sermonItems.getChildAt(i));
            sermonItems.removeAllViews();
        }
        sermonResults=snapshot.entries;sermonShownRevision=snapshot.revision;sermonPendingSnapshot=null;sermonTopicKinds=snapshot.topicKinds;
        if(changed){
            contentTarget=sermonItems;
            try{for(int i=0;i<Math.min(sermonVisibleLimit,sermonResults.size());i++)addMergedSermon(sermonResults.get(i));}
            finally{contentTarget=null;}
        }
        sermonRefresh.setVisibility(View.GONE);updateSermonMore();updateSermonStatus();
        if(returnToTop)scroll.smoothScrollTo(0,0);
        else{final ScrollView target=scroll;target.post(()->maybeExpandSermons(target));}
    }
    private void updateSermonStatus(){
        if(sermonStatus==null||!"sermons".equals(current))return;
        SermonCatalogSync sync=sermonCatalogSync;
        if(sync==null){
            sermonStatus.setText(catalogInitFailed?"예배 목록을 열지 못했어요. 다시 시도해 주세요.":"예배 목록을 준비하고 있어요…");
            if(sermonRetry!=null)sermonRetry.setVisibility(catalogInitFailed?View.VISIBLE:View.GONE);
            updateSermonMore();
            return;
        }
        boolean complete=sync.catalog().isComplete(),running=sync.isRunning(),failed=sync.hasFailed();
        String message;
        if(sermonResults.isEmpty()){
            message=complete&&!running&&!failed?"선택한 조건에 맞는 예배가 없어요.":
                failed?"확인된 예배가 없어요.":"예배 목록을 불러오는 중…";
        }else{
            message="예배 "+sermonResults.size()+"개";
            if(!failed&&(!complete||running))message+=" · 더 확인 중";
        }
        if(failed)message+="\n일부 목록을 확인하지 못했어요. 연도가 더 있을 수 있어요.";
        if(sync.hasStorageError())message+="\n목록을 휴대폰에 저장하지 못했어요.";
        if(sermonPendingSnapshot!=null)message+="\n새로 확인한 예배는 아래에 이어서 표시돼요.";
        sermonStatus.setText(message);
        if(sermonRetry!=null)sermonRetry.setVisibility((failed||sync.hasStorageError())&&!running?View.VISIBLE:View.GONE);
        updateSermonMore();
    }
    private void attachSermonScroll(ScrollView target){
        target.getViewTreeObserver().addOnScrollChangedListener(()->{
            if(target==scroll&&homeLivePreview!=null){
                // ponytail: Wait for scrolling to settle before opening or closing a media session.
                handler.removeCallbacks(homeLiveAfterScroll);
                handler.postDelayed(homeLiveAfterScroll,280);
            }
            maybeExpandSermons(target);maybeExpandGlobalSearch(target);
        });
    }
    private void maybeExpandSermons(ScrollView target){
        if(target!=scroll||!"sermons".equals(current)||sermonItems==null||sermonResults==null)return;
        if(sermonItems.getChildCount()>=sermonResults.size())return;
        View content=target.getChildAt(0);if(content==null||target.getHeight()<=0||content.getHeight()<=0)return;
        if(target.getScrollY()+target.getHeight()<content.getBottom()-dp(220))return;
        long now=android.os.SystemClock.uptimeMillis(),delay=400-(now-lastSermonExpand);
        if(delay>0){
            if(!sermonExpandPosted){
                sermonExpandPosted=true;
                target.postDelayed(()->{sermonExpandPosted=false;maybeExpandSermons(target);},delay);
            }
            return;
        }
        lastSermonExpand=now;showMoreSermons();
    }
    private void showMoreSermons(){
        if(sermonItems==null||sermonResults==null)return;
        sermonVisibleLimit=Math.min(sermonResults.size(),sermonVisibleLimit+20);
        contentTarget=sermonItems;
        try{while(sermonItems.getChildCount()<Math.min(sermonVisibleLimit,sermonResults.size())){
            int before=sermonItems.getChildCount();addMergedSermon(sermonResults.get(before));
            if(sermonItems.getChildCount()==before)break;
        }}
        finally{contentTarget=null;}
        updateSermonMore();
    }
    private void updateSermonMore(){
        if(sermonMore==null||sermonItems==null||sermonResults==null)return;
        int hidden=Math.max(0,sermonResults.size()-sermonItems.getChildCount());
        String moreLabel="말씀 더 보기 · "+hidden+"개";
        if(!TextUtils.equals(sermonMore.getText(),moreLabel))sermonMore.setText(moreLabel);
        sermonMore.setVisibility(hidden>0?View.VISIBLE:View.GONE);
        if(sermonTailStatus!=null&&sermonTailRetry!=null){
            SermonCatalogSync sync=sermonCatalogSync;
            boolean atEnd=hidden==0&&sermonItems.getChildCount()>0&&sync!=null;
            boolean running=atEnd&&sync.isRunning(),failed=atEnd&&!running&&sync.hasFailed();
            boolean complete=atEnd&&!running&&!failed&&sync.catalog().isComplete();
            String message=running?"말씀 목록을 더 확인하는 중이에요…":
                failed?"일부 목록을 확인하지 못했어요.":complete?"마지막 예배예요.":"";
            if(!TextUtils.equals(sermonTailStatus.getText(),message))sermonTailStatus.setText(message);
            sermonTailStatus.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
            sermonTailRetry.setVisibility(failed?View.VISIBLE:View.GONE);
        }
    }
    private void removeDownloadBindings(View card){
        java.util.Iterator<DownloadBinding> iterator=downloadButtons.iterator();
        while(iterator.hasNext()){
            android.view.ViewParent parent=iterator.next().button.getParent();
            while(parent instanceof View&&parent!=card)parent=parent.getParent();
            if(parent==card)iterator.remove();
        }
    }
    private void addMergedSermon(MergedSermons.Entry entry){
        try{
            String url=entry.streamUrl.isEmpty()?entry.detailUrl:entry.streamUrl;
            if(url.isEmpty())return;
            String source=entry.source==(MergedSermons.LOGOS|MergedSermons.YBS)?"양쪽":
                entry.source==MergedSermons.LOGOS?"로고스박스":"YBSTV";
            JSONObject item=new JSONObject();
            item.put("title",entry.title);item.put("date",entry.date+(entry.category.isEmpty()?"":" · "+entry.category)+" · "+source);
            item.put("offline_date",entry.date);
            item.put("offline_id",entry.identity());item.put("offline_alt",entry.alternateTitle);
            Integer topicKind=sermonTopicKinds.get(entry.identity());
            if("sermons".equals(current)&&!sermonTopic.isEmpty()&&topicKind!=null)item.put("topic_label",
                topicKind==SermonPublisher.PUBLISHER_TITLE?"말씀사 제목 일치":"제목 관련");
            item.put("thumbnail",entry.thumbnail);item.put("url",url);
            YbsCatalog.Video website=new YbsCatalog.Video(entry.title,entry.detailUrl,entry.thumbnail,entry.date);
            Runnable play=()->{if(!entry.streamUrl.isEmpty())openStream(entry.streamUrl,entry.title,entry.date,
                    entry.thumbnail,entry.identity(),entry.alternateTitle);
                else openYbsVideo(website,false,entry.identity(),entry.alternateTitle);};
            Runnable save=()->{if(!entry.streamUrl.isEmpty())startOfflineDownload(entry.streamUrl,entry.title,entry.date,entry.thumbnail,entry.identity(),entry.alternateTitle);
                else openYbsVideo(website,true,entry.identity(),entry.alternateTitle);};
            Runnable saveAudio="search".equals(current)?()->{
                if(!entry.streamUrl.isEmpty())startOfflineDownload(entry.streamUrl,entry.title,entry.date,
                    entry.thumbnail,entry.identity(),entry.alternateTitle,true);
                else openYbsVideo(website,true,entry.identity(),entry.alternateTitle,true);
            }:null;
            addVideo(item,"B139",play,save,saveAudio);
        }catch(Exception error){android.util.Log.w("LogosboxSermons","Cannot render sermon",error);}
    }
    private void renderYbsIndex(){
        pageHeading("YBSTV 영상","원하는 분야를 선택해 방송 사이트의 세부 영상을 찾아보세요");
        Button search=AppleStyle.button(this,"YBSTV 영상 검색",true);
        LogosIcons.start(search,LogosIcons.Icon.SEARCH);
        page.addView(search,verticalSpace(1,13));
        search.setOnClickListener(v->showYbsSearch(""));
        for(YbsCatalog.Group group:YbsCatalog.groups()){
            LinearLayout card=column();
            card.setPadding(dp(16),dp(13),dp(16),dp(13));
            card.setBackground(AppleStyle.bordered(this,AppleStyle.SURFACE,15));
            card.setClickable(true);card.setFocusable(true);
            card.setContentDescription(group.title+" 영상 분류 열기");
            LinearLayout line=row();
            TextView title=text(group.title,16,AppleStyle.INK,true);
            line.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            line.addView(LogosIcons.image(this,LogosIcons.Icon.CHEVRON,AppleStyle.ACCENT),
                new LinearLayout.LayoutParams(dp(24),dp(24)));
            card.addView(line);
            TextView detail=text(group.description+" · "+group.sections.size()+"개 분류",12,AppleStyle.SECONDARY,false);
            detail.setPadding(0,dp(5),0,0);
            card.addView(detail);
            page.addView(card,verticalSpace(1,8));
            card.setOnClickListener(v->showYbsGroup(group.key));
        }
        Button site=button("YBSTV 홈페이지 열기");
        page.addView(site,verticalSpace(10,7));
        site.setOnClickListener(v->openWebsite("https://www.ybstv.com/main/main.html"));
        Button schedule=button("YBSTV 생방송 일정 보기");
        page.addView(schedule,verticalSpace(1,8));
        schedule.setOnClickListener(v->openWebsite("https://www.ybstv.com/page/live_web.html"));
    }
    private void showYbsSearch(String query){
        currentKey="";ybsSection="";
        ybsSearchQuery=query==null?"":query.trim();
        showYbsDetail("ybs_search");
    }
    private void renderYbsSearchForm(String query){
        page.removeAllViews();
        pageHeading("YBSTV 영상 검색","예배·찬양·행사 등 전체 영상에서 검색해요");
        LinearLayout box=row();
        EditText field=new EditText(this);
        field.setSingleLine(true);field.setTextSize(16);
        field.setTextColor(AppleStyle.INK);field.setHintTextColor(AppleStyle.SECONDARY);
        field.setHint("제목이나 검색어 입력");field.setText(query);
        field.setPadding(dp(10),0,dp(10),0);field.setBackground(bg(AppleStyle.SURFACE,10));
        field.setImeOptions(3);
        box.addView(field,new LinearLayout.LayoutParams(0,dp(50),1));
        Button go=button("검색");
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(78),dp(50));
        size.leftMargin=dp(7);box.addView(go,size);page.addView(box,verticalSpace(3,12));
        Runnable submit=()->{
            String value=field.getText().toString().trim();
            if(value.isEmpty()){Toast.makeText(this,"검색어를 입력해 주세요",Toast.LENGTH_SHORT).show();return;}
            InputMethodManager keyboard=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
            if(keyboard!=null)keyboard.hideSoftInputFromWindow(field.getWindowToken(),0);
            generation++;ybsSearchQuery=value;
            fetchYbsSearch(value,1,null);
        };
        go.setOnClickListener(v->submit.run());
        field.setOnEditorActionListener((v,action,event)->{submit.run();return true;});
    }
    private void fetchYbsSearch(String query,int number,Button more){
        final int job=generation;
        final boolean append=number>1;
        if(!append){renderYbsSearchForm(query);loading("검색 결과");}
        else if(more!=null)more.setEnabled(false);
        workers.execute(()->{
            try{
                String html=requestYbs(YbsCatalog.searchUrl(query,number));
                final java.util.List<YbsCatalog.Video> videos=YbsCatalog.parseList(html,null);
                handler.post(()->{
                    if(job!=generation||isFinishing())return;
                    if(!append)renderYbsSearchForm(query);else if(more!=null)page.removeView(more);
                    if(videos.isEmpty()){
                        if(!append)error("검색 결과가 없거나 불러오지 못했어요.",null);
                        else Toast.makeText(this,"마지막 검색 결과까지 불러왔어요",Toast.LENGTH_SHORT).show();
                        if(!append)addYbsWebsiteButton(YbsCatalog.searchUrl(query,1));
                        return;
                    }
                    for(YbsCatalog.Video video:videos)addYbsVideo(video);
                    Button next=button("검색 결과 더 불러오기");
                    page.addView(next,verticalSpace(9,14));
                    next.setOnClickListener(v->fetchYbsSearch(query,number+1,next));
                });
            }catch(Exception failure){
                handler.post(()->{
                    if(job!=generation||isFinishing())return;
                    if(append){
                        if(more!=null)more.setEnabled(true);
                        Toast.makeText(this,"검색 결과를 더 불러오지 못했어요.",Toast.LENGTH_LONG).show();
                    }else{
                        renderYbsSearchForm(query);
                        error("YBSTV에 연결하지 못했어요.",()->fetchYbsSearch(query,1,null));
                        addYbsWebsiteButton(YbsCatalog.searchUrl(query,1));
                    }
                });
            }
        });
    }
    private void showYbsGroup(String key){
        currentKey=key;ybsSection="";
        showYbsDetail("ybs_group");
    }
    private void showYbsSection(String groupKey,String code){
        currentKey=groupKey;ybsSection=code;
        showYbsDetail("ybs_list");
    }
    private void showYbsDetail(String mode){
        String validMode=validatedYbsMode(mode);
        if(!mode.equals(validMode)){choose(validMode,true);return;}
        generation++;current=mode;
        transitionContent(true);
        final int job=generation;
        handler.post(()->{
            if(job!=generation||isFinishing())return;
            rebuildTabs();
            renderYbsDetail();
        });
    }
    private String validatedYbsMode(String mode){
        boolean list="ybs_list".equals(mode);
        if(!list&&!"ybs_group".equals(mode))return mode;
        YbsCatalog.Group group=YbsCatalog.group(currentKey);
        if(group==null||(list&&!group.sections.contains(YbsCatalog.section(ybsSection))))return "ybstv";
        return mode;
    }
    private void renderYbsDetail(){
        if("ybs_search".equals(current)){
            if(ybsSearchQuery.isEmpty())renderYbsSearchForm("");
            else fetchYbsSearch(ybsSearchQuery,1,null);
            return;
        }
        YbsCatalog.Group group=YbsCatalog.group(currentKey);
        if("ybs_list".equals(current)){
            YbsCatalog.Section section=YbsCatalog.section(ybsSection);
            fetchYbsPage(group,section,1,null);
            return;
        }
        pageHeading(group.title+" 분류","YBSTV에서 보고 싶은 세부 항목을 선택하세요");
        for(YbsCatalog.Section section:group.sections){
            Button item=button(section.title);
            LogosIcons.end(item,LogosIcons.Icon.CHEVRON);
            item.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            item.setContentDescription(section.title+" 영상 목록");
            page.addView(item,verticalSpace(1,7));
            item.setOnClickListener(v->showYbsSection(group.key,section.code));
        }
    }
    private void fetchYbsPage(YbsCatalog.Group group,YbsCatalog.Section section,int number,Button more){
        final int job=generation;
        final boolean append=number>1;
        if(!append){
            page.removeAllViews();
            pageHeading(section.title,"YBSTV 영상 목록");
            loading("영상");
        }else if(more!=null)more.setEnabled(false);
        workers.execute(()->{
            try{
                String html=requestYbs(YbsCatalog.listUrl(section,number));
                final java.util.List<YbsCatalog.Video> videos=YbsCatalog.parseList(html,section.code);
                handler.post(()->{
                    if(job!=generation||isFinishing())return;
                    if(!append){page.removeAllViews();pageHeading(section.title,"YBSTV 영상 목록");}
                    else if(more!=null)page.removeView(more);
                    if(videos.isEmpty()){
                        if(!append)error("목록을 불러오지 못했거나 등록된 영상이 없어요.",()->fetchYbsPage(group,section,1,null));
                        else Toast.makeText(this,"마지막 영상까지 불러왔어요",Toast.LENGTH_SHORT).show();
                        if(!append)addYbsWebsiteButton(YbsCatalog.listUrl(section,1));
                        return;
                    }
                    for(YbsCatalog.Video video:videos)addYbsVideo(video);
                    Button next=button("영상 더 불러오기");
                    page.addView(next,verticalSpace(9,14));
                    next.setOnClickListener(v->fetchYbsPage(group,section,number+1,next));
                    if(!append)LogosMotion.reveal(page);
                });
            }catch(Exception failure){
                handler.post(()->{
                    if(job!=generation||isFinishing())return;
                    if(append){
                        if(more!=null)more.setEnabled(true);
                        Toast.makeText(this,"영상을 더 불러오지 못했어요. 다시 눌러 주세요.",Toast.LENGTH_LONG).show();
                    }else{
                        page.removeAllViews();pageHeading(section.title,"YBSTV 영상 목록");
                        error("YBSTV에 연결하지 못했어요.",()->fetchYbsPage(group,section,1,null));
                        addYbsWebsiteButton(YbsCatalog.listUrl(section,1));
                    }
                });
            }
        });
    }
    private void addYbsWebsiteButton(String url){
        Button site=button("YBSTV에서 열기");
        page.addView(site,verticalSpace(4,8));
        site.setOnClickListener(v->openWebsite(url));
    }
    private void openWebsite(String url){
        if(!YbsCatalog.isOfficialUrl(url))return;
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(Exception ignored){Toast.makeText(this,"웹사이트를 열 수 없어요.",Toast.LENGTH_SHORT).show();}
    }
    private void addYbsVideo(YbsCatalog.Video video){
        try{
            JSONObject item=new JSONObject();
            item.put("title",video.title);item.put("url",video.pageUrl);
            item.put("date",video.date);item.put("thumbnail",video.thumbnail);
            Runnable audio="ybs_search".equals(current)?()->openYbsVideo(video,true,"","",true):null;
            addVideo(item,"",()->openYbsVideo(video,false),()->openYbsVideo(video,true),audio);
        }catch(Exception ignored){}
    }
    private void openYbsVideo(YbsCatalog.Video video){openYbsVideo(video,false);}
    private void openYbsVideo(YbsCatalog.Video video,boolean download){
        openYbsVideo(video,download,"","");
    }
    private void openYbsVideo(YbsCatalog.Video video,boolean download,String content,String alternate){
        openYbsVideo(video,download,content,alternate,false);
    }
    private void openYbsVideo(YbsCatalog.Video video,boolean download,String content,String alternate,boolean audio){
        if(ybsOpening)return;
        ybsOpening=true;
        final int job=generation;
        Toast.makeText(this,download?"받을 영상을 확인하고 있어요":"영상을 연결하고 있어요",Toast.LENGTH_SHORT).show();
        workers.execute(()->{
            String stream=null;
            try{stream=YbsCatalog.streamUrl(requestYbs(video.pageUrl));}catch(Exception ignored){}
            final String result=stream;
            handler.post(()->{
                ybsOpening=false;
                if(job!=generation||isFinishing())return;
                if(result!=null){if(download)startOfflineDownload(result,video.title,video.date,video.thumbnail,content,alternate,audio);
                    else openStream(result,video.title,video.date,video.thumbnail,content,alternate);}
                else new android.app.AlertDialog.Builder(this).setTitle(download?"파일을 받을 수 없어요":"영상 열기")
                    .setMessage(download?"이 영상은 앱에서 받을 수 없어요. YBSTV에서 시청할 수 있어요.":
                        "이 영상은 YBSTV 화면에서 확인할 수 있어요.")
                    .setNegativeButton("취소",null)
                    .setPositiveButton("YBSTV 열기",(dialog,which)->openWebsite(video.pageUrl))
                    .show();
            });
        });
    }
    private LinearLayout menuGroup(){
        return menuGroup(page);
    }
    private LinearLayout menuGroup(LinearLayout parent){
        LinearLayout group=column();group.setBackground(bg(AppleStyle.SURFACE,15));
        group.setClipToOutline(true);parent.addView(group,verticalSpace(3,12));
        return group;
    }

    private final class HomeTile extends LinearLayout {
        final HomeLayout.Card card;
        final LinearLayout body, editor, tools;
        final View up, down, dragHandle;
        private final android.graphics.Paint holdPaint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private android.animation.ValueAnimator holdAnimator;
        private float holdProgress;

        HomeTile(HomeLayout.Card card){
            super(MobileHomeActivity.this);
            this.card=card;
            setOrientation(VERTICAL);
            editor=column();
            tools=row();
            View remove=homeEditorAction(LogosIcons.Icon.CLOSE,card.title+" 홈에서 빼기",()->removeHomeCard(card));
            ((ImageView)remove).setImageTintList(android.content.res.ColorStateList.valueOf(AppleStyle.ACCENT));
            tools.addView(remove);
            TextView label=text(card.title,15,AppleStyle.INK,true);
            LogosIcons.start(label,LogosIcons.Icon.DRAG);
            label.setMinimumHeight(dp(48));
            label.setGravity(Gravity.CENTER_VERTICAL);
            label.setContentDescription(card.title+" · 길게 눌러 이동");
            dragHandle=label;
            label.setMaxLines(2);
            label.setEllipsize(TextUtils.TruncateAt.END);
            tools.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            up=homeEditorAction(LogosIcons.Icon.DOWN,card.title+" 위로 이동",()->moveHomeCard(card,homeCards.indexOf(card)-1));
            up.setRotation(180);
            down=homeEditorAction(LogosIcons.Icon.DOWN,card.title+" 아래로 이동",()->moveHomeCard(card,homeCards.indexOf(card)+1));
            tools.addView(up);
            tools.addView(down);
            editor.addView(tools,new LinearLayout.LayoutParams(-1,-2));
            addView(editor,new LinearLayout.LayoutParams(-1,-2));
            body=column();
            addView(body,new LinearLayout.LayoutParams(-1,-2));
        }

        void showHold(int remainingMillis){
            clearHold();
            holdPaint.setColor(AppleStyle.ACCENT);
            holdAnimator=android.animation.ValueAnimator.ofFloat(0f,1f);
            holdAnimator.setDuration(remainingMillis);
            holdAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
            holdAnimator.addUpdateListener(animation->{
                holdProgress=(float)animation.getAnimatedValue();
                invalidate();
            });
            holdAnimator.start();
        }

        void clearHold(){
            if(holdAnimator==null)return;
            holdAnimator.cancel();
            holdAnimator=null;
            holdProgress=0;
            invalidate();
        }

        @Override protected void dispatchDraw(android.graphics.Canvas canvas){
            super.dispatchDraw(canvas);
            if(holdProgress<=0)return;
            float inset=dp(12), bottom=getHeight()-dp(3);
            canvas.drawRoundRect(inset,bottom-dp(3),inset+(getWidth()-2*inset)*holdProgress,
                bottom,dp(2),dp(2),holdPaint);
        }

        void showControls(int index){
            editor.setVisibility(homeEditing?View.VISIBLE:View.GONE);
            if(homeEditing&&body.hasFocus())body.clearFocus();
            body.setVisibility(homeEditing?View.GONE:View.VISIBLE);
            up.setEnabled(index>0);
            down.setEnabled(index<homeCards.size()-1);
            setBackground(homeEditing?AppleStyle.bordered(MobileHomeActivity.this,AppleStyle.SURFACE,15):null);
            setClipToOutline(homeEditing);
        }
    }

    private void setHomeEditing(boolean editing){
        if(!"home".equals(current)||homeEditing==editing)return;
        if(!editing&&homeDrag!=null)homeDrag.cancel();
        View anchor=visibleHomeTile();
        homeEditing=editing;
        updateHomeEditHeader();
        arrangeHomeCards(anchor);
        syncHomeLivePreview();
        if(!editing)refreshHomeOnReconnect();
    }

    private void refreshHeaderLogo(){
        if(appLogo==null)return;
        LogosWordmark.bindHeader(appLogo,this);
    }

    private void updateHomeEditHeader(){
        if(appLogo!=null){
            if(!homeEditing)refreshHeaderLogo();
            appLogo.setVisibility(homeEditing?View.GONE:View.VISIBLE);
        }
        appTitle.setVisibility(homeEditing?View.VISIBLE:View.GONE);
        if(homeEditing)appTitle.setText("홈 편집");
        homeEdit.setVisibility(homeEditing?View.VISIBLE:View.GONE);
        addHomeCard.setVisibility(homeEditing?View.VISIBLE:View.GONE);
        addHomeCard.setEnabled(homeCards.size()<HomeLayout.Card.values().length);
        homeSettings.setVisibility(homeEditing?View.GONE:View.VISIBLE);
    }

    private void showHomeCardChoices(){
        java.util.List<HomeLayout.Card> available=new java.util.ArrayList<>(java.util.Arrays.asList(HomeLayout.Card.values()));
        available.removeAll(homeCards);
        String[] labels=new String[available.size()];
        for(int i=0;i<labels.length;i++)labels[i]=available.get(i).title;
        new AlertDialog.Builder(this).setTitle("카드 추가").setItems(labels,(dialog,which)->{
            HomeLayout.Card card=available.get(which);
            java.util.Map<ChurchGuideData.NewsTopic,LinearLayout> topics=new java.util.EnumMap<>(ChurchGuideData.NewsTopic.class);
            ChurchGuideData.Archive archive=new ChurchGuideData.Archive(ChurchGuideData::news);
            invalidateHomeCache();
            homeCards.add(card);
            HomeTile tile=buildHomeTile(card,archive,topics);
            saveHomeCards();
            arrangeHomeCards(null);
            if(!topics.isEmpty())loadHomeNewsTopics(archive,topics);
            scroll.post(()->{if(homeEditing)scroll.smoothScrollTo(0,tile.getTop());});
        }).setNegativeButton("닫기",null).show();
    }

    private View homeEditorAction(LogosIcons.Icon icon,String label,Runnable action){
        View button=LogosIcons.button(this,icon,label);
        AppleStyle.quietAction(button,false);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
        button.setOnClickListener(v->action.run());
        return button;
    }

    private void removeHomeCard(HomeLayout.Card card){
        if(!homeCards.remove(card))return;
        invalidateHomeCache();
        HomeTile removed=homeTiles.remove(card);
        if(removed!=null&&removed.getParent() instanceof ViewGroup)
            ((ViewGroup)removed.getParent()).removeView(removed);
        if(card==HomeLayout.Card.LIVE){
            clearHomeLive();
            quickRecordStatus=null;
            quickRecordStop=null;
            quickRecordDiscard=null;
            quickRecordFinish=null;
        }
        saveHomeCards();
        arrangeHomeCards(null);
    }

    private void moveHomeCard(HomeLayout.Card card,int position){
        if(!HomeLayout.move(homeCards,card,position))return;
        invalidateHomeCache();
        saveHomeCards();
        arrangeHomeCards(null);
    }

    private void saveHomeCards(){
        AppSettings.prefs(this).edit().putString(HomeLayout.PREF,HomeLayout.write(homeCards)).apply();
        updateHomeEditHeader();
    }

    private int screenY(View view){
        view.getLocationOnScreen(homeScreenLocation);
        return homeScreenLocation[1];
    }

    private View visibleHomeTile(){
        int y=screenY(scroll);
        for(HomeLayout.Card card:homeCards){
            HomeTile tile=homeTiles.get(card);
            if(tile!=null&&tile.isAttachedToWindow()&&screenY(tile)+tile.getHeight()>y)return tile;
        }
        return null;
    }

    private boolean isHomeTouch(float x,float y){
        if(!"home".equals(current)||isFinishing()||scroll==null)return false;
        if(homeCards.isEmpty()&&homeSearchBar!=null&&homeSearchBar.isShown()){
            homeSearchBar.getLocationOnScreen(homeScreenLocation);
            int left=homeScreenLocation[0],top=homeScreenLocation[1];
            if(x>=left&&x<left+homeSearchBar.getWidth()&&y>=top&&y<top+homeSearchBar.getHeight())return false;
        }
        scroll.getLocationOnScreen(homeScreenLocation);
        int left=homeScreenLocation[0],top=homeScreenLocation[1];
        return x>=left&&x<left+scroll.getWidth()&&y>=top&&y<top+scroll.getHeight();
    }

    private HomeLayout.Card homeCardAt(float x,float y){
        if(!isHomeTouch(x,y))return null;
        if(!homeEditing&&homeLivePreview!=null&&homeLivePreview.isShown()){
            homeLivePreview.getLocationOnScreen(homeScreenLocation);
            int left=homeScreenLocation[0],top=homeScreenLocation[1];
            if(x>=left&&x<left+homeLivePreview.getWidth()&&y>=top&&y<top+homeLivePreview.getHeight())
                return null;
        }
        for(HomeLayout.Card card:homeCards){
            HomeTile tile=homeTiles.get(card);
            if(tile==null||!tile.isAttachedToWindow())continue;
            View handle=homeEditing?tile.dragHandle:tile.body;
            handle.getLocationOnScreen(homeScreenLocation);
            int left=homeScreenLocation[0],top=homeScreenLocation[1];
            if(x>=left&&x<left+handle.getWidth()&&y>=top&&y<top+handle.getHeight())return card;
        }
        return null;
    }

    private void beginHomeDrag(HomeLayout.Card card,MotionEvent cancel){
        super.dispatchTouchEvent(cancel);
        if(card==null){
            setHomeEditing(true);
            page.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            return;
        }
        HomeTile tile=homeTiles.get(card);
        if(tile==null)return;
        if(!homeEditing){
            homeEditing=true;
            updateHomeEditHeader();
            arrangeHomeCards(tile);
            syncHomeLivePreview();
        }
        draggedTile=tile;
        dragY=dragStartY=cancel.getRawY();
        homeDragMoved=false;
        tile.setAlpha(.46f);
        tile.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        dropLine=new View(this);
        dropLine.setBackground(bg(AppleStyle.ACCENT,2));
        dropLine.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        dropLine.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams line=new FrameLayout.LayoutParams(-1,dp(3));
        line.leftMargin=dp(16);line.rightMargin=dp(16);
        contentStage.addView(dropLine,line);
        dragLabel=text(card.title,14,AppleStyle.INK,true);
        dragLabel.setPadding(dp(15),0,dp(15),0);
        dragLabel.setGravity(Gravity.CENTER_VERTICAL);
        dragLabel.setSingleLine(true);
        dragLabel.setEllipsize(TextUtils.TruncateAt.END);
        dragLabel.setMaxWidth(Math.max(dp(100),contentStage.getWidth()-dp(55)));
        dragLabel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        dragLabel.setBackground(AppleStyle.bordered(this,AppleStyle.SURFACE,12));
        dragLabel.setElevation(dp(7));
        FrameLayout.LayoutParams label=new FrameLayout.LayoutParams(-2,dp(42));
        label.leftMargin=dp(26);
        contentStage.addView(dragLabel,label);
        positionHomeDrag();
    }

    private void updateHomeDrag(float y){
        if(draggedTile==null)return;
        dragY=y;
        homeDragMoved|=Math.abs(dragY-dragStartY)>dp(8);
        positionHomeDrag();
        handler.removeCallbacks(scrollHomeDrag);
        if(homeDragMoved)handler.post(scrollHomeDrag);
    }

    private int homeDropIndex(boolean show){
        int position=0;
        int boundary=screenY(draggedTile);
        for(HomeLayout.Card card:homeCards){
            HomeTile tile=homeTiles.get(card);
            if(tile==null||tile==draggedTile)continue;
            int top=screenY(tile);
            if(dragY<top+tile.getHeight()/2f){
                boundary=top;
                break;
            }
            boundary=top+tile.getHeight();
            position++;
        }
        if(show){
            int y=boundary-screenY(contentStage);
            dropLine.setTranslationY(y-dp(1));
            dropLine.setVisibility(homeDragMoved&&position!=homeCards.indexOf(draggedTile.card)&&y>=0&&
                y<=contentStage.getHeight()?View.VISIBLE:View.INVISIBLE);
        }
        return position;
    }

    private void positionHomeDrag(){
        float y=dragY-screenY(contentStage)-dp(50);
        dragLabel.setTranslationY(Math.max(0,Math.min(y,contentStage.getHeight()-dp(42))));
        homeDropIndex(true);
    }

    private void scrollDuringHomeDrag(){
        if(draggedTile==null)return;
        int top=screenY(scroll),edge=dp(48);
        int speed=dragY<top+edge?-dp(11):dragY>top+scroll.getHeight()-edge?dp(11):0;
        if(speed==0)return;
        int old=scroll.getScrollY();
        scroll.scrollBy(0,speed);
        if(scroll.getScrollY()!=old){
            positionHomeDrag();
            handler.postDelayed(scrollHomeDrag,16);
        }
    }

    private void endHomeDrag(HomeLayout.Card card,float y,boolean commit){
        if(draggedTile==null)return;
        handler.removeCallbacks(scrollHomeDrag);
        dragY=y;
        int position=commit&&(homeDragMoved||Math.abs(y-dragStartY)>dp(8))?homeDropIndex(false):-1;
        draggedTile.setAlpha(1f);
        draggedTile=null;
        contentStage.removeView(dragLabel);
        contentStage.removeView(dropLine);
        dragLabel=null;
        dropLine=null;
        if(position>=0)moveHomeCard(card,position);
    }

    private void addMenuActivity(LinearLayout group,String label,LogosIcons.Icon icon,Class<?> destination){
        addMenuAction(group,label,icon,()->{
            prepareInternalNavigation();
            LogosMotion.start(this,new Intent(this,destination));
        });
    }
    private void addMenuAction(LinearLayout group,String label,Runnable action){
        addMenuAction(group,label,null,action);
    }
    private LinearLayout addMenuAction(LinearLayout group,String label,LogosIcons.Icon icon,Runnable action){
        if(group.getChildCount()>0){
            View separator=new View(this);separator.setBackgroundColor(AppleStyle.SEPARATOR);
            LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(1));
            line.leftMargin=dp(16);group.addView(separator,line);
        }
        LinearLayout item=row();item.setPadding(dp(16),0,dp(16),0);
        item.setContentDescription(label);item.setClickable(true);item.setFocusable(true);
        android.util.TypedValue value=new android.util.TypedValue();
        if(getTheme().resolveAttribute(android.R.attr.selectableItemBackground,value,true))
            item.setBackgroundResource(value.resourceId);
        TextView title=text(label,15,AppleStyle.INK,false);title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        if(icon!=null)LogosIcons.start(title,icon);
        item.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        item.addView(LogosIcons.image(this,LogosIcons.Icon.CHEVRON,AppleStyle.TERTIARY),
            new LinearLayout.LayoutParams(dp(24),dp(24)));
        group.addView(item,new LinearLayout.LayoutParams(-1,dp(50)));
        item.setOnClickListener(v->action.run());
        return item;
    }
    private void renderHomeLiveCard(LinearLayout parent){
        LinearLayout card=column();
        card.setPadding(dp(14),dp(12),dp(14),dp(5));
        card.setBackground(AppleStyle.rounded(this,AppleStyle.SURFACE,16));
        LinearLayout heading=row();
        TextView title=text("라이브 예배",19,AppleStyle.INK,true);
        heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView signal=text("상태 확인 중",12,AppleStyle.SECONDARY,true);
        signal.setPadding(dp(9),dp(5),dp(9),dp(5));
        signal.setBackground(bg(AppleStyle.CANVAS,20));
        heading.addView(signal);
        card.addView(heading);
        TextView description=text("",13,AppleStyle.SECONDARY,false);
        description.setVisibility(View.GONE);
        description.setPadding(0,dp(5),0,0);
        card.addView(description);
        HomeLivePreview preview=new HomeLivePreview(this);
        homeLivePreview=preview;
        preview.setVisibility(View.GONE);
        preview.setOnClickListener(v->{
            String url=homeLiveInfo==null?null:homeLiveInfo.url;
            if(url!=null)openLive(url,"");
        });
        card.addView(preview,verticalSpace(10,0));
        Button watch=AppleStyle.button(this,"라이브 화면 열기",false);
        AppleStyle.secondaryButton(watch);
        watch.setOnClickListener(v->choose("live"));
        card.addView(watch,verticalSpace(8,0));
        LinearLayout recordButtons=row();
        Button record=quick(recordButtons,"녹화",LogosIcons.Icon.RECORD,()->quickRecord(false));
        record.setContentDescription("라이브 녹화");
        record.setVisibility(View.GONE);
        Button audio=quick(recordButtons,"녹음",LogosIcons.Icon.MIC,()->quickRecord(true));
        audio.setContentDescription("라이브 녹음");
        audio.setVisibility(View.GONE);
        Button schedule=quick(recordButtons,"녹화 예약",LogosIcons.Icon.CALENDAR,()->
            LogosMotion.start(this,new Intent(this,RecordingScheduleActivity.class)));
        schedule.setContentDescription("녹화 예약");
        LinearLayout.LayoutParams recordButtonSpace=new LinearLayout.LayoutParams(-1,-2);
        recordButtonSpace.topMargin=dp(3);
        card.addView(recordButtons,recordButtonSpace);
        TextView recordStatus=text(RecordingService.activeNow?
            RecordingService.publicStatus():"",12,AppleStyle.SECONDARY,false);
        recordStatus.setVisibility(recordStatus.length()>0?View.VISIBLE:View.GONE);
        recordStatus.setPadding(0,dp(4),0,0);
        quickRecordStatus=recordStatus;
        card.addView(recordStatus);
        LinearLayout finish=row();
        finish.setVisibility(RecordingService.activeNow?View.VISIBLE:View.GONE);
        Button stop=AppleStyle.button(this,"중지·저장",true);
        stop.setOnClickListener(v->{
            if(RecordingDiscardActivity.request(this,RecordingService.captureToken(),false))stop.setEnabled(false);
        });
        finish.addView(stop,new LinearLayout.LayoutParams(0,-2,1));
        Button discard=AppleStyle.button(this,RecordingDiscardActivity.LABEL,false);
        AppleStyle.quietAction(discard,true);
        discard.setTextSize(13);
        discard.setPadding(dp(5),0,dp(5),0);
        discard.setOnClickListener(v->RecordingDiscardActivity.confirm(this,RecordingService.captureToken()));
        LinearLayout.LayoutParams discardSize=new LinearLayout.LayoutParams(0,-2,1);
        discardSize.setMarginStart(dp(8));
        finish.addView(discard,discardSize);
        quickRecordStop=stop;
        quickRecordDiscard=discard;
        quickRecordFinish=finish;
        card.addView(finish,verticalSpace(5,5));
        parent.addView(card,verticalSpace(0,10));
        homeLiveCheck=()->{
            if(!foreground||!"home".equals(current)||preview!=homeLivePreview||homeLiveChecking||isFinishing())return;
            homeLiveChecking=true;
            workers.execute(()->{
                LiveBroadcastApi.LiveInfo result=null;
                try{result=LiveBroadcastApi.current(this);}catch(Exception ignored){}
                LiveBroadcastApi.LiveInfo live=result;
                handler.post(()->{
                    if(preview!=homeLivePreview)return;
                    homeLiveChecking=false;
                    if(!foreground||!"home".equals(current)||isFinishing())return;
                    homeLiveInfo=live;
                    boolean open=live!=null&&live.open;
                    signal.setText(open?"방송 중":live==null?"상태 미확인":"방송 대기");
                    signal.setTextColor(open?AppleStyle.ACCENT:AppleStyle.SECONDARY);
                    signal.setBackground(bg(open?AppleStyle.SOFT_RED:AppleStyle.CANVAS,20));
                    description.setText(live==null?"방송 연결을 확인해 주세요.":"지금 진행 중인 예배 방송이 없어요.");
                    description.setVisibility(open?View.GONE:View.VISIBLE);
                    preview.setVisibility(open?View.VISIBLE:View.GONE);
                    watch.setVisibility(open?View.GONE:View.VISIBLE);
                    watch.setText("라이브 상태 확인");
                    record.setVisibility(open?View.VISIBLE:View.GONE);
                    audio.setVisibility(open?View.VISIBLE:View.GONE);
                    schedule.setText(open?"예약":"녹화 예약");
                    preview.post(()->{
                        if(preview!=homeLivePreview)return;
                        syncHomeLivePreview();
                        preview.retry();
                    });
                    handler.postDelayed(homeLiveCheck,AppSettings.pollMs(this));
                });
            });
        };
        resumeHomeLive();
    }
    private void resumeHomeLive(){
        if(!foreground||!"home".equals(current)||homeLiveCheck==null)return;
        handler.removeCallbacks(homeLiveCheck);
        handler.post(homeLiveCheck);
    }
    private void syncHomeLivePreview(){
        HomeLivePreview preview=homeLivePreview;
        if(preview==null)return;
        String stream=homeLiveInfo!=null&&homeLiveInfo.open?homeLiveInfo.url:null;
        boolean visible=stream!=null&&foreground&&"home".equals(current)&&!homeEditing&&!inMiniPip&&preview.isShown()&&
            preview.getGlobalVisibleRect(homeLiveVisibleArea)&&
            homeLiveVisibleArea.height()>=preview.getHeight()/2;
        preview.setStream(stream,visible);
    }
    private void pauseHomeLive(){
        handler.removeCallbacks(homeLiveAfterScroll);
        if(homeLiveCheck!=null)handler.removeCallbacks(homeLiveCheck);
        if(homeLivePreview!=null)homeLivePreview.setStream(null,false);
    }
    private void clearHomeLive(){
        pauseHomeLive();
        homeLivePreview=null;
        homeLiveInfo=null;
        homeLiveCheck=null;
        homeLiveChecking=false;
    }
    private void renderNowPlaying(){
        PlaybackSessionService playback=PlaybackSessionService.get();
        if(playback==null || !PlaybackSessionService.hasSession())return;
        LinearLayout playing=row();
        playing.setPadding(dp(13),dp(9),dp(11),dp(9));
        playing.setBackground(bg(AppleStyle.SOFT_RED,12));
        LinearLayout info=column();
        TextView label=text("현재 재생 중",12,AppleStyle.ACCENT,true);
        info.addView(label);
        TextView title=text(playback.getTitle(),14,AppleStyle.INK,true);
        title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);
        playing.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        Button reopen=button("열기");
        reopen.setTextSize(13);
        reopen.setOnClickListener(v->{
            PlaybackSessionService liveSession=PlaybackSessionService.get();
            String url=PlaybackSessionService.sessionUrl();
            if(url==null)return;
            if(liveSession!=null&&liveSession.isLive())openLive(url,"");
            else openStream(url);
        });
        playing.addView(reopen,new LinearLayout.LayoutParams(dp(62),dp(42)));
        android.widget.ImageButton playPause=LogosIcons.button(this,
            playback.isPlaying()?LogosIcons.Icon.PAUSE:LogosIcons.Icon.PLAY,
            playback.isPlaying()?"일시정지":"계속 재생");
        playPause.setOnClickListener(v->{
            PlaybackSessionService s=PlaybackSessionService.get();
            if(s!=null){if(s.isPlaying())s.userPause();else s.userResume();}
            if(s!=null){
                LogosIcons.show(playPause,s.isPlaying()?LogosIcons.Icon.PAUSE:LogosIcons.Icon.PLAY);
                playPause.setContentDescription(s.isPlaying()?"일시정지":"계속 재생");
            }
        });
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(dp(48),dp(48));
        pp.leftMargin=dp(6);playing.addView(playPause,pp);
        page.addView(playing,verticalSpace(0,11));
    }
    private LinearLayout createHomeSearchBar(){
        LinearLayout block=column();
        block.setContentDescription("홈 영상 검색");
        LinearLayout search=row();
        EditText field=videoSearchField("설교 제목 검색","");
        homeSearchField=field;
        LogosIcons.start(field,LogosIcons.Icon.SEARCH);
        search.addView(field,new LinearLayout.LayoutParams(0,dp(51),1));
        addVideoSearchSubmit(search,field);
        block.addView(search,new LinearLayout.LayoutParams(-1,-2));
        homeSearchHistory=addRecentSearches(block,field);
        syncSearchHistoryPanels();
        return block;
    }
    private void homeBulletinCard(LinearLayout church,String label){
        LinearLayout item=addMenuAction(church,label,LogosIcons.Icon.DOCUMENT,
            ()->openChurchGuide(ChurchGuideActivity.BULLETINS));
        TextView date=text("",13,AppleStyle.SECONDARY,false);
        date.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        date.setVisibility(View.GONE);
        Configuration config=getResources().getConfiguration();
        if(config.fontScale>=1.3f||config.screenWidthDp<360){
            TextView title=(TextView)item.getChildAt(0);
            item.removeView(title);
            LinearLayout copy=column();
            copy.addView(title,new LinearLayout.LayoutParams(-1,-2));
            date.setPaddingRelative(dp(26),0,dp(6),dp(5));
            copy.addView(date,new LinearLayout.LayoutParams(-1,-2));
            item.addView(copy,0,new LinearLayout.LayoutParams(0,-2,1));
            item.getLayoutParams().height=ViewGroup.LayoutParams.WRAP_CONTENT;
            item.setMinimumHeight(dp(50));
        }else{
            LinearLayout.LayoutParams position=new LinearLayout.LayoutParams(-2,-2);
            position.setMarginEnd(dp(8));
            item.addView(date,1,position);
        }
        final int job=generation;
        // ponytail: Refresh when Home is rendered; a missing date leaves the row usable.
        workers.execute(()->{
            try{
                ChurchGuideData.Entry latest=ChurchGuideData.bulletins(1).entries.get(0);
                String issueDate=ChurchGuideData.bulletinIssueDate(latest.title);
                if(issueDate.isEmpty())return;
                handler.post(()->{
                    if(job!=generation)return;
                    date.setText(issueDate);
                    date.setVisibility(View.VISIBLE);
                    item.setContentDescription(label+", "+issueDate);
                });
            }catch(java.io.IOException unavailable){
                android.util.Log.w("LogosboxChurch","Could not read the latest bulletin date",unavailable);
            }
        });
    }
    private void homeNewsCard(HomeTile tile,ChurchGuideData.Archive news){
        LinearLayout church=tile.body;
        LinearLayout preview=column();
        int count=AppSettings.prefs(this).getInt(HOME_NEWS_OPTION,3);
        int selected=1;
        String[] choices=new String[HOME_NEWS_COUNTS.length];
        for(int i=0;i<choices.length;i++){
            choices[i]=HOME_NEWS_COUNTS[i]==0?"숨김":HOME_NEWS_COUNTS[i]+"건";
            if(HOME_NEWS_COUNTS[i]==count)selected=i;
        }
        AppleStyle.Stepper stepper=new AppleStyle.Stepper(this,"홈 교우소식 개수",choices,selected,index->{
            int updated=HOME_NEWS_COUNTS[index];
            AppSettings.prefs(this).edit().putInt(HOME_NEWS_OPTION,updated).apply();
            showHomeNews(preview,news,updated);
        });
        LinearLayout countRow=row();
        countRow.setPadding(dp(14),0,dp(8),dp(4));
        countRow.addView(text("미리보기 개수",14,AppleStyle.SECONDARY,false),
            new LinearLayout.LayoutParams(0,-2,1));
        countRow.addView(stepper);
        tile.editor.addView(countRow,new LinearLayout.LayoutParams(-1,-2));
        homeNewsHeader(church,"교우소식",ChurchGuideActivity.NEWS);
        church.addView(preview,new LinearLayout.LayoutParams(-1,-2));
        showHomeNews(preview,news,HOME_NEWS_COUNTS[selected]);
    }

    private void homeNewsHeader(LinearLayout church,String label,String screen){
        TextView more=text("더 보기",13,AppleStyle.SECONDARY,false);
        more.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout header=addMenuAction(church,label,LogosIcons.Icon.NEWS,()->openChurchGuide(screen));
        LinearLayout.LayoutParams spacing=new LinearLayout.LayoutParams(-2,-2);
        spacing.setMarginEnd(dp(4));
        header.addView(more,1,spacing);
        header.setContentDescription(label+" 더 보기");
    }
    private void homeNewspaperCard(LinearLayout church){
        homeNewsHeader(church,"연세뉴스",ChurchGuideActivity.NEWSPAPER);
        LinearLayout list=column();
        church.addView(list,new LinearLayout.LayoutParams(-1,-2));
        loadHomeNewspaper(list);
    }

    private void loadHomeNewspaper(LinearLayout list){
        final TextView[] status=new TextView[1];
        loadingSkeleton(list,3,"최근 기사를 불러오는 중…");
        if(list.getChildAt(list.getChildCount()-1) instanceof TextView)
            status[0]=(TextView)list.getChildAt(list.getChildCount()-1);
        final int job=generation;
        workers.execute(()->{
            try{
                java.util.List<ChurchGuideData.Entry> articles=ChurchGuideData.recentNewspaper(3);
                TextView[] excerpts=new TextView[articles.size()];
                handler.post(()->{
                    if(isFinishing()||job!=generation)return;
                    if(articles.isEmpty()){
                        if(status[0]!=null)status[0].setText("아직 올라온 기사가 없어요.");
                        list.setMinimumHeight(0);
                        return;
                    }
                    list.removeAllViews();
                    list.setMinimumHeight(0);
                    for(int i=0;i<articles.size();i++){
                        ChurchGuideData.Entry entry=articles.get(i);
                        LinearLayout item=ChurchGuideActivity.addArticleRow(this,list,entry,()->{
                            prepareInternalNavigation();
                            ChurchGuideActivity.openOfficial(this,entry.url);
                        });
                        excerpts[i]=addHomeExcerpt(item,3);
                    }
                });
                for(int i=0;i<articles.size()&&job==generation;i++){
                    try{
                        String excerpt=ChurchGuideData.newspaperExcerpt(articles.get(i));
                        int index=i;
                        handler.post(()->{
                            if(job==generation&&excerpts[index]!=null)showHomeExcerpt(excerpts[index],excerpt);
                        });
                    }catch(java.io.IOException ignored){}
                }
            }catch(java.io.IOException unavailable){
                handler.post(()->{
                    if(isFinishing()||job!=generation)return;
                    if(status[0]!=null){
                        status[0].setText("기사를 불러오지 못했어요. 눌러서 다시 시도");
                        status[0].setMinimumHeight(dp(48));
                        status[0].setFocusable(true);
                        status[0].setOnClickListener(v->loadHomeNewspaper(list));
                    }
                });
            }
        });
    }

    private static final class HomeNewsSummary{
        final ChurchGuideData.NewsTopic topic;
        final String excerpt;
        HomeNewsSummary(ChurchGuideData.NewsTopic topic,String excerpt){
            this.topic=topic;
            this.excerpt=excerpt;
        }
    }

    private HomeNewsSummary homeNewsSummary(ChurchGuideData.Entry entry)throws java.io.IOException{
        HomeNewsSummary summary=homeNewsSummaries.get(entry.id);
        if(summary!=null)return summary;
        String body=ChurchGuideData.newsBody(entry.id);
        ChurchGuideData.NewsTopic topic=ChurchGuideData.newsTopic(entry.title,body);
        summary=new HomeNewsSummary(topic,ChurchGuideData.homeNewsExcerpt(entry.title,body,topic));
        homeNewsSummaries.put(entry.id,summary);
        return summary;
    }

    private TextView addHomeNewsPreview(LinearLayout list,ChurchGuideData.Entry entry){
        LinearLayout item=ChurchGuideActivity.addNewsRow(this,list,entry,()->{
            prepareInternalNavigation();
            ChurchGuideActivity.openOfficial(this,entry.url);
        });
        return addHomeExcerpt(item,2);
    }
    private TextView addHomeExcerpt(LinearLayout item,int maxLines){
        TextView excerpt=text("",14,AppleStyle.SECONDARY,false);
        excerpt.setMaxLines(maxLines);
        excerpt.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams spacing=new LinearLayout.LayoutParams(-1,-2);
        spacing.topMargin=dp(5);
        spacing.bottomMargin=dp(3);
        ChurchGuideActivity.insertBeforeDate(item,excerpt,spacing);
        excerpt.setVisibility(View.GONE);
        return excerpt;
    }

    private void showHomeExcerpt(TextView view,String excerpt){
        if(excerpt.isEmpty())return;
        view.setText(excerpt);
        view.setVisibility(View.VISIBLE);
    }

    private void loadHomeNewsTopics(ChurchGuideData.Archive archive,
        java.util.Map<ChurchGuideData.NewsTopic,LinearLayout> panels){
        final int job=generation;
        workers.execute(()->{
            java.util.Map<ChurchGuideData.NewsTopic,Integer> found=new java.util.EnumMap<>(ChurchGuideData.NewsTopic.class);
            boolean incomplete=false;
            int unfilled=panels.size();
            // ponytail: Load at most three recent source pages, with three previews per visible topic.
            // Keep each topic current without crawling the church's full archive.
            for(int pageIndex=0;pageIndex<3&&job==generation;pageIndex++){
                ChurchGuideData.EntryPage batch;
                try{
                    synchronized(archive){batch=archive.read(pageIndex,30);}
                }catch(java.io.IOException unavailable){
                    incomplete=true;
                    break;
                }
                for(ChurchGuideData.Entry entry:batch.entries){
                    if(job!=generation)return;
                    HomeNewsSummary summary;
                    try{
                        summary=homeNewsSummary(entry);
                    }catch(java.io.IOException unavailable){
                        incomplete=true;
                        continue;
                    }
                    LinearLayout panel=panels.get(summary.topic);
                    int count=found.containsKey(summary.topic)?found.get(summary.topic):0;
                    if(panel==null||count>=3)continue;
                    found.put(summary.topic,count+1);
                    handler.post(()->{
                        if(isFinishing()||job!=generation)return;
                        if(count==0)panel.removeAllViews();
                        showHomeExcerpt(addHomeNewsPreview(panel,entry),summary.excerpt);
                    });
                    if(count==2&&--unfilled==0)break;
                }
                if(unfilled==0||!batch.hasMore)break;
            }
            String message=incomplete?"일부 소식을 불러오지 못했어요.":"최근 소식에 이 주제의 글이 없어요.";
            handler.post(()->{
                if(isFinishing()||job!=generation)return;
                for(LinearLayout panel:panels.values()){
                    View first=panel.getChildAt(0);
                    if(first instanceof TextView)((TextView)first).setText(message);
                }
            });
        });
    }
    private void showHomeNews(LinearLayout preview,ChurchGuideData.Archive archive,int count){
        final int request=++homeNewsRequest;
        preview.removeAllViews();
        if(count==0)return;
        final int job=generation;
        final TextView[] status=new TextView[1];
        loadingSkeleton(preview,Math.min(3,Math.max(1,count)),"최근 교우소식을 불러오는 중…");
        if(preview.getChildAt(preview.getChildCount()-1) instanceof TextView)
            status[0]=(TextView)preview.getChildAt(preview.getChildCount()-1);
        workers.execute(()->{
            try{
                ChurchGuideData.EntryPage recent;
                synchronized(archive){
                    if(job!=generation||request!=homeNewsRequest)return;
                    recent=archive.read(0,count);
                }
                TextView[] excerpts=new TextView[recent.entries.size()];
                handler.post(()->{
                    if(isFinishing()||job!=generation||!preview.isAttachedToWindow())return;
                    if(status[0]==null||!status[0].isAttachedToWindow())return;
                    if(recent.entries.isEmpty()){
                        status[0].setText("아직 올라온 교우소식이 없어요.");
                        preview.setMinimumHeight(0);
                        return;
                    }
                    preview.removeAllViews();
                    preview.setMinimumHeight(0);
                    View separator=new View(this);
                    separator.setBackgroundColor(AppleStyle.SEPARATOR);
                    LinearLayout.LayoutParams inset=new LinearLayout.LayoutParams(-1,1);
                    inset.setMarginStart(dp(15));
                    preview.addView(separator,inset);
                    LinearLayout list=column();
                    preview.addView(list,new LinearLayout.LayoutParams(-1,-2));
                    for(int i=0;i<recent.entries.size();i++)
                        excerpts[i]=addHomeNewsPreview(list,recent.entries.get(i));
                });
                for(int i=0;i<excerpts.length&&job==generation&&request==homeNewsRequest;i++){
                    ChurchGuideData.Entry entry=recent.entries.get(i);
                    try{
                        String excerptText=homeNewsSummary(entry).excerpt;
                        if(excerptText.isEmpty())continue;
                        final int index=i;
                        handler.post(()->{
                            TextView excerpt=excerpts[index];
                            if(job!=generation||request!=homeNewsRequest||excerpt==null||!excerpt.isAttachedToWindow())return;
                            showHomeExcerpt(excerpt,excerptText);
                        });
                    }catch(java.io.IOException unavailable){
                        // The title and date still link to the published post.
                    }
                }
            }catch(java.io.IOException error){
                handler.post(()->{
                    if(status[0]!=null)status[0].setText("최근 교우소식을 불러오지 못했어요.");
                });
            }
        });
    }
    private Button quick(LinearLayout parent,String label,LogosIcons.Icon icon,Runnable action){
        Button b=AppleStyle.button(this,label,false);
        b.setTextSize(13);
        b.setMinimumHeight(dp(48));
        b.setPadding(dp(5),dp(5),dp(5),dp(5));
        AppleStyle.quietAction(b,false);
        LogosIcons.start(b,icon);
        b.setOnClickListener(v->action.run());
        parent.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        return b;
    }
    private void quickRecord(boolean audio){
        if(quickRecordChecking){
            Toast.makeText(this,"라이브 방송 상태를 확인하고 있어요",Toast.LENGTH_SHORT).show();return;
        }
        if(RecordingService.activeNow){
            Toast.makeText(this,"녹화·녹음 중이에요. 종료하려면 상단 알림창에서 중지·저장을 누르세요",Toast.LENGTH_LONG).show();return;
        }
        if(!AppSettings.enabled(this,audio?AppSettings.AUDIO_RECORD:AppSettings.VIDEO_RECORD)){
            Toast.makeText(this,"설정에서 "+(audio?"음성 녹음":"영상 녹화")+" 사용을 켜 주세요",Toast.LENGTH_LONG).show();return;
        }
        if(!AppSettings.wifiAllowed(this)){
            Toast.makeText(this,"Wi-Fi 전용 녹화 설정으로 녹화할 수 없어요",Toast.LENGTH_LONG).show();return;
        }
        quickRecordChecking=true;
        if(quickRecordStatus!=null){
            quickRecordStatus.setText((audio?"녹음":"녹화")+" 전 · 방송 상태 확인 중…");
            quickRecordStatus.setVisibility(View.VISIBLE);
            quickRecordStatus.setTextColor(AppleStyle.ACCENT);
        }
        workers.execute(()->{
            LiveBroadcastApi.LiveInfo live=null;
            String error=null;
            try{live=LiveBroadcastApi.current(MobileHomeActivity.this);}
            catch(Exception e){error=e.getMessage();}
            final LiveBroadcastApi.LiveInfo found=live;
            final String problem=error;
            handler.post(()->{
                quickRecordChecking=false;
                if(isFinishing()||isDestroyed())return;
                if(found==null||!found.open||found.url==null){
                    String reason=problem!=null?"방송에 연결하지 못했어요. 인터넷 연결을 확인해 주세요.":
                        (found==null?"라이브 상태를 확인하지 못했어요":found.message);
                    if(quickRecordStatus!=null){
                        quickRecordStatus.setText((audio?"녹음":"녹화")+" 시작 안 됨 · "+reason);
                        quickRecordStatus.setTextColor(AppleStyle.ACCENT);
                    }
                    new android.app.AlertDialog.Builder(this)
                        .setTitle(audio?"지금은 라이브 녹음을 시작할 수 없어요":"지금은 라이브 녹화를 시작할 수 없어요")
                        .setMessage(reason+"\n\n홈의 라이브 화면에서 방송이 진행되는지 확인해 주세요.")
                        .setPositiveButton("라이브 화면",(d,w)->choose("live"))
                        .setNegativeButton("닫기",null).show();
                    return;
                }
                if(RecordingService.activeNow){
                    Toast.makeText(this,"이미 녹화 중이에요",Toast.LENGTH_SHORT).show();return;
                }
                Intent record=new Intent(this,RecordingService.class);
                record.setAction(RecordingService.ACTION_START);
                record.putExtra(RecordingService.EXTRA_URL,found.url);
                record.putExtra(RecordingService.EXTRA_MODE,
                    audio?RecordingService.MODE_AUDIO:"video");
                if(ForegroundServiceStarts.launch(this,record)){
                    if(quickRecordStatus!=null)
                        quickRecordStatus.setText("녹화 연결 요청 완료 · 실제 시작 여부는 상단 알림창에서 확인하세요");
                    Toast.makeText(this,audio?"라이브 녹음 연결 중":"라이브 녹화 연결 중",Toast.LENGTH_SHORT).show();
                }else{
                    android.util.Log.e("LogosboxHome","Recording start denied");
                    if(quickRecordStatus!=null)quickRecordStatus.setText(
                        audio?"녹음을 시작하지 못했어요. 다시 시도해 주세요.":"녹화를 시작하지 못했어요. 다시 시도해 주세요.");
                    Toast.makeText(this,"시작하지 못했어요. 다시 시도해 주세요.",Toast.LENGTH_LONG).show();
                }
            });
        });
    }
    private void pageHeading(String main,String desc){
        pageHeading(page,main,desc);
    }
    private void pageHeading(LinearLayout parent,String main,String desc){
        pageHeading(parent,main,desc,false);
    }
    private void pageHeading(LinearLayout parent,String main,String desc,boolean liveGuide){
        TextView header=text(main,21,AppleStyle.INK,true);
        header.setPadding(0,dp(7),0,dp(7));
        parent.addView(header,verticalSpace(0,0));
        if(desc!=null&&!desc.isEmpty()){
            TextView note=text(desc,13,liveGuide?AppleStyle.GUIDE_ON_CANVAS:AppleStyle.SECONDARY,false);
            note.setPadding(0,0,0,dp(11));
            parent.addView(note,verticalSpace(0,3));
        }
    }
    private void error(String msg,Runnable retry){
        error(page,msg,retry);
    }
    private void error(LinearLayout parent,String msg,Runnable retry){
        TextView details=text(msg,14,AppleStyle.SECONDARY,false);
        details.setGravity(Gravity.CENTER);
        details.setPadding(dp(12),dp(30),dp(12),dp(16));
        parent.addView(details,verticalSpace(8,6));
        if(retry!=null){
            Button b=button("다시 시도");
            parent.addView(b,verticalSpace(2,8));
            b.setOnClickListener(v->retry.run());
        }
    }
    private void loading(String name){
        TextView p=text(name+" 불러오는 중…",14,AppleStyle.SECONDARY,false);
        p.setGravity(Gravity.CENTER);
        p.setPadding(0,dp(26),0,dp(24));
        page.addView(p,verticalSpace(4,8));
    }
    private void loadingSkeleton(LinearLayout parent,int rows,String message){
        parent.removeAllViews();
        parent.setMinimumHeight(dp(rows*52+18));
        for(int i=0;i<rows;i++){
            View line=new View(this);
            line.setBackground(bg(AppleStyle.SEPARATOR,7));
            LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(-1,dp(13));
            slot.topMargin=dp(i==0?0:10);
            parent.addView(line,slot);
        }
        TextView status=text(message,13,AppleStyle.SECONDARY,false);
        status.setPadding(dp(2),dp(12),dp(2),dp(8));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        parent.addView(status,new LinearLayout.LayoutParams(-1,-2));
    }
    private String encoded(String s){
        try{return URLEncoder.encode(s==null?"":s,"UTF-8");}
        catch(Exception ignored){return "";}
    }
    private static synchronized SermonCatalogSync obtainCatalog(File files,File cache,String account){
        try{
            byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(account.getBytes(StandardCharsets.UTF_8));
            StringBuilder name=new StringBuilder();
            for(byte b:digest){int n=b&255;name.append(Character.forDigit(n>>>4,16)).append(Character.forDigit(n&15,16));}
            File index=new File(new File(files,"sermon_catalog"),name+".bin");String key=index.getAbsolutePath();
            SermonCatalogSync sync=CATALOG_SESSIONS.get(key);
            if(sync==null){
                sync=new SermonCatalogSync(new SermonCatalog(index),new SermonSources(account,cache),System::currentTimeMillis);
                CATALOG_SESSIONS.put(key,sync);
            }
            return sync;
        }catch(Exception impossible){throw new IllegalStateException("예배 목록을 준비하지 못했습니다",impossible);}
    }
    private String getSavedUserId(){
        try{
            Class<?> p=Class.forName("yonsei_church.yonsei.tv.utils.PreferenceManager");
            Object prefs=p.getMethod("getInstance",Context.class).invoke(null,this);
            Object id=p.getMethod("getString",String.class,String.class).invoke(prefs,"userId","");
            return id instanceof String?(String)id:"";
        }catch(Exception ignored){return "";}
    }
    private String request(String endpoint)throws Exception {
        return request(endpoint,10000,15000);
    }
    private String request(String endpoint,int connectMs,int readMs)throws Exception {
        HttpURLConnection conn=ChurchHttp.openApiConnection(endpoint);
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(connectMs);conn.setReadTimeout(readMs);
        conn.setRequestProperty("User-Agent","YonseiChurchMobile/1.0 Android");
        conn.setRequestProperty("Accept","application/json");
        try{
            int status=conn.getResponseCode();
            if(status<200||status>=300)throw new Exception("서버 HTTP "+status);
            InputStream in=conn.getInputStream();
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buffer=new byte[8192];
            int n;
            while((n=in.read(buffer))!=-1){
                if(out.size()+n>3*1024*1024)throw new Exception("응답이 너무 큽니다");
                out.write(buffer,0,n);
            }
            in.close();
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }finally{conn.disconnect();}
    }
    private String requestYbs(String address)throws Exception {
        return requestYbs(address,10000,15000);
    }
    private String requestYbs(String address,int connectMs,int readMs)throws Exception {
        String currentUrl=address;
        for(int redirects=0;redirects<4;redirects++){
            if(!YbsCatalog.isOfficialUrl(currentUrl))throw new Exception("허용되지 않은 주소");
            HttpURLConnection conn=(HttpURLConnection)new URL(currentUrl).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(connectMs);conn.setReadTimeout(readMs);
            conn.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36");
            conn.setRequestProperty("Accept","text/html,application/xhtml+xml");
            try{
                int status=conn.getResponseCode();
                if(status>=300&&status<400){
                    String location=conn.getHeaderField("Location");
                    if(location==null)throw new Exception("페이지 주소가 없습니다");
                    currentUrl=new URL(new URL(currentUrl),location).toExternalForm();
                    continue;
                }
                if(status<200||status>=300)throw new Exception("서버 HTTP "+status);
                try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buffer=new byte[8192];int n;
                    while((n=in.read(buffer))!=-1){
                        if(out.size()+n>4*1024*1024)throw new Exception("응답이 너무 큽니다");
                        out.write(buffer,0,n);
                    }
                    return new String(out.toByteArray(),StandardCharsets.UTF_8);
                }
            }finally{conn.disconnect();}
        }
        throw new Exception("페이지 이동이 너무 많습니다");
    }
    private void async(String endpoint,String label,Consumer onData,Runnable onRetry){
        final int job=generation;
        loading(label);
        workers.execute(()->{
            try{
                final String data=request(endpoint);
                handler.post(()->{
                    if(isFinishing()||job!=generation)return;
                    page.removeAllViews();
                    try{onData.got(data);}
                    catch(Exception e){error("영상 목록을 열지 못했어요.",onRetry);}
                    LogosMotion.reveal(page);
                });
            }catch(Exception e){
                handler.post(()->{
                    if(isFinishing()||job!=generation)return;
                    page.removeAllViews();
                    error("영상 목록을 불러오지 못했어요. 인터넷 연결을 확인한 뒤 다시 시도해 주세요.",onRetry);
                    LogosMotion.reveal(page);
                });
            }
        });
    }
    private interface Consumer{void got(String value)throws Exception;}

    /** The live card, mini-player and bottom navigation remain mounted while
     * the network feed loads. Only the feed itself fades in after data arrives.
     */
    private void loadHome(){
        quickRecordStatus=null;
        quickRecordStop=null;
        quickRecordDiscard=null;
        quickRecordFinish=null;
        homeTiles.clear();
        homeNeedsReconnect=!hasNetwork();
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        if(homeSearchHistory!=null)homeSearchHistory.removeAllViews();
        ChurchGuideData.Archive archive=new ChurchGuideData.Archive(ChurchGuideData::news);
        java.util.Map<ChurchGuideData.NewsTopic,LinearLayout> topics=new java.util.EnumMap<>(ChurchGuideData.NewsTopic.class);
        for(HomeLayout.Card card:homeCards)buildHomeTile(card,archive,topics);
        arrangeHomeCards(null);
        if(!topics.isEmpty())loadHomeNewsTopics(archive,topics);
    }

    private HomeTile buildHomeTile(HomeLayout.Card card,ChurchGuideData.Archive archive,
        java.util.Map<ChurchGuideData.NewsTopic,LinearLayout> topics){
        HomeTile tile=new HomeTile(card);
        homeTiles.put(card,tile);
        switch(card){
            case LIVE: renderHomeLiveCard(tile.body); break;
            case VIDEOS: loadHomeVideoFeed(tile.body); break;
            case BULLETIN: homeBulletinCard(tile.body,card.title); break;
            case WORSHIP:
                addMenuAction(tile.body,card.title,LogosIcons.Icon.CALENDAR,()->openChurchGuide(ChurchGuideActivity.WORSHIP));
                break;
            case NEWSPAPER: homeNewspaperCard(tile.body); break;
            case NEWS: homeNewsCard(tile,archive); break;
            default:
                pageHeading(tile.body,card.title,null);
                LinearLayout panel=menuGroup(tile.body);
                TextView status=text("최근 소식을 확인하는 중…",13,AppleStyle.SECONDARY,false);
                status.setPadding(dp(15),dp(11),dp(15),dp(11));
                panel.addView(status);
                topics.put(card.topic,panel);
                break;
        }
        return tile;
    }

    private void arrangeHomeCards(View anchor){
        int oldTop=anchor==null?0:screenY(anchor);
        ScrollView positionedScroll=scroll;
        LinearLayout positionedPage=page;
        // ponytail: Reuse mounted previews so reordering never waits for a feed to reload.
        for(HomeTile tile:homeTiles.values()){
            if(tile.getParent() instanceof ViewGroup)((ViewGroup)tile.getParent()).removeView(tile);
        }
        page.removeAllViews();
        if(!homeEditing){
            if(homeSearchBar==null)homeSearchBar=createHomeSearchBar();
            if(homeSearchBar.getParent() instanceof ViewGroup)
                ((ViewGroup)homeSearchBar.getParent()).removeView(homeSearchBar);
            page.addView(homeSearchBar,verticalSpace(0,10));
            Button refresh=button("최신 정보 새로고침");
            refresh.setTextSize(13);
            AppleStyle.quietAction(refresh,false);
            refresh.setContentDescription("홈 카드와 목록 새로고침");
            refresh.setOnClickListener(v->refreshHomeContent());
            page.addView(refresh,verticalSpace(0,6));
        }else if(homeSearchHistory!=null)homeSearchHistory.removeAllViews();
        if(homeCards.isEmpty()){
            pageHeading("홈 카드가 없어요",homeEditing?"상단의 카드 추가에서 원하는 카드를 골라 주세요.":
                "화면을 3초 동안 꾹 눌러 카드를 추가할 수 있어요.");
            return;
        }
        LinearLayout guide=null;
        for(int index=0;index<homeCards.size();index++){
            HomeLayout.Card card=homeCards.get(index);
            HomeTile tile=homeTiles.get(card);
            tile.showControls(index);
            if(!homeEditing&&card.isChurchGuide()){
                if(guide==null){
                    if(index+1<homeCards.size()&&homeCards.get(index+1).isChurchGuide())
                        page.addView(text("교회 안내",21,AppleStyle.INK,true),verticalSpace(0,0));
                    guide=menuGroup();
                }else{
                    View separator=new View(this);
                    separator.setBackgroundColor(AppleStyle.SEPARATOR);
                    LinearLayout.LayoutParams inset=new LinearLayout.LayoutParams(-1,dp(1));
                    inset.setMarginStart(dp(16));
                    guide.addView(separator,inset);
                }
                guide.addView(tile,new LinearLayout.LayoutParams(-1,-2));
            }else{
                guide=null;
                page.addView(tile,verticalSpace(0,homeEditing?8:0));
            }
        }
        if(anchor!=null)positionedPage.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener(){
            @Override public boolean onPreDraw(){
                positionedPage.getViewTreeObserver().removeOnPreDrawListener(this);
                if(scroll==positionedScroll&&anchor.isAttachedToWindow()){
                    scroll.scrollBy(0,screenY(anchor)-oldTop);
                    if(draggedTile!=null)positionHomeDrag();
                }
                return true;
            }
        });
    }

    private void loadHomeVideoFeed(LinearLayout parent){
        pageHeading(parent,"최근 예배 · 찬양","최근 영상부터 편하게 이어서 볼 수 있어요");
        final LinearLayout feed=column();
        TextView loading=text("최근 영상 불러오는 중…",13,AppleStyle.SECONDARY,false);
        loading.setGravity(Gravity.CENTER);
        loading.setPadding(dp(5),dp(26),dp(5),dp(27));
        feed.addView(loading);
        parent.addView(feed,verticalSpace(0,4));
        final int job=generation;
        workers.execute(()->{
            try{
                final JSONArray sections=new JSONArray(
                    request("tv_home.php?mt="+encoded(userId)+"&pg=1&list_qty=50"));
                handler.post(()->{
                    if(isFinishing()||job!=generation||!"home".equals(current))return;
                    feed.removeAllViews();
                    contentTarget=feed;
                    try{
                        boolean foundWorship=false;
                        if(sections.length()==0){
                            TextView empty=text("아직 표시할 최신 영상이 없어요.",14,AppleStyle.SECONDARY,false);
                            empty.setPadding(dp(7),dp(20),dp(7),dp(20));
                            feed.addView(empty);
                        }
                        for(int i=0;i<sections.length();i++){
                            JSONObject section=sections.optJSONObject(i);
                            if(section==null)continue;
                            String key=section.optString("key","");
                            String title=section.optString("category","최근 영상");
                            JSONArray banners=section.optJSONArray("bannerimg");
                            if(i==0&&banners!=null&&banners.length()>0){
                                JSONObject banner=banners.optJSONObject(0);
                                if(banner!=null)showBanner(banner);
                            }
                            JSONArray groups=section.optJSONArray("items");
                            if(groups==null)continue;
                            JSONArray videos=flatten(groups);
                            if(videos.length()==0)continue;
                            if("B139".equals(key)||title.contains("예배"))foundWorship=true;
                            sectionHeader(title,()->{
                                String go=key.isEmpty()?keyForTitle(title):key;
                                if("B139".equals(go))choose("sermons");
                                else if("R000".equals(go))choose("replay");
                                else loadCategory(title,go,true);
                            });
                            for(int n=0;n<Math.min(5,videos.length());n++){
                                JSONObject item=videos.optJSONObject(n);
                                if(item!=null)addVideo(item,
                                    key.isEmpty()?keyForTitle(title):key,videos,n);
                            }
                        }
                        if(!foundWorship)addOfflineWorshipEntry();
                    }catch(Exception renderError){
                        android.util.Log.e("LogosboxMotion","Home feed render failed",renderError);
                        TextView note=text("영상 목록을 표시하지 못했어요.",13,AppleStyle.SECONDARY,false);
                        feed.addView(note);
                    }finally{
                        contentTarget=null;
                    }
                    // The persisted live card doesn't blink while video cards
                    // arrive: only the new feed gently eases into its space.
                    feed.setAlpha(0f);
                    feed.setTranslationY(dp(11));
                    feed.animate().alpha(1f).translationY(0)
                        .setDuration(265)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .start();
                });
            }catch(Exception error){
                handler.post(()->{
                    if(isFinishing()||job!=generation||!"home".equals(current))return;
                    feed.removeAllViews();
                    TextView note=text("영상 목록을 불러오지 못했어요. 연결을 확인해 주세요.",
                        13,AppleStyle.SECONDARY,false);
                    note.setPadding(dp(5),dp(14),dp(5),dp(6));
                    feed.addView(note);
                    Button retry=button("영상 목록 다시 불러오기");
                    retry.setOnClickListener(v->refreshHomeContent());
                    feed.addView(retry,verticalSpace(3,14));
                    contentTarget=feed;
                    try{addOfflineWorshipEntry();}finally{contentTarget=null;}
                });
            }
        });
    }

    private void addOfflineWorshipEntry(){
        sectionHeader("예배",()->choose("sermons"));
        TextView note=text("저장된 목록에서도 예배를 찾을 수 있어요.",13,AppleStyle.SECONDARY,false);
        note.setPadding(dp(4),dp(4),dp(4),dp(8));resultsParent().addView(note);
    }

    private String keyForTitle(String category){
        if(category.contains("찬양"))return "B140";
        if(category.contains("다시"))return "R000";
        return "B139";
    }
    private JSONArray flatten(JSONArray groups){
        JSONArray result=new JSONArray();
        for(int i=0;i<groups.length();i++){
            JSONObject group=groups.optJSONObject(i);
            if(group==null)continue;
            JSONArray arr=group.optJSONArray("videos");
            if(arr==null)continue;
            for(int j=0;j<arr.length();j++){
                JSONObject video=arr.optJSONObject(j);
                if(video!=null)result.put(video);
            }
        }
        return result;
    }
    private void showBanner(JSONObject banner){
        String image=banner.optString("thumbnail","");
        String url=banner.optString("url","");
        if(image.isEmpty()||url.isEmpty())return;
        LinearLayout panel=column();
        panel.setBackground(bg(AppleStyle.SURFACE,19));
        panel.setPadding(dp(10),dp(10),dp(10),dp(11));
        ImageView cover=new ImageView(this);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(bg(AppleStyle.CANVAS,13));
        panel.addView(cover,new LinearLayout.LayoutParams(-1,dp(170)));
        loadImage(cover,image,650);
        TextView desc=text("추천 영상 바로보기",14,AppleStyle.INK,true);
        LogosIcons.start(desc,LogosIcons.Icon.PLAY);
        desc.setPadding(dp(5),dp(10),0,0);
        panel.addView(desc);
        resultsParent().addView(panel,verticalSpace(5,15));
        panel.setOnClickListener(v->openStream(url));
    }
    private void sectionHeader(String title,Runnable more){
        LinearLayout bar=row();
        TextView t=text(title,18,AppleStyle.INK,true);
        bar.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        if(more!=null){
            Button b=button("더보기");
            LogosIcons.end(b,LogosIcons.Icon.CHEVRON);
            b.setOnClickListener(v->more.run());
            b.setMinHeight(dp(48));
            bar.addView(b,new LinearLayout.LayoutParams(-2,-2));
        }
        resultsParent().addView(bar,verticalSpace(13,7));
    }
    private void addVideo(JSONObject item,String key,JSONArray group,int index){
        addVideo(item,key,()->openVideo(item,key,group,index));
    }
    private void addVideo(final JSONObject item,String key,Runnable customAction){
        addVideo(item,key,customAction,null);
    }
    private void addVideo(final JSONObject item,String key,Runnable customAction,Runnable customDownload){
        addVideo(item,key,customAction,customDownload,null);
    }
    private void addVideo(final JSONObject item,String key,Runnable customAction,Runnable customDownload,Runnable customAudio){
        final String url=item.optString("url","");
        final String name=item.optString("title","영상");
        final String offlineDate=item.optString("offline_date",item.optString("date",""));
        final String content=item.optString("offline_id",""),alternate=item.optString("offline_alt","");
        if(url.isEmpty())return;
        LinearLayout card=row();
        boolean largerText=getResources().getConfiguration().fontScale>=1.35f;
        if(largerText||customAudio!=null)card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(9),dp(10),dp(9),dp(10));
        card.setBackground(bg(AppleStyle.SURFACE,16));
        card.setTag(new ResumeChipData(content,alternate,url,offlineDate,name));
        LinearLayout playTarget=row();
        if(largerText)playTarget.setOrientation(LinearLayout.VERTICAL);
        playTarget.setFocusable(true);playTarget.setContentDescription(name+" "+item.optString("date","")+" 재생");
        card.addView(playTarget,largerText||customAudio!=null?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
        ImageView photo=new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackground(bg(AppleStyle.CANVAS,10));
        photo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams imageSize=new LinearLayout.LayoutParams(dp(largerText?160:84),dp(largerText?90:56));
        playTarget.addView(photo,imageSize);
        loadImage(photo,item.optString("thumbnail",""),imageSize.width);
        LinearLayout info=column();
        info.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        playTarget.addView(info,largerText?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
        info.setPadding(largerText?0:dp(12),largerText?dp(8):0,0,0);
        TextView title=text(name,14,AppleStyle.INK,true);
        title.setMaxLines(3);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title,new LinearLayout.LayoutParams(-1,-2));
        TextView date=text(item.optString("date",""),13,AppleStyle.SECONDARY,false);
        date.setPadding(0,dp(8),0,0);
        info.addView(date,new LinearLayout.LayoutParams(-1,-2));
        String topicLabel=item.optString("topic_label","");
        if(!topicLabel.isEmpty()){
            playTarget.setContentDescription(name+" "+topicLabel+" "+item.optString("date","")+" 재생");
            TextView match=text(topicLabel,12,AppleStyle.SECONDARY,false);match.setPadding(0,dp(4),0,0);info.addView(match);
        }
        if(customDownload!=null||url.startsWith("https://")||url.startsWith("http://")){
            LinearLayout actions=card;
            if(customAudio!=null){
                actions=largerText?column():row();
                card.addView(actions,verticalSpace(8,0));
            }
            Button download=bindDownload(actions,name,offlineDate,url,content,alternate,false,customAudio!=null);
            if(customAudio==null){
                LinearLayout.LayoutParams size=(LinearLayout.LayoutParams)download.getLayoutParams();
                if(largerText)size.topMargin=dp(6);else size.leftMargin=dp(6);
            }
            download.setOnClickListener(v->playSavedOr(content,name,alternate,offlineDate,url,false,()->{
                if(customDownload!=null)customDownload.run();
                else startOfflineDownload(url,name,offlineDate,item.optString("thumbnail",""),content,alternate);
            }));
            if(customAudio!=null){
                Button audio=bindDownload(actions,name,offlineDate,url,content,alternate,true,true);
                LinearLayout.LayoutParams size=(LinearLayout.LayoutParams)audio.getLayoutParams();
                if(largerText)size.topMargin=dp(4);else size.leftMargin=dp(6);
                audio.setOnClickListener(v->playSavedOr(content,name,alternate,offlineDate,url,true,customAudio));
            }
        }
        resultsParent().addView(card,verticalSpace(2,8));
        playTarget.setOnClickListener(v->playSavedOr(content,name,alternate,offlineDate,url,false,()->
            confirmSermonResume(content,name,alternate,offlineDate,url,()->{
                if(customAction!=null)customAction.run();
            })));
        if(SermonPlaybackResume.read(this,SermonPlaybackResume.key(content,alternate,url,offlineDate))>0)
            attachResumeChip(info,new ResumeChipData(content,alternate,url,offlineDate,name),
                item.optString("thumbnail",""));
    }
    private void refreshResumeChips(){
        refreshResumeChipsIn(sermonItems);
        refreshResumeChipsIn(globalItems);
        if(contentTarget==null)refreshResumeChipsIn(page);
    }
    private void refreshResumeChipsIn(LinearLayout parent){
        if(parent==null)return;
        for(int i=0;i<parent.getChildCount();i++){
            View card=parent.getChildAt(i);
            if(!(card.getTag() instanceof ResumeChipData))continue;
            ResumeChipData meta=(ResumeChipData)card.getTag();
            if(SermonPlaybackResume.read(this,SermonPlaybackResume.key(meta.content,meta.alternate,meta.url,meta.date))<=0)
                continue;
            LinearLayout info=findVideoCardInfo(card);
            if(info==null||hasResumeChip(info))continue;
            attachResumeChip(info,meta,"");
        }
    }
    private LinearLayout findVideoCardInfo(View card){
        if(!(card instanceof LinearLayout))return null;
        LinearLayout row=(LinearLayout)card;
        if(row.getChildCount()==0)return null;
        View playTarget=row.getChildAt(0);
        if(!(playTarget instanceof LinearLayout))return null;
        LinearLayout target=(LinearLayout)playTarget;
        if(target.getChildCount()<2)return null;
        View info=target.getChildAt(1);
        return info instanceof LinearLayout?(LinearLayout)info:null;
    }
    private boolean hasResumeChip(LinearLayout info){
        for(int i=0;i<info.getChildCount();i++){
            View child=info.getChildAt(i);
            CharSequence label=child.getContentDescription();
            if(label!=null&&label.toString().contains("이어듣기"))return true;
        }
        return false;
    }
    private void attachResumeChip(LinearLayout info,ResumeChipData meta,String thumbnail){
        Button resumeChip=button("이어듣기");
        resumeChip.setTextSize(12);
        resumeChip.setContentDescription(meta.name+" 이어듣기");
        AppleStyle.quietAction(resumeChip,false);
        LogosIcons.start(resumeChip,LogosIcons.Icon.PLAY);
        LinearLayout chipRow=row();
        chipRow.setPadding(0,dp(6),0,0);
        chipRow.addView(resumeChip,new LinearLayout.LayoutParams(-2,-2));
        info.addView(chipRow);
        final String key=SermonPlaybackResume.key(meta.content,meta.alternate,meta.url,meta.date);
        resumeChip.setOnClickListener(v->openStream(meta.url,meta.name,meta.date,thumbnail,
            meta.content,meta.alternate,key));
    }
    private void confirmSermonResume(String content,String title,String alternate,String date,String url,Runnable play){
        String key=SermonPlaybackResume.key(content,alternate,url,date);
        if(SermonPlaybackResume.read(this,key)<=0){play.run();return;}
        new android.app.AlertDialog.Builder(this).setTitle(title)
            .setMessage("이전에 듣던 위치가 있어요.")
            .setNegativeButton("처음부터",(dialog,which)->{SermonPlaybackResume.clear(this,key);play.run();})
            .setPositiveButton("이어듣기",(dialog,which)->
                openStream(url,title,date,null,content,alternate,key))
            .show();
    }
    private Button bindDownload(LinearLayout parent,String name,String date,String url,String content,
                                String alternate,boolean audio,boolean split){
        String label=audio?"음성 받기":split?"영상 받기":"받기";
        Button action=button(label);action.setTextSize(12);
        LogosIcons.start(action,LogosIcons.Icon.DOWNLOAD);
        action.setContentDescription(name+" "+label);
        action.setMinWidth(0);action.setMinimumWidth(0);
        action.setMinimumHeight(dp(48));
        AppleStyle.quietAction(action,false);
        parent.addView(action,split&&parent.getOrientation()==LinearLayout.HORIZONTAL?
            new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-2,-2));
        downloadButtons.add(new DownloadBinding(action,name,date,url,content,alternate,audio));
        handler.removeCallbacks(refreshDownloadLabels);handler.postDelayed(refreshDownloadLabels,150);
        return action;
    }
    private void playSavedOr(String content,String title,String alternate,String date,String url,boolean audio,Runnable fallback){
        final int job=generation;
        savedLookup.execute(()->{
            OfflineStore.Item saved=OfflineStore.findSermon(this,content,title,alternate,date,url,audio);
            handler.post(()->{
                if(job!=generation||isFinishing())return;
                if(saved==null){fallback.run();return;}
                Intent intent=new Intent(this,RecordedMediaActivity.class);
                intent.putExtra(RecordedMediaActivity.EXTRA_MEDIA_URI,saved.uri().toString());
                intent.putExtra(RecordedMediaActivity.EXTRA_MIME,saved.mime);
                intent.putExtra(RecordedMediaActivity.EXTRA_FILENAME,saved.title);
                intent.putExtra(RecordedMediaActivity.EXTRA_FROM_HOME_LIBRARY,true);
                intent.setData(saved.uri());intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                prepareInternalNavigation();startActivity(intent);
            });
        });
    }
    private void startOfflineDownload(String url,String title,String date){
        startOfflineDownload(url,title,date,"");
    }
    private void startOfflineDownload(String url,String title,String date,String thumbnail){
        startOfflineDownload(url,title,date,thumbnail,"","");
    }
    private void startOfflineDownload(String url,String title,String date,String thumbnail,String content,String alternate){
        startOfflineDownload(url,title,date,thumbnail,content,alternate,false);
    }
    private void startOfflineDownload(String url,String title,String date,String thumbnail,String content,String alternate,boolean audio){
        Toast.makeText(this,OfflineDownloadService.request(this,url,title,date,thumbnail,content,alternate,audio),Toast.LENGTH_LONG).show();
        refreshDownloadButtons();
    }
    private void refreshDownloadButtons(){
        if(downloadButtons.isEmpty()||downloadRefreshPending)return;
        downloadRefreshPending=true;
        final int pageGeneration=generation;
        final java.util.List<DownloadBinding> bindings=new java.util.ArrayList<>(downloadButtons);
        workers.execute(()->{
            java.util.List<String> labels=new java.util.ArrayList<>();
            try{
                java.util.List<OfflineQueue.Job> jobs=OfflineJobs.list(this);
                java.util.List<OfflineStore.Item> saved=OfflineStore.list(this);
                for(DownloadBinding binding:bindings){
                    String label="받기";
                    for(OfflineStore.Item item:saved){
                        if(OfflineIdentity.matches(item.identity,item.title,item.date,binding.content,binding.title,
                            binding.alternate,binding.date,binding.url,binding.audio)){
                            label="저장본 재생";break;
                        }
                    }
                    if(!label.equals("저장본 재생"))for(OfflineQueue.Job job:jobs)if(
                        OfflineIdentity.matches(job.id,job.title,job.date,binding.content,binding.title,binding.alternate,binding.date,binding.url,binding.audio)){
                        label="downloading".equals(job.state)?"저장 중":
                            "waiting".equals(job.state)?"대기 중":"다시 시도";break;
                    }
                    labels.add(label);
                }
            }catch(Exception error){android.util.Log.w("LogosboxOffline","Cannot refresh download states",error);}
            handler.post(()->{
                downloadRefreshPending=false;
                if(pageGeneration!=generation||isFinishing())return;
                for(int i=0;i<Math.min(bindings.size(),labels.size());i++){
                    DownloadBinding binding=bindings.get(i);String label=labels.get(i);
                    String kind=("search".equals(current)||"ybs_search".equals(current))?(binding.audio?"음성 ":"영상 "):"";
                    binding.button.setText(kind+label);binding.button.setContentDescription(binding.title+" "+kind+label);
                    LogosIcons.start(binding.button,"저장본 재생".equals(label)?LogosIcons.Icon.PLAY:LogosIcons.Icon.DOWNLOAD);
                }
                if(downloadButtons.size()!=bindings.size())handler.post(refreshDownloadLabels);
            });
        });
    }
    private void loadCategory(String title,String key,boolean fromHome){
        // choose("worship"/"praise"/etc.) has already created the new page.
        // A second transition here would slide in an empty intermediate screen.
        boolean pageAlreadyPrepared=isBrowseMode(current)&&
            !"category".equals(current);
        if(fromHome)browseBack="home";
        else if(!isBrowseMode(current))browseBack="more";
        lastHomeBackAt=0L;
        generation++;
        current="category";
        currentKey=key;
        selectedCategoryTitle=title;
        currentPage=1;
        if(!pageAlreadyPrepared)transitionContent(true);
        rebuildTabs();
        fetchCategory(title,key,1,false);
    }
    private void fetchCategory(String title,String key,int number,boolean append){
        final int requestId=generation;
        if(!append){page.removeAllViews();loading(title);}
        final String endpoint="tv_list.php?mt="+encoded(userId)+"&pg="+number+"&key="+encoded(key);
        workers.execute(()->{
            try{
                final JSONArray items=new JSONArray(request(endpoint));
                handler.post(()->{
                    if(requestId!=generation||isFinishing())return;
                    if(!append){page.removeAllViews();pageHeading(title,"설교·찬양 영상 목록");addYbsSubcategoryButton(key);}
                    if(items.length()==0 && number==1){error("이 분류에는 영상이 없어요.",()->loadCategory(title,key,false));return;}
                    for(int i=0;i<items.length();i++){
                        JSONObject v=items.optJSONObject(i);if(v!=null)addVideo(v,key,items,i);
                    }
                    if(!append)LogosMotion.reveal(page);
                    if(items.length()>0){
                        final Button more=button("영상 더 불러오기");
                        page.addView(more,verticalSpace(9,14));
                        more.setOnClickListener(v->{
                            page.removeView(more);
                            fetchCategory(title,key,number+1,true);
                        });
                    }
                });
            }catch(Exception error){
                handler.post(()->{
                    if(requestId!=generation||isFinishing())return;
                    if(!append){page.removeAllViews();pageHeading(title,"영상 목록");addYbsSubcategoryButton(key);}
                    error("영상 목록을 불러오지 못했어요. 다시 시도해 주세요.",()->fetchCategory(title,key,number,append));
                });
            }
        });
    }
    private void addYbsSubcategoryButton(String key){
        YbsCatalog.Group group=YbsCatalog.group(key);
        if(group==null)return;
        Button details=button("YBSTV 세부 분류 보기");
        LogosIcons.end(details,LogosIcons.Icon.CHEVRON);
        page.addView(details,verticalSpace(0,12));
        details.setOnClickListener(v->showYbsGroup(group.key));
    }
    private void loadReplay(){
        async("tv_review.php?mt="+encoded(userId)+"&pg=1&list_qty=50","다시보기",
          value->{
              pageHeading("다시보기","놓친 방송과 예전 프로그램을 다시 볼 수 있어요");
              JSONArray arr=new JSONArray(value);
              int count=0;
              for(int i=0;i<arr.length();i++){
                  JSONObject group=arr.optJSONObject(i);
                  if(group==null)continue;
                  JSONArray videos=flatten(group.optJSONArray("items")==null?
                      new JSONArray():group.optJSONArray("items"));
                  for(int j=0;j<videos.length();j++){
                      JSONObject item=videos.optJSONObject(j);
                      if(item!=null){addVideo(item,"R000",videos,j);count++;}
                  }
              }
              if(count==0)error("다시보기 영상이 없어요.",this::loadReplay);
          },this::loadReplay);
    }

    private EditText videoSearchField(String hint,String value){
        EditText field=new EditText(this);
        field.setSingleLine(true);
        field.setTextColor(AppleStyle.INK);
        field.setHintTextColor(AppleStyle.SECONDARY);
        field.setTextSize(16);
        field.setHint(hint);field.setText(value);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        field.setPadding(dp(10),0,dp(10),0);
        field.setBackground(bg(AppleStyle.SURFACE,10));
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        field.setContentDescription(hint);
        return field;
    }
    private void addVideoSearchSubmit(LinearLayout box,EditText field){
        Button go=button("검색");
        go.setContentDescription("검색 실행");
        AppleStyle.secondaryButton(go);
        LinearLayout.LayoutParams goParams=new LinearLayout.LayoutParams(-2,-2);
        goParams.leftMargin=dp(7);
        box.addView(go,goParams);
        Runnable search=()->submitVideoSearch(field,field.getText().toString());
        go.setOnClickListener(v->search.run());
        field.setOnEditorActionListener((v,action,event)->{search.run();return true;});
    }
    private void renderSearch(){
        page.setFocusableInTouchMode(true);
        if(globalQuery.isEmpty())page.requestFocus();
        pageHeading("영상 검색","로고스박스와 YBSTV 영상을 함께 찾아요");
        LinearLayout searchColumn=column();
        LinearLayout box=row();
        EditText field=videoSearchField("검색어 입력",globalQuery);
        box.addView(field,new LinearLayout.LayoutParams(0,dp(51),1));
        if(!globalQuery.isEmpty()){
            Button reset=button("");AppleStyle.quietAction(reset,false);
            LogosIcons.start(reset,LogosIcons.Icon.CLOSE);reset.setContentDescription("검색어 지우기");
            reset.setPadding(dp(16),0,0,0);reset.setMinWidth(0);reset.setMinimumWidth(0);
            box.addView(reset,new LinearLayout.LayoutParams(dp(48),dp(51)));
            reset.setOnClickListener(v->resetVideoSearch());
        }
        addVideoSearchSubmit(box,field);
        searchColumn.addView(box,new LinearLayout.LayoutParams(-1,-2));
        searchRecentField=field;
        searchRecentPanel=addRecentSearches(searchColumn,field);
        page.addView(searchColumn,verticalSpace(4,8));
        syncSearchHistoryPanels();
        handler.post(this::syncSearchHistoryPanels);
        LinearLayout filters=row();
        AppleStyle.segmentBar(filters);
        page.addView(filters,verticalSpace(0,8));
        for(String key:new String[]{"","B139","B140","B141"}){
            String name=key.isEmpty()?"전체":categoryTitle(key);
            Button filter=AppleStyle.segment(filters,name,key.equals(globalGroup));
            filter.setContentDescription(name+" 영상 필터");
            filter.setOnClickListener(v->{
                String query=VideoSearch.clean(field.getText().toString());
                if(key.equals(globalGroup)&&query.equals(globalQuery))return;
                globalGroup=key;
                ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(),0);
                if(!query.isEmpty()){searchResults(query);return;}
                resetVideoSearch();
            });
        }
        handler.removeCallbacks(searchTrendsPoll);
        trendsList=null;trendsField=null;
        if(globalQuery.isEmpty()&&!SearchTrends.endpoint(this).isEmpty())renderSearchTrends(field);
    }
    private void resetVideoSearch(){
        generation++;
        if(globalFeed!=null){globalFeed.close();globalFeed=null;}
        globalQuery="";globalResults.clear();shareSearch=false;
        downloadButtons.clear();page.removeAllViews();renderSearch();
    }
    private java.util.List<String> recentSearches(){
        java.util.List<String> entries=new java.util.ArrayList<>();
        try{
            JSONArray stored=new JSONArray(AppSettings.prefs(this).getString(VIDEO_SEARCH_HISTORY,"[]"));
            for(int i=0;i<stored.length();i++)entries.add(stored.getString(i));
        }catch(org.json.JSONException ignored){}
        return entries;
    }
    private void saveRecentSearches(java.util.List<String> entries){
        AppSettings.prefs(this).edit().putString(VIDEO_SEARCH_HISTORY,new JSONArray(entries).toString()).apply();
    }
    private void submitVideoSearch(EditText field,String input){
        submitVideoSearch(field,input,true);
    }
    private void submitVideoSearch(EditText field,String input,boolean countForTrends){
        String query=VideoSearch.clean(input);
        boolean fromHome="home".equals(current);
        if(query.isEmpty()&&!fromHome){Toast.makeText(this,"검색어를 입력해 주세요",Toast.LENGTH_SHORT).show();return;}
        if(!query.isEmpty()){
            java.util.List<String> entries=recentSearches();
            VideoSearch.remember(entries,query);saveRecentSearches(entries);
        }
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(),0);
        if(fromHome){
            field.clearFocus();
            globalGroup="B139";globalQuery=query;
            choose("search");
        }else searchResults(query);
        shareSearch=!query.isEmpty()&&countForTrends&&!SearchTrends.endpoint(this).isEmpty();
        SearchTrends.participating(this);
    }
    private void renderSearchTrends(EditText field){
        LinearLayout group=menuGroup(page);
        TextView heading=text("실시간 검색 순위",16,AppleStyle.INK,true);
        heading.setPadding(dp(14),dp(12),dp(14),0);group.addView(heading);
        TextView period=text("최근 24시간",12,AppleStyle.SECONDARY,false);
        period.setPadding(dp(14),dp(4),dp(14),dp(4));group.addView(period);
        trendsField=field;
        trendsList=column();group.addView(trendsList,new LinearLayout.LayoutParams(-1,-2));
        showTrendsMessage(trendsList,"순위를 불러오는 중이에요");
        SearchTrends.participating(this);
        handler.post(searchTrendsPoll);
    }
    private void showTrendsMessage(LinearLayout list,String message){
        TextView status=text(message,13,AppleStyle.SECONDARY,false);
        status.setPadding(dp(14),dp(8),dp(14),dp(8));list.addView(status);
    }
    private void refreshSearchTrends(){
        if(!foreground||!"search".equals(current)||trendsList==null)return;
        final LinearLayout list=trendsList;
        final EditText field=trendsField;
        final String endpoint=SearchTrends.endpoint(this);
        workers.execute(()->{
            java.util.List<String> values=null;
            try{values=SearchTrends.read(endpoint);}catch(Exception ignored){}
            final java.util.List<String> terms=values;
            handler.post(()->{
                if(!foreground||!"search".equals(current)||list!=trendsList||isFinishing())return;
                list.removeAllViews();
                if(terms==null)showTrendsMessage(list,"지금 순위를 불러오지 못했어요");
                else if(terms.isEmpty())showTrendsMessage(list,"아직 집계된 검색어가 없어요");
                else for(int i=0;i<terms.size();i++){
                    String term=terms.get(i);
                    Button action=button((i+1)+"   "+term);AppleStyle.quietAction(action,false);
                    action.setTextSize(14);action.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                    action.setContentDescription((i+1)+"위 "+term+" 검색");
                    list.addView(action,new LinearLayout.LayoutParams(-1,dp(48)));
                    action.setOnClickListener(v->submitVideoSearch(field,term,false));
                }
                handler.removeCallbacks(searchTrendsPoll);
                handler.postDelayed(searchTrendsPoll,60000);
            });
        });
    }
    private LinearLayout addRecentSearches(LinearLayout parent,EditText field){
        LinearLayout panel=column();
        panel.setVisibility(View.GONE);
        parent.addView(panel,new LinearLayout.LayoutParams(-1,-2));
        field.setOnFocusChangeListener((view,focused)->{
            if(focused){
                InputMethodManager keyboard=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
                if(keyboard!=null)keyboard.showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);
            }
            handler.post(this::syncSearchHistoryPanels);
        });
        field.setOnTouchListener((view,event)->{
            if(event.getAction()==MotionEvent.ACTION_UP){
                field.requestFocus();
                handler.post(this::syncSearchHistoryPanels);
            }
            return false;
        });
        return panel;
    }
    private void renderRecentSearches(LinearLayout panel,EditText field){
        panel.removeAllViews();
        java.util.List<String> entries=recentSearches();
        if(entries.isEmpty()){
            hideSearchHistoryPanel(panel);
            return;
        }
        LinearLayout group=menuGroup(panel);
        LinearLayout header=row();group.addView(header,new LinearLayout.LayoutParams(-1,-2));
        TextView title=text("최근 검색",14,AppleStyle.INK,true);
        title.setPaddingRelative(dp(12),0,0,0);
        if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button clear=button("전체 삭제");AppleStyle.quietAction(clear,false);clear.setTextSize(13);
        header.addView(clear,new LinearLayout.LayoutParams(-2,dp(48)));
        clear.setOnClickListener(v->new android.app.AlertDialog.Builder(this).setTitle("최근 검색을 모두 삭제할까요?")
            .setNegativeButton("취소",null).setPositiveButton("삭제",(dialog,which)->{
                saveRecentSearches(java.util.Collections.emptyList());renderRecentSearches(panel,field);
            }).show());
        for(String query:entries){
            LinearLayout line=row();group.addView(line,new LinearLayout.LayoutParams(-1,-2));
            Button reuse=button(query);AppleStyle.quietAction(reuse,false);reuse.setTextSize(14);
            reuse.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);reuse.setSingleLine(true);reuse.setEllipsize(TextUtils.TruncateAt.END);
            LogosIcons.start(reuse,LogosIcons.Icon.CLOCK);
            line.addView(reuse,new LinearLayout.LayoutParams(0,dp(48),1));
            reuse.setOnClickListener(v->{
                field.setText(query);
                submitVideoSearch(field,query);
            });
            Button remove=button("");AppleStyle.quietAction(remove,false);
            LogosIcons.start(remove,LogosIcons.Icon.CLOSE);remove.setContentDescription(query+" 검색 기록 삭제");
            remove.setPadding(dp(16),0,0,0);remove.setMinWidth(0);remove.setMinimumWidth(0);
            line.addView(remove,new LinearLayout.LayoutParams(dp(48),dp(48)));
            remove.setOnClickListener(v->{
                java.util.List<String> saved=recentSearches();
                VideoSearch.remove(saved,query);saveRecentSearches(saved);
                renderRecentSearches(panel,field);
            });
        }
    }
    private void searchResults(String q){
        generation++;
        if(globalFeed!=null)globalFeed.close();
        globalQuery=q;globalResults.clear();globalLoading=false;globalMore=true;shareSearch=false;
        downloadButtons.clear();page.removeAllViews();renderSearch();
        globalStatus=text("로고스박스와 YBSTV에서 검색하고 있어요…",13,AppleStyle.SECONDARY,false);
        globalStatus.setContentDescription("검색 진행 상태");
        globalStatus.setPadding(dp(3),dp(5),dp(3),dp(8));page.addView(globalStatus);
        globalItems=column();page.addView(globalItems,verticalSpace(0,4));
        globalNext=button("결과 더 보기");
        globalNext.setContentDescription("검색 결과 더 보기");
        globalNext.setVisibility(View.GONE);
        globalNext.setOnClickListener(v->loadMoreGlobalSearch(true));page.addView(globalNext,verticalSpace(6,14));
        handler.post(this::syncSearchHistoryPanels);
        final YbsCatalog.Group group=YbsCatalog.group(globalGroup);
        final String folded=VideoSearch.fold(q);
        final String anchor=VideoSearch.anchor(q);
        MergedSermons.Filter titleMatches=entry->VideoSearch.fold(entry.title).contains(folded);
        java.util.List<MergedSermons.Source> sources=new java.util.ArrayList<>();
        MergedSermons.Source logos=number->searchLogos(q,group,number);
        // Category endpoints return the full category even when a query is supplied.
        sources.add(group==null?logos:MergedSermons.filtered(logos,titleMatches));
        sources.add(number->searchYbs(q,number));
        if(!anchor.isEmpty()){
            if(group==null)sources.add(MergedSermons.filtered(number->searchLogos(anchor,null,number),titleMatches));
            sources.add(MergedSermons.filtered(number->searchYbs(anchor,number),titleMatches));
        }
        MergedSermons.Filter category=group==null?null:entry->entry.source==MergedSermons.LOGOS||
            group.sections.contains(YbsCatalog.sectionForUrl(entry.detailUrl));
        globalFeed=new MergedSermons(sources,0,category,group!=null||!anchor.isEmpty());
        loadMoreGlobalSearch(false);
    }
    private java.util.List<MergedSermons.Entry> searchLogos(String query,YbsCatalog.Group group,int number)throws Exception{
        JSONArray data=new JSONArray(request("tv_list.php?mt="+encoded(userId)+"&pg="+number+
            "&key="+(group==null?"S000":group.key)+"&sw="+encoded(query)+"&list_qty="+(group==null?50:100)));
        java.util.List<MergedSermons.Entry> result=new java.util.ArrayList<>();
        for(int i=0;i<data.length();i++){
            JSONObject item=data.optJSONObject(i);if(item==null)continue;
            String url=item.optString("url",""),title=item.optString("title","");
            if(!url.isEmpty()&&!title.isEmpty())result.add(new MergedSermons.Entry(item.optString("seq",""),title,
                item.optString("date",""),item.optString("thumbnail",""),url,"",MergedSermons.LOGOS));
        }
        return result;
    }
    private java.util.List<MergedSermons.Entry> searchYbs(String query,int number)throws Exception{
        String html=requestYbs(YbsCatalog.searchUrl(query,number),5000,8000);
        java.util.List<MergedSermons.Entry> result=new java.util.ArrayList<>();
        for(YbsCatalog.Video item:YbsCatalog.parseList(html,null)){
            YbsCatalog.Section section=YbsCatalog.sectionForUrl(item.pageUrl);
            result.add(new MergedSermons.Entry(YbsCatalog.sequence(item.pageUrl),item.title,item.date,item.thumbnail,
                "",item.pageUrl,MergedSermons.YBS,section==null?"":section.title));
        }
        return result;
    }
    private void maybeExpandGlobalSearch(ScrollView target){
        if(target!=scroll||!"search".equals(current)||globalLoading||!globalMore||globalItems==null)return;
        View content=target.getChildAt(0);
        if(content!=null&&target.getHeight()>0&&target.getScrollY()+target.getHeight()>=content.getBottom()-dp(180))
            loadMoreGlobalSearch(false);
    }
    private void loadMoreGlobalSearch(boolean retry){
        if(globalLoading||!globalMore||globalFeed==null||!"search".equals(current))return;
        globalLoading=true;globalNext.setEnabled(false);
        final int job=generation;final MergedSermons feed=globalFeed;
        workers.execute(()->{
            MergedSermons.Batch found=null;
            try{found=feed.next(20,null,()->job!=generation||isFinishing(),retry);}
            catch(Exception error){android.util.Log.w("LogosboxSearch","Cannot search videos",error);}
            final MergedSermons.Batch batch=found;
            handler.post(()->{
                if(job!=generation||feed!=globalFeed||isFinishing()||!"search".equals(current))return;
                globalLoading=false;globalNext.setEnabled(true);
                if(batch==null){globalStatus.setText("검색하지 못했어요. 다시 시도해 주세요.");
                    globalNext.setText("다시 시도");globalNext.setVisibility(View.VISIBLE);return;}
                contentTarget=globalItems;
                try{for(MergedSermons.Entry entry:batch.entries){
                    if(shareSearch){
                        String term=SearchTrends.publicTerm(entry.title,globalQuery);
                        if(!term.isEmpty()){
                            shareSearch=false;
                            final String endpoint=SearchTrends.endpoint(this);
                            workers.execute(()->{
                                try{SearchTrends.vote(this,endpoint,term);}catch(Exception ignored){}
                            });
                        }
                    }
                    View previous=globalResults.get(entry.identity());
                    int count=globalItems.getChildCount();
                    addMergedSermon(entry);
                    if(count==globalItems.getChildCount())continue;
                    View card=globalItems.getChildAt(count);
                    if(previous!=null){
                        int position=globalItems.indexOfChild(previous);
                        removeDownloadBindings(previous);globalItems.removeView(previous);
                        globalItems.removeView(card);globalItems.addView(card,position);
                    }
                    globalResults.put(entry.identity(),card);
                }}
                finally{contentTarget=null;}
                globalMore=batch.more;
                String label=globalGroup.isEmpty()?"전체":categoryTitle(globalGroup);
                String status=label+" · "+globalResults.size()+"개";
                if(globalResults.isEmpty()&&!batch.more)status+=" · 검색 결과가 없어요";
                if(batch.failures>0)status+="\n일부 검색을 불러오지 못했어요. 다시 시도할 수 있어요.";
                else if(batch.initialPending)status+="\n다른 검색 결과도 확인하고 있어요.";
                globalStatus.setText(status);
                globalNext.setVisibility(batch.more?View.VISIBLE:View.GONE);
                globalNext.setText(batch.failures>0?"검색 계속하기 · 다시 시도":globalResults.isEmpty()?"계속 찾아보기":"결과 더 보기");
                if(batch.more&&batch.autoMore&&(batch.initialPending||batch.pagesChecked==0))
                    handler.postDelayed(()->{if(job==generation)loadMoreGlobalSearch(false);},250);
                else if(batch.more&&batch.autoMore&&!globalResults.isEmpty()&&!batch.entries.isEmpty()){
                    final ScrollView target=scroll;target.post(()->maybeExpandGlobalSearch(target));
                }
            });
        });
    }

    static final String CTS_LIVE_URL="https://video.cdn.cts.tv/index.m3u8";
    static final String CTS_LIVE_TITLE="CTS 기독교TV";
    private LinearLayout churchLive;

    private void renderLiveWelcome(){
        lastLiveState="";
        page.removeAllViews();
        churchLive=column();
        page.addView(churchLive,new LinearLayout.LayoutParams(-1,-2));
        pageHeading(churchLive,"라이브 생방송","방송 일정에 따라 서버가 영상을 열면 재생할 수 있어요",true);
        TextView tip=text("라이브 방송 상태를 확인하고 있어요.\n"+
            "자동 대기가 켜져 있으면 방송이 시작될 때 이 화면에서 바로 입장해요.",15,AppleStyle.INK,false);
        tip.setPadding(dp(16),dp(16),dp(16),dp(16));
        tip.setBackground(bg(AppleStyle.SURFACE,16));
        churchLive.addView(tip,verticalSpace(3,12));
        Button refresh=button("지금 방송 확인");
        churchLive.addView(refresh,verticalSpace(0,8));
        refresh.setOnClickListener(v->fetchLive());
        LinearLayout cts=menuGroup(page);
        addMenuAction(cts,CTS_LIVE_TITLE,LogosIcons.Icon.PLAY,()->openLive(CTS_LIVE_URL,""));
        TextView schedule=text("힐웨이즈 워십 · 화 21:00 본방 · 토 22:40 재방",13,AppleStyle.SECONDARY,false);
        schedule.setPadding(dp(14),0,dp(14),dp(12));
        cts.addView(schedule,new LinearLayout.LayoutParams(-1,-2));
        fetchLive();
    }
    private void fetchLive(){
        if(!"live".equals(current)||liveOpened||liveFetching)return;
        liveFetching=true;
        final int job=generation;
        workers.execute(()->{
            String data=null;String message=null;
            try{data=request("liveurl.php?userid="+encoded(userId));}
            catch(Exception error){message=error.getMessage();}
            final String raw=data,why=message;
            handler.post(()->{
                if(isFinishing()||job!=generation||!"live".equals(current))return;
                liveFetching=false;
                if(raw==null){
                    String failure="ERROR:"+why;
                    if(!failure.equals(lastLiveState)){
                        lastLiveState=failure;
                        churchLive.removeAllViews();
                        pageHeading(churchLive,"라이브 연결 상태","방송 상태를 확인할 수 없어요");
                        error(churchLive,"인터넷 연결을 확인한 뒤 다시 시도해 주세요.",()->renderLiveWelcome());
                    }
                }else{
                    try{handleLive(new JSONObject(raw));}
                    catch(Exception error){
                        lastLiveState="";
                        churchLive.removeAllViews();
                        error(churchLive,"방송 정보를 읽지 못했어요. 다시 시도해 주세요.",this::fetchLive);
                    }
                }
                handler.removeCallbacks(liveTimer);
                if(foreground && !"off".equals(AppSettings.get(this,AppSettings.LIVE_AUTO_RECORD,"off"))
                      && !liveOpened){
                    // Automatic recording only begins after stream is available.
                }
                if(foreground&&!"live".equals(current)==false&&!liveOpened
                        &&AppSettings.enabled(this,AppSettings.LIVE_WAIT)){
                    handler.postDelayed(liveTimer,AppSettings.pollMs(this));
                }
            });
        });
    }
    private void handleLive(JSONObject live){
        String flag=live.optString("liveflag","");
        String stream=live.optString("url","");
        String notice=live.optString("livebr","");
        boolean open="Y".equals(flag)&&(stream.startsWith("http://")||stream.startsWith("https://"));
        LiveBroadcastApi.publishWatchCheck(this,flag,open);
        String signature=flag+"|"+stream+"|"+notice;
        // Scheduled 20-second live checks must not redraw an unchanged
        // screen and restart its appearance animation on every poll.
        if(signature.equals(lastLiveState))return;
        lastLiveState=signature;
        churchLive.removeAllViews();
        if(open){
            pageHeading(churchLive,"방송 중",null);
            Button ready=AppleStyle.button(this,"라이브 시청",true);
            LogosIcons.start(ready,LogosIcons.Icon.PLAY);
            churchLive.addView(ready,verticalSpace(8,10));
            ready.setOnClickListener(v->openLive(stream,live.optString("finishTime","")));
            if(AppSettings.enabled(this,AppSettings.LIVE_WAIT)&&foreground&&!liveOpened&&
                    !PlaybackSessionService.hasSession()){
                liveOpened=true;
                openLive(stream,live.optString("finishTime",""));
            }
        }else{
            pageHeading(churchLive,"지금은 방송 중이 아니에요",null);
            Button recent=AppleStyle.button(this,"지난 예배 보기",true);
            recent.setOnClickListener(v->choose("sermons"));
            churchLive.addView(recent,verticalSpace(3,8));
            LinearLayout schedule=menuGroup(churchLive);
            addMenuAction(schedule,"생방송 일정",LogosIcons.Icon.PLAY,()->{
                prepareInternalNavigation();
                ChurchGuideActivity.openOfficial(this,"https://www.yonsei.or.kr/mc/include/live_schedule.html");
            });
            addMenuAction(schedule,"교회 예배 시간",LogosIcons.Icon.CALENDAR,()->openChurchGuide(ChurchGuideActivity.WORSHIP));
            if(!notice.trim().isEmpty()){
                addMenuAction(schedule,"방송 서버 안내",LogosIcons.Icon.CLOCK,()->
                    new android.app.AlertDialog.Builder(this).setTitle("방송 서버 안내")
                    .setMessage(notice).setPositiveButton("닫기",null).show());
            }
            if(AppSettings.enabled(this,AppSettings.LIVE_WAIT)){
                TextView poll=text("이 화면을 열어 두면 방송이 시작될 때 자동으로 입장해요",12,AppleStyle.GUIDE_ON_CANVAS,false);
                churchLive.addView(poll,verticalSpace(2,6));
            }else{
                Button again=button("방송 다시 확인");
                churchLive.addView(again,verticalSpace(3,8));
                again.setOnClickListener(v->fetchLive());
            }
        }
    }

    private String playbackActivityName(){
        if("tv".equals(AppSettings.get(this,AppSettings.PLAYBACK_ENGINE,"mobile")))
            return "yonsei_church.yonsei.tv.view.playback.activity.PlaybackActivity";
        return "com.church.recordmod.MobilePlayerActivity";
    }

    private void openLive(String url,String time){
        try{
            Intent intent=new Intent(this,Class.forName(playbackActivityName()));
            intent.putExtra("liveUrl",url);
            intent.putExtra("liveTime",time);
            // Mobile player now lives in the same Android task as Home:
            // no NEW_TASK jump, and system Back can reveal the catalog.
            LogosMotion.start(this,intent);
            // Changing to the legacy TV player is a user-selected engine
            // switch, not lifecycle navigation. Avoid two audio sources.
            if("tv".equals(AppSettings.get(this,AppSettings.PLAYBACK_ENGINE,"mobile")))
                PlaybackSessionService.command(this,PlaybackSessionService.ACTION_STOP);
        }catch(Exception e){
            android.util.Log.e("LogosboxHome","Live player did not open",e);
            Toast.makeText(this,"방송을 열지 못했어요. 다시 시도해 주세요.",Toast.LENGTH_LONG).show();
        }
    }
    private void openStream(String url){openStream(url,null,null);}
    private void openStream(String url,String title){openStream(url,title,null);}
    private void openStream(String url,String title,String date){
        openStream(url,title,date,null,null,null);
    }
    private void openStream(String url,String title,String date,String thumbnail,String identity,String alternate){
        openStream(url,title,date,thumbnail,identity,alternate,
            SermonPlaybackResume.key(identity,alternate,url,date));
    }
    private void openStream(String url,String title,String date,String thumbnail,String identity,String alternate,
                            String resumeKey){
        try{
            Intent intent=new Intent(this,Class.forName(playbackActivityName()));
            intent.putExtra("bannerUrl",url);
            if(title!=null&&!title.isEmpty())intent.putExtra("session_title",title);
            if(date!=null&&!date.isEmpty())intent.putExtra("session_date",date);
            if(identity!=null)intent.putExtra("offline_id",identity);
            if(alternate!=null)intent.putExtra("offline_alt",alternate);
            if(resumeKey!=null&&!resumeKey.isEmpty())
                intent.putExtra(PlaybackSessionService.EXTRA_RESUME_KEY,resumeKey);
            if(thumbnail!=null)intent.putExtra("offline_thumbnail",thumbnail);
            // Mobile player now lives in the same Android task as Home:
            // no NEW_TASK jump, and system Back can reveal the catalog.
            LogosMotion.start(this,intent);
            // Changing to the legacy TV player is a user-selected engine
            // switch, not lifecycle navigation. Avoid two audio sources.
            if("tv".equals(AppSettings.get(this,AppSettings.PLAYBACK_ENGINE,"mobile")))
                PlaybackSessionService.command(this,PlaybackSessionService.ACTION_STOP);
        }catch(Exception e){Toast.makeText(this,"영상 재생 오류",Toast.LENGTH_LONG).show();}
    }
    static Intent videoIntent(Context context,Class<?> player,JSONObject data,String key,String group,int index)
            throws ReflectiveOperationException{
        Class<?> cl=Class.forName("yonsei_church.yonsei.tv.api.vo.VideoItem");
        Object obj=cl.newInstance();
        String[] names={"date","nextseq","nexttitle","nexturl","seq","thumbnail","title","url"};
        for(String name:names){
            try{
                Field f=cl.getDeclaredField(name);
                f.setAccessible(true);
                if(f.getType()==String.class)f.set(obj,data.optString(name,""));
            }catch(NoSuchFieldException ignored){}
        }
        Intent intent=new Intent(context,player);
        intent.putExtra("Video",(Serializable)obj);
        intent.putExtra("offline_id",data.optString("offline_id",""));
        intent.putExtra("offline_title",data.optString("title",""));
        intent.putExtra("offline_alt",data.optString("offline_alt",""));
        intent.putExtra("offline_thumbnail",data.optString("thumbnail",""));
        intent.putExtra("session_date",data.optString("offline_date",data.optString("date","")));
        intent.putExtra("play_key",key);
        if(player==MobilePlayerActivity.class){
            // ponytail: keep one response group in the Intent within Android's transaction limit.
            if(group!=null&&group.length()<=64*1024)intent.putExtra("replay_group",group).putExtra("replay_index",index);
            intent.putExtra("replay_next_url",data.optString("nexturl",""));
            intent.putExtra("replay_next_title",data.optString("nexttitle",""));
            intent.putExtra("replay_next_seq",data.optString("nextseq",""));
        }
        return intent;
    }
    private void openVideo(JSONObject data,String key,JSONArray group,int index){
        try{
            Class<?> player=Class.forName(playbackActivityName());
            Intent intent=videoIntent(this,player,data,key,player==MobilePlayerActivity.class?group.toString():null,index);
            // Mobile player now lives in the same Android task as Home:
            // no NEW_TASK jump, and system Back can reveal the catalog.
            LogosMotion.start(this,intent);
            // Changing to the legacy TV player is a user-selected engine
            // switch, not lifecycle navigation. Avoid two audio sources.
            if("tv".equals(AppSettings.get(this,AppSettings.PLAYBACK_ENGINE,"mobile")))
                PlaybackSessionService.command(this,PlaybackSessionService.ACTION_STOP);
        }catch(Exception e){
            android.util.Log.e("LogosboxHome","Video did not open",e);
            Toast.makeText(this,"영상을 열지 못했어요. 다시 시도해 주세요.",Toast.LENGTH_LONG).show();
        }
    }
    private void loadImage(ImageView image,String url,int targetPx){
        if(url==null||(!url.startsWith("https://")&&!url.startsWith("http://")))return;
        String cacheKey=targetPx+"\n"+url;
        Bitmap cached=imageCache.get(cacheKey);
        if(cached!=null){image.setImageBitmap(cached);return;}
        imageWorkers.execute(()->{
            HttpURLConnection conn=null;
            try{
                conn=(HttpURLConnection)new URL(url).openConnection();
                conn.setConnectTimeout(7000);conn.setReadTimeout(7000);
                if(conn.getResponseCode()!=200)return;
                InputStream in=conn.getInputStream();
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buffer=new byte[8192];int n;
                while((n=in.read(buffer))!=-1){
                    if(out.size()+n>4*1024*1024)break;
                    out.write(buffer,0,n);
                }
                in.close();
                byte[] bytes=out.toByteArray();
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                options.inSampleSize=1;
                while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize/2>=targetPx)
                    options.inSampleSize*=2;
                options.inJustDecodeBounds=false;
                final Bitmap bmp=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                if(bmp==null)return;
                imageCache.put(cacheKey,bmp);
                handler.post(()->{if(!isFinishing()&&image.getParent()!=null)image.setImageBitmap(bmp);});
            }catch(Exception ignored){}
            finally{if(conn!=null)conn.disconnect();}
        });
    }
}
