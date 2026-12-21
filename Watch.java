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
 static String currency(String s){return s.startsWith("hk")?"港元":s.startsWith("us")?"美元":"元";}
 static String plan(String[] r){return r[0].substring(2)+"  "+r[1]+" "+r[3]+" 股  "+(r[1].equals("买入")?"≤ ":"≥ ")+r[2]+" "+currency(r[0])+(r.length>4?" · 金额 "+r[4]+" "+currency(r[0]):"");}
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
 startForeground(1,note(this,"到价铃正在监测","仅交易时段查询行情",false));running=true;
 }
 ScheduledFuture<?> next;
 boolean sleeping;
 private synchronized void schedule(long millis){
     if(worker.isShutdown())return;
     if(next!=null)next.cancel(false);
     next=worker.schedule(()->{
         boolean idle=false;
         try{idle=poll();}finally{
             schedule(idle?60000-System.currentTimeMillis()%60000:10000);
         }
     },millis,TimeUnit.MILLISECONDS);
 }
 public int onStartCommand(Intent i,int f,int id){schedule(0);return START_STICKY;}
 public void onDestroy(){running=false;worker.shutdownNow();super.onDestroy();}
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
     if(!sleeping)ui.post(()->{
         if(!worker.isShutdown())manager(this).notify(1,note(this,"到价铃 · 等待开市","休市期间不请求行情，开市自动恢复",false));
     });
     sleeping=true;
     return true;
 }
 sleeping=false;
 Map<String,Quote> data=new HashMap<>();
 try{
 HttpURLConnection h=(HttpURLConnection)new URL("https://qt.gtimg.cn/q="+String.join(",",ids)).openConnection();
 h.setConnectTimeout(5000);h.setReadTimeout(6000);h.setUseCaches(false);
 try(BufferedReader in=new BufferedReader(new InputStreamReader(h.getInputStream(),"GBK"))){
 String s;while((s=in.readLine())!=null)for(String id:ids)if(s.startsWith("v_"+id+"="))try{data.put(id,new Quote(id,s,System.currentTimeMillis()/1000));}catch(Exception ignored){}
 }finally{h.disconnect();}
 }catch(Exception ignored){}
 ui.post(()->{
 if(worker.isShutdown())return;
 int valid=0;
 for(String k:p.getAll().keySet())if(k.startsWith("r")&&p.getBoolean("a"+k,false)){
 String[] r=p.getString(k,"").split(",");if(!ids.contains(r[0]))continue;
 Quote q=data.get(r[0]);boolean ok=q!=null&&q.fresh(p.getBoolean("delay",false));
 String msg=q==null?"查询失败，请核对代码或网络":q.label+(ok?(q.age>120?" · 延时":""):" · 休市或时间异常，跳过");
 SharedPreferences.Editor e=p.edit().putString("q"+k,msg);
 if(ok){valid++;if(q.hit(r[1],r[2])){
 alert(this,Integer.parseInt(k.substring(1)),"到价 · "+plan(r),msg);
 e.putBoolean("a"+k,false).putBoolean("f"+k,true);}}
 e.apply();}
 manager(this).notify(1,note(this,"到价铃 · "+valid+" 条有效报价",java.time.LocalTime.now().withNano(0)+" 已查询，点击查看详情",false));
 });
 return false;
 }
}
