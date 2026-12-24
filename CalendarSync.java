package app.price.bell;

import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;

/** Called on the main thread, including publication of completed downloads. */
final class CalendarSync {
    private static final String URL_RAW="https://raw.githubusercontent.com/yuanfanggo/PriceBell/calendar/calendar.json";
    private static final String URL_API="https://api.github.com/repos/yuanfanggo/PriceBell/contents/calendar.json?ref=calendar";
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    private static SharedPreferences cache;
    private static CalendarData data;
    private static boolean busy;
    private static long next;
    static final String MODE="hkConnect", VERSION="calendarRevision";

    static void init(Context c){
        if(cache!=null)return;
        cache=c.getSharedPreferences("calendar",0);
        MarketHours.connect=c.getSharedPreferences("rules",0).getBoolean(MODE,false);
        String raw=cache.getString("payload","");
        if(!raw.isEmpty()){
            try{data=new CalendarData(raw);MarketHours.schedule=data;}
            catch(Exception ex){
                cache.edit().remove("payload").remove("last").apply();
                RunLog.event(c,"日历缓存无效，使用内置日历");
            }
        }
        long last=cache.getLong("last",0);
        if(data!=null && last>0 && last<=System.currentTimeMillis())next=tomorrow(last);
    }

    private static long tomorrow(long now){
        return Instant.ofEpochMilli(now).atZone(ZONE).toLocalDate().plusDays(1)
                .atStartOfDay(ZONE).toInstant().toEpochMilli();
    }

    private static String fetch(String endpoint) throws IOException {
        HttpURLConnection h=(HttpURLConnection)new URL(endpoint).openConnection();
        try{
            h.setConnectTimeout(6000);
            h.setReadTimeout(8000);
            h.setInstanceFollowRedirects(false);
            h.setUseCaches(false);
            h.setRequestProperty("User-Agent","PriceBell-Android");
            if(endpoint.equals(URL_API))h.setRequestProperty("Accept","application/vnd.github.raw+json");
            if(h.getResponseCode()!=200 || h.getContentLength()>CalendarData.LIMIT)throw new IOException();
            try(InputStream in=h.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];
                int n;
                while((n=in.read(buf))!=-1){
                    if(out.size()+n>CalendarData.LIMIT)throw new IOException();
                    out.write(buf,0,n);
                }
                return new String(out.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{h.disconnect();}
    }

    static void check(Context c){check(c,null);}
    private static void check(Context c,Runnable done){
        init(c);
        long now=System.currentTimeMillis();
        if(busy || (done==null && now<next && next-now<=86400000L))return;
        busy=true;
        Context app=c.getApplicationContext();
        CalendarData old=data;
        Handler main=new Handler(Looper.getMainLooper());
        new Thread(()->{
            for(String endpoint:new String[]{URL_RAW,URL_API}){
                try{
                    String raw=fetch(endpoint);
                    CalendarData fresh=new CalendarData(raw);
                    boolean same=old!=null && raw.equals(cache.getString("payload",""));
                    if(old!=null && !same && !old.accepts(fresh))continue;
                    long time=System.currentTimeMillis();
                    if(!cache.edit().putString("payload",raw).putLong("last",time)
                            .putBoolean("failed",false).commit())break;
                    main.post(()->{
                        busy=false;
                        next=tomorrow(time);
                        if(!same){
                            data=fresh;
                            MarketHours.schedule=fresh;
                            app.getSharedPreferences("rules",0).edit().putLong(VERSION,fresh.revision).apply();
                            RunLog.event(app,"交易日历已同步 · 至 "+fresh.through()+" 年");
                        }
                        if(done!=null)done.run();
                    });
                    return;
                }catch(Exception ignored){ /* Retry the other GitHub endpoint. */ }
            }
            main.post(()->{
                busy=false;
                next=System.currentTimeMillis()+3600000L;
                if(!cache.getBoolean("failed",false))RunLog.event(app,"日历同步失败，继续使用本地日历");
                cache.edit().putBoolean("failed",true).apply();
                if(done!=null)done.run();
            });
        },"PriceBell-calendar").start();
    }

    private static String status(){
        long last=cache.getLong("last",0);
        int end=data==null?2027:data.through();
        String info=data==null?"内置日历":"缓存版本 "+data.revision;
        if(last>0)info+=" · "+Instant.ofEpochMilli(last).atZone(ZONE)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))+" 同步";
        info+="\n四个市场覆盖至 "+end+" 年";
        if(LocalDate.now(ZONE).getYear()>end)info+=" · 请同步最新日历，节假日可能不准确";
        if(cache.getBoolean("failed",false))info+="\n上次同步失败，已保留本地日历";
        return info;
    }

    static void add(Main page){
        Button entry=page.btn(page.root,"",null);
        Runnable title=()->entry.setText("交易日历 · "+(MarketHours.connect?"港股通":"港股本地"));
        title.run();
        entry.setOnClickListener(v->{
            LinearLayout panel=page.group(null,false);
            int pad=page.dp(20);
            panel.setPadding(pad,pad,pad,0);
            page.label(panel,"所有港股提醒共用，切换立即生效。只调整监测时间，不改变行情来源或判断个股交易资格。",14,page.grey);
            RadioGroup modes=new RadioGroup(page);
            RadioButton local=new RadioButton(page),south=new RadioButton(page);
            local.setId(android.view.View.generateViewId());
            south.setId(android.view.View.generateViewId());
            local.setText("港股本地 · 按港交所交易时段");
            south.setText("港股通 · 仅南向交易可用时段");
            modes.addView(local);modes.addView(south);
            modes.check(MarketHours.connect?south.getId():local.getId());
            page.add(panel,modes);
            modes.setOnCheckedChangeListener((group,id)->{
                MarketHours.connect=id==south.getId();
                page.p.edit().putBoolean(MODE,MarketHours.connect).apply();
                title.run();
                page.render();
                RunLog.event(page,MarketHours.connect?"监测时段已切换为港股通":"监测时段已切换为港股本地");
            });
            TextView state=page.label(panel,status(),14,page.green);
            Button sync=page.btn(panel,"立即同步",null);
            sync.setOnClickListener(b->{
                if(busy){page.warn("正在同步日历");return;}
                state.setText("正在同步…");
                sync.setEnabled(false);
                check(page,()->{
                    if(page.isFinishing()||page.isDestroyed())return;
                    state.setText(status());
                    sync.setEnabled(true);
                });
            });
            ScrollView scroll=new ScrollView(page);
            scroll.addView(panel);
            new AlertDialog.Builder(page).setTitle("交易日历").setView(scroll)
                    .setPositiveButton("关闭",null).show();
        });
    }
}
