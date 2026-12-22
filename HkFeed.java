package app.price.bell;

import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

final class HkFeed {
    static final class InvalidKey extends IOException {}
    static Quote parse(String id,String body,long now) throws Exception {
        JSONObject root=new JSONObject(body);
        int ret=root.getInt("ret");
        if(ret==5002)throw new InvalidKey();
        if(ret!=0)throw new IOException();
        JSONObject rsp=root.getJSONObject("rsp");
        int code=rsp.getInt("ret_code");
        if(code==5002)throw new InvalidKey();
        if(code!=0)throw new IOException();
        JSONObject data=new JSONObject(rsp.getString("data"));
        JSONObject base=data.getJSONObject("BaseInfo"),hq=data.getJSONObject("HQInfo");
        if(!id.matches("hk[0-9]{5}") || base.getInt("Setcode")!=31 ||
                !id.equals("hk"+base.getString("Code")))throw new IOException();
        String date=hq.get("HQDate").toString(),time=hq.get("HQTime").toString();
        if(!date.matches("[0-9]{8}")||!time.matches("[0-9]{5,6}"))throw new IOException();
        String[] fields=new String[31];
        fields[1]=base.optString("Name",id.substring(2));
        fields[2]=id.substring(2);
        fields[3]=hq.get("Now").toString();
        fields[30]=date+(time.length()==5?"0":"")+time;
        Quote q=new Quote(id,fields,now,"中金财富");
        if(!q.newer(null))throw new IOException();
        return q;
    }

    static Quote get(String id,String key) throws Exception {
        if(!id.matches("hk[0-9]{5}"))throw new IOException();
        JSONObject payload=new JSONObject().put("Head",new JSONObject().put("Target",1))
            .put("Setcode","31").put("Code",id.substring(2)).put("HasProInfo",1)
            .put("HasHQInfo",1).put("HasExtInfo",1).put("HasCwInfo",1);
        JSONObject param=new JSONObject().put("entry","HQServ.PBHQInfo").put("tdx_param",payload.toString());
        byte[] bytes=new JSONObject().put("cmdname","SkillTdxQuotationQueryCommon").put("param",param)
            .toString().getBytes(StandardCharsets.UTF_8);
        HttpsURLConnection h=(HttpsURLConnection)new URL("https://skill.ciccwm.com/zzt/ext/fcgi/common.fcgi").openConnection();
        try {
            h.setInstanceFollowRedirects(false);
            h.setUseCaches(false);
            h.setConnectTimeout(2200);
            h.setReadTimeout(2500);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setFixedLengthStreamingMode(bytes.length);
            h.setRequestProperty("Content-Type","application/json");
            h.setRequestProperty("User-Agent","PriceBell/Android");
            h.setRequestProperty("version","20260612");
            h.setRequestProperty("Cookie","apiKey="+key);
            try(OutputStream out=h.getOutputStream()){out.write(bytes);}
            int status=h.getResponseCode();
            if(status==401)throw new InvalidKey();
            if(status!=200)throw new IOException();
            try(Reader reader=new InputStreamReader(h.getInputStream(),StandardCharsets.UTF_8)){
                StringBuilder result=new StringBuilder();
                char[] buf=new char[4096];
                int count;
                while((count=reader.read(buf))!=-1){
                    if(result.length()+count>262144)throw new IOException();
                    result.append(buf,0,count);
                }
                return parse(id,result.toString(),System.currentTimeMillis()/1000);
            }
        } finally {h.disconnect();}
    }
}
