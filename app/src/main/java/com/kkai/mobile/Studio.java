package com.kkai.mobile;

import android.content.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.UUID;

final class Studio {
    final MainActivity a;
    final SharedPreferences prefs;
    final Session image=new Session(false), movie=new Session(true);
    Studio(MainActivity app){
        a=app;prefs=a.getSharedPreferences("media-models",Context.MODE_PRIVATE);
    }
    void show(){
        a.top(L.t("更多模型"),a.backButton(),null);
        LinearLayout body=a.formBody();
        for(Session s:new Session[]{image,movie}){
            GlassUi u=a.u;
            String model=s.get("model");
            LinearLayout row=u.row();u.surface(row,27,0,2);row.setPadding(u.dp(20),u.dp(19),u.dp(10),u.dp(19));
            LinearLayout labels=u.col();
            labels.addView(u.text(s.title(),22,u.ink,true),u.lp(-1,-2));u.space(labels,8);
            TextView meta=u.text(s.job!=null?L.t("生成中…"):model.isEmpty()?(s.video?"/v1/videos":"/v1/images/generations"):model,13,u.secondary,false);
            meta.setMaxLines(2);meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(meta,u.lp(-1,-2));u.space(labels,13);
            LinearLayout link=u.row();int tint=s.video?(u.dark?0xffcebfff:0xff6341be):u.accent;
            link.addView(u.text(s.get("address").isEmpty()?L.t("模型设置"):L.t("画面描述"),14,tint,true));
            link.addView(new GlassUi.Icon(a,"next",tint),u.lp(17,17));
            labels.addView(link);
            row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            row.addView(new StudioArt(a,s.video),u.lp(112,105));
            u.click(row,27,()->a.open(s.route,0));
            body.addView(row,u.lp(-1,-2));u.space(body,14);
        }
        body.addView(a.u.text(L.t("长按 AI 回复可以起草提示词。图片和视频服务只会收到确认后的画面描述。"),13,a.u.secondary,false));
    }
    void close(){for(Session s:new Session[]{image,movie})if(s.job!=null)s.job.cancel();}
    final class Session {
        final boolean video;
        final String route;
        MediaApi job;
        ScenePrompt scene;
        void fromReply(Store.Person p,Timeline.Msg reply){
            if(!a.onChat(p.id)||p.chat.find(reply.id)!=reply)return;
            if(job!=null){a.toast(L.t("请等待当前生成任务结束"));return;}
            if(!a.configured()){a.needsApi();return;}
            scene=new ScenePrompt(p,reply,video);message="";
            a.open(route,p.id);
        }
        void compose(LinearLayout body,ScenePrompt selected,EditText idea,TextView run,boolean busy){
            GlassUi u=a.u;
            LinearLayout citation=u.col();u.surface(citation,20,1,0);u.pad(citation,15,13);
            TextView source=u.text(selected.name,13,u.accent,true);
            citation.addView(source);u.space(citation,5);
            TextView quote=u.text(Timeline.preview(selected.quote,96),14,u.secondary,false);
            quote.setMaxLines(3);quote.setEllipsize(android.text.TextUtils.TruncateAt.END);citation.addView(quote);
            body.addView(citation,u.lp(-1,-2));u.space(body,16);
            LinearLayout header=u.row();
            header.addView(new GlassUi.Icon(a,"spark",u.accent),u.lp(20,20));
            TextView title=u.text(L.t("AI 提示词"),16,u.ink,true);u.pad(title,7,0);
            header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            TextView retry=u.action(L.t("重写"),0,()->{});header.addView(retry,u.lp(-2,46));
            body.addView(header,u.lp(-1,-2));u.space(body,7);
            body.addView(idea,u.lp(-1,-2));u.space(body,7);
            TextView note=u.text(L.t("可先修改，点生成后才会提交给媒体模型。"),13,u.secondary,false);
            note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            body.addView(note,u.lp(-1,-2));u.space(body,16);
            if(busy){retry.setVisibility(View.GONE);return;}
            final View screen=a.page;
            Runnable write=()->{
                if(!retry.isEnabled()||screen!=a.page)return;
                String address=a.store.address,model=a.store.model,language=L.directive();
                String key;
                try{key=a.apiKey();}catch(Exception ex){note.setText(L.t("API Key 读取失败，请重新保存 API 设置。"));return;}
                Reasoning.Config config=a.store.reasoning;
                String original=idea.getText().toString();
                selected.requested=true;
                retry.setEnabled(false);run.setEnabled(false);run.setAlpha(.52f);
                note.setText(L.t("正在结合上下文写提示词…"));note.setTextColor(u.accent);
                a.work(()->selected.write(address,key,model,language,config),(result,error)->{
                    if(a.page!=screen||scene!=selected)return;
                    retry.setEnabled(true);run.setEnabled(true);run.setAlpha(1);
                    if(error!=null){note.setTextColor(u.red);note.setText(Timeline.preview(error,150));return;}
                    if(!idea.getText().toString().equals(original)){
                        note.setText(L.t("草稿有新改动，已保留你的编辑。"));return;
                    }
                    idea.setText(result);idea.setSelection(0);idea.scrollTo(0,0);
                    note.setTextColor(u.secondary);note.setText(L.t("可先修改，点生成后才会提交给媒体模型。"));
                    if(a.animate()){idea.setAlpha(.35f);idea.animate().alpha(1).setDuration(300).start();}
                });
            };
            u.click(retry,20,write);
            if(!selected.requested)write.run();
        }
        String prompt="",message="";
        Session(boolean film){video=film;route=film?"movie":"image";}
        String title(){return L.t(video?"生视频":"生图");}
        String get(String key){return prefs.getString(route+key,"");}
        void show(){
            GlassUi u=a.u;
            ScenePrompt selected=a.place.who>0?scene:null;
            if(selected==null)scene=null;
            a.top(selected==null?title():L.t(video?"视频创作":"图片创作"),a.backButton(),null);
            LinearLayout body=a.formBody();
            LinearLayout fields=u.col();
            boolean busy=job!=null;
            String saved=get("address");
            EditText address=a.input("192.168.1.8:8080  /  https://…",saved,1,2048,false);
            EditText model=a.input(video?"video-model":"image-model",get("model"),1,160,false);
            EditText key=a.input(L.t("无鉴权可留空"),"",1,2048,true);
            String sealed=get("key");
            if(!sealed.isEmpty())try{key.setText(Secret.open(sealed));}catch(Exception ex){message="密钥读取失败，请重新填写";}
            a.watch(address,value->{if(!saved.equals(value.trim())&&!sealed.isEmpty()&&key.getText().length()>0)key.setText("");});
            a.label(fields,L.t("服务地址或 IP"),L.t("支持局域网和公网。可填根地址、/v1 或完整接口路径。公网请用 HTTPS。"),address);
            a.label(fields,L.t("模型 ID"),L.t("使用服务端默认模型时可留空"),model);
            a.label(fields,"API Key",null,key);
            EditText idea=a.personaField(L.t(video?"描述主体、动作和镜头变化":"描述主体、构图和光线"),selected==null?prompt:selected.draft,selected==null?4:6,4000);
            a.watch(idea,value->{if(selected==null)prompt=value;else selected.draft=value;});
            TextView status=u.text(message,13,u.secondary,false);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            String caption=busy?L.t("停止等待"):L.t(video?"生成视频":"生成图片");
            TextView run=u.action(caption,busy?3:2,()->{});
            if(selected!=null)compose(body,selected,idea,run,busy);
            if(!saved.isEmpty()){
                fields.setVisibility(View.GONE);
                LinearLayout summary=a.row("key",get("model").isEmpty()?L.t("模型设置"):Timeline.preview(get("model"),28),Timeline.preview(saved,48),false);
                u.click(summary,17,()->{
                    if(busy)return;
                    if(a.animate())android.transition.TransitionManager.beginDelayedTransition(body,new android.transition.AutoTransition().setDuration(190));
                    fields.setVisibility(fields.getVisibility()==View.GONE?View.VISIBLE:View.GONE);
                });
                body.addView(summary,u.lp(-1,-2));u.space(body,14);
            }
            fields.addView(u.action(L.t("保存配置"),0,()->{
                if(!run.isEnabled()){a.toast(L.t("正在结合上下文写提示词…"));return;}
                submit(address,model,key,idea,false,status);
            }),u.lp(-1,-2));u.space(fields,18);
            body.addView(fields,u.lp(-1,-2));
            idea.setEnabled(!busy);
            if(selected==null)a.label(body,L.t("画面描述"),null,idea);
            u.click(run,17,()->{
                if(job!=null){job.cancel();run.setEnabled(false);status.setText(L.t("正在停止等待，服务端可能仍会执行。"));return;}
                submit(address,model,key,idea,true,status);
            });
            LinearLayout footer=u.col();footer.setPadding(u.dp(18),u.dp(4),u.dp(18),u.dp(12));
            status.setGravity(Gravity.CENTER);status.setMaxLines(3);status.setEllipsize(android.text.TextUtils.TruncateAt.END);
            footer.addView(status,u.lp(-1,-2));u.space(footer,6);
            footer.addView(run,u.lp(-1,-2));a.page.addView(footer,u.lp(-1,-2));
            if(busy){
                ProgressBar progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
                progress.setIndeterminate(true);footer.addView(progress,u.lp(-1,12));
            }
            String ref=get("result");
            if(!ref.isEmpty()&&MediaFiles.file(a,ref).isFile())preview(body,ref);
            body.setFocusableInTouchMode(true);body.requestFocus();
        }
        void submit(EditText address,EditText model,EditText key,EditText idea,boolean generate,TextView status){
            String url=address.getText().toString().trim(),id=model.getText().toString().trim(),raw=key.getText().toString().trim();
            String text=idea.getText().toString().trim();
            java.net.URI endpoint;
            try{endpoint=MediaApi.endpoint(url,video);}
            catch(IllegalArgumentException bad){status.setText(L.t(bad.getMessage()));a.toast(L.t(bad.getMessage()));return;}
            if(generate&&text.isEmpty()){status.setText(L.t("请先写下画面描述"));return;}
            Runnable save=()->{
                if(job!=null||!a.is(route))return;
                try{
                    String cipher=Secret.seal(raw);
                    if(!prefs.edit().putString(route+"address",url).putString(route+"model",id).putString(route+"key",cipher).commit())throw new IOException();
                }catch(Exception ex){a.toast(L.t("保存失败，请重试"));return;}
                a.hideKeyboard();
                if(!generate){message=L.t("配置已保存");a.render(0);return;}
                start(url,raw,id,text);
            };
            if(generate&&"http".equals(endpoint.getScheme())&&(!raw.isEmpty()||!AiApi.isLocalHttpHost(endpoint.getHost())))
                a.confirm(L.t("使用明文 HTTP？"),L.t("描述和密钥可能被网络中的其他人看到。建议改用 HTTPS。"),L.t("继续"),save);
            else save.run();
        }
        void start(String url,String key,String model,String text){
            MediaApi task=new MediaApi();job=task;message=L.t("生成中…");a.render(0);
            a.work(()->{
                File tmp=File.createTempFile("render-",".part",MediaFiles.directory(a,false));
                try{
                    String ext=task.generate(url,key,model,text,video,tmp);
                    if(!video){
                        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
                        BitmapFactory.decodeFile(tmp.getPath(),bounds);
                        if(bounds.outWidth<=0||bounds.outHeight<=0)throw new IOException("图片无法解码");
                    }
                    String ref=UUID.randomUUID()+"."+ext;
                    File target=MediaFiles.file(a,ref);
                    if(!tmp.renameTo(target)){
                        try{java.nio.file.Files.copy(tmp.toPath(),target.toPath());}
                        catch(IOException failed){target.delete();throw new IOException("无法保存生成结果");}
                    }
                    return ref;
                }finally{tmp.delete();}
            },(ref,error)->{
                job=null;
                if(task.cancelled()){
                    if(ref!=null)MediaFiles.remove(a,ref);
                    message=L.t("已停止等待");
                }else if(error!=null)message=Timeline.preview(error,160);
                else{
                    String old=get("result");
                    if(prefs.edit().putString(route+"result",ref).commit()){
                        MediaFiles.remove(a,old);message=L.t("生成完成");
                    }else{MediaFiles.remove(a,ref);message=L.t("保存失败，请重试");}
                }
                if(a.is(route))a.render(0);
                else{if(a.is("models"))a.render(0);a.toast(title()+" · "+message);}
            });
        }
        void preview(LinearLayout body,String ref){
            GlassUi u=a.u;
            File file=MediaFiles.file(a,ref);
            Uri uri=MediaFiles.share(a,file,false);
            String mime=a.getContentResolver().getType(uri);
            u.space(body,16);
            body.addView(u.text(L.t("最近一次结果 · 再次生成成功后会替换"),12,u.secondary,false));
            u.space(body,8);
            if(!video){
                BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(file.getPath(),opt);
                opt.inSampleSize=1;
                while(Math.max(opt.outHeight,opt.outWidth)/opt.inSampleSize>1200)opt.inSampleSize*=2;
                opt.inJustDecodeBounds=false;
                Bitmap bmp=BitmapFactory.decodeFile(file.getPath(),opt);
                if(bmp!=null){
                    ImageView image=new ImageView(a);image.setImageBitmap(bmp);image.setAdjustViewBounds(true);image.setMaxHeight(u.dp(300));
                    image.setContentDescription(L.t("查看图片"));image.setBackground(u.rounded(u.active,16));image.setClipToOutline(true);
                    u.click(image,16,()->a.viewFile(ref,mime,ref));body.addView(image,u.lp(-1,-2));u.space(body,8);
                    if(a.animate()){image.setAlpha(.3f);image.animate().alpha(1).setDuration(250).start();}
                }
            }
            LinearLayout actions=u.row();
            actions.addView(u.action(L.t(video?"播放视频":"查看图片"),0,()->a.viewFile(ref,mime,ref)),new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-2,1);right.leftMargin=u.dp(10);
            actions.addView(u.action(L.t("分享"),0,()->{
                Intent send=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                send.setClipData(ClipData.newRawUri(ref,uri));a.startActivity(Intent.createChooser(send,L.t("分享")));
            }),right);
            body.addView(actions,u.lp(-1,-2));
            body.addView(u.action(L.t("删除结果"),3,()->a.confirm(L.t("删除结果"),L.t("将删除本机保存的这份文件。"),L.t("删除"),()->{
                if(ref.equals(get("result"))&&prefs.edit().remove(route+"result").commit()){
                    MediaFiles.remove(a,ref);message="";a.render(0);
                }
            })),u.lp(-1,-2));
        }
    }
}
