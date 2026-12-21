package app.price.bell;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;

final class Feeds {
    private int cursor;
    private long nextBackup;
    private static long now(){return System.currentTimeMillis()/1000;}

    static void accept(Map<String,Quote> data,Set<String> ids,String s,long time) {
        int end = s.indexOf('=');
        if (!s.startsWith("v_") || end < 3) return;
        String wire = s.substring(2,end);
        String id = wire.startsWith("r_") ? wire.substring(2) : wire;
        if (!ids.contains(id)) return;
        try {
            Quote candidate = new Quote(wire,s,time);
            if (candidate.newer(data.get(id))) data.put(id,candidate);
        } catch (RuntimeException ignored) {}
    }

    static Quote nasdaq(String ticker,String json,long time) throws Exception {
        JSONObject data = new JSONObject(json).getJSONObject("data");
        if (!ticker.equals(data.getString("symbol"))) throw new IOException();
        JSONObject q = data.getJSONObject("primaryData");
        if (!q.getBoolean("isRealTime")) throw new IOException();
        return new Quote(ticker,q.getString("lastSalePrice"),q.getString("lastTradeTimestamp"),time);
    }

    private static HttpURLConnection connect(String url,int timeout) throws IOException {
        HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();
        h.setConnectTimeout(timeout);
        h.setReadTimeout(timeout);
        h.setUseCaches(false);
        h.setRequestProperty("Cache-Control","no-cache");
        return h;
    }

    Map<String,Quote> read(Set<String> ids) {
        Map<String,Quote> data=new HashMap<>();
        List<String> keys=new ArrayList<>();
        for(String id:ids) {
            keys.add(id);
            if(id.startsWith("us")||id.startsWith("hk"))keys.add("r_"+id);
        }
        try {
            HttpURLConnection h=connect("https://qt.gtimg.cn/q="+String.join(",",keys),3500);
            try(BufferedReader in=new BufferedReader(new InputStreamReader(h.getInputStream(),"GBK"))){
                String s;
                while((s=in.readLine())!=null)accept(data,ids,s,now());
            } finally {h.disconnect();}
        } catch(IOException ignored) {}

        // Bound extra traffic to one US backup per cycle. Rotate when several symbols are stale.
        List<String> stale=new ArrayList<>();
        for(String id:ids)if(id.startsWith("us") && (!data.containsKey(id)||now()-data.get(id).stamp>=60))stale.add(id);
        if(!stale.isEmpty() && now()>=nextBackup && !Thread.currentThread().isInterrupted()){
            String id=stale.get(Math.floorMod(cursor++,stale.size()));
            String ticker=id.substring(2);
            try {
                HttpURLConnection h=connect("https://api.nasdaq.com/api/quote/"+ticker+"/info?assetclass=stocks",2200);
                try(BufferedReader in=new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8"))){
                    StringBuilder json=new StringBuilder();
                    String line;
                    while((line=in.readLine())!=null){
                        json.append(line);
                        if(json.length()>262144)throw new IOException();
                    }
                    Quote q=nasdaq(ticker,json.toString(),now());
                    if(q.newer(data.get(id)))data.put(id,q);
                } finally {h.disconnect();}
            } catch(Exception ignored){nextBackup=now()+60;}
        }
        return data;
    }
}
