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
 LinearLayout root,list;TextView status;SharedPreferences p;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 void box(View v,int color,int pad){GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(16));d.setColor(color);v.setBackground(d);v.setPadding(dp(pad),dp(pad),dp(pad),dp(pad));}
 LinearLayout group(LinearLayout parent,boolean row){LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);if(parent!=null){LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(-1,-2);a.topMargin=dp(10);parent.addView(l,a);}return l;}
 void add(LinearLayout l,View v){if(l.getOrientation()==0)l.addView(v,new LinearLayout.LayoutParams(0,-2,1));else l.addView(v,-1,-2);}
 TextView label(LinearLayout l,String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(5),0,dp(5));if(size>=17)v.setTypeface(null,1);add(l,v);return v;}
 Button btn(LinearLayout l,String s,View.OnClickListener f){Button b=new Button(this);b.setText(s);b.setTextSize(15);b.setTextColor(green);b.setOnClickListener(f);b.setBackgroundResource(android.R.drawable.list_selector_background);add(l,b);return b;}
 EditText input(LinearLayout l,String hint,int type){EditText v=new EditText(this);v.setHint(hint);v.setTextSize(16);v.setSingleLine();v.setInputType(type);add(l,v);return v;}
 Spinner select(LinearLayout l,String... values){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setMinimumHeight(dp(48));add(l,s);return s;}
 void warn(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
 boolean ready(){
 if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0){requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},5);warn("请允许通知后再试");return false;}
 if(!Watch.manager(this).areNotificationsEnabled()||Watch.manager(this).getNotificationChannel("alarm").getImportance()==0){warn("请在系统设置开启到价通知");startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE",getPackageName()));return false;}
 return true;}
 void start(){startForegroundService(new Intent(this,Watch.class));render();}
 public void onCreate(Bundle saved){super.onCreate(saved);Watch.channels(this);p=getSharedPreferences("rules",0);
 getWindow().setStatusBarColor(ink);ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xffeef4f4);root=group(null,false);root.setPadding(dp(16),dp(10),dp(16),dp(32));scroll.addView(root);setContentView(scroll);
 LinearLayout top=group(root,false);box(top,ink,18);
 label(top,"到价铃",27,-1);status=label(top,"",15,0xff79f1cf);
 label(top,"腾讯行情  /  开市约 10 秒刷新  /  仅提醒，不下单",13,0xffc0d4db);
 LinearLayout actions=group(root,true);
 btn(actions,"试响",v->{if(ready())Watch.alert(this,2,"到价铃 · 试响","点击通知或按停止响铃");});
 btn(actions,"停止响铃",v->{for(android.service.notification.StatusBarNotification n:Watch.manager(this).getActiveNotifications())if(n.getId()!=1)Watch.manager(this).cancel(n.getId());});
 btn(actions,"恢复监测",v->{if(ready())start();});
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
     preview.setText(byShares.isChecked()?"按输入股数提醒":n.isEmpty()?"金额 ÷ 目标价，向下取整":n.equals("0")?"金额不足 1 股":"预计 "+n+" 股 · 约 "+new BigDecimal(n).multiply(new BigDecimal(price.getText().toString())).stripTrailingZeros().toPlainString()+" "+unit);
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
 label(root,"默认跳过超过 2 分钟的报价。港美股可能延时。请允许后台运行，重启后打开应用恢复监测。",13,grey);
 updates=new Updates(this,btn(root,"检查更新",null));
 label(root,"我的提醒",20,ink);list=group(root,false);render();
 if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},5);
 }
 String last="";
 void render(){
 ArrayList<String> keys=new ArrayList<>();int count=0;
 for(String k:p.getAll().keySet())if(k.startsWith("r")){keys.add(k);if(p.getBoolean("a"+k,false))count++;}
 status.setText(Watch.running?"监测中   ·   "+count+" 条启用":count>0?"监测已停止，请点恢复监测":"暂无启用的提醒");
 String state=p.getAll().toString()+System.currentTimeMillis()/60000;if(last.equals(state))return;last=state;
 keys.sort((a,b)->Integer.compare(Integer.parseInt(b.substring(1)),Integer.parseInt(a.substring(1))));
 list.removeAllViews();if(keys.isEmpty())label(list,"添加第一条规则后，这里会显示行情和监测状态。",14,grey);
 for(String k:keys){
 boolean active=p.getBoolean("a"+k,false);
 LinearLayout card=group(list,false);box(card,-1,14);
 label(card,Watch.plan(p.getString(k,"").split(",")),17,ink);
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
 Runnable tick=new Runnable(){public void run(){render();handler.postDelayed(this,1000);}};
 protected void onResume(){super.onResume();resumeAfterUpgrade();tick.run();updates.resume();}
 protected void onPause(){updates.pause();handler.removeCallbacks(tick);super.onPause();}
}
