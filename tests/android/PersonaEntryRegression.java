package com.kkai.mobile;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "zh-rCN-w360dp-h780dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PersonaEntryRegression {
    private View find(View view, Predicate<View> predicate) {
        if (predicate.test(view)) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), predicate);
                if (match != null) return match;
            }
        }
        return null;
    }

    private View title(View view, String label) {
        return find(view, child -> child instanceof TextView
            && label.contentEquals(((TextView) child).getText()));
    }

    private View description(View view, String label) {
        return find(view, child -> label.contentEquals(
            child.getContentDescription() == null ? "" : child.getContentDescription()));
    }

    private View target(View view) {
        assertNotNull(view);
        while (!view.isClickable()) view = (View) view.getParent();
        return view;
    }

    private ActivityController<MainActivity> offlineActivity(){
        ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class);
        ctl.get().channel=()->null;
        return ctl.setup();
    }

    private void idle() {
        ShadowLooper.idleMainLooper(550, TimeUnit.MILLISECONDS);
    }

    private void draw(MainActivity activity) {
        draw(activity,360,780,activity.place.kind+activity.tab+(activity.store.dark?"dark":""));
    }

    private void draw(MainActivity activity,int w,int h,String name) {
        View stage = activity.stage;
        stage.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        stage.layout(0, 0, w, h);
        Bitmap snapshot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        stage.draw(new Canvas(snapshot));
        if(Boolean.getBoolean("kkai.screenshots"))try(java.io.FileOutputStream f=new java.io.FileOutputStream("shot-"+name+".png")){
            snapshot.compress(Bitmap.CompressFormat.PNG,100,f);
        }catch(Exception e){throw new RuntimeException(e);}
        snapshot.recycle();
    }

    private void await(java.util.function.BooleanSupplier until) throws Exception {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
        while(!until.getAsBoolean() && System.nanoTime()<end){Thread.sleep(35);ShadowLooper.idleMainLooper(80,TimeUnit.MILLISECONDS);}
        assertTrue(until.getAsBoolean());
        idle();
    }
    private void overlay(MainActivity app,String name) throws Exception {
        View panel=ShadowDialog.getLatestDialog().getWindow().getDecorView();
        panel.measure(View.MeasureSpec.makeMeasureSpec(334,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(748,View.MeasureSpec.AT_MOST));
        panel.layout(0,0,334,panel.getMeasuredHeight());
        Bitmap bmp=Bitmap.createBitmap(360,780,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bmp);app.stage.draw(canvas);
        canvas.drawColor(0x4a0f263a);canvas.translate(13,(780-panel.getHeight())/(name.equals("update")?2:1)-12);
        panel.draw(canvas);
        if(Boolean.getBoolean("kkai.screenshots"))try(java.io.FileOutputStream f=new java.io.FileOutputStream("shot-"+name+".png")){bmp.compress(Bitmap.CompressFormat.PNG,100,f);}
    }
    @Test public void menuWritesContextToDraftOnly() throws Exception{
        java.util.List<String> media=new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.List<String> requests=new java.util.concurrent.CopyOnWriteArrayList<>();
        HttpServer backend=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        backend.createContext("/v1/chat/completions",e->{
            requests.add(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            byte[] answer="{\"choices\":[{\"message\":{\"content\":\"山间电台，深蓝夜幕下亮着一盏橙灯。\"}}]}".getBytes(StandardCharsets.UTF_8);
            e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,answer.length);
            try(java.io.OutputStream out=e.getResponseBody()){out.write(answer);}
        });
        for(String path:new String[]{"/v1/images/generations","/v1/videos"})backend.createContext(path,e->{
            media.add(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            e.sendResponseHeaders(400,-1);e.close();
        });
        backend.start();
        try(ActivityController<MainActivity> ctl=offlineActivity()){
            MainActivity a=ctl.get();a.store.model="chat-local";a.store.address="http://127.0.0.1:"+backend.getAddress().getPort();
            Store.Person p=a.store.create();p.name="云岚";
            a.store.create().chat.send("别的联系人","","","");
            p.chat.send("去山上听电台好吗？","secret.pdf","application/pdf","");p.chat.reply(p.chat.last().id,"晚霞散了，窗里还有一盏灯。");
            p.chat.send("之后的内容","","","");
            a.openChat(p.id);idle();draw(a);
            title(a.page,"去山上听电台好吗？").performLongClick();idle();
            Dialog self=ShadowDialog.getLatestDialog();assertNull(title(self.getWindow().getDecorView(),"生成图片"));self.dismiss();idle();
            for(boolean video:new boolean[]{false,true}){
                assertTrue(title(a.page,"晚霞散了，窗里还有一盏灯。").performLongClick());idle();
                View menu=ShadowDialog.getLatestDialog().getWindow().getDecorView();
                assertNotNull(title(menu,"生成视频"));assertNotNull(title(menu,"生成图片"));
                overlay(a,"actions");
                target(title(menu,video?"生成视频":"生成图片")).performClick();idle();
                await(()->a.is(video?"movie":"image")&&title(a.page,"山间电台，深蓝夜幕下亮着一盏橙灯。")!=null);
                draw(a);
                String sent=requests.get(requests.size()-1);
                assertTrue(sent.contains("去山上听电台好吗")&&sent.contains("晚霞散了")&&sent.contains(video?"视频":"图片"));
                assertFalse(sent.contains("之后的内容")||sent.contains("secret.pdf")||sent.contains("别的联系人"));
                assertEquals(3,p.chat.messages.size());
                assertTrue(title(a.page,"山间电台，深蓝夜幕下亮着一盏橙灯。") instanceof EditText);
                assertNull(a.studio.image.job);assertNull(a.studio.movie.job);
                int n=video?1:0;
                assertEquals(n,media.size());
                draw(a,320,390,"compact");
                View generate=find(a.page,v->v instanceof android.widget.Button&&(video?"生成视频":"生成图片").contentEquals(((TextView)v).getText()));
                assertTrue(generate.getGlobalVisibleRect(new android.graphics.Rect()));
                EditText writing=(EditText)title(a.page,"山间电台，深蓝夜幕下亮着一盏橙灯。");
                target(title(a.page,"重写")).performClick();
                writing.setText("只要橙灯");
                await(()->title(a.page,"草稿有新改动，已保留你的编辑。")!=null);
                assertEquals("只要橙灯",writing.getText().toString());
                ((EditText)description(a.page,"192.168.1.8:8080  /  https://…")).setText(a.store.address);
                generate.performClick();idle();
                await(()->a.studio.image.job==null&&a.studio.movie.job==null&&media.size()>n);
                org.json.JSONObject payload=new org.json.JSONObject(media.get(n));
                assertEquals(1,payload.length());assertEquals("只要橙灯",payload.getString("prompt"));
                a.goBack();idle();assertTrue(a.onChat(p.id));
            }
            assertEquals(4,requests.size());
        }finally{backend.stop(0);}
    }
    @Test public void updatePromptOnLaunch() throws Exception{
        HttpServer backend=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        java.util.concurrent.atomic.AtomicInteger version=new java.util.concurrent.atomic.AtomicInteger(31);
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        backend.createContext("/latest.json",e->{
            calls.incrementAndGet();
            String data="{\"versionCode\":"+version.get()+",\"versionName\":\"2.8.0\",\"notes\":\"提升聊天体验，新增更多模型和液态玻璃导航。\",\"sha256\":\""+"b".repeat(64)+"\",\"apkUrl\":\"next.apk\",\"apkFileName\":\"next.apk\"}";
            byte[] bytes=data.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,bytes.length);
            try(java.io.OutputStream out=e.getResponseBody()){out.write(bytes);}
        });
        backend.start();
        try{
            for(int step=0;step<4;step++){
                version.set(new int[]{31,31,32,1}[step]);
                try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class)){
                    MainActivity a=ctl.get();
                    MainActivity.Work<Updates.Release> feed=()->Updates.latest("http://127.0.0.1:"+backend.getAddress().getPort()+"/latest.json");
                    a.channel=feed;
                    int before=calls.get();ctl.setup().windowFocusChanged(true);idle();draw(a);
                    await(()->calls.get()>before);Thread.sleep(125);idle();
                    Dialog d=ShadowDialog.getLatestDialog();
                    if(step==1||step==3){
                        assertTrue(d==null||!d.isShowing());
                        if(step==1){
                            a.open("update",0);idle();
                            await(()->title(a.page,"下载并安装")!=null);
                        }
                        continue;
                    }
                    assertNotNull(d);assertTrue(d.isShowing());View body=d.getWindow().getDecorView();
                    assertNotNull(title(body,"忽略"));assertNotNull(title(body,"更新"));overlay(a,"update");
                    if(step==0){target(title(body,"忽略")).performClick();idle();assertFalse(d.isShowing());}
                    if(step==2){
                        target(title(body,"更新")).performClick();
                        await(()->title(body,"更新")!=null&&title(body,"更新").isEnabled());
                        assertNull(a.pendingApk);d.dismiss();
                    }
                }
            }
        }finally{backend.stop(0);}
    }
    @Test public void dragNav() throws Exception {
        try(ActivityController<MainActivity> ctl=offlineActivity()){
            MainActivity a=ctl.get();idle();draw(a);
            View v=description(a.stage,"消息");assertNotNull(v);
            int[] xy=new int[2];v.getLocationInWindow(xy);int[] origin=new int[2];a.stage.getLocationInWindow(origin);xy[0]-=origin[0];xy[1]-=origin[1];
            long t=android.os.SystemClock.uptimeMillis();
            for(int i=0;i<=6;i++){
                android.view.MotionEvent ev=android.view.MotionEvent.obtain(t,t+i*28,i==0?0:i==6?1:2,xy[0]+v.getWidth()*(.5f+i/3f),xy[1]+v.getHeight()/2f,0);
                a.stage.dispatchTouchEvent(ev);ev.recycle();ShadowLooper.idleMainLooper(25,TimeUnit.MILLISECONDS);
            }
            idle();assertEquals(2,a.tab);
        }
    }
    @Test public void scrollNarrow() throws Exception{
        try(ActivityController<MainActivity> ctl=offlineActivity()){
            MainActivity a=ctl.get();
            for(int i=0;i<21;i++){
                Store.Person p=a.store.create();p.name="夜航的听众与很长的名字 "+i;
                p.chat.send("沿着江边的路走一走，直到大雾吹散，远处还有一辆车。","","","");
            }
            for(boolean dark:new boolean[]{false,true}){
                a.store.dark=dark;a.render(0);idle();
                draw(a,320,610,"small");
                android.widget.ScrollView list=(android.widget.ScrollView)find(a.page,v->v instanceof android.widget.ScrollView);
                list.scrollTo(0,340);idle();
                draw(a,320,610,dark?"listDark":"list");
                assertTrue(list.canScrollVertically(1));
            }
        }
    }
    @Test public void conversations() throws Exception {
        try(ActivityController<MainActivity> ctl=offlineActivity()){
            MainActivity a=ctl.get();
            Store.Person person=a.store.create();person.name="林舟";
            person.chat.send("昨晚那首歌，叫什么名字？","","","");
            person.chat.send("我只记得前奏有一阵雨声。","","","");
            person.chat.reply(person.chat.last().id,"你听出来了？那是我在便利店门口录的。歌叫《夜航》。");
            Store.Person second=a.store.create();second.name="小满";second.chat.send("明天码头见。","","","");
            second.chat.reply(second.chat.last().id,"好，我带两杯热的。").unread=true;
            a.store.create().name="苏溪";
            a.render(0);idle();draw(a);draw(a,360,780,"messages");
            a.toTab(1);idle();draw(a);draw(a,360,780,"people");
            a.openChat(person.id);idle();draw(a);
            a.store.dark=true;a.render(0);idle();draw(a);
        }
    }
    @Test public void studioImageDownloadAndPersistence() throws Exception {
        HttpServer backend=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        backend.createContext("/v1/images/generations",e->{
            e.getRequestBody().close();
            byte[] bytes=java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+ip1sAAAAASUVORK5CYII=");
            e.getResponseHeaders().set("Content-Type","image/png");e.sendResponseHeaders(200,bytes.length);
            try(java.io.OutputStream out=e.getResponseBody()){out.write(bytes);}
        });
        backend.start();
        try(ActivityController<MainActivity> ctl=offlineActivity()){
            MainActivity a=ctl.get();a.open("image",0);idle();
            ((EditText)description(a.page,"192.168.1.8:8080  /  https://…")).setText("127.0.0.1:"+backend.getAddress().getPort());
            ((EditText)description(a.page,"描述主体、构图和光线")).setText("月亮");
            target(title(a.page,"生成图片")).performClick();idle();
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
            while(a.studio.image.job!=null&&System.nanoTime()<until){Thread.sleep(40);ShadowLooper.idleMainLooper();}
            assertEquals("生成完成",a.studio.image.message);
            assertTrue(MediaFiles.file(a,a.studio.image.get("result")).isFile());
            assertTrue(a.studio.movie.get("address").isEmpty());
            a.goBack();idle();a.open("image",0);idle();draw(a);
            assertNotNull(title(a.page,"分享"));
            assertNotNull(description(a.page,"查看图片"));
        }finally{backend.stop(0);}
    }
    @Test public void studio() throws Exception {
        try(ActivityController<MainActivity> ctl=offlineActivity()){
            MainActivity a=ctl.get();idle();draw(a);
            a.toTab(2);idle();draw(a);
            target(title(a.page,"更多模型")).performClick();idle();draw(a);
            target(title(a.page,"生图")).performClick();idle();draw(a);
            target(title(a.page,"生成图片")).performClick();idle();
            assertNotNull(title(a.page,"请填写服务地址"));
            a.goBack();idle();target(title(a.page,"生视频")).performClick();idle();draw(a);
            assertNotNull(title(a.page,"生成视频"));
        }
    }
    private View sheet(MainActivity app) {
        app.toTab(1);
        idle();
        assertTrue(target(description(app.page, "新建人设")).performClick());
        idle();
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());
        return dialog.getWindow().getDecorView();
    }

    @Test public void rendersAndGeneratesWithLocalFixture() throws Exception {
        HttpServer backend = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        backend.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().close();
            byte[] payload = ("{\"choices\":[{\"message\":{\"content\":"
                + "\"{\\\"name\\\":\\\"电台主持人\\\",\\\"persona\\\":\\\"深夜主持节目。\\\",\\\"examples\\\":\\\"晚上好。\\\"}\"}}]}")
                .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(200, payload.length);
            try (java.io.OutputStream output = exchange.getResponseBody()) { output.write(payload); }
        });
        backend.start();
        try (ActivityController<MainActivity> ctl = offlineActivity()) {
            MainActivity app = ctl.get();
            View options = sheet(app);
            assertTrue(target(title(options, "AI 写人设")).performClick());
            idle();
            assertTrue(app.is("generate"));
            draw(app);
            View submit = target(title(app.page, "生成人设"));
            assertTrue(submit.performClick());
            assertNotNull(title(app.page, "先写一点想法再生成。"));
            ScrollEditor input = (ScrollEditor) description(app.page, "例如：一位午夜电台主持人，与旧识重逢，语气亲密又克制");
            assertNotNull(input);
            assertTrue(input.isVerticalScrollBarEnabled());
            assertFalse(input.isScrollbarFadingEnabled());
            input.requestFocus();
            input.setText(String.join("\n", java.util.Collections.nCopies(20, "午夜电台")));
            draw(app);
            assertTrue(input.overflow() > 0);
            input.setText("午夜电台");
            assertTrue(submit.performClick());
            assertTrue(ShadowDialog.getLatestDialog().isShowing());
            ShadowDialog.getLatestDialog().dismiss();
            idle();
            app.store.address = "http://127.0.0.1:" + backend.getAddress().getPort() + "/v1";
            app.store.model = "persona-fixture";
            assertTrue(submit.performClick());
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(6);
            while (app.is("generate") && System.nanoTime() < until) {
                Thread.sleep(30);
                ShadowLooper.idleMainLooper();
            }
            assertTrue("Actual status: " + ((TextView) submit).getText(), app.is("edit"));
            assertEquals("电台主持人", app.editor.name);
            assertEquals("深夜主持节目。", app.editor.persona);
            assertEquals("晚上好。", app.editor.examples);
            ((EditText)description(app.page,"性格、背景和说话方式")).setText("保留我的改动");
            target(title(app.page,"AI 润色")).performClick();
            until=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
            while(title(app.page,"撤销上次修改")==null&&System.nanoTime()<until){
                Thread.sleep(40);ShadowLooper.idleMainLooper();
            }
            target(title(app.page,"撤销上次修改")).performClick();idle();
            assertEquals("保留我的改动",app.editor.persona);
            draw(app);
            app.goBack();
            idle();
            assertTrue(app.is("home"));
            assertEquals(1, app.tab);
        } finally {
            backend.stop(0);
        }
    }

    @Test public void manualFormAndOriginalIdeaBothDraw() {
        try (ActivityController<MainActivity> ctl = offlineActivity()) {
            MainActivity app = ctl.get();
            View options = sheet(app);
            assertTrue(target(title(options, "手动添加")).performClick());
            idle();
            assertTrue(app.is("edit"));
            draw(app);
            app.goBack();
            idle();
            assertTrue(app.is("home"));
            options = sheet(app);
            assertTrue(target(title(options, "AI 写人设")).performClick());
            idle();
            EditText idea = (EditText) description(app.page, "例如：一位午夜电台主持人，与旧识重逢，语气亲密又克制");
            idea.setText("原始想法");
            assertTrue(target(title(app.page, "用原想法继续编辑")).performClick());
            idle();
            assertTrue(app.is("edit"));
            assertEquals("原始想法", app.editor.persona);
            draw(app);
        }
    }
}
