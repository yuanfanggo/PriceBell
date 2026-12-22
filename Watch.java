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
 ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
 Handler ui=new Handler(Looper.getMainLooper());
 SharedPreferences p;
 public IBinder onBind(Intent i){return null;}
 public void onCreate(){super.onCreate();channels(this);p=getSharedPreferences("rules",0);
 startForeground(1,note(this,"到价铃正在监测","仅交易时段查询行情",false));running=true;RunLog.event(this,"后台监测服务启动");
 }
 ScheduledFuture<?> next;
 boolean sleeping;
 private synchronized void schedule(long millis){
     if(worker.isShutdown())return;
     if(next!=null)next.cancel(false);
     next=worker.schedule(()->{
         boolean idle=false;
         try{idle=poll();}catch(RuntimeException ex){RunLog.event(this,"检查异常，稍后重试");}finally{
             schedule(idle?60000-System.currentTimeMillis()%60000:10000);
         }
     },millis,TimeUnit.MILLISECONDS);
 }
 public int onStartCommand(Intent i,int f,int id){schedule(0);return START_STICKY;}
 public void onDestroy(){running=false;RunLog.event(this,"后台监测服务停止");worker.shutdownNow();feeds.close();super.onDestroy();}
 boolean vaultError;
 String lastHkStatus="";
 final Feeds feeds=new Feeds();
 boolean poll(){
 Set<String> ids=new LinkedHashSet<>();
 for(String k:p.getAll().keySet())if(k.startsWith("r")&&p.getBoolean("a"+k,false))ids.add(p.getString(k,"").split(",")[0]);
 if(ids.isEmpty()){
     ui.post(()->{
         if(worker.isShutdown())return;
         for(String k:p.getAll().keySet())if(k.startsWith("r")&&p.getBoolean("a"+k,false))return;
         stopSelf();
     });
     return true;
 }
 java.time.Instant now=java.time.Instant.now();
 ids.removeIf(id->!MarketHours.open(id,now));
 if(ids.isEmpty()){
     RunLog.check(this,true,0,0,0,0,false);
     if(!sleeping)ui.post(()->{
         if(!worker.isShutdown())manager(this).notify(1,note(this,"到价铃 · 等待开市","休市期间不请求行情，开市自动恢复",false));
     });
     sleeping=true;
     return true;
 }
 sleeping=false;
 String hkKey=null;
 long version=HkVault.revision(this);
 if(ids.stream().anyMatch(s->s.startsWith("hk")) && HkVault.configured(this)){
     try{hkKey=HkVault.read(this);}catch(Exception e){
         if(!vaultError)RunLog.event(this,"港股密钥读取失败，请重新配置");
         vaultError=true;
     }
 }
 if(hkKey!=null)vaultError=false;
 Map<String,Quote> data=feeds.read(ids,hkKey,version);
 if(version!=HkVault.revision(this))return false;
 if(!feeds.hkStatus.equals(lastHkStatus)){
     lastHkStatus=feeds.hkStatus;
     if(!lastHkStatus.isEmpty())RunLog.event(this,lastHkStatus);
 }
 boolean network=feeds.networkFailure;
 ui.post(()->{
 if(worker.isShutdown())return;
 int valid=0,missing=0,stale=0,delayed=0;
 for(String k:p.getAll().keySet())if(k.startsWith("r")&&p.getBoolean("a"+k,false)){
 String[] r=p.getString(k,"").split(",");if(!ids.contains(r[0]))continue;
 Quote q=data.get(r[0]);
 if(q!=null)q.age=System.currentTimeMillis()/1000-q.stamp;
 boolean ok=q!=null&&q.fresh(p.getBoolean("delay",false));
 if(q==null)missing++;else if(!ok)stale++;else if(q.age>120)delayed++;
 String msg=q==null?"未取得可用报价，等待重试":q.label+" · 查询时 "+q.elapsed()+(ok?(q.age>120?" · 延时":""):" · 报价过旧或时间异常，未触发");
 SharedPreferences.Editor e=p.edit().putString("q"+k,msg);
 if(ok){valid++;if(q.hit(r[1],r[2])){
 alert(this,Integer.parseInt(k.substring(1)),"到价 · "+Amount.headline(r),Amount.reference(r)+"\n"+msg);
 RunLog.event(this,"规则 #"+k.substring(1)+" 到价 · 已提交通知");
 e.putBoolean("a"+k,false).putBoolean("f"+k,true);}}
 e.apply();}
 RunLog.check(this,false,valid,stale,missing,delayed,network);
 manager(this).notify(1,note(this,"到价铃 · "+valid+" 条有效报价",java.time.LocalTime.now().withNano(0)+" 已查询，点击查看详情",false));
 });
 return false;
 }
}
