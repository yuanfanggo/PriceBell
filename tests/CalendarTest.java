package app.price.bell;

import java.time.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;

public class CalendarTest {
    static long at(String s){return Instant.parse(s).toEpochMilli();}
    static void reject(String raw){
        try{new CalendarData(raw);throw new AssertionError("accepted bad calendar");}
        catch(Exception expected){}
    }
    static void checkMode(){
        Set<String> hk=Collections.singleton("hk00700");
        Set<String> mixed=new HashSet<>(Arrays.asList("hk00700","usAAPL"));
        long eve=at("2027-02-04T08:00:00Z");
        MarketHours.connect=false;
        assert MonitorPolicy.nextOpen(hk,eve)==at("2027-02-05T01:30:00Z");
        assert RulesTest.open("hk","2027-02-05T03:59");
        assert RulesTest.open("hk","2027-02-10T05:00");
        assert RulesTest.open("hk","2027-09-15T02:00");
        MarketHours.connect=true;
        assert MonitorPolicy.nextOpen(hk,eve)==at("2027-02-05T08:00:00Z");
        assert MonitorPolicy.nextOpen(mixed,eve)==at("2027-02-04T14:30:00Z");
        assert !RulesTest.open("hk","2027-02-05T03:59");
        assert !RulesTest.open("hk","2027-02-10T05:00");
        assert !RulesTest.open("hk","2027-09-15T02:00");
        assert !RulesTest.open("hk","2027-09-16T02:00");
        assert RulesTest.open("hk","2027-09-17T02:00");
        assert RulesTest.open("hk","2027-02-15T01:30");
        assert !RulesTest.open("hk","2027-10-08T02:00");
        assert RulesTest.open("sh","2027-10-08T02:00");
        assert RulesTest.open("us","2027-02-10T15:00");
        for(String day:new String[]{"2026-12-24","2026-12-31","2027-12-24","2027-12-31"}){
            assert RulesTest.open("hk",day+"T03:59");
            assert !RulesTest.open("hk",day+"T04:00");
            assert !RulesTest.open("hk",day+"T05:00");
        }
        MarketHours.connect=false;
    }

    public static void main(String[] args) throws Exception {
        checkMode();
        String raw=new String(Files.readAllBytes(Paths.get("calendar/seed.json")),"UTF-8");
        CalendarData base=new CalendarData(raw);
        assert base.through()==2027 && !base.accepts(base);
        assert base.session("CN",LocalDate.of(2028,1,3))==MarketHours.UNKNOWN;
        MarketHours.schedule=base;
        checkMode();
        RulesTest.calendar2027();
        MonitorTest.main(args);
        reject(raw.substring(0,raw.length()/2));
        reject(raw+" trailing");
        reject(raw.replaceFirst("2027-01-01","2027-02-29"));
        reject(raw.replaceFirst("2027-01-01","2027-01-02"));
        reject(raw.replaceFirst("2027-02-08","2027-02-09"));
        reject(raw.replaceFirst("HK_CONNECT","MISSING"));
        reject(raw.replaceFirst("2027-02-05","2027-02-08"));
        JSONObject extra=new JSONObject(raw);
        extra.put("revision",base.revision+1);
        JSONObject row=extra.getJSONObject("years").getJSONObject("2027");
        row.getJSONObject("HK_CONNECT").getJSONArray("closed").put("2027-01-04");
        CalendarData revised=new CalendarData(extra.toString());
        assert base.accepts(revised) && !revised.accepts(base);
        MarketHours.schedule=revised;
        assert RulesTest.open("hk","2027-01-04T02:00");
        MarketHours.connect=true;
        assert !RulesTest.open("hk","2027-01-04T02:00");
        assert MonitorPolicy.nextOpen(Collections.singleton("hk00700"),at("2027-01-04T02:00:00Z"))
                ==at("2027-01-05T01:30:00Z");
        assert RulesTest.open("sh","2027-01-04T02:00");
        assert RulesTest.open("us","2027-01-04T15:00");
        System.out.println("Calendar fallback, validation, southbound switch and wake-ups passed");
    }
}
