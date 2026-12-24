package app.price.bell;

import java.time.*;
import java.util.*;
import org.json.*;

/** Immutable after parsing. A snapshot contains whole years, never partial market updates. */
final class CalendarData implements MarketHours.Schedule {
    static final int LIMIT=128*1024;
    private static final String[] MARKETS={"CN","HK","HK_CONNECT","US"};
    private final SortedMap<Integer,Map<String,Days>> years=new TreeMap<>();
    final long revision;

    private static void require(boolean valid){
        if(!valid)throw new IllegalArgumentException("Invalid market calendar");
    }

    private static Set<LocalDate> dates(JSONArray a,int year) throws JSONException {
        Set<LocalDate> days=new HashSet<>();
        for(int i=0;i<a.length();i++){
            LocalDate d=LocalDate.parse(a.getString(i));
            require(d.getYear()==year && d.getDayOfWeek().getValue()<=5 && days.add(d));
        }
        return days;
    }

    private static final class Days {
        final Set<LocalDate> closed, half;
        Days(JSONObject o,int year,String market) throws JSONException {
            require(o.length()==2);
            closed=dates(o.getJSONArray("closed"),year);
            half=dates(o.getJSONArray("short"),year);
            int min=market.equals("CN")?14:market.equals("HK_CONNECT")?18:market.equals("HK")?9:8;
            require(closed.size()>=min && closed.size()<=45 && half.size()<=8);
            require(Collections.disjoint(closed,half));
            require(market.equals("CN")?half.isEmpty():market.equals("HK_CONNECT")||!half.isEmpty());
            LocalDate jan=LocalDate.of(year,1,1);
            require(jan.getDayOfWeek().getValue()>5 || closed.contains(jan));
        }
    }

    CalendarData(String raw) throws JSONException {
        require(raw.length()<=LIMIT);
        JSONTokener tok=new JSONTokener(raw);
        JSONObject root=new JSONObject(tok);
        require(tok.nextClean()==0 && root.length()==4 && "1".equals(root.get("schema").toString()));
        YearMonth.parse(root.getString("verified"));
        revision=Long.parseLong(root.get("revision").toString());
        require(revision>0);
        JSONObject all=root.getJSONObject("years");
        require(all.length()>0 && all.length()<=50);
        for(Iterator<String> keys=all.keys();keys.hasNext();){
            String key=keys.next();
            int y=Integer.parseInt(key);
            require(y>=2026 && y<=2100 && key.equals(Integer.toString(y)));
            JSONObject markets=all.getJSONObject(key);
            require(markets.length()==MARKETS.length);
            Map<String,Days> map=new HashMap<>();
            for(String m:MARKETS)map.put(m,new Days(markets.getJSONObject(m),y,m));
            Days south=map.get("HK_CONNECT");
            require(south.closed.containsAll(map.get("CN").closed));
            require(south.closed.containsAll(map.get("HK").closed));
            for(LocalDate d:map.get("HK").half)
                require(south.closed.contains(d)||south.half.contains(d));
            years.put(y,map);
        }
        require(years.firstKey()==2026 && years.lastKey()>=2027 && years.size()==years.lastKey()-2025);
    }

    int through(){return years.lastKey();}

    boolean accepts(CalendarData next){
        if(next.revision<=revision || next.through()<through())return false;
        // Remote additions may close a session, never silently reopen a known holiday.
        for(int year:years.keySet())for(String market:MARKETS){
            Days before=years.get(year).get(market),after=next.years.get(year).get(market);
            if(!after.closed.containsAll(before.closed))return false;
            for(LocalDate d:before.half)if(!after.half.contains(d)&&!after.closed.contains(d))return false;
        }
        return true;
    }

    public int session(String market,LocalDate date){
        Map<String,Days> row=years.get(date.getYear());
        if(row==null)return MarketHours.UNKNOWN;
        Days days=row.get(market);
        return days.closed.contains(date)?MarketHours.CLOSED:
                days.half.contains(date)?MarketHours.SHORT:MarketHours.FULL;
    }
}
