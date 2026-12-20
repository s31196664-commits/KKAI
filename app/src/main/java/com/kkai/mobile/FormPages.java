package com.kkai.mobile;

import android.text.InputType;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.List;

final class FormPages {
    final MainActivity a;
    FormPages(MainActivity a){this.a=a;}
    void edit(MainActivity.Editor owner){
        GlassUi u=a.u;
        a.top(owner.who==0?L.t("添加人设"):L.t("编辑人设"),a.backButton(),u.action(L.t("保存"),2,()->save(owner)));
        LinearLayout b=a.formBody();
        if(owner.generated||!owner.idea.isEmpty()){
            EditText seed=a.personaField(L.t("修改原提示词后可重新生成"),owner.idea,4,1800);
            a.watch(seed,value->owner.idea=value);
            a.label(b,L.t("原提示词"),null,seed);
        }
        View avatar=a.avatar(owner.name,owner.avatar,86);avatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        avatar.setContentDescription(L.t("选择头像"));u.click(avatar,43,()->a.choose(L.t("设置头像"),
            new MainActivity.Choice(L.t("从相册选择"),"photo",()->a.pick("avatar",owner.who,true)),
            new MainActivity.Choice(L.t("拍照"),"camera",()->a.camera())));
        LinearLayout.LayoutParams av=u.lp(86,86);av.gravity=Gravity.CENTER_HORIZONTAL;av.topMargin=u.dp(5);b.addView(avatar,av);
        u.space(b,7);
        TextView cap=u.text(L.t("点击更换头像"),12,u.secondary,false);cap.setGravity(Gravity.CENTER);b.addView(cap,u.lp(-1,-2));u.space(b,19);
        EditText name=a.personaField(L.t("给角色起个名字"),owner.name,1,32);a.watch(name,s->owner.name=s);
        a.label(b,L.t("名字"),null,name);
        EditText persona=a.personaField(L.t("性格、背景和说话方式"),owner.persona,7,12000);a.watch(persona,s->owner.persona=s);
        a.label(b,L.t("人设"),null,persona);
        EditText examples=a.personaField(L.t("输入示例你来我往的对话（可选）"),owner.examples,5,10000);a.watch(examples,s->owner.examples=s);
        a.label(b,L.t("示例对话"),L.t("会提供给 AI，帮助它理解角色的口吻、互动方式和边界。"),examples);
        EditText direction=a.personaField(L.t("例如：说话更简短，保留原来的关系"),owner.revision,2,800);
        a.watch(direction,value->owner.revision=value);
        a.label(b,L.t("润色方向（可选）"),L.t("将当前草稿交给聊天模型修改，保存后才会应用。"),direction);
        LinearLayout actions=u.row();
        TextView status=u.text("",13,u.secondary,false);
        TextView refine=u.action(L.t("AI 润色"),2,()->{});
        u.click(refine,17,()->generateNow(owner,refine,status,true));
        actions.addView(refine,new LinearLayout.LayoutParams(0,-2,1));
        if(owner.generated||!owner.idea.isEmpty()){
            TextView refresh=u.action(L.t("重新生成"),0,()->{});
            u.click(refresh,17,()->generateNow(owner,refresh,status,false));
            LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-2,1);right.leftMargin=u.dp(8);
            actions.addView(refresh,right);
        }
        b.addView(actions,u.lp(-1,-2));u.space(b,8);b.addView(status,u.lp(-1,-2));
        if(owner.previous!=null){
            b.addView(u.action(L.t("撤销上次修改"),0,()->{
                owner.writing=false;owner.requestId++;owner.name=owner.previous[0];owner.persona=owner.previous[1];owner.examples=owner.previous[2];
                owner.previous=null;a.render(0);
            }),u.lp(-1,-2));
        }
    }
    private void save(MainActivity.Editor owner){
        if(a.editor!=owner)return;
        String name=owner.name.trim(), persona=owner.persona.trim();
        if(name.isEmpty()){a.toast(L.t("请先写名字"));return;}
        if(persona.isEmpty()){a.toast(L.t("请先写人设"));return;}
        if(owner.who!=0 && a.store.get(owner.who)==null){a.toast(L.t("找不到该联系人"));return;}
        Store.Person p=owner.who==0?a.store.create():a.store.get(owner.who);
        String prevName=p.name, prevPersona=p.persona, prevExamples=p.examples, prevAvatar=p.avatar,prevIdea=p.idea;
        p.name=name;p.persona=persona;p.examples=owner.examples.trim();p.avatar=owner.avatar;p.idea=owner.idea.trim();
        if(!a.save()){
            if(owner.who==0)a.store.people.remove(p);
            else {p.name=prevName;p.persona=prevPersona;p.examples=prevExamples;p.avatar=prevAvatar;p.idea=prevIdea;}
            return;
        }
        if(!owner.originalAvatar.equals(owner.avatar))MediaFiles.remove(a,owner.originalAvatar);
        a.toast(L.t("人设已保存"));a.savedEditor();
    }
    void generate(MainActivity.Editor owner){
        GlassUi u=a.u;a.top(L.t("AI 写人设"),a.backButton(),null);
        LinearLayout b=a.formBody();u.space(b,8);
        TextView tip=u.text(L.t("想象你们刚打开聊天窗口。对方是谁，你们上一次见面发生了什么？"),16,u.ink,true);
        tip.setLineSpacing(u.dp(5),1);b.addView(tip,u.lp(-1,-2));u.space(b,18);
        EditText idea=a.personaField(L.t("例如：一位午夜电台主持人，与旧识重逢，语气亲密又克制"),owner.idea,4,1800);
        a.watch(idea,s->owner.idea=s);a.label(b,L.t("写入你的想法"),null,idea);
        TextView status=u.text("",13,u.secondary,false);status.setLineSpacing(u.dp(4),1);
        TextView btn=u.action(L.t("生成人设"),2,()->{});
        u.click(btn,17,()->generateNow(owner,btn,status,false));b.addView(btn,u.lp(-1,49));u.space(b,12);b.addView(status,u.lp(-1,-2));
        u.space(b,12);b.addView(u.action(L.t("用原想法继续编辑"),0,()->{
            String raw=owner.idea.trim();if(raw.isEmpty()){status.setText(L.t("先写一点你的想法。"));return;}
            Runnable adopt=()->{owner.writing=false;owner.requestId++;owner.persona=limit(raw,12000);a.replace("edit",owner.who);};
            if(!owner.persona.trim().isEmpty()&&!owner.persona.equals(raw))
                a.confirm(L.t("替换人设草稿？"),L.t("名字和示例对话会保留。保存前不会修改联系人。"),L.t("使用原想法"),adopt);
            else adopt.run();
        }),u.lp(-1,49));
    }
    void generateNow(MainActivity.Editor owner,TextView button,TextView status,boolean refine){
        if(owner.writing)return;
        String idea=owner.idea.trim(),name=owner.name,persona=owner.persona,examples=owner.examples,revision=owner.revision;
        if(refine&&persona.trim().isEmpty()){status.setText(L.t("请先写人设"));return;}
        if(!refine&&idea.isEmpty()){status.setText(L.t("先写一点想法再生成。"));return;}
        if(!a.configured()){a.needsApi();return;}
        String address=a.store.address, model=a.store.model,language=L.directive();
        Reasoning.Config reasoning=a.store.reasoning;
        final String key;
        try{key=a.apiKey();}catch(Exception e){status.setText(L.t("API Key 读取失败，请重新保存 API 设置。"));return;}
        owner.writing=true;final int requestId=++owner.requestId;String old=button.getText().toString();button.setEnabled(false);button.setText(L.t("生成中…"));status.setText(L.t("正在生成名字、人物设定和示例对话…"));
        a.hideKeyboard();
        a.work(()->{
            JSONArray messages=new JSONArray();
            messages.put(AiApi.message("system",language+"\n你为一对一聊天塑造有自己生活的联系人。忠实保留创作者给出的名字、时代、关系、复杂情感、冲突和明确边界。留白可以合理补足，别替用户决定经历、感受或动作。"
                +"只返回一个合法 JSON，三个字段都用字符串。name 最多32字符。persona 约500至900中文字或等量目标语言，按以下线索自然分段："
                +"从一个具体的日常细节写出身份和处境；用一段过去解释当下的愿望、顾虑和矛盾；写清与用户的距离、触发信任或退缩的条件；"
                +"给出有辨识度的措辞、句长、停顿、回避方式和一个小习惯。让性格通过取舍和反应体现，避免堆砌标签、重复口头禅和无关的悲惨经历。"
                +"examples 写三组自然的短消息，分别展示普通闲聊、意见不合和意外关心。每组以用户和角色姓名标明说话者，用换行分开。台词要能听出同一个人的声音，不能复述设定。"
                +"遵守创作者对篇幅、语气和场景的明确要求。输出前检查姓名、时间线和关系是否一致。"));
            JSONObject material=new JSONObject().put("原始想法",idea);
            if(refine)material.put("名字",name).put("人设",persona).put("示例对话",examples).put("修改要求",revision);
            messages.put(AiApi.message("user",(refine?"以当前草稿为准，按修改要求润色，保留手写细节和姓名。未指定方向时只修补逻辑和口吻，返回修改后的完整草稿。":"按这个想法创作完整人设。")+material));
            return AiApi.writePersona(address,key,model,messages,reasoning);
        },(profile,error)->{
            if(a.editor!=owner||owner.requestId!=requestId)return;
            owner.writing=false;button.setEnabled(true);button.setText(old);
            if(error!=null){if(button.isAttachedToWindow())status.setText(Timeline.preview(error,220));else a.toast(Timeline.preview(error,150));return;}
            if(!idea.equals(owner.idea.trim())||!name.equals(owner.name)||!persona.equals(owner.persona)||!examples.equals(owner.examples)||!revision.equals(owner.revision)){
                status.setText(L.t("草稿有新改动，已保留你的编辑。"));return;
            }
            if(a.is("edit"))owner.previous=new String[]{name,persona,examples};
            owner.name=refine&&!name.trim().isEmpty()?name:limit(profile.optString("name"),32);owner.persona=limit(profile.optString("persona"),12000);
            String written=profile.optString("examples");
            owner.examples=refine&&written.trim().isEmpty()?examples:limit(written,10000);
            if(!refine)owner.generated=true;
            if(a.is("generate"))a.replace("edit",owner.who);
            else if(a.is("edit"))a.render(0);
        });
    }
    static String limit(String v,int n){if(v.length()<=n)return v; int end=n;if(Character.isHighSurrogate(v.charAt(end-1)))end--;return v.substring(0,end);}

    void api(){
        GlassUi u=a.u;final String[] oldKey={""};
        String readError="";
        try{oldKey[0]=a.apiKey();}catch(Exception ex){readError=L.t("上次保存的 API Key 读不到，请重新填写。");}
        EditText address=a.input(L.t("https://服务地址/v1"),a.store.address,1,512,false);
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        EditText key=a.input(L.t("API Key（本地接口可留空）"),oldKey[0],1,2048,true);
        EditText model=a.input(L.t("模型 ID"),a.store.model,1,300,false);
        TextView status=u.text(readError,13,u.secondary,false);status.setLineSpacing(u.dp(4),1);
        final ReasoningControl thinking=new ReasoningControl(address,key,model,oldKey[0]);
        EditText turns=a.input("20",String.valueOf(a.store.memoryTurns),1,3,false);turns.setInputType(InputType.TYPE_CLASS_NUMBER);
        final ContextControl context=new ContextControl(address,key,model,oldKey[0]);
        a.top(L.t("API 设置"),a.backButton(),u.action(L.t("保存"),2,()->{
            String root=address.getText().toString().trim(), name=model.getText().toString().trim();
            if(root.isEmpty()){address.setError(L.t("请填写 API 地址"));return;}
            if(name.isEmpty()){model.setError(L.t("请选择模型或手动填写模型 ID"));return;}
            try{
                AiApi.endpoint(root,"chat/completions");
                String secret=Secret.seal(key.getText().toString().trim());
                int parsed;
                try{parsed=Integer.parseInt(turns.getText().toString().trim());}catch(NumberFormatException invalid){parsed=0;}
                if(parsed<1||parsed>300){turns.setError(L.t("请输入 1–300 轮。"));turns.requestFocus();return;}
                String prevAddress=a.store.address,prevModel=a.store.model,prevSecret=a.store.sealedKey;
                int oldTurns=a.store.memoryTurns,oldModelContext=a.store.modelContext,oldCustom=a.store.customContext;
                Reasoning.Config oldThinking=a.store.reasoning;
                a.store.address=root;a.store.model=name;a.store.sealedKey=secret;a.store.reasoning=thinking.options;
                a.store.memoryTurns=parsed;a.store.modelContext=context.detected;a.store.customContext=context.custom;
                if(a.save()){a.probeSavedContext();a.toast(L.t("API 设置已保存"));a.goBack();}
                else {a.store.address=prevAddress;a.store.model=prevModel;a.store.sealedKey=prevSecret;a.store.reasoning=oldThinking;a.store.memoryTurns=oldTurns;a.store.modelContext=oldModelContext;a.store.customContext=oldCustom;}
            }catch(Exception ex){status.setText(Timeline.preview(String.valueOf(ex.getLocalizedMessage()),200));}
        }));
        LinearLayout b=a.formBody();
        a.label(b,L.t("API 地址"),L.t("可填服务根地址、/v1、/v1/chat 或完整的 /v1/chat/completions。"),address);
        a.label(b,"API Key",null,key);
        a.label(b,L.t("模型"),L.t("可从接口获取列表，也可直接填写模型 ID。"),model);
        TextView fetch=u.action(L.t("获取并选择模型"),2,()->{});
        b.addView(fetch,u.lp(-1,49));u.space(b,10);b.addView(status,u.lp(-1,-2));
        u.space(b,17);thinking.attach(b);u.space(b,17);
        a.label(b,L.t("记忆轮次"),L.t("以用户发言计一轮。更早的消息参与摘要，不会删除原记录。"),turns);
        context.attach(b);
        final Runnable select=()->{thinking.allowCurrentEndpoint();context.allow();fetchModels(address,key,model,status,fetch,true);};
        u.click(fetch,17,select);
        if(!a.store.address.isEmpty())fetch.postDelayed(()->{
            if(fetch.isAttachedToWindow()&&address.getText().toString().trim().equals(a.store.address)&&fetch.isEnabled())
                fetchModels(address,key,model,status,fetch,false);
        },290);
    }

    private final class ContextControl {
        final EditText address,key,model;final String originalKey;
        final LinearLayout root;final TextView value,help;
        String allowed="",identity="";
        int detected,custom,serial;
        Runnable delay;
        ContextControl(EditText a1,EditText k,EditText m,String old){
            address=a1;key=k;model=m;originalKey=old;
            detected=a.store.modelContext;custom=a.store.customContext;
            identity=identity(a.store.address,a.store.model);
            GlassUi u=a.u;root=u.col();
            value=u.action("",1,this::choose);help=u.text("",12,u.secondary,false);
            root.addView(u.text(L.t("上下文上限"),14,u.ink,true),u.lp(-1,-2));u.space(root,6);
            root.addView(value,u.lp(-1,49));u.space(root,7);root.addView(help,u.lp(-1,-2));
        }
        String endpoint(String v){try{return AiApi.endpoint(v,"models");}catch(Exception ex){return "";}}
        String identity(String v,String m){return endpoint(v)+"|"+m;}
        void attach(LinearLayout b){
            b.addView(root,a.u.lp(-1,-2));a.watch(address,x->detect());a.watch(key,x->detect());a.watch(model,x->detect());detect();
        }
        void allow(){allowed=endpoint(address.getText().toString());detect();}
        void show(boolean checking){
            java.text.NumberFormat numbers=java.text.NumberFormat.getIntegerInstance(L.locale());
            value.setText(custom==0?L.t("自动 · 使用模型上限")+(detected>0?"  "+numbers.format(detected):""):
                L.t("手动")+" · "+numbers.format(MemoryEngine.effective(detected,custom)));
            help.setText(checking?L.t("正在检测模型上下文…"):detected>0?
                L.t("当前模型支持 ")+numbers.format(detected)+" tokens":
                L.t("接口未公开模型上限；自动模式暂按 32,768 tokens 预算。"));
            if(!checking&&detected>0&&detected<MemoryEngine.MIN_CUSTOM)help.append("\n"+L.t("该模型低于 128K，只能使用自动上限。"));
        }
        void detect(){
            int request=++serial;if(delay!=null)a.main.removeCallbacks(delay);
            String addr=address.getText().toString().trim(), id=model.getText().toString().trim(),token=key.getText().toString().trim();
            String ep=endpoint(addr), selected=identity(addr,id);
            if(!selected.equals(identity)){identity=selected;detected=custom=0;}
            if(ep.isEmpty()||id.isEmpty()||(!token.isEmpty()&&token.equals(originalKey)&&!ep.equals(endpoint(a.store.address))&&!ep.equals(allowed))){
                show(false);return;
            }
            show(true);delay=()->{
                if(request!=serial||!root.isAttachedToWindow()||!a.is("api"))return;
                a.work(()->AiApi.inspectContext(addr,token,id),(n,error)->{
                    if(request!=serial||!root.isAttachedToWindow()||!a.is("api"))return;
                    if(error==null)detected=n;if(detected>0&&detected<MemoryEngine.MIN_CUSTOM)custom=0;
                    else if(custom>0&&detected>0)custom=Math.min(detected,custom);
                    if(error==null&&selected.equals(identity(a.store.address,a.store.model))&&detected>0&&detected!=a.store.modelContext){
                        a.store.modelContext=detected;if(n<MemoryEngine.MIN_CUSTOM)a.store.customContext=0;a.save();
                    }
                    show(false);
                });
            };a.main.postDelayed(delay,700);
        }
        void choose(){
            EditText entry=a.input("131072",custom==0?"":String.valueOf(custom),1,8,false);entry.setInputType(InputType.TYPE_CLASS_NUMBER);
            LinearLayout panel=a.u.col();a.u.pad(panel,20,10);panel.addView(entry,a.u.lp(-1,-2));a.u.space(panel,8);
            String limit=detected>0?L.t("当前模型支持 ")+java.text.NumberFormat.getIntegerInstance(L.locale()).format(detected)+" tokens":
                L.t("接口未公开模型上限；自动模式暂按 32,768 tokens 预算。");
            panel.addView(a.u.text(limit,13,a.u.secondary,false),a.u.lp(-1,-2));a.u.space(panel,6);
            panel.addView(a.u.text(L.t("手动上下文不得少于 128K（131,072 tokens），也不能超过模型上限。"),13,a.u.secondary,false),a.u.lp(-1,-2));
            android.app.AlertDialog d=a.dialog().setTitle(L.t("上下文上限")).setView(panel)
                .setNeutralButton(L.t("恢复自动"),(x,w)->{custom=0;show(false);})
                .setNegativeButton(L.t("取消"),null).setPositiveButton(L.t("确定"),null).show();
            d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setEnabled(detected==0||detected>=MemoryEngine.MIN_CUSTOM);
            d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(view->{
                int n=0;try{n=Integer.parseInt(entry.getText().toString());}catch(NumberFormatException ignored){}
                if(n<MemoryEngine.MIN_CUSTOM){entry.setError(L.t("上下文不得少于 128K。"));return;}
                if(n>MemoryEngine.MAX_BUDGET||detected>0&&n>detected){entry.setError(L.t("超过可用上下文上限。"));return;}
                custom=n;show(false);d.dismiss();
            });
        }
    }

    private final class ReasoningControl {
        final EditText address,key,model;
        final String previousKey;
        final LinearLayout content, choices, label;
        final TextView value,help;
        boolean expanded;
        String allowedEndpoint="";
        Reasoning.Config options;
        int generation=0;
        Runnable delay;
        ReasoningControl(EditText address,EditText key,EditText model,String previousKey) {
            this.address=address;this.key=key;this.model=model;this.previousKey=previousKey;
            options=a.store.reasoning;
            GlassUi u=a.u;
            content=u.col();
            label=u.row();u.pad(label,14,10);u.surface(label,17,0,0);
            TextView title=u.text(L.t("思考程度"),15,u.ink,true);
            label.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            value=u.text("",14,u.accent,true);
            label.addView(value,u.lp(-2,-2));
            choices=u.col();choices.setVisibility(View.GONE);
            help=u.text("",12,u.secondary,false);help.setLineSpacing(u.dp(4),1);
            content.addView(label,u.lp(-1,52));
            content.addView(choices,u.lp(-1,-2));u.space(content,7);content.addView(help,u.lp(-1,-2));
            u.click(label,17,()->{
                expanded=!expanded;
                if(a.animate())TransitionManager.beginDelayedTransition(content,new AutoTransition().setDuration(160));
                draw();
            });
        }
        void attach(LinearLayout root) {
            root.addView(content,a.u.lp(-1,-2));
            a.watch(address,v->detect(true));a.watch(key,v->detect(true));a.watch(model,v->detect(true));
            detect(false);
        }
        void allowCurrentEndpoint(){allowedEndpoint=canon(address.getText().toString().trim());detect(false);}
        private String canon(String input){
            try{return AiApi.endpoint(input,"models");}catch(IllegalArgumentException e){return "";}
        }
        private void detect(boolean reset) {
            int current=++generation;
            if(delay!=null)a.main.removeCallbacks(delay);
            String base=address.getText().toString().trim(), token=key.getText().toString().trim(), name=model.getText().toString().trim();
            String endpoint=canon(base);
            if(reset) {
                if(endpoint.equals(canon(a.store.address))&&name.equals(a.store.model)&&token.equals(previousKey))
                    options=a.store.reasoning;
                else options=Reasoning.UNSET;
            }
            draw();
            if(endpoint.isEmpty()||name.isEmpty()){help.setText(L.t("选定模型后自动检测档位。"));return;}
            if(!token.isEmpty() && token.equals(previousKey) && !endpoint.equals(canon(a.store.address)) && !endpoint.equals(allowedEndpoint)){
                help.setText(L.t("更换服务地址后，请重新填写密钥或点「获取并选择模型」确认。"));return;
            }
            help.setText(L.t("正在检测模型支持的档位…"));
            delay=()->{
                if(current!=generation || !content.isAttachedToWindow() || !a.is("api"))return;
                a.work(()->AiApi.inspectReasoning(base,token,name),(supported,error)->{
                    if(current!=generation || !content.isAttachedToWindow() || !a.is("api"))return;
                    if(error==null){options=supported.select(options.selected);draw();}
                    else help.setText(L.t("暂未检测到档位，可检查 API 地址或密钥。"));
                });
            };
            a.main.postDelayed(delay,580);
        }
        private String off(){return options.mandatory?L.t("模型默认（不可关闭）"):L.t("Off（关闭）");}
        private String format(String level){return "off".equals(level)?off():level;}
        private void draw(){
            GlassUi u=a.u;
            value.setText(format(options.selected)+(expanded?"  ▴":"  ▾"));
            label.setContentDescription(L.t("思考程度：")+format(options.selected)+(expanded?L.t("，已展开"):L.t("，已折叠")));
            choices.removeAllViews();choices.setVisibility(expanded?View.VISIBLE:View.GONE);
            if(expanded){
                u.space(choices,5);add("off");
                for(String level:options.levels)add(level);
            }
            if(options.mandatory)help.setText(L.t("模型始终会思考，可用档位因模型而异。"));
            else if(!options.levels.isEmpty()||options.canDisable)help.setText(L.t("默认关闭。设置在保存后生效。"));
            else if(options.known())help.setText(L.t("该模型未提供可调节的思考档位。"));
            else help.setText(L.t("接口未声明档位时，关闭状态不会附加思考参数。"));
        }
        private void add(String level){
            boolean selected=level.equals(options.selected);
            TextView choice=a.u.action((selected?"✓   ":"      ")+format(level),selected?2:1,()->{
                options=options.select(level);expanded=false;draw();
            });
            choice.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);choice.setSelected(selected);
            LinearLayout.LayoutParams p=a.u.lp(-1,49);p.bottomMargin=a.u.dp(3);choices.addView(choice,p);
        }
    }

    void fetchModels(EditText addr,EditText key,EditText mdl,TextView status,TextView fetch,boolean explicit){
        String endpoint=addr.getText().toString().trim(), token=key.getText().toString().trim();
        if(endpoint.isEmpty()){addr.setError(L.t("请先填写 API 地址"));return;}
        if(!fetch.isEnabled())return;
        fetch.setEnabled(false);fetch.setText(L.t("正在获取模型…"));status.setText("");
        if(explicit)a.hideKeyboard();
        a.work(()->AiApi.models(endpoint,token),(models,error)->{
            fetch.setEnabled(true);
            fetch.setText(L.t("获取并选择模型"));
            if(!fetch.isAttachedToWindow()||!a.is("api")||!endpoint.equals(addr.getText().toString().trim())
                ||!token.equals(key.getText().toString().trim()))return;
            if(error!=null){status.setText(Timeline.preview(error,220));return;}
            if(models==null||models.isEmpty()){status.setText(L.t("接口未返回模型，可手动填写模型 ID。"));return;}
            status.setText("已找到 "+models.size()+" 个模型。");
            if(explicit)chooseModel(models,mdl);
            else{
                fetch.setText(L.t("选择已获取的模型"));
                a.u.click(fetch,17,()->{
                    if(endpoint.equals(addr.getText().toString().trim())&&token.equals(key.getText().toString().trim()))chooseModel(models,mdl);
                    else fetchModels(addr,key,mdl,status,fetch,true);
                });
            }
        });
    }
    void chooseModel(List<String> models,EditText target){
        String[] names=models.toArray(new String[0]);int selected=models.indexOf(target.getText().toString().trim());
        a.dialog().setTitle(L.t("选择模型")).setSingleChoiceItems(names,selected,(dialog,which)->{
            target.setText(names[which]);dialog.dismiss();
        }).setNegativeButton(L.t("取消"),null).show();
    }
    void theme(){
        GlassUi u=a.u;a.top(L.t("外观"),a.backButton(),null);LinearLayout b=a.formBody();
        b.addView(u.text(L.t("色彩模式"),14,u.ink,true),u.lp(-1,-2));u.space(b,9);
        LinearLayout options=u.row();TextView light=u.action(L.t("浅色"),a.store.dark?0:2,()->themeTo(false));
        TextView dark=u.action(L.t("深色"),a.store.dark?2:0,()->themeTo(true));
        light.setSelected(!a.store.dark);dark.setSelected(a.store.dark);
        options.addView(light,new LinearLayout.LayoutParams(0,u.dp(49),1));
        LinearLayout.LayoutParams r=new LinearLayout.LayoutParams(0,u.dp(49),1);r.leftMargin=u.dp(8);options.addView(dark,r);
        b.addView(options,u.lp(-1,49));u.space(b,20);
        LinearLayout change=a.row("photo",L.t("自定义全局背景"),L.t("从相册选择一张图片"),false);u.click(change,17,()->a.pick("wallpaper",0,true));
        b.addView(change,u.lp(-1,62));u.space(b,8);
        LinearLayout movie=a.row("file",L.t("视频背景"),L.t("静音循环播放 · 最大 60 MB"),false);
        u.click(movie,17,()->a.pick("videoWallpaper",0,false));b.addView(movie,u.lp(-1,62));u.space(b,8);
        LinearLayout gif=a.row("photo",L.t("GIF 背景"),L.t("循环播放 · 最大 15 MB"),false);
        u.click(gif,17,()->a.pick("gifWallpaper",0,true));b.addView(gif,u.lp(-1,62));u.space(b,8);
        if(!a.store.wallpaper.isEmpty()||!a.store.video.isEmpty()||!a.store.gif.isEmpty()){
            b.addView(u.action(L.t("恢复默认背景"),0,()->a.changeBackground("","")),u.lp(-1,49));
        }
        u.space(b,20);u.rule(b);u.space(b,16);
        LinearLayout self=u.row();u.pad(self,12,10);u.surface(self,17,1,0);
        self.addView(a.avatar(L.t("我的头像"),a.store.userAvatar,42),u.lp(42,42));
        LinearLayout details=u.col();LinearLayout.LayoutParams text=new LinearLayout.LayoutParams(0,-2,1);text.leftMargin=u.dp(12);
        self.addView(details,text);details.addView(u.text(L.t("我的头像"),15,u.ink,true),u.lp(-1,-2));u.space(details,4);
        details.addView(u.text(L.t("设置后显示在自己发送的消息旁。"),12,u.secondary,false),u.lp(-1,-2));
        self.addView(new GlassUi.Icon(a,"next",u.faint),u.lp(19,19));
        u.click(self,17,()->a.pick("userAvatar",0,true));b.addView(self,u.lp(-1,66));
        if(!a.store.userAvatar.isEmpty()){
            u.space(b,8);b.addView(u.action(L.t("移除我的头像"),0,()->a.changeUserAvatar("")),u.lp(-1,49));
        }
    }
    void general(){
        GlassUi u=a.u;a.top(L.t("通用设置"),a.backButton(),null);LinearLayout b=a.formBody();
        toggle(b,L.t("流式输出"),L.t("支持流式的模型会边生成边显示。"),a.store.streaming,value->{
            boolean old=a.store.streaming;a.store.streaming=value;if(!a.save())a.store.streaming=old;
        });
        toggle(b,L.t("使用独立发送按钮"),L.t("开启时回车换行；关闭后隐藏发送按钮，回车发送。"),a.store.separateSend,value->{
            boolean old=a.store.separateSend;a.store.separateSend=value;if(!a.save())a.store.separateSend=old;
        });
        LinearLayout type=a.row("file",L.t("聊天字号"),a.store.chatSize+" sp",false);
        u.click(type,17,()->fontDialog());b.addView(type,u.lp(-1,66));u.space(b,10);
        toggle(b,L.t("消息提醒"),Alerts.permitted(a)?L.t("收到未读消息时显示系统通知。"):L.t("开启后需允许手机通知权限。"),a.store.notifications,a::notificationSetting);
        if(a.store.notifications&&!Alerts.permitted(a)){
            b.addView(u.action(L.t("打开手机通知设置"),1,()->Alerts.settings(a)),u.lp(-1,46));u.space(b,10);
        }
        LinearLayout language=a.row("people",L.t("语言"),L.NAMES[L.index()],false);
        u.click(language,17,()->a.dialog().setTitle(L.t("切换语言")).setSingleChoiceItems(L.NAMES,L.index(),(d,which)->{
            d.dismiss();String old=a.store.language;a.store.language=L.TAGS[which];
            if(a.save()){L.use(a.store.language);a.render(0);}else a.store.language=old;
        }).setNegativeButton(L.t("取消"),null).show());
        b.addView(language,u.lp(-1,69));u.space(b,10);
        LinearLayout caches=a.row("close",L.t("清理缓存"),L.t("保留聊天记录、附件、人设和背景。"),false);
        u.click(caches,17,()->a.confirm(L.t("清理缓存？"),L.t("只清理临时文件和旧安装包。"),L.t("清理"),()->{
            a.work(()->CacheFiles.clean(a),(bytes,error)->{
                if(error!=null){a.toast(L.t("缓存清理失败，请重试。"));return;}
                a.toast(L.t("已清理缓存")+" · "+android.text.format.Formatter.formatFileSize(a,bytes));
            });
        }));b.addView(caches,u.lp(-1,69));
    }
    private void fontDialog(){
        int[] sizes=Store.FONT_SIZES;String[] titles=new String[sizes.length];int index=0;
        for(int i=0;i<sizes.length;i++){
            titles[i]=sizes[i]+" sp"+(sizes[i]==15?" · "+L.t("默认"):"");
            if(a.store.chatSize==sizes[i])index=i;
        }
        a.dialog().setTitle(L.t("聊天字号")).setSingleChoiceItems(titles,index,(d,which)->{
            d.dismiss();int old=a.store.chatSize;a.store.chatSize=sizes[which];
            if(a.save())a.render(0);else a.store.chatSize=old;
        }).setNegativeButton(L.t("取消"),null).show();
    }
    private void toggle(LinearLayout body,String title,String description,boolean checked,java.util.function.Consumer<Boolean> change){
        GlassUi u=a.u;LinearLayout row=a.row(null,title,description,false);
        Switch box=new Switch(a);box.setContentDescription(L.t(title));box.setChecked(checked);
        row.addView(box,u.lp(-2,-2));box.setOnCheckedChangeListener((v,value)->change.accept(value));
        u.click(row,17,()->box.setChecked(!box.isChecked()));body.addView(row,u.lp(-1,-2));
        row.setMinimumHeight(u.dp(70));u.space(body,10);
    }
    void about(){
        GlassUi u=a.u;a.top(L.t("关于我们"),a.backButton(),null);LinearLayout b=a.formBody();
        LinearLayout panel=u.col();u.surface(panel,23,1,1);u.pad(panel,18,20);b.addView(panel,u.lp(-1,-2));
        panel.addView(u.text("kkAI",25,u.ink,true),u.lp(-1,-2));u.space(panel,12);
        TextView copy=u.text(ABOUT,14,u.ink,false);copy.setLineSpacing(u.dp(5),1.07f);
        copy.setTextIsSelectable(true);android.text.util.Linkify.addLinks(copy,android.text.util.Linkify.WEB_URLS);panel.addView(copy,u.lp(-1,-2));
    }
    private static final String ABOUT="KKAI是kk数码制作的一款无限制AI\n\n免责声明:此无限制只是软件层面无限制词 部分AI模型还是有审核的\n完全无限制只能本地部署 或者deepseek的API关闭思考\n此软件只提供聊天场景 请勿聊黄赌毒等违法行为 概不负责\n\nkk数码主页http://8.137.216.136:10000/";
    void themeTo(boolean dark){if(a.store.dark!=dark){a.store.dark=dark;a.save();a.render(0);}}

    private void releaseCard(LinearLayout result,String title,String text){
        GlassUi u=a.u;
        LinearLayout card=u.col();u.surface(card,20,1,1);u.pad(card,17,16);
        TextView heading=u.text(title,16,u.ink,true);
        if(android.os.Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
        card.addView(heading,u.lp(-1,-2));
        String clean=text==null?"":text.trim();
        for(String item:(clean.isEmpty()?L.t("此版本暂未提供更新说明。"):clean).split("\\r?\\n")){
            if(item.trim().isEmpty())continue;
            TextView line=u.text(item.trim(),14,u.ink,false);line.setTextIsSelectable(true);
            line.setLineSpacing(u.dp(3),1);u.space(card,9);card.addView(line,u.lp(-1,-2));
        }
        result.removeAllViews();result.addView(card,u.lp(-1,-2));u.space(result,12);
    }
    void updates(){
        GlassUi u=a.u;a.top(L.t("检查更新"),a.backButton(),null);LinearLayout b=a.formBody();
        b.addView(a.row("info",L.t("当前版本"),ReleaseChannel.name(a),false),u.lp(-1,66));u.space(b,16);
        TextView status=u.text("",14,u.secondary,false);status.setLineSpacing(u.dp(4),1);
        LinearLayout result=u.col();
        TextView check=u.action(L.t("检查更新"),2,()->{});
        b.addView(check,u.lp(-1,49));u.space(b,12);b.addView(status,u.lp(-1,-2));u.space(b,8);b.addView(result,u.lp(-1,-2));
        u.click(check,17,()->checkUpdate(check,status,result));
        releaseCard(result,L.t("本版更新内容 · ")+ReleaseChannel.name(a),ReleaseChannel.NOTES);
        check.postDelayed(()->{if(check.isAttachedToWindow()&&check.isEnabled())checkUpdate(check,status,result);},220);
    }
    void checkUpdate(TextView check,TextView status,LinearLayout result){
        if(!check.isEnabled())return;
        status.setText(L.t("正在检查更新…"));check.setEnabled(false);
        long installed=ReleaseChannel.code(a);
        a.work(Updates::channel,(release,error)->{
            if(!check.isAttachedToWindow())return;check.setEnabled(true);
            if(error!=null){status.setText(L.t("检查未完成：")+Timeline.preview(error,160));return;}
            if(release.versionCode<=installed){
                status.setText(release.versionCode==installed?L.t("已是最新版本。"):L.t("当前版本高于服务器版本。"));
                releaseCard(result,L.t("本版更新内容 · ")+ReleaseChannel.name(a),
                    release.versionCode==installed&&!release.notes.trim().isEmpty()?release.notes:ReleaseChannel.NOTES);
                return;
            }
            status.setText(L.t("发现新版本 ")+release.versionName);
            GlassUi u=a.u;
            releaseCard(result,L.t("新版本更新内容 · ")+release.versionName,release.notes);
            TextView install=u.action(L.t("下载并安装"),2,()->{});
            u.click(install,17,()->{
                install.setText(L.t("下载并校验中…"));install.setEnabled(false);check.setEnabled(false);
                a.work(()->Updates.download(a,release),(apk,problem)->{
                    if(!install.isAttachedToWindow())return;
                    install.setText(L.t("下载并安装"));install.setEnabled(true);check.setEnabled(true);
                    if(problem!=null)status.setText(Timeline.preview(problem,220));
                    else {status.setText(L.t("安装包校验通过，等待系统确认。"));a.install(apk);}
                });
            });
            result.addView(install,u.lp(-1,49));
        });
    }
}
