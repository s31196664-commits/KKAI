package com.kkai.mobile;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    final ExecutorService workers=Executors.newFixedThreadPool(3);
    final Handler main=new Handler(Looper.getMainLooper());
    Work<Updates.Release> channel=Updates::channel;
    private LaunchUpdate updates;
    boolean sheetOpen(){return activeSheet!=null;}
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused&&updates!=null)updates.showPending();
    }
    Store store; GlassUi u; FrameLayout stage, mainLayer; LinearLayout page;
    ImageView wallpaperView; View wallpaperWash;
    HomePages home; FormPages form; ChatPage chat; Studio studio;
    boolean foreground; TextView unreadBadge;
    private static final int RETIRED_AUTOMATION_JOB=26020;
    int tab=0; Place place=new Place("home",0); final Deque<Place> back=new ArrayDeque<>();
    static final int PICK=101, CAMERA=102, INSTALL=103;
    String pickup=""; int pickPerson; File cameraFile, pendingApk;
    WallpaperStage backgrounds; VideoWallpaper videoView; GifWallpaper gifView;
    String cachedWallpaper=""; Bitmap wallpaper,frostedWallpaper;
    Editor editor;
    static final class Place {
        final String kind; final int who;
        Place(String k,int i){kind=k;who=i;}
    }
    static final class Editor {
        int who=0; String name="", persona="", examples="", avatar="", originalAvatar="", idea="";
        boolean generated=false; int requestId=0; boolean writing; String revision=""; String[] previous;
    }
    final Map<Integer,String> busy=new HashMap<>(), chatError=new HashMap<>();
    final Map<Integer,Integer> historyCount=new HashMap<>();
    private static final PathInterpolator EASE_OUT=new PathInterpolator(.18f,.78f,.24f,1f);
    private static final PathInterpolator EASE_IN=new PathInterpolator(.38f,0f,.82f,.55f);
    static final int NAV_HEIGHT=72;
    private FrameLayout tabBar;
    private float selectedPosition;
    private final View[] activeIcons=new View[3], inactiveIcons=new View[3], tabItems=new View[3];
    private final TextView[] tabLabels=new TextView[3];
    private ValueAnimator pageMotion;
    private Runnable pageMotionEnd;
    private boolean tracking,swiping;
    private float x0,y0;
    private int pointer=MotionEvent.INVALID_POINTER_ID;
    private VelocityTracker velocity;
    private HomePages previewHome;
    private LinearLayout previewPage;
    private int previewTab=-1;
    private SheetDialog activeSheet;
    final Runnable saveDraft=()->save();
    interface Work<T>{T run() throws Exception;}
    interface Ready<T>{void receive(T result,String error);}
    interface Changed{void change(String text);}
    static final class Choice {
        final String label,icon; final Runnable action; final boolean red;
        Choice(String l,String i,Runnable a){this(l,i,a,false);}
        Choice(String l,String i,Runnable a,boolean red){label=l;icon=i;action=a;this.red=red;}
    }

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        store=new Store(this);updates=new LaunchUpdate(this);L.use(store.language);
        if(saved!=null){
            tab=Math.max(0,Math.min(2,saved.getInt("tab")));
            String active=saved.getString("screen","home");
            if(!retiredPage(active)&&!"update".equals(active))place=new Place(active,saved.getInt("who"));
            ArrayList<String> keys=saved.getStringArrayList("back");
            int[] ids=saved.getIntArray("backIds");
            if(keys!=null && ids!=null && keys.size()==ids.length)
                for(int i=0;i<ids.length;i++)back.addLast(new Place(keys.get(i),ids[i]));
            pickup=saved.getString("pickup","");pickPerson=saved.getInt("pickPerson");
            String name=saved.getString("camera","");
            if(name.matches("photo-[0-9]{1,22}\\.jpg"))cameraFile=new File(MediaFiles.directory(this,true),name);
            String apk=saved.getString("pendingApk","");
            if(!apk.isEmpty())pendingApk=new File(apk);
            if(saved.containsKey("editorId")){
                editor=new Editor();editor.who=saved.getInt("editorId");
                editor.name=saved.getString("editorName","");editor.persona=saved.getString("editorPersona","");
                editor.examples=saved.getString("editorExamples","");editor.avatar=saved.getString("editorAvatar","");
                editor.originalAvatar=saved.getString("editorOriginal","");editor.idea=saved.getString("editorIdea","");
                editor.generated=saved.getBoolean("editorGenerated");editor.revision=saved.getString("revision","");editor.previous=saved.getStringArray("draftBefore");
            }
        }
        home=new HomePages(this);form=new FormPages(this);chat=new ChatPage(this);studio=new Studio(this);
        android.app.job.JobScheduler scheduler=getSystemService(android.app.job.JobScheduler.class);
        if(scheduler!=null)scheduler.cancel(RETIRED_AUTOMATION_JOB);
        render(0);
        if(store.retiredAutomationSettings)save();
        acceptNotification(getIntent());
        if(store.recovered)toast("上次本地数据读取异常，原文件已尽可能保留");
    }
    private static boolean retiredPage(String kind){return "diary".equals(kind)||"automation".equals(kind);}
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putInt("tab",tab);b.putString("screen",place.kind);b.putInt("who",place.who);
        ArrayList<String> keys=new ArrayList<>();int[] ids=new int[back.size()];int n=0;
        for(Place p:back){keys.add(p.kind);ids[n++]=p.who;}
        b.putStringArrayList("back",keys);b.putIntArray("backIds",ids);
        b.putString("pickup",pickup);b.putInt("pickPerson",pickPerson);
        if(cameraFile!=null)b.putString("camera",cameraFile.getName());
        if(pendingApk!=null)b.putString("pendingApk",pendingApk.getPath());
        if(editor!=null){
            b.putInt("editorId",editor.who);b.putString("editorName",editor.name);
            b.putString("editorPersona",editor.persona);b.putString("editorExamples",editor.examples);
            b.putString("editorAvatar",editor.avatar);b.putString("editorOriginal",editor.originalAvatar);
            b.putString("editorIdea",editor.idea);b.putBoolean("editorGenerated",editor.generated);b.putString("revision",editor.revision);b.putStringArray("draftBefore",editor.previous);
        }
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;updates.resume();
        if(is("chat"))markRead(store.get(place.who));
        if(videoView!=null)videoView.resumePlayback();if(gifView!=null)gifView.playback(true);}
    @Override protected void onPause(){ foreground=false;super.onPause();if(videoView!=null)videoView.pausePlayback();if(gifView!=null)gifView.playback(false);finishPageMotion();discardPreview();resetGesture();main.removeCallbacks(saveDraft);save(); }
    @Override protected void onDestroy(){
        finishPageMotion();
        if(activeSheet!=null)activeSheet.closeNow();
        if(videoView!=null)videoView.close();
        if(gifView!=null){gifView.playback(false);gifView.show(null);}
        updates.close();studio.close();workers.shutdownNow();main.removeCallbacksAndMessages(null);super.onDestroy();
    }
    @Override public void onConfigurationChanged(Configuration cfg){
        super.onConfigurationChanged(cfg);
        finishPageMotion();discardPreview();resetGesture();
        if(mainLayer!=null)mainLayer.setLayoutParams(layerParams());
    }
    private FrameLayout.LayoutParams layerParams(){
        int max = u.dp(700);
        return new FrameLayout.LayoutParams(getResources().getDisplayMetrics().widthPixels>max?max:-1,-1,Gravity.CENTER_HORIZONTAL);
    }

    void persistDraft(){main.removeCallbacks(saveDraft);main.postDelayed(saveDraft,460);}
    boolean save(){try{store.save();return true;}catch(Exception e){toast(L.t("本地保存失败，请检查设备剩余空间"));return false;}}
    void toast(String message){if(!isFinishing() && !isDestroyed())Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
    boolean is(String page){return page.equals(place.kind);}
    boolean onChat(int who){return is("chat") && place.who==who;}
    void hideKeyboard(){
        View f=getCurrentFocus();
        if(f!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(),0);
    }
    void open(String kind,int who){finishPageMotion();hideKeyboard(); back.push(place); place=new Place(kind,who);render(1);}
    void replace(String kind,int who){finishPageMotion();hideKeyboard();place=new Place(kind,who);render(1);}
    void toTab(int value){
        if(value<0||value>2||(value==tab&&is("home")))return;
        finishPageMotion();discardPreview();resetGesture();
        if(!is("home")||home.searching||!animate()||viewportWidth()==0){
            setTab(value);home.query="";home.searching=false;hideKeyboard();render(0);
            return;
        }
        preparePreview(value);
        final int previous=tab;
        movePager(previous,value,0);
        settleTab(value,0);
    }
    private void setTab(int value){tab=value;place=new Place("home",0);back.clear();}
    void goBack(){
        finishPageMotion();
        if(is("home")) {
            if(home.searching){home.searching=false;home.query="";hideKeyboard();render(0);}
            else if(tab!=0)toTab(0);
            else finish();
            return;
        }
        if(is("edit") || is("generate")) discardEditor();
        if(is("movie"))studio.movie.scene=null;
        if(is("image"))studio.image.scene=null;
        hideKeyboard();
        place=back.isEmpty()?new Place("home",0):back.pop();
        render(-1);
    }
    @Override public void onBackPressed(){goBack();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);acceptNotification(intent);}
    void acceptNotification(Intent i){
        if(i==null||!"com.kkai.mobile.OPEN_CHAT".equals(i.getAction()))return;
        int selected=i.getIntExtra("openContact",0);
        i.removeExtra("openContact");i.setAction(null);
        if(selected>0&&store.get(selected)!=null&&!onChat(selected))openChat(selected);
    }
    void markRead(Store.Person p){
        if(p!=null&&p.chat.read()){save();Alerts.read(this,p.id);refreshBadge();}
    }
    void received(Store.Person p,Timeline.Msg m){
        m.unread=!(foreground&&onChat(p.id));save();
        if(m.unread)Alerts.message(this,store,p,m);
        refreshBadge();
    }
    void refreshBadge(){
        if(unreadBadge==null)return;
        int count=store.totalUnread();
        unreadBadge.setText(count>99?"99+":String.valueOf(count));
        unreadBadge.setVisibility(count==0?View.GONE:View.VISIBLE);
        if(tabItems[0]!=null)tabItems[0].setContentDescription(L.t("消息")+(count==0?"":" · "+unreadBadge.getText()));
    }
    void openChat(int id){
        if(!back.isEmpty() && back.peek().kind.equals("chat") && back.peek().who==id && is("detail")) {goBack();return;}
        historyCount.put(id,80);open("chat",id);
    }
    void edit(Store.Person p){
        editor=new Editor();
        if(p!=null){editor.who=p.id;editor.name=p.name;editor.persona=p.persona;editor.examples=p.examples;editor.idea=p.idea;
            editor.avatar=p.avatar;editor.originalAvatar=p.avatar;}
        open("edit",p==null?0:p.id);
    }
    void startGenerate(){
        if(isDestroyed()||isFinishing())return;
        finishPageMotion();hideKeyboard();
        editor=new Editor();back.push(place);place=new Place("generate",0);render(0);
    }
    void discardEditor(){
        if(editor!=null&&!editor.avatar.equals(editor.originalAvatar))MediaFiles.remove(this,editor.avatar);
        editor=null;
    }
    void savedEditor(){
        editor=null;goBack();
    }

    void render(int direction){
        if(isFinishing()||isDestroyed())return;
        finishPageMotion();discardPreview();resetGesture();
        final LinearLayout old=page;
        final boolean hadNav=tabBar!=null && tabBar.getVisibility()==View.VISIBLE;
        prepareStage();chat.detach();
        page=u.col();page.setFocusableInTouchMode(true);mountPage(page);
        Store.Person p=store.get(place.who);
        switch(place.kind){
            case "chat": if(p!=null){if(foreground)markRead(p);chat.show(p);break;} showHome();break;
            case "detail": if(p!=null){home.detail(p);break;} showHome();break;
            case "edit": if(editor!=null){form.edit(editor);break;} showHome();break;
            case "generate": if(editor!=null){form.generate(editor);break;} showHome();break;
            case "api": form.api();break;
            case "models": studio.show();break;
            case "image": studio.image.show();break;
            case "movie": studio.movie.show();break;
            case "theme": form.theme();break;
            case "about": form.about();break;
            case "general": form.general();break;
            case "update": form.updates();break;
            default: showHome();
        }
        boolean showNav=is("home");
        if(showNav){ensureNav();navFrost.refresh();setNavPosition(tab);markTabs();refreshBadge();}
        if(direction==0||old==null||!animate()) {
            removePage(old);showNav(showNav);return;
        }
        final LinearLayout incoming=page;
        old.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        final float shift=Math.min(u.dp(90),Math.max(u.dp(32),viewportWidth()*.21f))*direction;
        if(showNav && !hadNav){showNav(true);tabBar.setAlpha(0);tabBar.setTranslationY(u.dp(14));}
        old.setTranslationX(0);incoming.setTranslationX(shift);incoming.setAlpha(.24f);
        playPageMotion(0,1,direction>0?355:290,f->{
            incoming.setScaleX(1-.045f*(1-f));incoming.setScaleY(1-.045f*(1-f));incoming.setTranslationX(shift*(1-f));incoming.setAlpha(.24f+.76f*f);
            old.setScaleX(1-.035f*f);old.setScaleY(1-.035f*f);old.setTranslationX(-shift*.45f*f);old.setAlpha(Math.max(0,1-f*1.56f));
            if(tabBar!=null && hadNav!=showNav){
                float visible=showNav?f:1-f;tabBar.setAlpha(visible);tabBar.setTranslationY(u.dp(38)*(1-visible));navFrost.refresh();
            }
        },()->{removePage(old);incoming.setScaleX(1);incoming.setScaleY(1);incoming.setTranslationX(0);incoming.setAlpha(1);showNav(showNav);});
    }

    private void prepareStage(){
        boolean colorsChanged=u==null||u.dark!=store.dark;
        if(colorsChanged)u=new GlassUi(this,store.dark);
        if(stage==null){
            stage=new FrameLayout(this);
            backgrounds=new WallpaperStage(this);
            stage.addView(backgrounds,new FrameLayout.LayoutParams(-1,-1));
            wallpaperView=new ImageView(this);wallpaperView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            wallpaperView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            wallpaperWash=new View(this);
            wallpaperWash.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            backgrounds.addView(wallpaperView,new FrameLayout.LayoutParams(-1,-1));
            gifView=new GifWallpaper(this);backgrounds.addView(gifView,new FrameLayout.LayoutParams(-1,-1));
            videoView=new VideoWallpaper(this); backgrounds.addView(videoView,new FrameLayout.LayoutParams(-1,-1));
            backgrounds.addView(wallpaperWash,new FrameLayout.LayoutParams(-1,-1));
            mainLayer=new FrameLayout(this);stage.addView(mainLayer,layerParams());
            setContentView(stage);
        }
        if(colorsChanged){
            int flags=store.dark?0:(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            getWindow().getDecorView().setSystemUiVisibility(flags);
            getWindow().setStatusBarColor(u.bg);getWindow().setNavigationBarColor(u.bg);
            if(Build.VERSION.SDK_INT>=29)getWindow().setNavigationBarContrastEnforced(false);
            stage.setBackground(u.backdrop());
            wallpaperWash.setBackgroundColor(u.dark?0x69181818:0x52ffffff);
            if(tabBar!=null){mainLayer.removeView(tabBar);tabBar=null;}
        }
        if(!store.wallpaper.equals(cachedWallpaper)){
            cachedWallpaper=store.wallpaper;wallpaper=null;
            if(!cachedWallpaper.isEmpty()) try{wallpaper=BitmapFactory.decodeFile(MediaFiles.file(this,cachedWallpaper).getPath());}
            catch(RuntimeException ignored){}
            frostedWallpaper=LiquidGlass.frost(wallpaper);
            wallpaperView.setImageBitmap(wallpaper);
        }
        File video=backgroundFile(store.video);
        File gif=backgroundFile(store.gif);gifView.show(gif);
        if(!videoView.use(video))video=null;
        Bitmap frame=gifView.poster()!=null?gifView.poster():videoView.poster();
        wallpaperView.setImageBitmap(frame==null?wallpaper:frame);
        wallpaperView.setVisibility(wallpaper==null&&frame==null?View.GONE:View.VISIBLE);
        wallpaperWash.setVisibility(wallpaper==null&&video==null&&gif==null?View.GONE:View.VISIBLE);
        u.glassBackdrop=backgrounds;u.glassWallpaper=gifView.blurred()!=null?gifView.blurred():frame==null?frostedWallpaper:frame;
    }
    private File backgroundFile(String ref){
        if(ref.isEmpty())return null;
        try{File f=MediaFiles.file(this,ref);return f.isFile()?f:null;}catch(IllegalArgumentException bad){return null;}
    }
    void changeUserAvatar(String next){
        String old=store.userAvatar;store.userAvatar=next;
        if(!save()){store.userAvatar=old;MediaFiles.remove(this,next);return;}
        if(!old.equals(next))MediaFiles.remove(this,old);
        render(0);
    }
    void changeBackground(String type,String next){
        String previousImage=store.wallpaper,previousVideo=store.video,previousGif=store.gif;
        store.wallpaper="wallpaper".equals(type)?next:"";store.video="videoWallpaper".equals(type)?next:"";
        store.gif="gifWallpaper".equals(type)?next:"";
        if(!save()){
            store.wallpaper=previousImage;store.video=previousVideo;store.gif=previousGif;MediaFiles.remove(this,next);return;
        }
        render(0);MediaFiles.remove(this,previousImage);MediaFiles.remove(this,previousVideo);MediaFiles.remove(this,previousGif);
    }
    private void mountPage(LinearLayout screen){
        int at=tabBar==null?mainLayer.getChildCount():mainLayer.indexOfChild(tabBar);
        mainLayer.addView(screen,at,new FrameLayout.LayoutParams(-1,-1));
    }
    private void removePage(LinearLayout screen){if(screen!=null)mainLayer.removeView(screen);}
    private int viewportWidth(){return mainLayer==null?0:mainLayer.getWidth();}

    interface Progress { void frame(float value); }
    private void playPageMotion(float from,float to,long duration,Progress progress,Runnable end){
        if(!animate()||Math.abs(from-to)<.001f){progress.frame(to);end.run();return;}
        ValueAnimator runner=ValueAnimator.ofFloat(from,to);
        pageMotion=runner;pageMotionEnd=end;
        runner.setDuration(duration);runner.setInterpolator(EASE_OUT);
        runner.addUpdateListener(a->progress.frame((float)a.getAnimatedValue()));
        runner.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator animation){
                if(pageMotion==runner){pageMotion=null;pageMotionEnd=null;end.run();}
            }
        });
        runner.start();
    }
    private void finishPageMotion(){
        if(pageMotion==null)return;
        ValueAnimator runner=pageMotion;Runnable end=pageMotionEnd;
        pageMotion=null;pageMotionEnd=null;runner.cancel();end.run();
    }
    private void showHome(){place=new Place("home",0);home.show(tab);}
    boolean animate(){return ValueAnimator.areAnimatorsEnabled();}
    View backButton(){return u.iconButton("back",L.t("返回"),()->goBack());}
    void homeTop(String title,View right){
        LinearLayout bar=u.row();bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp=u.lp(-1,72);lp.setMargins(u.dp(14),u.dp(8),u.dp(14),u.dp(4));
        page.addView(bar,lp);
        TextView label=u.text(title,30,u.ink,true);label.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        label.setSingleLine(true);label.setEllipsize(TextUtils.TruncateAt.END);
        if(Build.VERSION.SDK_INT>=28)label.setAccessibilityHeading(true);
        u.pad(bar,8,0);if(u.glassWallpaper!=null)u.surface(bar,24,0,1);
        bar.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        if(right!=null)bar.addView(right,u.lp(-2,48));
    }
    void top(String title,View left,View right){
        FrameLayout f=new FrameLayout(this);
        LinearLayout.LayoutParams bar=u.lp(-1,58);bar.setMargins(u.dp(12),u.dp(8),u.dp(12),u.dp(9));if(u.glassWallpaper!=null)u.surface(f,27,0,2);u.pad(f,4,0);
        page.addView(f,bar);
        TextView label=u.text(title,18,u.ink,true);
        if(Build.VERSION.SDK_INT>=28)label.setAccessibilityHeading(true); label.setMaxLines(1);label.setEllipsize(TextUtils.TruncateAt.END);label.setGravity(Gravity.CENTER);
        u.pad(label,5,9);
        if(is("chat")&&store.get(place.who)!=null){
            Store.Person p=store.get(place.who);LinearLayout head=u.row();u.pad(head,7,6);
            head.addView(avatar(p.name,p.avatar,38),u.lp(38,38));
            head.addView(label,u.lp(-2,-2));u.click(head,24,()->open("detail",p.id));
            f.addView(head,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        }else f.addView(label,new FrameLayout.LayoutParams(-2,u.dp(42),Gravity.CENTER));
        f.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int n=Math.max(u.dp(54),(r-l)-2*Math.max(left==null?0:left.getWidth(),right==null?0:right.getWidth())-u.dp(is("chat")?74:16));
            if(label.getMaxWidth()!=n)label.setMaxWidth(n);
        });
        if(left!=null)f.addView(left,new FrameLayout.LayoutParams(-2,u.dp(48),Gravity.LEFT|Gravity.CENTER_VERTICAL));
        if(right!=null)f.addView(right,new FrameLayout.LayoutParams(-2,u.dp(48),Gravity.RIGHT|Gravity.CENTER_VERTICAL));
    }
    FrameLayout content(){
        FrameLayout holder=new FrameLayout(this);page.addView(holder,new LinearLayout.LayoutParams(-1,0,1));return holder;
    }
    LinearLayout formBody(){
        FrameLayout holder=content();ScrollView scroll=u.scroll();holder.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout body=u.col();body.setPadding(u.dp(18),u.dp(7),u.dp(18),u.dp(22));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));return body;
    }
    void nav(){
        // Pages reserve the bottom inset in their scroll content; one persistent rail is
        // composited over that content and stays still while the pages move beneath it.
        page.setClipToPadding(false);
    }
    private NavFrost navFrost;
    private final class GlassRail extends FrameLayout {
        private float origin,pressure;
        private boolean dragging;
        private ValueAnimator spring;
        GlassRail(){super(MainActivity.this);}
        void touch(float target){
            if(spring!=null)spring.cancel();
            if(!MainActivity.this.animate())return;
            spring=ValueAnimator.ofFloat(pressure,target);
            spring.setDuration(target==0?285:135);
            spring.setInterpolator(target==0?new android.view.animation.OvershootInterpolator(.9f):EASE_OUT);
            spring.addUpdateListener(frame->{
                if(this!=tabBar)return;
                pressure=(float)frame.getAnimatedValue();navFrost.pressure(pressure);
                setScaleX(1+.017f*pressure);setScaleY(1+.035f*pressure);
            });
            spring.start();
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    finishPageMotion();dragging=false;origin=e.getX();touch(1);break;
                case MotionEvent.ACTION_MOVE:
                    if(Math.abs(e.getX()-origin)>ViewConfiguration.get(getContext()).getScaledTouchSlop()){
                        dragging=true;track(e.getX());return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:touch(0);break;
            }
            return false;
        }
        private void track(float x){
            float value=(x-u.dp(7))*3f/Math.max(1,getWidth()-u.dp(14))-.5f;
            setNavPosition(value);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){dragging=true;track(e.getX());}
            if(!dragging)return false;
            if(action==MotionEvent.ACTION_MOVE)track(e.getX());
            if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP){
                dragging=false;touch(0);
                if(action==MotionEvent.ACTION_UP)track(e.getX());
                int next=action==MotionEvent.ACTION_CANCEL?tab:Math.round(selectedPosition);
                float previous=selectedPosition;
                if(tab!=next){
                    toTab(next);
                    if(pageMotion!=null){lensStart=previous;setNavPosition(previous);}
                }else playPageMotion(previous,tab,200,MainActivity.this::setNavPosition,()->setNavPosition(tab));
            }
            return true;
        }
    }
    private float lensStart=Float.NaN;
    private void ensureNav(){
        if(tabBar!=null)return;
        tabBar=new GlassRail();
        tabBar.setClipChildren(false);
        tabBar.setBackground(null);
        navFrost=new NavFrost(this,()->previewPage);tabBar.addView(navFrost,new FrameLayout.LayoutParams(-1,-1));
        FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(-1,u.dp(NAV_HEIGHT),Gravity.BOTTOM);
        bounds.setMargins(u.dp(22),0,u.dp(22),u.dp(12));mainLayer.addView(tabBar,bounds);
        LinearLayout entries=u.row();u.pad(entries,7,6);
        tabBar.addView(entries,new FrameLayout.LayoutParams(-1,-1));
        String[] titles={L.t("消息"),L.t("联系人"),L.t("设置")};String[] icons={"chat","people","settings"};
        for(int i=0;i<3;i++){
            final int to=i;
            LinearLayout cell=u.col();cell.setGravity(Gravity.CENTER);cell.setContentDescription(titles[i]);
            u.click(cell,26,()->toTab(to));entries.addView(cell,new LinearLayout.LayoutParams(0,-1,1));
            FrameLayout pair=new FrameLayout(this);cell.addView(pair,u.lp(24,24));
            FrameLayout.LayoutParams icon=new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER);
            inactiveIcons[i]=new GlassUi.Icon(this,icons[i],u.ink);pair.addView(inactiveIcons[i],icon);
            activeIcons[i]=new GlassUi.Icon(this,icons[i]+"On",u.accent);pair.addView(activeIcons[i],new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
            if(i==0){
                cell.setClipChildren(false);pair.setClipChildren(false);
                unreadBadge=u.text("",9,0xffffffff,true);unreadBadge.setGravity(Gravity.CENTER);
                unreadBadge.setMinimumWidth(u.dp(16));unreadBadge.setPadding(u.dp(3),0,u.dp(3),0);
                unreadBadge.setBackground(u.rounded(0xffcf3450,9));
                unreadBadge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(-2,u.dp(16),Gravity.TOP|Gravity.RIGHT);
                badge.topMargin=-u.dp(4);badge.rightMargin=-u.dp(14);pair.addView(unreadBadge,badge);
            }
            u.space(cell,2);tabLabels[i]=u.text(titles[i],11,u.ink,true);
            tabLabels[i].setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cell.addView(tabLabels[i],u.lp(-2,-2));tabItems[i]=cell;
            cell.setOnTouchListener((v,event)->{
                if(animate()){
                    int action=event.getActionMasked();
                    if(action==MotionEvent.ACTION_DOWN)v.animate().scaleX(.91f).scaleY(.91f).setDuration(105).start();
                    else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)
                        v.animate().scaleX(1).scaleY(1).setDuration(315).setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
                }
                return false;
            });
        }
        setNavPosition(tab);
    }
    private void showNav(boolean visible){
        if(tabBar==null)return;
        if(visible)navFrost.refresh();
        tabBar.setVisibility(visible?View.VISIBLE:View.GONE);tabBar.setAlpha(1);tabBar.setTranslationY(0);
    }
    private void markTabs(){for(int i=0;i<3;i++)if(tabItems[i]!=null)tabItems[i].setSelected(i==tab);}
    private void setNavPosition(float position){
        selectedPosition=Math.max(0,Math.min(2,position));
        if(tabBar==null)return;
        if(stage.getBackground() instanceof Tide)((Tide)stage.getBackground()).position(selectedPosition);
        navFrost.refresh();
        float between=Math.abs(selectedPosition-Math.round(selectedPosition))*2f;
        float lift=animate()?between*(2f-between):0;
        navFrost.move(selectedPosition,lift);
        for(int i=0;i<3;i++){
            if(tabItems[i]==null)continue;
            float freshness=1-Math.min(1,Math.abs(i-selectedPosition));
            float bounce=1+.12f*lift*freshness;
            activeIcons[i].setScaleX(bounce);activeIcons[i].setScaleY(bounce);
            activeIcons[i].setTranslationY(-u.dp(3)*lift*freshness);activeIcons[i].setAlpha(freshness);inactiveIcons[i].setAlpha(1-freshness);
            tabLabels[i].setTextColor(freshness>.54f?u.accent:u.secondary);
        }
    }
    private void preparePreview(int next){
        if(previewPage!=null&&previewTab==next)return;
        discardPreview();
        HomePages target=new HomePages(this);
        LinearLayout saved=page;
        try{
            page=u.col();page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            previewPage=page;previewHome=target;previewTab=next;
            mountPage(page);target.show(next);
            page.setTranslationX((next>tab?1:-1)*viewportWidth());
        }finally{page=saved;}
    }
    private void discardPreview(){
        if(previewPage!=null)removePage(previewPage);
        previewPage=null;previewHome=null;previewTab=-1;
        if(page!=null){page.setTranslationX(0);page.setAlpha(1);}
        setNavPosition(tab);
    }
    private void movePager(int current,int next,float fraction){
        if(previewPage==null)return;
        float direction=next>current?-1:1, width=viewportWidth();
        page.setTranslationX(direction*fraction*width);
        previewPage.setTranslationX(direction*(fraction-1)*width);
        float start=Float.isNaN(lensStart)?current:lensStart;
        setNavPosition(start+(next-start)*fraction);
    }
    private void settleTab(int destination,float speed){
        if(previewPage==null){settleEdge();return;}
        final int from=tab,target=previewTab;
        final LinearLayout leaving=page;
        float start=Math.min(1f,Math.abs(page.getTranslationX())/Math.max(1,viewportWidth()));
        boolean commit=destination==target;
        float end=commit?1:0;
        long duration=Motion.duration(Math.abs(end-start),Math.abs(speed)/Math.max(1,viewportWidth()));
        playPageMotion(start,end,duration,f->movePager(from,target,f),()->{
            lensStart=Float.NaN;
            if(commit){
                removePage(leaving);
                page=previewPage;home=previewHome;
                previewPage=null;previewHome=null;previewTab=-1;
                setTab(target);
                page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
                page.setTranslationX(0);
                markTabs();setNavPosition(tab);navFrost.refresh();
            }else discardPreview();
        });
    }
    private void settleEdge(){
        LinearLayout active=page;if(active==null)return;
        playPageMotion(active.getTranslationX(),0,145,active::setTranslationX,()->active.setTranslationX(0));
    }
    private void resetGesture(){
        tracking=false;swiping=false;pointer=MotionEvent.INVALID_POINTER_ID;
        if(velocity!=null){velocity.recycle();velocity=null;}
    }
    final Rect railBounds=new Rect(), layerBounds=new Rect();
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(!is("home")||home==null||home.searching||page==null) return super.dispatchTouchEvent(e);
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            if(pageMotion!=null){finishPageMotion();}
            resetGesture();
            float rawX=e.getRawX(),rawY=e.getRawY();
            boolean inTabBar=tabBar!=null&&tabBar.getGlobalVisibleRect(railBounds)&&railBounds.contains((int)rawX,(int)rawY);
            boolean within=mainLayer.getGlobalVisibleRect(layerBounds)&&layerBounds.contains((int)rawX,(int)rawY);
            boolean edge=rawX<layerBounds.left+u.dp(24)||rawX>layerBounds.right-u.dp(tab==1?46:24);
            if(within&&!inTabBar&&!edge){
                tracking=true;pointer=e.getPointerId(0);x0=e.getX();y0=e.getY();
                velocity=VelocityTracker.obtain();velocity.addMovement(e);
            }
            return super.dispatchTouchEvent(e);
        }
        if(!tracking) return super.dispatchTouchEvent(e);
        if(velocity!=null)velocity.addMovement(e);
        if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_POINTER_UP){
            if(swiping)return true;
            resetGesture();return super.dispatchTouchEvent(e);
        }
        int position=e.findPointerIndex(pointer);
        if(position<0||action==MotionEvent.ACTION_CANCEL){
            boolean consumed=swiping;
            if(consumed)settleTab(-1,0);resetGesture();
            return consumed||super.dispatchTouchEvent(e);
        }
        float dx=e.getX(position)-x0,dy=e.getY(position)-y0;
        if(action==MotionEvent.ACTION_MOVE){
            if(!swiping){
                int lock=Motion.lock(dx,dy,Math.max(u.dp(12),ViewConfiguration.get(this).getScaledTouchSlop()));
                if(lock==Motion.VERTICAL){resetGesture();return super.dispatchTouchEvent(e);}
                if(lock==Motion.HORIZONTAL){
                    swiping=true;
                    MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);cancel.recycle();
                }
            }
            if(swiping){
                if(animate()){
                    int next=Motion.dest(tab,dx);
                    if(next<0){discardPreview();page.setTranslationX(Motion.edge(dx,viewportWidth()));}
                    else{preparePreview(next);movePager(tab,next,Math.min(1,Math.abs(dx)/Math.max(1,viewportWidth())));}
                }
                return true;
            }
        }else if(action==MotionEvent.ACTION_UP){
            if(swiping){
                if(velocity!=null)velocity.computeCurrentVelocity(1000);
                float vX=velocity==null?0:velocity.getXVelocity(pointer),vY=velocity==null?0:velocity.getYVelocity(pointer);
                int direction=Motion.dest(tab,dx);
                boolean commit=direction>=0&&Motion.commit(Math.abs(dx)/Math.max(1,viewportWidth()),
                    direction>tab?-vX:vX,vY,u.dp(590));
                if(animate())settleTab(commit?direction:-1,vX);
                else if(commit)toTab(direction);
                resetGesture();return true;
            }
            resetGesture();
        }
        return super.dispatchTouchEvent(e);
    }

    void replyMenu(String title,String text,Runnable image,Runnable video,Choice... rest){
        hideKeyboard();
        LinearLayout b=sheetBody(title);
        TextView preview=u.text(Timeline.preview(text,85),13,u.secondary,false);preview.setMaxLines(2);
        preview.setEllipsize(TextUtils.TruncateAt.END);u.pad(preview,6,0);
        b.addView(preview,u.lp(-1,-2));u.space(b,14);
        Dialog d=sheetDialog(b);
        LinearLayout group=u.row();
        Choice[] create={new Choice(L.t("生成图片"),"photo",image),new Choice(L.t("生成视频"),"film",video)};
        for(int i=0;i<2;i++){
            Choice ch=create[i];LinearLayout option=u.row();option.setGravity(Gravity.CENTER);
            int fg=i==0?u.accent:(u.dark?0xffcfbfff:0xff6143b5);
            option.setBackground(u.rounded(i==0?u.active:(u.dark?0xff302950:0xffede7ff),19));
            option.addView(new GlassUi.Icon(this,ch.icon,fg),u.lp(22,22));
            TextView label=u.text(ch.label,14,fg,true);label.setPadding(u.dp(7),0,0,0);
            option.addView(label,u.lp(-2,-2));
            LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,u.dp(60),1);
            if(i==1)slot.leftMargin=u.dp(10);group.addView(option,slot);
            u.click(option,19,()->afterDismiss(d,ch.action));
        }
        b.addView(group,u.lp(-1,-2));u.space(b,9);
        for(Choice ch:rest){
            LinearLayout item=u.row();u.pad(item,10,10);
            int fg=ch.red?u.red:u.ink;
            item.addView(new GlassUi.Icon(this,ch.icon,fg),u.lp(21,21));
            TextView label=u.text(ch.label,16,fg,false);u.pad(label,14,0);item.addView(label);
            b.addView(item,u.lp(-1,48));u.click(item,15,()->afterDismiss(d,ch.action));
        }
        showSheet(d,b);
    }
    private void afterDismiss(Dialog dialog,Runnable action){
        if(dialog instanceof SheetDialog&&((SheetDialog)dialog).closing)return;
        dialog.setOnDismissListener(x->main.post(()->{if(!isFinishing()&&!isDestroyed())action.run();}));
        dialog.dismiss();
    }
    void choose(String title,Choice... choices){
        LinearLayout b=sheetBody(title);
        Dialog d=sheetDialog(b);
        for(Choice ch:choices){
            LinearLayout item=row(ch.icon,ch.label,null,ch.red);
            LinearLayout.LayoutParams lp=u.lp(-1,54);lp.topMargin=u.dp(5);
            b.addView(item,lp);
            u.click(item,16,()->{
                item.setEnabled(false);
                afterDismiss(d,ch.action);
            });
        }
        showSheet(d,b);
    }
    LinearLayout sheetBody(String title){
        LinearLayout b=u.col();b.setPadding(u.dp(17),u.dp(8),u.dp(17),u.dp(18));
        Bitmap behind=LiquidGlass.snapshot(stage,u.glassWallpaper,u.dp(8));
        b.setBackground(new LiquidGlass(b,stage,behind,u.dark,u.dp(27),getResources().getDisplayMetrics().density));
        b.setElevation(u.dp(4));
        View handle=new View(this);handle.setBackground(u.rounded(u.faint,3));
        LinearLayout.LayoutParams h=u.lp(34,4);h.gravity=Gravity.CENTER_HORIZONTAL;h.bottomMargin=u.dp(15);b.addView(handle,h);
        TextView t=u.text(title,18,u.ink,true);t.setPadding(u.dp(5),0,u.dp(5),u.dp(9));b.addView(t,u.lp(-1,-2));
        return b;
    }
    private final class SheetDialog extends Dialog {
        final LinearLayout body;boolean closing;
        SheetDialog(LinearLayout body){super(MainActivity.this);this.body=body;
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            ScrollView scroll=u.scroll();scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
            setContentView(scroll);setCanceledOnTouchOutside(true);}
        @Override public void dismiss(){
            if(closing)return;
            if(!animate()||!isShowing()||!body.isAttachedToWindow()){closeNow();return;}
            closing=true;body.animate().cancel();
            body.animate().translationY(Math.max(u.dp(54),body.getHeight()*.48f)).scaleX(.985f).scaleY(.985f).alpha(.12f)
                .setDuration(165).setInterpolator(EASE_IN).withEndAction(this::closeNow).start();
        }
        void closeNow(){
            body.animate().cancel();closing=true;
            if(activeSheet==this)activeSheet=null;
            super.dismiss();
        }
    }
    Dialog sheetDialog(LinearLayout body){return new SheetDialog(body);}
    void showSheet(Dialog d,LinearLayout body){
        Window w=d.getWindow();if(w==null)return;
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setGravity(Gravity.BOTTOM);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(u.dark?.52f:.27f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);w.setWindowAnimations(0);
        if(activeSheet!=null)activeSheet.closeNow();
        if(d instanceof SheetDialog)activeSheet=(SheetDialog)d;
        if(animate()){
            body.setTranslationY(u.dp(116));body.setScaleX(.925f);body.setScaleY(.94f);body.setAlpha(.22f);
            d.setOnShowListener(x->body.animate().translationY(0).scaleX(1).scaleY(1).alpha(1).setDuration(380)
                .setInterpolator(new android.view.animation.OvershootInterpolator(.65f)).start());
        }
        d.show();WindowManager.LayoutParams params=w.getAttributes();params.y=u.dp(10);w.setAttributes(params);
        w.setLayout(Math.min(u.dp(520),getResources().getDisplayMetrics().widthPixels-u.dp(20)),-2);
    }
    void notificationSetting(boolean value){
        store.notifications=value;
        if(!save())return;
        if(!value){Alerts.manager(this).cancelAll();return;}
        Alerts.prepare(this);
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},Alerts.PERMISSION);
        else if(!Alerts.permitted(this))Alerts.settings(this);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==Alerts.PERMISSION&&is("general"))render(0);
    }
    AlertDialog.Builder dialog(){return u.dark?new AlertDialog.Builder(this,R.style.DarkDialog):new AlertDialog.Builder(this);}
    void confirm(String title,String subtitle,String button,Runnable cb){
        dialog().setTitle(title).setMessage(subtitle).setNegativeButton(L.t("取消"),null)
            .setPositiveButton(button,(d,w)->cb.run()).show();
    }
    LinearLayout row(String icon,String title,String hint,boolean danger){
        LinearLayout row=u.row();u.pad(row,12,8);u.surface(row,17,danger?3:1,0);
        if(icon!=null){
            FrameLayout tile=new FrameLayout(this);int tint=danger?u.red:u.tile(tile,icon);
            tile.addView(new GlassUi.Icon(this,icon,tint),new FrameLayout.LayoutParams(u.dp(20),u.dp(20),Gravity.CENTER));
            LinearLayout.LayoutParams pl=u.lp(38,38);pl.rightMargin=u.dp(12);row.addView(tile,pl);
        }
        LinearLayout text=u.col();row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        text.addView(u.text(title,16,danger?u.red:u.ink,true),u.lp(-1,-2));
        if(hint!=null&&!hint.isEmpty()){u.space(text,4);TextView s=u.text(hint,12,u.secondary,false);text.addView(s,u.lp(-1,-2));}
        row.addView(new GlassUi.Icon(this,"next",danger?u.red:u.faint),u.lp(19,19));return row;
    }
    EditText input(String hint,String value,int lines,int limit,boolean secret){
        return styleField(new EditText(this),hint,value,lines,limit,secret);
    }
    EditText personaField(String hint,String value,int lines,int limit){
        ScrollEditor v=(ScrollEditor)getLayoutInflater().inflate(R.layout.persona_scroll_editor,null);
        styleField(v,hint,value,lines,limit,false);
        if(lines>1)v.setMaxLines(lines+1);
        return v;
    }
    <T extends EditText> T styleField(T v,String hint,String value,int lines,int limit,boolean secret){
        v.setTextSize(15);v.setTextColor(u.ink);v.setHintTextColor(u.faint);
        v.setHint(hint);v.setContentDescription(hint);
        v.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        v.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
            (secret?android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD:
            lines>1?android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES:0));
        if(lines>1){v.setMinLines(lines);v.setMaxLines(Math.max(5,lines));v.setGravity(Gravity.TOP|Gravity.LEFT);}
        else v.setSingleLine(true);
        if(secret){v.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);}
        v.setText(value);u.pad(v,16,14);v.setMinHeight(u.dp(Math.max(52,lines*21+28)));u.field(v);
        return v;
    }
    void watch(EditText e,Changed f){
        e.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){f.change(s.toString());}
            public void afterTextChanged(Editable s){}
        });
    }
    void label(LinearLayout b,String title,String note,View input){
        TextView l=u.text(title,14,u.secondary,true);l.setPadding(u.dp(4),0,0,0);
        if(input.getId()==View.NO_ID)input.setId(View.generateViewId());l.setLabelFor(input.getId());
        b.addView(l,u.lp(-1,-2));u.space(b,7);b.addView(input,u.lp(-1,-2));
        if(note!=null){u.space(b,6);TextView helper=u.text(note,12,u.secondary,false);helper.setLineSpacing(u.dp(4),1);b.addView(helper,u.lp(-1,-2));}
        u.space(b,17);
    }
    View avatar(String name,String ref,int size){
        FrameLayout frame=new FrameLayout(this);frame.setLayoutParams(u.lp(size,size));
        frame.setBackground(u.rounded(u.active,Math.round(size*.34f)));frame.setClipToOutline(true);
        if(ref!=null&&!ref.isEmpty()) try{
            ImageView image=new ImageView(this);BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=size<56?8:4;
            Bitmap b=BitmapFactory.decodeFile(MediaFiles.file(this,ref).getPath(),options);
            if(b!=null){image.setImageBitmap(b);image.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.addView(image,new FrameLayout.LayoutParams(-1,-1));return frame;}
        }catch(RuntimeException ignored){}
        if(name.isEmpty())frame.addView(new GlassUi.Icon(this,"camera",u.accent),new FrameLayout.LayoutParams(u.dp(size/3f),u.dp(size/3f),Gravity.CENTER));
        else {
            u.portrait(frame,name,size);
            String first=name.substring(0,name.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT);
            TextView t=u.text(first,Math.max(15,size*.38f),0xffffffff,true);t.setGravity(Gravity.CENTER);
            frame.addView(t,new FrameLayout.LayoutParams(-1,-1));
        }
        frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return frame;
    }
    <T> void work(Work<T> task,Ready<T> then){
        workers.execute(()->{
            T value=null;String err=null;
            try{ value=task.run(); }
            catch(Exception e){
                if(e instanceof java.net.SocketTimeoutException) err=L.t("请求超时，请重试");
                else if(e instanceof java.net.UnknownHostException) err=L.t("找不到服务器，请检查地址和网络");
                else if(e instanceof javax.net.ssl.SSLException) err="HTTPS 连接校验失败，请检查服务器证书";
                else if(e instanceof java.net.ConnectException)err=L.t("连接失败，请检查服务是否在线");
                else {err=e.getLocalizedMessage();if(err==null||err.isEmpty())err=L.t("操作失败，请重试");}
            }
            final T result=value;final String error=err;
            main.post(()->{if(!isDestroyed()&&!isFinishing())then.receive(result,error);});
        });
    }
    String apiKey() throws Exception {return Secret.open(store.sealedKey);}
    void probeSavedContext(){
        if(!configured()||store.modelContext>0)return;
        final String addr=store.address,model=store.model,key;
        try{key=apiKey();}catch(Exception ignored){return;}
        work(()->AiApi.inspectContext(addr,key,model),(found,error)->{
            if(error==null&&found!=null&&found>0&&store.address.equals(addr)&&store.model.equals(model)){
                store.modelContext=found;
                if(found<MemoryEngine.MIN_CUSTOM)store.customContext=0;
                else if(store.customContext>found)store.customContext=found;
                save();
            }
        });
    }
    boolean configured(){return !store.address.trim().isEmpty()&&!store.model.trim().isEmpty();}
    void needsApi(){confirm(L.t("先设置 AI 接口"),L.t("保存服务地址和模型后即可使用 AI 功能。"),L.t("打开 API 设置"),()->open("api",0));}

    void pick(String purpose,int person,boolean image){
        pickup=purpose;pickPerson=person;hideKeyboard();
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("gifWallpaper".equals(purpose)?"image/gif":"videoWallpaper".equals(purpose)?"video/*":image?"image/*":"*/*").addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(i,PICK);}catch(ActivityNotFoundException e){pickup="";toast("设备没有文件选择器");}
    }
    void camera(){
        pickup="avatar";pickPerson=editor==null?0:editor.who;hideKeyboard();
        try{
            cameraFile=MediaFiles.capture(this);Uri output=MediaFiles.share(this,cameraFile,true);
            Intent capture=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,output)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
            capture.setClipData(ClipData.newRawUri("camera",output));
            startActivityForResult(capture,CAMERA);
        }catch(Exception e){if(cameraFile!=null)cameraFile.delete();cameraFile=null;pickup="";toast("设备没有可用的相机应用");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==INSTALL){
            File file=pendingApk;pendingApk=null;
            if(file!=null && getPackageManager().canRequestPackageInstalls())install(file);
            else if(file!=null)toast("尚未允许从 kkAI 安装应用，可在更新页重试");
            return;
        }
        if(request!=PICK&&request!=CAMERA)return;
        final File photo=request==CAMERA?cameraFile:null;cameraFile=null;
        final String purpose=pickup;final int pid=pickPerson;pickup="";
        if(result!=RESULT_OK){if(photo!=null)photo.delete();return;}
        Uri uri=photo!=null?MediaFiles.share(this,photo,true):data==null?null:data.getData();
        if(uri==null||purpose.isEmpty())return;
        Editor owner=editor;
        work(()->{try{return "gifWallpaper".equals(purpose)?MediaFiles.importGif(this,uri):"videoWallpaper".equals(purpose)?MediaFiles.importVideo(this,uri):MediaFiles.importDocument(this,uri,!"attachment".equals(purpose));}
            finally{if(photo!=null){revokeUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);photo.delete();}}},
            (f,error)->{
            if(error!=null){toast(Timeline.preview(error,150));return;}
            if("avatar".equals(purpose)&&owner!=null&&owner==editor&&owner.who==pid){
                if(!owner.avatar.equals(owner.originalAvatar))MediaFiles.remove(this,owner.avatar);
                owner.avatar=f.ref;if(is("edit"))render(0);
            }else if("userAvatar".equals(purpose)){
                changeUserAvatar(f.ref);
            }else if("wallpaper".equals(purpose)||"videoWallpaper".equals(purpose)||"gifWallpaper".equals(purpose)){
                changeBackground(purpose,f.ref);
            }else if("attachment".equals(purpose)||"chatImage".equals(purpose)){
                Store.Person p=store.get(pid);
                if(p==null){MediaFiles.remove(this,f.ref);return;}
                MediaFiles.remove(this,p.draftRef);p.draftRef=f.ref;p.draftName=f.name;p.draftMime=f.mime;save();
                if(onChat(pid))chat.refreshAttachment();
            }else MediaFiles.remove(this,f.ref);
        });
    }
    void viewFile(String name,String mime,String ref){
        try{
            Uri uri=MediaFiles.share(this,MediaFiles.file(this,ref),false).buildUpon().appendQueryParameter("display",name).build();
            Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri(name,uri));startActivity(i);
        } catch(ActivityNotFoundException e){toast("设备没有可打开此文件的应用");}
        catch(RuntimeException e){toast("文件已不可用");}
    }
    void install(File apk){
        try{
            if(!getPackageManager().canRequestPackageInstalls()){
                pendingApk=apk;startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())),INSTALL);
            }else Updates.install(this,apk);
        }catch(Exception e){toast("安装器未打开："+Timeline.preview(String.valueOf(e.getMessage()),100));}
    }
}

