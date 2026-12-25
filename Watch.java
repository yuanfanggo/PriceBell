package app.price.bell;
import android.app.*;
import android.content.*;
import android.os.*;
import android.media.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
public class Watch extends Service {
 static volatile boolean running;
 static NotificationManager manager(Context c){return c.getSystemService(NotificationManager.class);}
 static void channels(Context c){
 NotificationChannel a=new NotificationChannel("alarm","到价响铃",4);
 a.setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
 a.enableVibration(true);a.setVibrationPattern(new long[]{0,800,250,800,250,800});
 manager(c).createNotificationChannel(a);
 manager(c).createNotificationChannel(new NotificationChannel("watch","监测状态",2));}
 static Notification note(Context c,String title,String body,boolean loud){
 Notification.Builder b=new Notification.Builder(c,loud?"alarm":"watch").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(PendingIntent.getActivity(c,0,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(loud);
 if(loud)b.setCategory(Notification.CATEGORY_ALARM).setTimeoutAfter(60000);
 Notification n=b.build();if(loud)n.flags|=Notification.FLAG_INSISTENT;return n;}
 static void alert(Context c,int key,String title,String body){
 Notification n=note(c,title,body,true);n.deleteIntent=null;
 manager(c).notify(key,n);}
 final Handler ui=new Handler(Looper.getMainLooper());
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 final Feeds feeds=new Feeds();
 final MonitorPolicy policy=new MonitorPolicy();
 SharedPreferences p;
 MonitorPower power;
 boolean busy,again,sleeping,warned;
 int failures;
 long lastStart;
 boolean retryPending;
 String lastHkStatus="";
 final Runnable check=this::begin;
 final SharedPreferences.OnSharedPreferenceChangeListener listener=(prefs,key)->{
     if(key!=null && (key.startsWith("ar") || key.equals("protect") || key.equals(CalendarSync.MODE) || key.equals(CalendarSync.VERSION))){
         refreshPower();
         schedule(0);
     }
 };
 public IBinder onBind(Intent i){return null;}
 public void onCreate(){
     super.onCreate();
     channels(this);
     manager(this).createNotificationChannel(new NotificationChannel("health","行情异常提醒",3));
     p=getSharedPreferences("rules",0);
     CalendarSync.init(this);
     startForeground(1,note(this,"到价铃正在监测","仅交易时段查询行情",false));
     running=true;
     power=new MonitorPower(this);
     p.registerOnSharedPreferenceChangeListener(listener);
     RunLog.event(this,"后台监测服务启动");
 }
 public int onStartCommand(Intent i,int f,int id){
     refreshPower();
     schedule(0);
     return START_STICKY;
 }
 public void onDestroy(){
     running=false;
     p.unregisterOnSharedPreferenceChangeListener(listener);
     ui.removeCallbacks(check);
     power.close();
     worker.shutdownNow();
     feeds.close();
     manager(this).cancel(3);
     RunLog.event(this,"后台监测服务停止");
     super.onDestroy();
 }
 Set<String> active(){
     Set<String> ids=new LinkedHashSet<>();
     for(String k:p.getAll().keySet())if(k.startsWith("r") && p.getBoolean("a"+k,false))
         ids.add(p.getString(k,"").split(",")[0]);
     return ids;
 }
 void refreshPower(){
     java.time.Instant now=java.time.Instant.now();
     power.update(active().stream().anyMatch(id->MarketHours.open(id,now)));
 }
 void schedule(long ms){
     if(worker.isShutdown())return;
     ui.removeCallbacks(check);
     if(ms==0)retryPending=false;
     if(busy){again=true;return;}
     ui.postDelayed(check,ms);
 }
 void begin(){
     if(worker.isShutdown())return;
     if(busy){again=true;return;}
     CalendarSync.check(this);
     Set<String> all=active();
     Set<String> ids=new LinkedHashSet<>(all);
     long wall=System.currentTimeMillis();
     java.time.Instant now=java.time.Instant.ofEpochMilli(wall);
     ids.removeIf(id->!MarketHours.open(id,now));
     power.update(!ids.isEmpty());
     if(all.isEmpty()){stopSelf();return;}
     if(ids.isEmpty()){
         long when=MonitorPolicy.nextOpen(all,wall);
         power.waitFor(when);
         lastStart=0;
         failures=0;
         retryPending=false;
         warning(policy.update(ids,ids,ids,0,false));
         if(!sleeping){
             RunLog.check(this,true,0,0,0,0,false);
             manager(this).notify(1,note(this,"到价铃 · 等待开市","休市不请求行情，已释放唤醒锁",false));
         }
         sleeping=true;
         schedule(Math.max(1000,when-wall));
         return;
     }
     sleeping=false;
     busy=true;
     long start=SystemClock.elapsedRealtime();
     boolean extra=retryPending && start-lastStart<5200 && ids.containsAll(policy.retry);
     retryPending=false;
     if(extra)ids.retainAll(policy.retry);
     long gap=extra || lastStart==0?0:start-lastStart;
     if(!extra)lastStart=start;
     String state=power.state();
     worker.execute(()->{
         feeds.retry=extra;
         long version=HkVault.revision(this);
         String key=null;
         boolean broken=false;
         if(ids.stream().anyMatch(s->s.startsWith("hk")) && HkVault.configured(this)){
             try{key=HkVault.read(this);}catch(Exception e){broken=true;}
         }
         Map<String,Quote> data;
         try{data=feeds.read(ids,key,version);}
         catch(RuntimeException ex){data=new HashMap<>();feeds.networkFailure=true;}
         Map<String,Quote> result=data;
         String hk=broken?"港股密钥读取失败，请重新配置":feeds.hkStatus;
         ui.post(()->{
             if(worker.isShutdown())return;
             try {
                 if(version==HkVault.revision(this)){
                     if(!hk.equals(lastHkStatus)){
                         lastHkStatus=hk;
                         if(!hk.isEmpty())RunLog.event(this,hk);
                     }
                     finishRound(ids,result,gap,state,extra);
                 }else again=true;
             }finally{
                 busy=false;
                 refreshPower();
                 long elapsed=SystemClock.elapsedRealtime()-lastStart;
                 long delay=retryPending?2500:MonitorPolicy.delay(elapsed,Math.max(2,failures));
                 schedule(again?0:delay);
                 again=false;
             }
         });
     });
 }
 void warning(boolean problem){
     if(warned==problem)return;
     warned=problem;
     if(!problem){manager(this).cancel(3);return;}
     RunLog.event(this,"持续 60 秒缺少新鲜报价 · 已提示");
     manager(this).notify(3,new Notification.Builder(this,"health")
         .setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("到价铃 · 行情可能中断")
         .setContentText("部分股票持续 60 秒无两分钟内报价，请检查网络和行情权限")
         .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE))
         .setAutoCancel(true).build());
 }
 void finishRound(Set<String> ids,Map<String,Quote> data,long gap,String state,boolean extra){
     int valid=0,missing=0,stale=0,delayed=0;
     Set<String> fresh=new HashSet<>();
     java.time.Instant now=java.time.Instant.now();
     Set<String> open=active();
     open.removeIf(id->!MarketHours.open(id,now));
     ids.retainAll(open);
     ids.removeIf(id->!MarketHours.open(id,now));
     if(ids.isEmpty()){again=true;return;}
     data.keySet().retainAll(ids);
     for(String k:p.getAll().keySet())if(k.startsWith("r")&&p.getBoolean("a"+k,false)){
         String[] r=p.getString(k,"").split(",");
         if(!ids.contains(r[0]))continue;
         Quote q=data.get(r[0]);
         if(q!=null)q.age=now.getEpochSecond()-q.stamp;
         boolean ok=q!=null&&q.fresh(p.getBoolean("delay",false));
         if(q==null)missing++;else if(!ok)stale++;else if(q.age>120)delayed++;else fresh.add(r[0]);
         String msg=q==null?"未取得可用报价，等待重试"+feeds.cached(r[0],now.getEpochSecond()):q.label+" · 查询时 "+q.elapsed()+(ok?(q.age>120?" · 延时":""):" · 报价过旧或时间异常，未触发");
         SharedPreferences.Editor e=p.edit().putString("q"+k,msg);
         if(ok){valid++;if(q.hit(r[1],r[2])){
             alert(this,Integer.parseInt(k.substring(1)),"到价 · "+Amount.headline(r),Amount.reference(r)+"\n"+msg);
             RunLog.event(this,"规则 #"+k.substring(1)+" 到价 · 已提交通知");
             e.putBoolean("a"+k,false).putBoolean("f"+k,true);
         }}
         e.apply();
     }
     if(!extra)failures=data.isEmpty()?Math.min(6,failures+1):0;
     else if(!data.isEmpty())failures=0;
     warning(policy.update(open,ids,fresh,SystemClock.elapsedRealtime(),extra));
     retryPending=!policy.retry.isEmpty() && SystemClock.elapsedRealtime()-lastStart<2500;
     RunLog.metrics(this,ids,policy.gaps,data,gap,state,feeds,retryPending?1:Math.max(2,failures));
     RunLog.check(this,false,valid,stale,missing,delayed,feeds.networkFailure);
     manager(this).notify(1,note(this,"到价铃 · "+(extra?"局部重试 ":"")+valid+" 条有效报价",
         java.time.LocalTime.now().withNano(0)+" · "+state+(retryPending?" · 即将重试":""),false));
 }
}
