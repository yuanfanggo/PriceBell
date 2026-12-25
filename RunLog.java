package app.price.bell;

import android.app.AlertDialog;
import android.content.*;
import android.content.SharedPreferences;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class RunLog {
    private static final int LIMIT = 200;
    private static final DateTimeFormatter FORMAT =
        DateTimeFormatter.ofPattern("MM-dd HH:mm:ss",Locale.US);
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("monitor_log",Context.MODE_PRIVATE);
    }
    private static String time(long ms) {
        return ms == 0 ? "暂无" : FORMAT.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()));
    }
    private static void append(SharedPreferences p,SharedPreferences.Editor e,long now,String text) {
        int n=p.getInt("next",0);
        e.putString("line"+(n%LIMIT),time(now)+"  "+text).putInt("next",n+1);
    }
    static synchronized void event(Context c,String text) {
        SharedPreferences p=prefs(c);
        SharedPreferences.Editor e=p.edit();
        append(p,e,System.currentTimeMillis(),text);
        e.apply();
    }
    static synchronized void check(Context c,boolean idle,int valid,int stale,int missing,
                                   int delayed,boolean network) {
        SharedPreferences p=prefs(c);
        long now=System.currentTimeMillis();
        long previous=p.getLong("check",0);
        String result=idle?"休市等待 · 未请求行情":"有效 "+valid+" 条";
        if(delayed>0)result+="（含延时 "+delayed+" 条）";
        if(stale>0)result+=" · 过期或异常 "+stale+" 条";
        if(missing>0)result+=(network?" · 网络请求失败 ":" · 无可用报价 ")+missing+" 条";
        SharedPreferences.Editor e=p.edit().putLong("check",now).putBoolean("idle",idle)
            .putString("result",result);
        if(!idle)e.putLong("query",now);
        if(valid>0)e.putLong("success",now);
        long gap=now-previous;
        if(!idle && !p.getBoolean("idle",false) && previous>0 && gap>45000)
            append(p,e,now,"距上次检查 "+gap/1000+" 秒 · "+result);
        else if(!result.equals(p.getString("result","")) ||
                now-p.getLong("sample",0)>=(idle?3600000:60000)) {
            append(p,e,now,result);
            e.putLong("sample",now);
        }
        e.apply();
    }
    static synchronized void metrics(Context c,java.util.Set<String> ids,java.util.Map<String,Long> gaps,java.util.Map<String,Quote> data,
                                     long gap,String state,Feeds feeds,int failures){
        int requested=ids.size();
        String diagnostics=feeds.diagnostics;
        int behind=feeds.hk.behind+feeds.qq.behind+feeds.sina.behind;
        if(behind>0)diagnostics+=" · 落后已用报价 "+behind;
        if(feeds.hk.back+feeds.qq.back+feeds.sina.back>0)diagnostics+=" · 同源倒退 "+(feeds.hk.back+feeds.qq.back+feeds.sina.back);
        if(feeds.retry)state+=" · 局部重试";
        SharedPreferences p=prefs(c);
        SharedPreferences.Editor e=p.edit();
        long age=0;
        int fresh=0;
        java.util.Map<String,Long> ages=new java.util.TreeMap<>();
        for(Quote q:data.values()){
            long seconds=Math.max(0,q.age);
            if(q.fresh(false)){fresh++;age+=seconds;}
            ages.put(q.source,Math.max(ages.getOrDefault(q.source,0L),seconds));
        }
        StringBuilder used=new StringBuilder(state);
        for(String source:ages.keySet())used.append(" · ").append(source).append(" 最旧 ").append(ages.get(source)).append(" 秒");
        if(!diagnostics.isEmpty())used.append(" · ").append(diagnostics);
        if(failures==1)used.append(" · 2.5 秒后重试");
        if(failures>=6)used.append(" · 降频至 30 秒");
        String info=used.toString();
        long now=System.currentTimeMillis();
        String marker=state+ages.keySet()+diagnostics+Math.min(failures,2);
        if(!marker.equals(p.getString("marker","")) || now-p.getLong("lastMetrics",0)>=60000 || gap>20000){
            append(p,e,now,info+" · 间隔 "+(feeds.retry?"不计":gap==0?"首次":seconds(gap)));
            e.putLong("lastMetrics",now).putString("marker",marker);
        }
        LocalDate today=LocalDate.now();
        boolean reset=!today.toString().equals(p.getString("day",""));
        e.putString("day",today.toString());
        long midnight=today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        for(String market:MARKETS){
            int count=0,ok=0;
            for(String id:ids)if(MonitorPolicy.market(id).equals(market)){
                count++;
                Quote q=data.get(id);
                if(q!=null && q.fresh(false))ok++;
            }
            long missing=gaps.getOrDefault(market,0L);
            tally(p,e,"all"+market,false,count,ok,missing);
            tally(p,e,"day"+market,reset,count,ok,Math.min(missing,Math.max(0,now-midnight)));
        }
        sample(p,e,"新浪",feeds.sina);
        sample(p,e,"中金",feeds.hk);
        sample(p,e,"腾讯",feeds.qq);
        e.putString("sources",info).putLong("lastGap",gap)
         .putLong("v16maxGap",Math.max(gap,p.getLong("v16maxGap",0)))
         .putLong("v16wanted",p.getLong("v16wanted",0)+requested)
         .putLong("v16received",p.getLong("v16received",0)+data.size())
         .putLong("v16recent",p.getLong("v16recent",0)+fresh)
         .putLong("v16ageTotal",p.getLong("v16ageTotal",0)+age)
         .putLong("v16rounds",p.getLong("v16rounds",0)+1).apply();
    }
    private static final String[] MARKETS={"港股","A股","美股"};
    private static void tally(SharedPreferences p,SharedPreferences.Editor e,String k,boolean reset,int n,int ok,long gap){
        e.putLong(k+"n",(reset?0:p.getLong(k+"n",0))+n)
         .putLong(k+"ok",(reset?0:p.getLong(k+"ok",0))+ok)
         .putLong(k+"gap",Math.max(gap,reset?0:p.getLong(k+"gap",0)));
    }
    private static String markets(SharedPreferences p,String prefix,String title){
        StringBuilder out=new StringBuilder();
        for(String market:MARKETS){
            String k=prefix+market;
            long n=p.getLong(k+"n",0),ok=p.getLong(k+"ok",0);
            if(n>0)out.append(String.format(Locale.US,"\n%s · %d/%d (%.1f%%) · 最长缺价 %s",
                market,ok,n,100.0*ok/n,seconds(p.getLong(k+"gap",0))));
        }
        return "\n"+title+" · 两分钟内"+(out.length()==0?" 暂无":out.toString());
    }
    private static void sample(SharedPreferences p,SharedPreferences.Editor e,String key,Feeds.Sample s){
        if(s.requested==0)return;
        key="v16"+key;
        e.putLong(key+"behind",p.getLong(key+"behind",0)+s.behind)
         .putLong(key+"n",p.getLong(key+"n",0)+s.requested)
         .putLong(key+"ok",p.getLong(key+"ok",0)+s.good)
         .putLong(key+"age",p.getLong(key+"age",0)+s.age)
         .putLong(key+"old",p.getLong(key+"old",0)+s.old)
         .putLong(key+"back",p.getLong(key+"back",0)+s.back);
    }
    private static String source(SharedPreferences p,String name){
        String key="v16"+name;
        long n=p.getLong(key+"n",0),ok=p.getLong(key+"ok",0);
        if(n==0)return "";
        return String.format(Locale.US,"\n%s · 新鲜成功 %d/%d (%.1f%%) · 均差 %s · 同源倒退 %d · 落后已用 %d · 超时效或异常 %d",
            name,ok,n,100.0*ok/n,ok==0?"暂无":seconds(p.getLong(key+"age",0)*1000/ok),
            p.getLong(key+"back",0),p.getLong(key+"behind",0),p.getLong(key+"old",0));
    }
    private static String seconds(long ms){
        return String.format(Locale.US,"%.1f 秒",ms/1000.0);
    }
    static String health(Context c){return health(prefs(c));}
    private static String health(SharedPreferences p){
        long wanted=p.getLong("v16wanted",0),received=p.getLong("v16received",0);
        long recent=p.getLong("v16recent",0);
        if(wanted==0)return "等待开市查询";
        return String.format(Locale.US,"%d 轮 · 取价成功 %.1f%% · 两分钟内 %.1f%%",
                p.getLong("v16rounds",0),100.0*received/wanted,100.0*p.getLong("v16recent",0)/wanted)
            +"\n新鲜报价平均时间差 "+(recent==0?"暂无":seconds(p.getLong("v16ageTotal",0)*1000/recent))
            +" · 超过两分钟 "+(received-recent)+" 次"
            +" · 最长间隔 "+seconds(p.getLong("v16maxGap",0))
            +(LocalDate.now().toString().equals(p.getString("day",""))?markets(p,"day","今日"):"\n今日暂无查询")
            +markets(p,"all","累计")
            +source(p,"中金")+source(p,"新浪")+source(p,"腾讯")
            +"\n上轮 "+p.getString("sources","");
    }
    static String status(Context c) {
        SharedPreferences p=prefs(c);
        long last=p.getLong("check",0);
        if(last==0)return Watch.running?"正在等待首次检查":"暂无监测记录";
        boolean idle=p.getBoolean("idle",false);
        long gap=(System.currentTimeMillis()-last)/1000;
        if(Watch.running && !idle && gap>45)return "检查已间隔 "+gap+" 秒，请检查后台权限";
        return "上次检查 "+time(last)+"\n"+p.getString("result","");
    }
    private static String details(SharedPreferences p) {
        StringBuilder b=new StringBuilder(health(p)).append("\n最近完成查询  ").append(time(p.getLong("query",0)))
            .append("\n最近有效报价  ").append(time(p.getLong("success",0)))
            .append("\n\n手机当地时间 · 最多 200 条\n自 v1.16 升级或清空后按股票计，含局部重试，最长间隔仅统计连续开市监测。休市暂停查询。\n");
        int n=p.getInt("next",0);
        for(int i=n-1;i>=Math.max(0,n-LIMIT);i--)
            b.append("\n").append(p.getString("line"+(i%LIMIT),"")).append("\n");
        if(n==0)b.append("\n暂无记录");
        return b.toString();
    }
    private static String export(Main page,SharedPreferences p) {
        String version="";
        try {
            version=" v"+page.getPackageManager().getPackageInfo(page.getPackageName(),0).versionName;
        } catch(android.content.pm.PackageManager.NameNotFoundException ignored) {}
        return "到价铃"+version+" · Android "+android.os.Build.VERSION.RELEASE+
            " · "+ZoneId.systemDefault()+"\n"+time(System.currentTimeMillis())+
            (Watch.running?"  监测服务运行中":"  监测服务未运行")+"\n"+details(p);
    }
    static void show(Main page) {
        SharedPreferences p=prefs(page);
        ScrollView scroll=new ScrollView(page);
        TextView body=new TextView(page);
        int pad=page.dp(18);
        body.setPadding(pad,pad,pad,pad);
        body.setTextSize(15);
        body.setTextColor(page.ink);
        body.setTextIsSelectable(true);
        body.setText(details(p));
        LinearLayout panel=page.group(null,false);
        LinearLayout tools=page.group(panel,true);
        page.btn(tools,"复制全部",v->{
            try {
                page.getSystemService(ClipboardManager.class).setPrimaryClip(
                    ClipData.newPlainText("到价铃运行日志",export(page,p)));
                page.warn("已复制日志，回到聊天长按粘贴即可");
            } catch(RuntimeException e){page.warn("复制失败，请长按日志选择文字");}
        });
        page.btn(tools,"分享日志",v->{
            Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT,"到价铃运行日志")
                .putExtra(Intent.EXTRA_TEXT,export(page,p));
            try {page.startActivity(Intent.createChooser(send,"分享运行日志"));}
            catch(ActivityNotFoundException e){page.warn("请改用复制全部");}
        });
        scroll.addView(body);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        AlertDialog dialog=new AlertDialog.Builder(page).setTitle("运行日志").setView(panel)
            .setPositiveButton("关闭",null).setNeutralButton("清空",null).create();
        SharedPreferences.OnSharedPreferenceChangeListener changes=(pref,key)->{
            if(("next".equals(key)||"check".equals(key)) && !body.hasSelection())body.setText(details(p));
        };
        dialog.setOnDismissListener(d->p.unregisterOnSharedPreferenceChangeListener(changes));
        dialog.show();
        p.registerOnSharedPreferenceChangeListener(changes);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->
            new AlertDialog.Builder(page).setMessage("清空本机运行日志和检查时间？提醒规则会保留。")
            .setNegativeButton("取消",null).setPositiveButton("清空",(d,i)->{
                p.edit().clear().apply();
                body.setText(details(p));
                scroll.scrollTo(0,0);
            }).show());
    }
}
