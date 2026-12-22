package app.price.bell;

import android.app.*;
import android.content.*;
import android.os.*;

final class MonitorPower extends BroadcastReceiver {
    private final Watch service;
    private final PowerManager power;
    private final PowerManager.WakeLock lock;
    private final AlarmManager alarms;
    private final PendingIntent open;
    private static final String WAKE="app.price.bell.OPEN_SESSION";
    private long renewal,scheduled;
    private boolean closed;
    MonitorPower(Watch service){
        this.service=service;
        power=service.getSystemService(PowerManager.class);
        lock=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"PriceBell:MarketWatch");
        lock.setReferenceCounted(false);
        alarms=service.getSystemService(AlarmManager.class);
        open=PendingIntent.getBroadcast(service,0,new Intent(WAKE).setPackage(service.getPackageName()),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        IntentFilter filter=new IntentFilter(WAKE);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED);
        if(Build.VERSION.SDK_INT>=33)service.registerReceiver(this,filter,Context.RECEIVER_NOT_EXPORTED);
        else service.registerReceiver(this,filter);
    }
    public void onReceive(Context c,Intent i){
        if(closed)return;
        if(WAKE.equals(i.getAction()))scheduled=0;
        service.refreshPower();
        boolean screen=Intent.ACTION_SCREEN_OFF.equals(i.getAction()) || Intent.ACTION_SCREEN_ON.equals(i.getAction());
        if(!screen || service.sleeping || SystemClock.elapsedRealtime()-service.lastStart>=10000)
            service.schedule(0);
    }
    void update(boolean trading){
        if(closed)return;
        if(trading && scheduled!=0){alarms.cancel(open);scheduled=0;}
        boolean wanted=trading && service.p.getBoolean("protect",true) && !power.isInteractive();
        if(wanted){
            boolean had=lock.isHeld();
            long now=SystemClock.elapsedRealtime();
            if(!had || now>=renewal){
                lock.acquire(90000L);
                renewal=now+40000;
                if(!had)RunLog.event(service,"熄屏 · 已申请交易时段 CPU 唤醒锁");
            }
        }else if(lock.isHeld()){
            lock.release();
            RunLog.event(service,"已释放 CPU 唤醒锁");
        }
    }
    void waitFor(long when){
        update(false);
        if(when==scheduled)return;
        // One inexact wakeup for the next session, no repeating wakeup alarms.
        try {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,open);
            scheduled=when;
        } catch(SecurityException e){RunLog.event(service,"系统限制开市唤醒");}
    }
    String state(){
        if(power.isDeviceIdleMode())return "系统深度休眠";
        if(power.isInteractive())return "亮屏";
        return lock.isHeld()?"熄屏增强":"熄屏省电";
    }
    void close(){
        closed=true;
        if(lock.isHeld())lock.release();
        alarms.cancel(open);
        service.unregisterReceiver(this);
    }
}
