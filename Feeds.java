package app.price.bell;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

final class Feeds {
    boolean networkFailure,sourceFailed;
    String diagnostics="";
    private int hkFailures,usFailures;
    private int cursor;
    private final ExecutorService pool = Executors.newFixedThreadPool(5);
    private long retryAt;
    private final Map<String,Quote> latest=new HashMap<>();
    final Sample hk=new Sample(),qq=new Sample();
    boolean retry;
    static final class Sample {
        int requested,good,old,back;
        long age;
        void reset(){requested=good=old=back=0;age=0;}
    }
    boolean backward(String id,Quote q){
        Quote last=latest.get(id);
        return last!=null && q.stamp<last.stamp;
    }
    boolean needsBackup(String id,Quote q,long time){
        return q==null || backward(id,q) || time-q.stamp>=15 || q.stamp>time+5;
    }
    void measure(Sample sample,String id,Quote q){
        if(backward(id,q))sample.back++;
        else if(q.fresh(false)){sample.good++;sample.age+=Math.max(0,q.age);}
        else sample.old++;
    }
    String cached(String id,long now){
        Quote q=latest.get(id);
        if(q==null || now<q.stamp || now-q.stamp>120)return "";
        return " · 仅展示缓存 "+q.label+"（不触发）";
    }

    // A slower feed must not trigger on a trade older than one already observed.
    Map<String,Quote> ordered(Set<String> ids,Map<String,Quote> data) {
        if(!retry)latest.keySet().retainAll(ids);
        long time=now();
        data.entrySet().removeIf(e->{
            Quote q=e.getValue();
            q.age=time-q.stamp;

            if(q.age < -5 || backward(e.getKey(),q))return true;
            latest.put(e.getKey(),q);
            return false;
        });
        return data;
    }
    void close(){pool.shutdownNow();}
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

    static Quote snapshot(String id,String json,long time) throws Exception {
        JSONObject root=new JSONObject(json);
        if(root.getInt("code")!=0)throw new IOException();
        org.json.JSONArray a=root.getJSONObject("data").getJSONObject(id)
                .getJSONObject("qt").getJSONArray(id);
        if(!"real".equals(a.getString(0)))throw new IOException();
        String[] f=new String[31];
        for(int i:new int[]{1,2,3,30})f[i]=a.getString(i);
        return new Quote(id,f,time,"腾讯美股快照");
    }

    private Quote fast(String id) throws Exception {
        HttpURLConnection h=connect("https://web.ifzq.gtimg.cn/appstock/app/usMinute/query?code="+id,retry?800:1800);
        try(BufferedReader in=new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8"))){
            StringBuilder body=new StringBuilder();
            String line;
            while((line=in.readLine())!=null){
                body.append(line);
                if(body.length()>262144)throw new IOException();
            }
            return snapshot(id,body.toString(),now());
        } finally {h.disconnect();}
    }

    private static HttpURLConnection connect(String url,int timeout) throws IOException {
        HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();
        h.setConnectTimeout(timeout);
        h.setReadTimeout(timeout);
        h.setUseCaches(false);
        h.setRequestProperty("Cache-Control","no-cache");
        return h;
    }

    private int hkCursor;
    private long hkRetryAt,revision=-1;
    String hkStatus="";

    private void hongKong(Set<String> ids,Map<String,Quote> data,String key,long version)
            throws InterruptedException {
        if(revision!=version){
            revision=version;
            hkRetryAt=0;hkFailures=0;
            hkStatus="";
        }
        if(key==null || now()<hkRetryAt)return;
        List<String> symbols=new ArrayList<>();
        for(String id:ids)if(id.matches("hk[0-9]{5}"))symbols.add(id);
        if(symbols.isEmpty())return;
        Collections.rotate(symbols,-(hkCursor%symbols.size()));
        List<Callable<Quote>> tasks=new ArrayList<>();
        for(String id:symbols.subList(0,Math.min(3,symbols.size())))tasks.add(()->HkFeed.get(id,key));
        hkCursor=(hkCursor+tasks.size())%symbols.size();
        hk.requested=tasks.size();
        List<Future<Quote>> results=pool.invokeAll(tasks,retry?1300:3500,TimeUnit.MILLISECONDS);
        int hits=0;
        boolean denied=false;
        for(int i=0;i<results.size();i++){
            try{
                Quote q=results.get(i).get();
                measure(hk,symbols.get(i),q);
                data.put(symbols.get(i),q);
                hits++;
            }catch(ExecutionException e){
                if(e.getCause() instanceof HkFeed.InvalidKey)denied=true;
            }catch(CancellationException ignored){}
        }
        if(hits<tasks.size() && !denied)sourceFailed=true;
        if(hits>0)hkFailures=0;
        if(denied){
            hkRetryAt=now()+600;
            hkStatus="中金财富鉴权失败，请更新密钥 · 暂用腾讯";
        }else if(hits==0){
            hkRetryAt=++hkFailures==1?0:now()+60;
            hkStatus=hkFailures==1?"中金财富请求失败 · 将重试":"中金财富暂不可用 · 60 秒后重试";
        }else if(hits<tasks.size()){
            hkStatus="部分中金港股查询失败 · 已补查腾讯";
        }else{
            hkStatus=symbols.size()>3?"中金港股轮换查询 · 每轮最多 3 只":"中金港股查询成功";
        }
    }

    Map<String,Quote> read(Set<String> ids,String hkKey,long version) {
        hk.reset();qq.reset();
        networkFailure=false;sourceFailed=false;diagnostics="";
        Map<String,Quote> data=new HashMap<>();
        List<String> us=new ArrayList<>();
        for(String id:ids)if(id.matches("us[A-Z]{1,6}"))us.add(id);
        // Limit concurrent requests. Larger watchlists rotate through the fast path.
        if(!us.isEmpty() && now()>=retryAt){
            Collections.rotate(us,-(cursor%us.size()));
            List<Callable<Quote>> tasks=new ArrayList<>();
            for(String id:us.subList(0,Math.min(5,us.size())))tasks.add(()->fast(id));
            cursor=(cursor+tasks.size())%us.size();
            try{
                List<Future<Quote>> results=pool.invokeAll(tasks,retry?1300:2300,TimeUnit.MILLISECONDS);
                qq.requested+=tasks.size();
                for(int i=0;i<results.size();i++){
                    try{
                        Quote q=results.get(i).get();
                        measure(qq,us.get(i),q);
                        if(q.newer(null))data.put(us.get(i),q);
                    }catch(ExecutionException | CancellationException ignored){}
                }
                if(data.size()<tasks.size())sourceFailed=true;
                if(data.isEmpty()){
                    if(++usFailures>=2)retryAt=now()+60;
                }else usFailures=0;
                diagnostics="美股快照 "+data.size()+"/"+tasks.size();
            }catch(InterruptedException e){
                Thread.currentThread().interrupt();
                return data;
            }catch(RejectedExecutionException e){return data;}
        }
        try{hongKong(ids,data,hkKey,version);}
        catch(InterruptedException e){Thread.currentThread().interrupt();return data;}
        catch(RejectedExecutionException e){return data;}
        if(ids.stream().anyMatch(id->id.startsWith("hk"))){
            long hits=data.keySet().stream().filter(id->id.startsWith("hk")).count();
            diagnostics+=hkKey==null?"中金未启用":now()<hkRetryAt?"中金暂停":"中金返回 "+hits+" 条";
        }
        List<String> keys=new ArrayList<>();
        for(String id:ids) {
            Quote fastQuote=data.get(id);
            if(!needsBackup(id,fastQuote,now()))continue;
            qq.requested++;
            keys.add(id);
            if(id.startsWith("us")||id.startsWith("hk"))keys.add("r_"+id);
        }
        if(keys.isEmpty() || Thread.currentThread().isInterrupted())return ordered(ids,data);
        try {
            HttpURLConnection h=connect("https://qt.gtimg.cn/q="+String.join(",",keys),retry?900:3500);
            try(BufferedReader in=new BufferedReader(new InputStreamReader(h.getInputStream(),"GBK"))){
                Map<String,Quote> batch=new HashMap<>();
                String s;
                while((s=in.readLine())!=null)accept(batch,ids,s,now());
                batch.forEach((id,q)->{
                    measure(qq,id,q);
                    if(q.newer(data.get(id)))data.put(id,q);
                });
            } finally {h.disconnect();}
            diagnostics+=(diagnostics.isEmpty()?"":" · ")+"腾讯批量已响应";
        } catch(IOException ignored) {
            networkFailure=true;
            diagnostics+=(diagnostics.isEmpty()?"":" · ")+"腾讯批量网络失败";
        }

        return ordered(ids,data);
    }
}
