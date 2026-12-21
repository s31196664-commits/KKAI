package com.kkai.mobile;

import android.graphics.Color;
import android.os.Build;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.text.Collator;
import java.text.DateFormat;
import java.util.*;

final class HomePages {
    final MainActivity a;
    GlassUi u;
    String query="";
    boolean searching=false;
    LinearLayout list;
    ScrollView scroll;
    FrameLayout holder;
    TextView indexTip;
    final TreeMap<String,View> indexes=new TreeMap<>();
    final Collator zh=Collator.getInstance(Locale.SIMPLIFIED_CHINESE);
    static final String LETTERS="↑ABCDEFGHIJKLMNOPQRSTUVWXYZ#";
    HomePages(MainActivity a){this.a=a;}
    void show(int tab){
        u=a.u;
        LinearLayout actions=u.row();
        if(tab!=2){
            if(searching)actions.addView(u.iconButton("close",L.t("关闭搜索"),()->{query="";searching=false;a.hideKeyboard();a.render(0);}),u.lp(48,48));
            else{
                actions.addView(u.iconButton("search",L.t("搜索"),()->{searching=true;a.render(0);}),u.lp(48,48));
                if(tab==0){
                    LinearLayout.LayoutParams pad=u.lp(48,48);pad.leftMargin=u.dp(8);
                    actions.addView(u.iconButton("plus",L.t("新建"),()->a.choose(L.t("新建"),
                        new MainActivity.Choice(L.t("新建人设"),"people",()->a.edit(null)),
                        new MainActivity.Choice(L.t("AI 写人设"),"spark",()->a.startGenerate()),
                        new MainActivity.Choice(L.t("生成图片"),"photo",()->a.open("image",0)),
                        new MainActivity.Choice(L.t("生成视频"),"film",()->a.open("movie",0)))),pad);
                }
                if(tab==1){
                    LinearLayout.LayoutParams plus=u.lp(48,48);plus.leftMargin=u.dp(7);
                    actions.addView(u.iconButton("plus",L.t("新建人设"),()->a.choose(L.t("新建人设"),
                        new MainActivity.Choice(L.t("手动添加"),"plus",()->a.edit(null)),
                        new MainActivity.Choice(L.t("AI 写人设"),"people",()->a.startGenerate()))),plus);
                }
            }
        }
        a.homeTop(tab==0?L.t("消息"):tab==1?L.t("联系人"):L.t("设置"),tab==2?null:actions);
        if(searching&&tab!=2){
            EditText filter=a.input(tab==0?L.t("搜索会话"):L.t("搜索联系人"),query,1,100,false);
            LinearLayout.LayoutParams p=u.lp(-1,-2);p.setMargins(u.dp(17),0,u.dp(17),u.dp(8));a.page.addView(filter,p);
            a.watch(filter,s->{query=s;populate(tab);});
            if(query.isEmpty()){
                filter.requestFocus();filter.postDelayed(()->{
                    if(filter.isAttachedToWindow())((InputMethodManager)a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE))
                        .showSoftInput(filter,InputMethodManager.SHOW_IMPLICIT);
                },120);
            }
        }
        holder=a.content();scroll=u.scroll();scroll.setVerticalFadingEdgeEnabled(true);scroll.setFadingEdgeLength(u.dp(30));
        FrameLayout.LayoutParams viewport=new FrameLayout.LayoutParams(-1,-1);
        // Fade the last row into the glass rim before it can cross the navigation labels.
        viewport.bottomMargin=u.dp(MainActivity.NAV_HEIGHT+3);
        holder.addView(scroll,viewport);
        list=u.col();list.setPadding(u.dp(14),u.dp(2),u.dp(tab==1?38:14),u.dp(28));
        scroll.addView(list,new ScrollView.LayoutParams(-1,-2));
        if(tab==1)addIndex();
        populate(tab);
        a.nav();
    }
    void populate(int tab){
        if(list==null)return;list.removeAllViews();indexes.clear();
        if(tab==0)messages();
        else if(tab==1)contacts();
        else settings();
    }
    void messages(){
        ArrayList<Store.Person> people=new ArrayList<>();
        for(Store.Person p:a.store.people){
            Timeline.Msg last=p.chat.last();
            if(last!=null){
                if(matches(p.name) || (!query.isEmpty() && p.chat.messages.stream().anyMatch(m->matches(m.summary()))))people.add(p);
            }
        }
        people.sort((l,r)->{
            int pin=Boolean.compare(r.pinned,l.pinned);if(pin!=0)return pin;
            return Long.compare(r.chat.last().when,l.chat.last().when);
        });
        if(people.isEmpty()){
            if(!query.trim().isEmpty()){empty("search",L.t("没有匹配的会话"),"试试其他联系人名字或消息内容。",null,null);return;}
            if(a.store.people.isEmpty())empty("chat",L.t("暂无消息"),L.t("添加联系人后，就可以开始聊天。"),L.t("添加人设"),()->a.edit(null));
            else empty("chat",L.t("还没有聊天记录"),L.t("打开联系人，选一个 AI 开始聊天。"),L.t("查看联系人"),()->a.toTab(1));
            return;
        }
        LinearLayout group=u.col();u.surface(group,26,0,1);list.addView(group,u.lp(-1,-2));
        for(Store.Person p:people){
            View item=personRow(p,p.chat.last(),()->a.openChat(p.id));
            group.addView(item,u.lp(-1,-2));
            item.setOnLongClickListener(v->{
                a.choose(p.name,new MainActivity.Choice(p.pinned?L.t("取消置顶"):L.t("置顶"),"pin",()->{p.pinned=!p.pinned;a.save();populate(0);}),
                    new MainActivity.Choice(L.t("删除聊天"),"close",()->clearHistory(p,()->populate(0)),true));return true;
            });
            if(p!=people.get(people.size()-1))line(group,78);
        }
    }
    void contacts(){
        TreeMap<String,ArrayList<Store.Person>> groups=new TreeMap<>((l,r)->l.equals(r)?0:l.equals("#")?1:r.equals("#")?-1:l.compareTo(r));
        for(Store.Person p:a.store.people)
            if(matches(p.name)||matches(p.number()))groups.computeIfAbsent(initial(p.name),x->new ArrayList<>()).add(p);
        if(groups.isEmpty()){
            empty("people",searching?L.t("没有匹配的联系人"):L.t("暂无联系人"),
                searching?L.t("可按名字或编号查找。"):L.t("点击右上角的＋添加，也可以先生成一份草稿。"),null,null);return;
        }
        if(!searching){
            LinearLayout quick=a.row("spark",L.t("AI 写人设"),null,false);
            u.click(quick,20,a::startGenerate);list.addView(quick,u.lp(-1,60));
        }
        for(Map.Entry<String,ArrayList<Store.Person>> group:groups.entrySet()){
            String key=group.getKey();
            group.getValue().sort((x,y)->zh.compare(x.name,y.name));
            TextView letter=u.text(key,13,u.secondary,true);
            letter.setPadding(u.dp(13),u.dp(15),0,u.dp(6));list.addView(letter,u.lp(-1,-2));indexes.put(key,letter);
            LinearLayout section=u.col();u.surface(section,21,1,0);list.addView(section,u.lp(-1,-2));
            for(Store.Person p:group.getValue()){
                section.addView(personRow(p,null,()->a.open("detail",p.id)),u.lp(-1,-2));
                if(p!=group.getValue().get(group.getValue().size()-1))line(section,70);
            }
        }
    }
    boolean matches(String value){return value.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));}
    String initial(String text){
        String trim=text.trim();if(trim.isEmpty())return "#";
        char direct=Character.toUpperCase(trim.charAt(0));
        if(direct>='A'&&direct<='Z')return String.valueOf(direct);
        String first=trim.substring(0,trim.offsetByCodePoints(0,1));
        String basic=java.text.Normalizer.normalize(first,java.text.Normalizer.Form.NFD);
        char normalized=Character.toUpperCase(basic.charAt(0));
        if(normalized>='A'&&normalized<='Z')return String.valueOf(normalized);
        if(Character.UnicodeScript.of(trim.codePointAt(0))==Character.UnicodeScript.HAN){
            if(Build.VERSION.SDK_INT>=29){
                try{
                    String latin=HanLatin.get(first);
                    if(!latin.isEmpty()){char ch=Character.toUpperCase(latin.charAt(0));if(ch>='A'&&ch<='Z')return String.valueOf(ch);}
                }catch(RuntimeException|LinkageError ignored){}
            }
            String cuts="阿芭擦搭蛾发噶哈击喀垃妈拿哦啪期然撒塌挖昔压匝", abc="ABCDEFGHJKLMNOPQRSTWXYZ";
            for(int i=cuts.length()-1;i>=0;i--)if(zh.compare(first,cuts.substring(i,i+1))>=0)return abc.substring(i,i+1);
            return "A";
        }
        return "#";
    }
    @android.annotation.TargetApi(29)
    private static final class HanLatin {
        private static final android.icu.text.Transliterator LATIN=android.icu.text.Transliterator.getInstance("Han-Latin; Latin-ASCII");
        static String get(String value){return LATIN.transliterate(value);}
    }
    void addIndex(){
        LinearLayout rail=u.col();rail.setGravity(Gravity.CENTER);if(u.glassWallpaper!=null)u.surface(rail,15,0,2);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(u.dp(26),-1,Gravity.RIGHT);
        lp.setMargins(0,u.dp(5),u.dp(6),u.dp(96));holder.addView(rail,lp);
        rail.setContentDescription(L.t("联系人首字母索引"));
        for(int i=0;i<LETTERS.length();i++){
            final String ch=LETTERS.substring(i,i+1);
            TextView mark=u.text(ch,10,u.accent,true);mark.setGravity(Gravity.CENTER);
            mark.setContentDescription(ch.equals("↑")?L.t("返回列表顶部"):L.t("转到 ")+ch);
            u.click(mark,9,()->jump(ch));rail.addView(mark,new LinearLayout.LayoutParams(-1,0,1));
        }
        rail.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN||e.getActionMasked()==MotionEvent.ACTION_MOVE){
                int i=Math.min(LETTERS.length()-1,Math.max(0,(int)(e.getY()*LETTERS.length()/Math.max(1,v.getHeight()))));
                jump(LETTERS.substring(i,i+1));return true;
            }
            return false;
        });
        for(int i=0;i<rail.getChildCount();i++)rail.getChildAt(i).setOnTouchListener((view,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE){
                float y=view.getTop()+event.getY();
                int at=Math.min(LETTERS.length()-1,Math.max(0,(int)(y*LETTERS.length()/Math.max(1,rail.getHeight()))));
                jump(LETTERS.substring(at,at+1));return true;
            }return false;
        });
        indexTip=u.text("",25,u.accent,true);indexTip.setGravity(Gravity.CENTER);u.surface(indexTip,17,2,6);
        indexTip.setVisibility(View.GONE);FrameLayout.LayoutParams tip=new FrameLayout.LayoutParams(u.dp(58),u.dp(58),Gravity.CENTER);
        holder.addView(indexTip,tip);
    }
    void jump(String wanted){
        String k=wanted;View hit=indexes.get(k);
        if(hit==null && !"↑".equals(k) && !"#".equals(k)){
            for(int i=LETTERS.indexOf(k)+1;i<LETTERS.length()&&hit==null;i++)hit=indexes.get(LETTERS.substring(i,i+1));
        }
        if("↑".equals(k))scroll.scrollTo(0,0);
        else if(hit!=null)scroll.scrollTo(0,hit.getTop());
        indexTip.setText(k);indexTip.setVisibility(View.VISIBLE);indexTip.setAlpha(1);indexTip.animate().cancel();
        TextView current=indexTip;
        if(a.animate())current.animate().alpha(0).setStartDelay(415).setDuration(130).withEndAction(()->current.setVisibility(View.GONE)).start();
        else current.postDelayed(()->current.setVisibility(View.GONE),460);
    }
    View personRow(Store.Person p,Timeline.Msg last,Runnable cb){
        LinearLayout row=u.row();u.pad(row,14,11);row.setMinimumHeight(u.dp(last==null?66:82));
        if(last!=null&&p.pinned){
            row.setBackground(u.rounded(u.active,16));
            row.setContentDescription(p.name+" · "+L.t("已置顶"));
        }
        int size=last==null?44:52;row.addView(a.avatar(p.name,p.avatar,size),u.lp(size,size));
        LinearLayout details=u.col();LinearLayout.LayoutParams dl=new LinearLayout.LayoutParams(0,-2,1);dl.leftMargin=u.dp(12);row.addView(details,dl);
        TextView title=u.text(p.name,17,u.ink,true);
        title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);details.addView(title,u.lp(-1,-2));
        if(last!=null){
            u.space(details,6);TextView desc=u.text(Timeline.preview(last.summary(),55),14,u.secondary,false);
            desc.setSingleLine(true);desc.setEllipsize(TextUtils.TruncateAt.END);details.addView(desc,u.lp(-1,-2));
            LinearLayout meta=u.col();meta.setGravity(Gravity.RIGHT);LinearLayout.LayoutParams ml=u.lp(-2,-2);ml.leftMargin=u.dp(12);row.addView(meta,ml);
            LinearLayout signal=u.row();signal.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);meta.addView(signal,u.lp(-2,-2));
            TextView when=u.text(time(last.when),11,u.faint,false);signal.addView(when,u.lp(-2,-2));
            if(p.chat.unread()>0){
                TextView dot=u.text(p.chat.unread()>99?"99+":Integer.toString(p.chat.unread()),11,Color.WHITE,true);
                dot.setGravity(Gravity.CENTER);dot.setMinWidth(u.dp(19));u.pad(dot,5,1);dot.setBackground(u.rounded(0xffeb455d,12));
                dot.setContentDescription(L.t("新消息"));u.space(meta,6);meta.addView(dot,u.lp(-2,19));
            }
            if(p.pinned){u.space(meta,4);meta.addView(new GlassUi.Icon(a,"pin",u.accent),u.lp(12,12));}
        }else row.addView(new GlassUi.Icon(a,"next",u.faint),u.lp(16,16));
        u.click(row,15,cb);return row;
    }
    String time(long date){
        if(date<=0)return "";
        Date value=new Date(date);
        Calendar t=Calendar.getInstance(), d=Calendar.getInstance();d.setTime(value);
        if(t.get(Calendar.YEAR)==d.get(Calendar.YEAR) && t.get(Calendar.DAY_OF_YEAR)==d.get(Calendar.DAY_OF_YEAR))
            return DateFormat.getTimeInstance(DateFormat.SHORT,L.locale()).format(value);
        if(t.get(Calendar.YEAR)==d.get(Calendar.YEAR))return new java.text.SimpleDateFormat("MM-dd",Locale.getDefault()).format(value);
        return new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.getDefault()).format(value);
    }
    void line(LinearLayout group,int start){
        View divider=new View(a);divider.setBackgroundColor(u.line);
        LinearLayout.LayoutParams l=u.lp(-1,1);l.leftMargin=u.dp(start);group.addView(divider,l);
    }
    void empty(String icon,String title,String copy,String action,Runnable cb){
        LinearLayout shell=u.col();shell.setGravity(Gravity.CENTER_HORIZONTAL);u.pad(shell,21,21);
        if(u.glassWallpaper!=null)u.surface(shell,26,0,2);
        LinearLayout.LayoutParams box=u.lp(-1,-2);box.topMargin=u.dp(71);
        FrameLayout badge=new FrameLayout(a);badge.setBackground(u.gradient(u.active,u.dark?0xff2a3959:0xffdaebff,31));
        badge.addView(new GlassUi.Icon(a,icon,u.accent),new FrameLayout.LayoutParams(u.dp(36),u.dp(36),Gravity.CENTER));
        shell.addView(badge,u.lp(82,82));u.space(shell,18);
        TextView label=u.text(title,21,u.ink,true);label.setGravity(Gravity.CENTER);
        shell.addView(label,u.lp(-1,-2));u.space(shell,7);
        TextView sub=u.text(copy,13,u.secondary,false);sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(u.dp(4),1);shell.addView(sub,u.lp(-1,-2));
        if(action!=null){u.space(shell,16);shell.addView(u.action(action,2,cb),u.lp(-2,48));}
        list.addView(shell,box);
    }
    LinearLayout settingsGroup;
    void group(){
        settingsGroup=u.col();u.surface(settingsGroup,24,0,1);list.addView(settingsGroup,u.lp(-1,-2));
    }
    void settings(){
        LinearLayout identity=u.row();u.pad(identity,11,9);
        if(u.glassWallpaper!=null)u.surface(identity,22,0,1);
        identity.addView(a.avatar(L.t("我"),a.store.userAvatar,64),u.lp(64,64));
        LinearLayout info=u.col();u.pad(info,16,0);
        info.addView(u.text(L.t("我的头像"),18,u.ink,true));u.space(info,5);
        info.addView(u.text(L.t("点击更换头像"),13,u.secondary,false));
        identity.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        identity.addView(new GlassUi.Icon(a,"camera",u.accent),u.lp(23,23));
        u.click(identity,22,()->a.pick("userAvatar",0,true));
        list.addView(identity,u.lp(-1,-2));u.space(list,17);
        group();
        setting("key",L.t("API 设置"),a.store.model.isEmpty()?null:Timeline.preview(a.store.model,27),"api");
        setting("spark",L.t("更多模型"),L.t("生图 · 生视频"),"models");
        u.space(list,15);group();
        setting("settings",L.t("通用设置"),null,"general");
        setting("palette",L.t("外观"),null,"theme");
        u.space(list,15);group();
        setting("info",L.t("关于我们"),null,"about");
        setting("update",L.t("检查更新"),ReleaseChannel.name(a),"update");
    }
    void setting(String icon,String name,String sub,String key){
        LinearLayout row=a.row(icon,name,sub,false);u.click(row,17,()->a.open(key,0));
        row.setBackground(null);u.pad(row,15,11);
        if(settingsGroup.getChildCount()>0)line(settingsGroup,64);
        settingsGroup.addView(row,u.lp(-1,-2));
    }
    void detail(Store.Person p){
        u=a.u;a.top(L.t("联系人详情"),a.backButton(),null);LinearLayout body=a.formBody();
        LinearLayout profile=u.row();u.pad(profile,17,20);u.surface(profile,25,1,2);
        profile.addView(a.avatar(p.name,p.avatar,70),u.lp(70,70));
        LinearLayout name=u.col();LinearLayout.LayoutParams pl=new LinearLayout.LayoutParams(0,-2,1);pl.leftMargin=u.dp(17);
        profile.addView(name,pl);
        name.addView(u.text(p.name,23,u.ink,true),u.lp(-1,-2));u.space(name,6);
        name.addView(u.text(L.t("人设编号  ")+p.number(),13,u.secondary,false),u.lp(-1,-2));
        body.addView(profile,u.lp(-1,-2));u.space(body,18);
        detailAction(body,"chat",L.t("发消息"),false,()->a.openChat(p.id));
        detailAction(body,"people",L.t("编辑人设"),false,()->a.edit(p));
        if(!p.chat.messages.isEmpty())detailAction(body,"close",L.t("清除聊天记录"),true,()->clearHistory(p,()->a.render(0)));
        detailAction(body,"close",L.t("删除人设"),true,()->{
            if(a.busy.containsKey(p.id)){a.toast(L.t("请等当前回复完成后再删除"));return;}
            a.confirm(L.t("删除人设？"),"「"+p.name+"」和与该联系人的全部聊天将被删除。",L.t("删除人设"),()->{
                for(Timeline.Msg m:p.chat.messages)MediaFiles.remove(a,m.ref);
                MediaFiles.remove(a,p.avatar);MediaFiles.remove(a,p.draftRef);
                a.store.people.remove(p);a.chatError.remove(p.id);a.save();a.refreshBadge();
                while(!a.back.isEmpty()&&a.back.peek().who==p.id)a.back.pop();
                a.goBack();
            });
        });
    }
    void clearHistory(Store.Person p,Runnable refresh){
        if(a.busy.containsKey(p.id)){a.toast(L.t("请等当前回复结束后再清除"));return;}
        if(p.chat.messages.isEmpty()){refresh.run();return;}
        a.confirm(L.t("清除聊天记录？"),"将清除与「"+p.name+"」的聊天、聊天附件和相关记忆。联系人、人设和未发送的草稿会保留。",L.t("清除记录"),()->{
            if(a.busy.containsKey(p.id)){a.toast(L.t("请等当前回复结束后再清除"));return;}
            ArrayList<Timeline.Msg> old=new ArrayList<>(p.chat.messages);
            boolean pinned=p.pinned;org.json.JSONObject memory=p.memory;
            p.chat.messages.clear();p.pinned=false;p.memory=new org.json.JSONObject();
            if(!a.save()){p.chat.messages.addAll(old);p.pinned=pinned;p.memory=memory;return;}
            Set<String> retained=new HashSet<>();retained.add(a.store.wallpaper);retained.add(a.store.gif);retained.add(a.store.video);retained.add(a.store.userAvatar);
            for(Store.Person person:a.store.people){
                retained.add(person.avatar);retained.add(person.draftRef);
                for(Timeline.Msg m:person.chat.messages)retained.add(m.ref);
            }
            for(Timeline.Msg m:old)if(!retained.contains(m.ref))MediaFiles.remove(a,m.ref);
            a.refreshBadge();Alerts.read(a,p.id);
            a.chatError.remove(p.id);a.historyCount.remove(p.id);refresh.run();a.toast(L.t("聊天记录已清除"));
        });
    }
    void detailAction(LinearLayout body,String icon,String title,boolean red,Runnable cb){
        LinearLayout row=a.row(icon,title,null,red);u.click(row,17,cb);
        body.addView(row,u.lp(-1,55));u.space(body,8);
    }
}

