package app.price.bell;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.*;
import java.util.*;
import java.math.*;
public class Main extends Activity {
 int ink=0xff103440,green=0xff007660,grey=0xff526876;
 LinearLayout root,list;TextView status,health;SharedPreferences p;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 void box(View v,int color,int pad){GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(16));d.setColor(color);v.setBackground(d);v.setPadding(dp(pad),dp(pad),dp(pad),dp(pad));}
 LinearLayout group(LinearLayout parent,boolean row){LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);if(parent!=null){LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(-1,-2);a.topMargin=dp(10);parent.addView(l,a);}return l;}
 void add(LinearLayout l,View v){if(l.getOrientation()==0)l.addView(v,new LinearLayout.LayoutParams(0,-2,1));else l.addView(v,-1,-2);}
 TextView label(LinearLayout l,String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(5),0,dp(5));if(size>=17)v.setTypeface(null,1);add(l,v);return v;}
 Button btn(LinearLayout l,String s,View.OnClickListener f){Button b=new Button(this);b.setText(s);b.setTextSize(15);b.setTextColor(green);b.setOnClickListener(f);b.setBackgroundResource(android.R.drawable.list_selector_background);add(l,b);return b;}
 EditText input(LinearLayout l,String hint,int type){EditText v=new EditText(this);v.setHint(hint);v.setTextSize(16);v.setSingleLine();v.setInputType(type);add(l,v);return v;}
 Spinner select(LinearLayout l,String... values){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setMinimumHeight(dp(48));add(l,s);return s;}
 void warn(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
 TextView feedback,soundInfo;
 long testUntil;
 void report(String text){
     feedback.setVisibility(View.VISIBLE);
     feedback.setText(text);
 }
 void audioStatus(){
     NotificationManager nm=Watch.manager(this);
     NotificationChannel channel=nm.getNotificationChannel("alarm");
     int mode=nm.getCurrentInterruptionFilter();
     String message="";
     if(mode==NotificationManager.INTERRUPTION_FILTER_NONE)message="勿扰已开启 · 全部静音，试响可能无声。";
     else if(mode==NotificationManager.INTERRUPTION_FILTER_PRIORITY || mode==NotificationManager.INTERRUPTION_FILTER_ALARMS)
         message="勿扰已开启 · 声音和振动可能被拦截。可在设置中允许到价铃。";
     if(!nm.areNotificationsEnabled()||channel.getImportance()==0)message+="通知已关闭，请开启通知。";
     else if(channel.getSound()==null || channel.getImportance()<3)message+="到价通知已静音。";
     if(getSystemService(android.media.AudioManager.class).getStreamVolume(android.media.AudioManager.STREAM_ALARM)==0)
         message+="闹钟音量为零。";
     soundInfo.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
     soundInfo.setText(message);
 }
 void openSettings(boolean channel){
     Intent intent=channel?new Intent("android.settings.CHANNEL_NOTIFICATION_SETTINGS")
         .putExtra("android.provider.extra.APP_PACKAGE",getPackageName())
         .putExtra("android.provider.extra.CHANNEL_ID","alarm"):
         new Intent("android.settings.ZEN_MODE_SETTINGS");
     try{startActivity(intent);}catch(ActivityNotFoundException | SecurityException e){
         try{startActivity(new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS));}
         catch(RuntimeException ignored){warn("请在系统设置中搜索勿扰模式");}
     }
 }
 void batterySettings(){
     try {startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
     catch(RuntimeException e){
         try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}
         catch(RuntimeException ignored){warn("请在系统设置中查找到价铃的电池选项");}
     }
 }
 void monitorSettings(){
     LinearLayout panel=group(null,false);
     int pad=dp(18);panel.setPadding(pad,pad,pad,pad);
     label(panel,RunLog.health(this),15,ink);
     label(panel,"自清空日志起按股票统计，最长间隔仅统计连续开市监测。",13,grey);
     CheckBox protect=new CheckBox(this);
     protect.setText("锁屏增强（仅开市且有启用规则时）");
     protect.setChecked(p.getBoolean("protect",true));
     protect.setOnCheckedChangeListener((v,on)->{
         p.edit().putBoolean("protect",on).apply();
         RunLog.event(this,on?"已开启锁屏增强":"已切换熄屏省电");
     });
     add(panel,protect);
     label(panel,"增强模式在熄屏时保持 CPU 运行，会增加耗电。亮屏或休市自动释放。连续 60 秒缺少两分钟内报价时发出一次普通通知。",14,grey);
     boolean free=getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
     label(panel,free?"已豁免系统电池优化":"系统可能限制后台联网。可在省电设置中将到价铃设为不限制。",14,green);
     ScrollView scroll=new ScrollView(this);scroll.addView(panel);
     new AlertDialog.Builder(this).setTitle("监测健康").setView(scroll)
        .setPositiveButton("关闭",null).setNeutralButton("省电设置",(d,i)->batterySettings()).show();
 }
 void testSound(){
     audioStatus();
     if(!ready()){report("试响未发送，请允许通知后重试");return;}
     Watch.manager(this).cancel(2);
     Watch.alert(this,2,"到价铃 · 试响","点击通知或按停止响铃");
     RunLog.event(this,"已提交通知 · 试响");
     testUntil=SystemClock.elapsedRealtime()+60000;
     report("已发送试响通知 · 最长 60 秒，可点停止响铃");
 }
 void stopSound(){
     NotificationManager nm=Watch.manager(this);
     int count=0;
     for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications()){
         if(n.getId()!=1 && n.getId()!=3){nm.cancel(n.getId());count++;}
     }
     nm.cancel(2);
     RunLog.event(this,"停止响铃 · 取消 "+count+" 条通知");
     report(count==0 && testUntil==0?"当前没有响铃中的通知":"已停止响铃 · 监测设置不变");
     testUntil=0;
 }
 void restore(){
     int count=0,open=0;
     for(String k:p.getAll().keySet())if(k.startsWith("r")&&p.getBoolean("a"+k,false)){
         count++;
         if(MarketHours.open(p.getString(k,"").split(",")[0],java.time.Instant.now()))open++;
     }
     if(count==0){report("没有启用的规则，请添加提醒或点击重新启用");return;}
     if(!ready()){report("请开启通知后再恢复监测");return;}
     boolean running=Watch.running;
     start();
     report((running?"监测已在运行":"已请求恢复监测")+" · "+count+" 条启用"+(open==0?"，休市中，等待开市":"，开市股票正在查询"));
 }
 boolean ready(){
 if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0){requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},5);warn("请允许通知后再试");return false;}
 if(!Watch.manager(this).areNotificationsEnabled()||Watch.manager(this).getNotificationChannel("alarm").getImportance()==0){warn("请在系统设置开启到价通知");startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE",getPackageName()));return false;}
 return true;}
 void start(){startForegroundService(new Intent(this,Watch.class));render();}
 public void onCreate(Bundle saved){super.onCreate(saved);Watch.channels(this);p=getSharedPreferences("rules",0);
 getWindow().setStatusBarColor(ink);ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xffeef4f4);root=group(null,false);root.setPadding(dp(16),dp(10),dp(16),dp(32));scroll.addView(root);setContentView(scroll);
 LinearLayout top=group(root,false);box(top,ink,18);
 LinearLayout heading=new LinearLayout(this);
 add(top,heading);
 label(heading,"到价铃",27,-1);
 Button log=btn(heading,"运行日志",v->RunLog.show(this));
 log.setTextColor(0xff79f1cf);
 health=label(top,"",13,0xffc0d4db);
 status=label(top,"",15,0xff79f1cf);
 label(top,"行情监测  /  开市约 10 秒刷新  /  仅提醒，不下单",13,0xffc0d4db);
 LinearLayout actions=group(root,true);
 btn(actions,"试响",v->testSound());
 btn(actions,"停止响铃",v->stopSound());
 btn(actions,"恢复监测",v->restore());
 feedback=label(root,"",15,green);
 feedback.setVisibility(View.GONE);
 soundInfo=label(root,"",14,0xff8a4900);
 LinearLayout settings=group(root,true);
 btn(settings,"到价通知设置",v->openSettings(true));
 btn(settings,"勿扰设置",v->openSettings(false));
 LinearLayout tools=group(root,true);
 btn(tools,"监测健康",v->monitorSettings());
 btn(tools,"省电设置",v->batterySettings());
 CalendarSync.init(this);CalendarSync.add(this);
 Button hkEntry=btn(root,"港股行情",null);
 HkSettings.update(hkEntry);
 hkEntry.setOnClickListener(v->HkSettings.show(this,hkEntry));
 LinearLayout form=group(root,false);box(form,-1,16);label(form,"新建到价提醒",19,ink);
 LinearLayout row=group(form,true);Spinner market=select(row,"沪深 A 股","港股","美股"),side=select(row,"买入 ≤","卖出 ≥");
 EditText code=input(form,"公司名、拼音首字母或代码",0x80001);
 LinearLayout matches=group(form,false);
 LinearLayout fields=group(form,true);EditText price=input(fields,"目标价",8194),qty=input(fields,"计划金额",8194);
 CheckBox byShares=new CheckBox(this);
 byShares.setText("直接输入股数");
 add(form,byShares);
 TextView preview=label(form,"",15,green);
 Runnable calculate=()->{
     String n=Amount.shares(price.getText().toString(),qty.getText().toString());
     String unit=new String[]{"元","港元","美元"}[market.getSelectedItemPosition()];
     qty.setHint(byShares.isChecked()?"数量（股）":"金额（"+unit+"）");
     String t=price.getText().toString(),value=qty.getText().toString();
     if(byShares.isChecked()){
         boolean valid=t.matches("[0-9]{1,8}([.][0-9]{1,6})?") && new BigDecimal(t).signum()>0 && value.matches("[1-9][0-9]{0,8}");
         preview.setText(valid?"预计金额 "+Amount.total(t,value)+" "+unit+" · 参考 "+value+" 股":"输入目标价和股数估算金额");
     }else{
         preview.setText(n.isEmpty()?"金额 ÷ 目标价，向下取整":n.equals("0")?"金额不足 1 股":"计划金额 "+value+" "+unit+" · 参考 "+n+" 股");
     }
 };
 android.text.TextWatcher recalc=new android.text.TextWatcher(){
     public void beforeTextChanged(CharSequence s,int a,int b,int c){}
     public void onTextChanged(CharSequence s,int a,int b,int c){}
     public void afterTextChanged(android.text.Editable s){calculate.run();}
 };
 price.addTextChangedListener(recalc);qty.addTextChangedListener(recalc);
 byShares.setOnCheckedChangeListener((v,b)->{qty.setText("");qty.setInputType(b?2:8194);calculate.run();});
 market.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
     public void onNothingSelected(AdapterView<?> a){}
     public void onItemSelected(AdapterView<?> a,View v,int i,long id){calculate.run();}
 });
 calculate.run();
 suggestions=new Suggestions(this,market,code,price,matches);
 label(form,"按整股估算，不含手续费，未按每手股数调整",13,grey);
 Button save=btn(form,"添加并开始监测",v->{
 if(!ready())return;
 String s=code.getText().toString().trim().toUpperCase(Locale.US);int m=market.getSelectedItemPosition();
 if(m==0&&s.matches("[603][0-9]{5}"))s=(s.startsWith("6")?"sh":"sz")+s;
 else if(m==1&&s.matches("[0-9]{1,5}"))s="hk"+String.format(Locale.US,"%05d",Integer.parseInt(s));
 else if(m==2&&s.matches("[A-Z]{1,6}"))s="us"+s;
 else{warn("请点选搜索结果，或核对市场和代码");return;}
 String t=price.getText().toString(),n=qty.getText().toString();
 String amount=byShares.isChecked()?"":n;
 if(!byShares.isChecked()){
     n=Amount.shares(t,amount);
     if(!n.matches("[1-9][0-9]{0,8}")){warn("请检查价格和金额，股数须在 1 至 999999999 之间");return;}
 }
 if(!t.matches("[0-9]{1,8}([.][0-9]{1,6})?")||new BigDecimal(t).signum()<=0||!n.matches("[1-9][0-9]{0,8}")){warn("请输入正数价格和整数股数");return;}
 if(list.getChildCount()>=30){warn("最多保存 30 条，请先删除旧规则");return;}
 int id=p.getInt("next",10);String k="r"+id;
 p.edit().putInt("next",id+1).putString(k,s+","+(side.getSelectedItemPosition()==0?"买入":"卖出")+","+t+","+n+(amount.isEmpty()?"":","+amount)).putBoolean("a"+k,true).apply();
 start();warn("已添加，开市时自动查询");});
 box(save,green,12);save.setTextColor(-1);
 CheckBox delay=new CheckBox(this);delay.setText("接受延时报价（最多 20 分钟）");delay.setChecked(p.getBoolean("delay",false));delay.setOnCheckedChangeListener((v,b)->p.edit().putBoolean("delay",b).apply());add(root,delay);
 label(root,"默认跳过超过 2 分钟的报价。美股优先使用快照，缺失或超过 15 秒时补查批量行情。请允许后台运行，重启后打开应用恢复监测。",13,grey);
 updates=new Updates(this,btn(root,"检查更新",null));
 label(root,"我的提醒",20,ink);list=group(root,false);render();
 if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},5);
 }
 String last="";
 void render(){
 ArrayList<String> keys=new ArrayList<>();int count=0;
 for(String k:p.getAll().keySet())if(k.startsWith("r")){keys.add(k);if(p.getBoolean("a"+k,false))count++;}
 String info=RunLog.status(this);
 if(!info.contentEquals(health.getText()))health.setText(info);
 String summary=Watch.running?"监测中   ·   "+count+" 条启用":count>0?"监测已停止，请点恢复监测":"暂无启用的提醒";
 if(!summary.contentEquals(status.getText()))status.setText(summary);
 String state=p.getAll().toString()+System.currentTimeMillis()/60000;if(last.equals(state))return;last=state;
 keys.sort((a,b)->Integer.compare(Integer.parseInt(b.substring(1)),Integer.parseInt(a.substring(1))));
 list.removeAllViews();if(keys.isEmpty())label(list,"添加第一条规则后，这里会显示行情和监测状态。",14,grey);
 for(String k:keys){
 boolean active=p.getBoolean("a"+k,false);
 LinearLayout card=group(list,false);box(card,-1,14);
 String[] rule=p.getString(k,"").split(",");
 label(card,Amount.headline(rule),19,ink);
 label(card,Amount.reference(rule),14,grey);
 boolean closed=active&&!MarketHours.open(p.getString(k,"").split(",")[0],java.time.Instant.now());
 label(card,(closed?"休市 · 等待开市":active?"已启用":p.getBoolean("f"+k,false)?"已到价":"已暂停")+"  ·  "+p.getString("q"+k,closed?"开市自动查询":"等待报价"),14,green);
 LinearLayout controls=group(card,true);
 btn(controls,active?"暂停":"重新启用",v->{if(!active&&!ready())return;p.edit().putBoolean("a"+k,!active).putBoolean("f"+k,false).apply();if(!active)start();else render();});
 btn(controls,"删除",v->new AlertDialog.Builder(this).setMessage("删除这条提醒？").setPositiveButton("删除",(d,i)->{p.edit().remove(k).remove("a"+k).remove("f"+k).remove("q"+k).apply();render();}).setNegativeButton("取消",null).show());
 }}
 // An APK replacement stops the foreground service. Restore enabled rules on first launch.
 private void resumeAfterUpgrade(){
     try {
         int current=getPackageManager().getPackageInfo(getPackageName(),0).versionCode;
         if(p.getInt("installedVersion",0)>=current)return;
         if(!Watch.running && Watch.manager(this).areNotificationsEnabled()
                 && Watch.manager(this).getNotificationChannel("alarm").getImportance()!=0){
             for(String k:p.getAll().keySet()){
                 if(k.startsWith("ar") && p.getBoolean(k,false) && p.contains(k.substring(1))){
                     start();
                     break;
                 }
             }
         }
         p.edit().putInt("installedVersion",current).apply();
     } catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
 }
 Updates updates; Suggestions suggestions;
 protected void onDestroy(){if(updates!=null)updates.close();if(suggestions!=null)suggestions.close();super.onDestroy();}
 Handler handler=new Handler(Looper.getMainLooper());
 Runnable tick=new Runnable(){public void run(){if(testUntil>0 && SystemClock.elapsedRealtime()>=testUntil){testUntil=0;if(feedback.getText().toString().startsWith("已发送试响"))report("试响已结束");}render();handler.postDelayed(this,1000);}};
 protected void onResume(){super.onResume();CalendarSync.check(this);audioStatus();resumeAfterUpgrade();tick.run();updates.resume();}
 protected void onPause(){updates.pause();handler.removeCallbacks(tick);super.onPause();}
}
