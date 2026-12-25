package app.price.bell;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class RecoveryTest {
    static Quote price(String id,long time,long now,String source){
        String[] f=new String[31];
        f[1]="test";f[2]=id.substring(2);f[3]="100";
        f[30]=Instant.ofEpochSecond(time).atZone(ZoneId.of("Asia/Shanghai"))
                .format(DateTimeFormatter.ofPattern("uuuuMMddHHmmss"));
        return new Quote(id,f,now,source);
    }
    public static void main(String[] args){
        long now=System.currentTimeMillis()/1000;
        String id="hk00700",other="sh600519";
        Set<String> ids=new HashSet<>(Arrays.asList(id,other));
        Feeds f=new Feeds();
        Map<String,Quote> data=new HashMap<>();
        data.put(id,price(id,now-5,now,"中金财富"));
        data.put(other,price(other,now-4,now,"腾讯"));
        f.measure(f.hk,id,data.get(id));
        f.hk.reset();
        f.ordered(ids,data);
        Quote older=price(id,now-8,now,"中金财富");
        assert f.needsBackup(id,older,now);
        f.measure(f.hk,id,older);
        assert f.hk.back==1 && f.hk.good==0;
        f.retry=true;
        data.clear();
        data.put(id,older);
        assert f.ordered(Collections.singleton(id),data).isEmpty();
        assert f.cached(id,now).contains("不触发");
        assert f.cached(id,now+116).isEmpty();
        assert f.backward(other,price(other,now-7,now,"腾讯"));
        Quote recovered=price(id,now-2,now,"腾讯 R");
        assert !f.needsBackup(id,recovered,now);
        data.put(id,recovered);
        assert f.ordered(ids,data).get(id)==recovered;
        f.measure(f.qq,id,recovered);
        assert f.qq.good==1 && f.qq.age==2;
        assert f.needsBackup(id,null,now);
        f.measure(f.qq,id,price(id,now-30,now,"腾讯"));
        assert f.qq.back==0 && f.qq.behind==1;
        f.measure(f.qq,id,price(id,now-31,now,"腾讯"));
        assert f.qq.back==1;
        String line="var hq_str_rt_hk00700=\"TENCENT,腾讯控股,356,360,361,355,359.000,-1,0,358,359,1,2,13,0,631,333,2026/12/24,12:08:50,100|0,N|Y|Y\";";
        long t=Instant.parse("2026-12-24T04:08:55Z").getEpochSecond();
        Quote q=Feeds.parseSina(line,ids,t);
        assert q.price.intValue()==359 && q.age==5;
        assert Feeds.parseSina(line.replace("00700","01810"),ids,t)==null;
        assert f.needsBackup(id,q,t+900);
        f.rank(id,true,t);
        assert !f.first(id,t);
        f.rank(id,true,t+10);
        assert f.first(id,t+20) && !f.first(id,t+71);
        f.rank(id,false,t+21);
        assert !f.first(id,t+22);
        f.close();
        System.out.println("Rollback, fallback, display-only cache and partial retry passed");
    }
}
