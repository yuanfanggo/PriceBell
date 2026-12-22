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

    private final Map<String,Integer> misses=new HashMap<>();
    boolean warning(Set<String> ids,Set<String> fresh){
        misses.keySet().retainAll(ids);
        boolean warn=false;
        for(String id:ids){
            int n=fresh.contains(id)?0:misses.getOrDefault(id,0)+1;
            misses.put(id,n);
            if(n>=3)warn=true;
        }
        return warn;
    }
}
