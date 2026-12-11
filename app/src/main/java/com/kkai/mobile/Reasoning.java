package com.kkai.mobile;

import java.util.*;
import org.json.*;

final class Reasoning {
    private static final List<String> ORDER=Arrays.asList("minimal","low","medium","high","xhigh","max","ultra");
    private static final List<String> OPENAI_ALL=Arrays.asList("low","medium","high","xhigh","max");
    static final Config UNSET=new Config("unknown",Collections.emptyList(),false,false,"off");
    static final Config NO=new Config("unsupported",Collections.emptyList(),false,false,"off");

    static final class Config {
        final String mode, selected;
        final List<String> levels;
        final boolean canDisable,mandatory;
        Config(String mode,Collection<String> levels,boolean canDisable,boolean mandatory,String selected) {
            this.mode=mode;this.mandatory=mandatory;this.canDisable=canDisable&&!mandatory;
            ArrayList<String> sorted=new ArrayList<>();
            for(String value:ORDER)if(levels.contains(value))sorted.add(value);
            this.levels=Collections.unmodifiableList(sorted);
            this.selected=this.levels.contains(selected)?selected:"off";
        }
        boolean known(){return !"unknown".equals(mode);}
        Config select(String level){return new Config(mode,levels,canDisable,mandatory,level);}
        JSONObject wire(JSONObject body) throws JSONException {
            boolean off="off".equals(selected);
            if(off&&!canDisable)return body;
            switch(mode){
                case "effort":
                    return body.put("reasoning_effort",off?"none":selected);
                case "deepseek":
                    body.put("thinking",new JSONObject().put("type",off?"disabled":"enabled"));
                    if(!off)body.put("reasoning_effort",selected);
                    return body;
                case "router":
                    return body.put("reasoning",new JSONObject().put("effort",off?"none":selected));
                default: return body;
            }
        }
        JSONObject json() throws JSONException {
            return new JSONObject().put("mode",mode).put("levels",new JSONArray(levels)).put("disable",canDisable)
                .put("mandatory",mandatory).put("selected",selected);
        }
        static Config read(JSONObject j) {
            if(j==null)return UNSET;
            String mode=j.optString("mode");
            if("unsupported".equals(mode))return NO;
            if(!Arrays.asList("effort","deepseek","router").contains(mode))return UNSET;
            return new Config(mode,entries(j.optJSONArray("levels")),j.optBoolean("disable"),j.optBoolean("mandatory"),j.optString("selected"));
        }
    }
    static Config metadata(String host,JSONObject j) {
        if(j==null)return UNSET;
        JSONObject capabilities=j.optJSONObject("capabilities"), detail=j.optJSONObject("reasoning");
        if(Boolean.FALSE.equals(j.opt("supports_reasoning"))||Boolean.FALSE.equals(j.opt("reasoning"))||
            capabilities!=null&&Boolean.FALSE.equals(capabilities.opt("reasoning")))return NO;
        if("openrouter.ai".equalsIgnoreCase(host)&&detail!=null) {
            boolean mandatory=detail.optBoolean("mandatory");
            List<String> levels=entries(detail.optJSONArray("supported_efforts"));
            if(detail.has("supported_efforts")&&detail.isNull("supported_efforts"))
                levels=Arrays.asList("minimal","low","medium","high","xhigh","max");
            return new Config("router",levels,!mandatory,mandatory,"off");
        }
        JSONObject effort=j.optJSONObject("effort");
        if("api.deepseek.com".equalsIgnoreCase(host)&&effort!=null&&effort.has("supported_levels"))
            return new Config("deepseek",entries(effort.optJSONArray("supported_levels")),true,false,"off");
        for(JSONObject node:new JSONObject[]{j,capabilities,j.optJSONObject("parameters"),detail}) {
            if(node==null)continue;
            List<String> levels=advertised(node);
            if(!levels.isEmpty()) {
                boolean mandatory=node.optBoolean("mandatory")||j.optBoolean("mandatory_reasoning")
                    ||(detail!=null&&detail.optBoolean("mandatory"));
                boolean canTurnOff=levels.contains("none")||node.optBoolean("supports_reasoning_off")||j.optBoolean("supports_reasoning_off");
                return new Config("effort",levels,canTurnOff,mandatory,"off");
            }
        }
        JSONArray supported=j.optJSONArray("supported_parameters");
        for(int i=0;supported!=null&&i<supported.length();i++){
            if("reasoning_effort".equals(supported.optString(i)))return known("api.openai.com",j.optString("id"));
        }
        return UNSET;
    }
    private static List<String> advertised(JSONObject obj){
        for(String k:Arrays.asList("supported_reasoning_efforts","reasoning_efforts","reasoning_levels","supported_efforts",
            "reasoning_effort","supported_levels")) {
            Object param=obj.opt(k);
            if(param instanceof JSONArray)return entries((JSONArray)param);
            if(param instanceof JSONObject) {
                JSONObject d=(JSONObject)param;
                for(String s:Arrays.asList("enum","values","options","supported_levels","supported_efforts","allowed_values")){
                    JSONArray result=d.optJSONArray(s);
                    if(result!=null)return entries(result);
                }
            }
        }
        return Collections.emptyList();
    }
    private static List<String> entries(JSONArray items){
        ArrayList<String> out=new ArrayList<>();
        if(items!=null)for(int i=0;i<items.length()&&i<64;i++) {
            Object obj=items.opt(i);
            String s=(obj instanceof JSONObject?((JSONObject)obj).optString("value"):items.optString(i)).trim().toLowerCase(Locale.ROOT);
            if(("none".equals(s)||ORDER.contains(s))&&!out.contains(s))out.add(s);
        }
        return out;
    }
    static Config known(String host,String model){
        String name=model.toLowerCase(Locale.ROOT).replaceFirst("-[0-9]{4}-[0-9]{2}-[0-9]{2}$","");
        if("api.deepseek.com".equalsIgnoreCase(host)) {
            if(name.matches("deepseek-(flash|v4-pro)"))
                return new Config("deepseek",Arrays.asList("low","high","max"),true,false,"off");
            if("deepseek-reasoner".equals(name))return new Config("deepseek",Collections.emptyList(),false,true,"off");
            if("deepseek-chat".equals(name))return NO;
        }
        if(!"api.openai.com".equalsIgnoreCase(host))return UNSET;
        if(name.matches("gpt-6([.]2-(astra|sol)|[.]1-sol|-astra|-sol)"))
            return new Config("effort",OPENAI_ALL,false,true,"off");
        if(name.matches("gpt-(5[.]6(-(terra|sol|luna))?|6[.]1-terra|6-luna)"))
            return new Config("effort",OPENAI_ALL,true,false,"off");
        if(name.matches("gpt-(5[.]1|5[.]2|5[.]4|5[.]5)"))
            return new Config("effort",name.equals("gpt-5.1")?Arrays.asList("low","medium","high"):Arrays.asList("low","medium","high","xhigh"),true,false,"off");
        if(name.matches("gpt-5(-(mini|nano))?"))
            return new Config("effort",Arrays.asList("minimal","low","medium","high"),false,true,"off");
        if(name.matches("(o1|o3|o4-mini|o3-mini)"))
            return new Config("effort",Arrays.asList("low","medium","high"),false,true,"off");
        return UNSET;
    }
}

