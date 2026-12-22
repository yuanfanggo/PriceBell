package app.price.bell;
import java.util.*;
import java.time.Instant;
public class MonitorTest {
    static long at(String time){return Instant.parse(time).toEpochMilli();}
    public static void main(String[] args){
        Set<String> cn=Collections.singleton("sh600519");
        Set<String> both=new HashSet<>(Arrays.asList("hk00700","sh600519"));
        assert MonitorPolicy.nextOpen(cn,at("2026-12-22T03:52:12Z"))==at("2026-12-22T05:00:00Z");
        assert MonitorPolicy.nextOpen(both,at("2026-12-22T04:00:00Z"))==at("2026-12-22T05:00:00Z");
        assert MonitorPolicy.nextOpen(Collections.singleton("usAAPL"),at("2026-12-22T04:00:00Z"))==at("2026-12-22T14:30:00Z");
        assert MonitorPolicy.delay(1700,0)==8300;
        assert MonitorPolicy.delay(13000,0)==1000;
        assert MonitorPolicy.delay(3000,1)==2500;
        assert MonitorPolicy.delay(500,6)==30000;
        MonitorPolicy m=new MonitorPolicy();
        Set<String> hk=Collections.singleton("hk00700");
        assert !m.update(both,both,cn,0,false);
        assert m.retry.equals(hk);
        assert !m.update(both,hk,Collections.emptySet(),2500,true);
        assert m.retry.isEmpty();
        assert !m.update(both,both,cn,59999,false);
        assert m.update(both,both,cn,60000,false);
        assert !m.update(both,both,both,61000,false);
        assert !m.update(both,both,cn,62000,false);
        assert m.retry.equals(hk);
        assert !m.update(cn,cn,cn,130000,false);
        System.out.println("Session boundaries, retry, backoff and per-symbol recovery passed");
    }
}
