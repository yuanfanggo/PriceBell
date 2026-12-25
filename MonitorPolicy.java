package app.price.bell;

import java.time.Instant;
import java.util.*;

final class MonitorPolicy {
    static long delay(long elapsed, int failures) {
        if (failures==1) return 2500;
        if (failures>=6) return 30000;
        if (failures>=3) return 15000;
        return Math.max(1000,10000-elapsed);
    }

    static long nextOpen(Set<String> ids,long now) {
        // US, HK and mainland sessions all start on a UTC half-hour boundary.
        long slot=1800000L;
        Set<String> markets=new HashSet<>();
        for(String id:ids) markets.add(id.substring(0,2));
        for(long t=(now/slot+1)*slot;t<=now+86400000L;t+=slot){
            Instant instant=Instant.ofEpochMilli(t);
            for(String market:markets)if(MarketHours.open(market,instant))return t;
        }
        return now+86400000L;
    }

    private final Map<String,Long> since=new HashMap<>();
    final Set<String> retry=new LinkedHashSet<>();
    final Map<String,Long> gaps=new HashMap<>();
    static String market(String id){return id.startsWith("hk")?"港股":id.startsWith("us")?"美股":"A股";}
    boolean update(Set<String> active,Set<String> checked,Set<String> fresh,long now,boolean extra){
        since.keySet().retainAll(active);
        retry.clear();
        gaps.clear();
        for(Map.Entry<String,Long> entry:since.entrySet()){
            String m=market(entry.getKey());
            gaps.put(m,Math.max(gaps.getOrDefault(m,0L),now-entry.getValue()));
        }
        for(String id:checked){
            if(fresh.contains(id))since.remove(id);
            else if(!since.containsKey(id)){
                since.put(id,now);
                if(!extra)retry.add(id);
            }
        }
        for(long start:since.values())if(now-start>=60000)return true;
        return false;
    }
}
