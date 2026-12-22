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
        if(previous>0 && gap>(p.getBoolean("idle",false)?150000:45000))
            append(p,e,now,"距上次检查 "+gap/1000+" 秒 · "+result);
        else if(!result.equals(p.getString("result","")) ||
                now-p.getLong("sample",0)>=(idle?3600000:60000)) {
            append(p,e,now,result);
            e.putLong("sample",now);
        }
        e.apply();
    }
    static String status(Context c) {
        SharedPreferences p=prefs(c);
        long last=p.getLong("check",0);
        if(last==0)return Watch.running?"正在等待首次检查":"暂无监测记录";
        boolean idle=p.getBoolean("idle",false);
        long gap=(System.currentTimeMillis()-last)/1000;
        if(Watch.running && gap>(idle?150:45))return "检查已间隔 "+gap+" 秒，请检查后台权限";
        return "上次检查 "+time(last)+"\n"+p.getString("result","");
    }
    private static String details(SharedPreferences p) {
        StringBuilder b=new StringBuilder("最近完成查询  ").append(time(p.getLong("query",0)))
            .append("\n最近有效报价  ").append(time(p.getLong("success",0)))
            .append("\n\n手机当地时间 · 最多 200 条\n相同结果每分钟记录一次，休市每小时一次。\n");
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
