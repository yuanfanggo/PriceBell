package app.price.bell;
import java.time.Instant;
import java.time.LocalDate;
public class RulesTest {
    static boolean open(String id,String time){return MarketHours.open(id,Instant.parse(time+":00Z"));}
    // Inputs to open() are UTC. Check both exchanges at 10:00 China time until reopening.
    static void mainlandBreak(String first, String reopen) {
        LocalDate end=LocalDate.parse(reopen);
        for(String id:new String[]{"sh600519","sz000001"}) {
            for(LocalDate d=LocalDate.parse(first);d.isBefore(end);d=d.plusDays(1))
                assert !open(id,d+"T02:00") : id+" "+d;
            assert !open(id,reopen+"T01:29") : id+" "+reopen;
            assert open(id,reopen+"T01:30") : id+" "+reopen;
        }
    }

    static void calendar2027() {
        assert open("sh","2026-12-31T06:59");
        assert !open("sh","2026-12-31T07:00");
        mainlandBreak("2027-01-01","2027-01-04");
        mainlandBreak("2027-02-05","2027-02-15");
        mainlandBreak("2027-04-03","2027-04-06");
        mainlandBreak("2027-05-01","2027-05-06");
        mainlandBreak("2027-06-09","2027-06-10");
        mainlandBreak("2027-09-15","2027-09-16");
        mainlandBreak("2027-10-01","2027-10-08");
        assert !open("sz","2027-05-08T02:00"); // Saturday, even on a make-up workday

        // HKEX quotes remain available on local trading days without southbound trading.
        assert open("hk00700","2027-02-10T05:00");
        assert open("hk00700","2027-09-15T02:00");
        for(String day:new String[]{"01-01","02-08","02-09","03-26","03-29","04-05","05-13",
                                    "06-09","07-01","09-16","10-01","10-08","12-27"})
            assert !open("hk","2027-"+day+"T02:00") : day;
        for(String day:new String[]{"2027-02-05","2027-12-24","2027-12-31"}) {
            assert open("hk",day+"T03:59") : day;
            assert !open("hk",day+"T04:00") : day;
            assert !open("hk",day+"T05:00") : day; // no afternoon session
        }

        for(String day:new String[]{"01-01","01-18","02-15","03-26","05-31",
                                    "06-18","07-05","09-06","11-25","12-24"})
            assert !open("us","2027-"+day+"T15:00") : day;
        assert open("us","2027-07-02T19:59"); // full session, EDT
        assert open("us","2027-11-26T17:59");
        assert !open("us","2027-11-26T18:00"); // 13:00 EST
        assert open("us","2027-12-31T20:59"); // no observed holiday for Jan 1, 2028
    }

    public static void main(String[] args) {
        String[] budget={"usAAPL","买入","12.34","810","10000"};
        assert Amount.headline(budget).equals("AAPL · 买入 10000 美元");
        assert Amount.reference(budget).equals("目标价 ≤ 12.34 美元 · 参考 810 股");
        assert Amount.headline(new String[]{"hk00700","卖出","321.25","20"}).equals("00700 · 卖出 约 6425 港元");
        assert "3".equals(Amount.shares("3.33","10"));
        assert "100".equals(Amount.shares("0.10","10.00"));
        assert "0".equals(Amount.shares("15","10"));
        assert "".equals(Amount.shares("0","10"));
        assert !open("sh","2026-12-21T01:29");
        assert open("sz","2026-12-21T01:30");
        assert !open("sh","2026-12-21T03:30");
        assert open("hk","2026-12-21T03:30");
        assert !open("hk","2026-12-21T04:00");
        assert open("sh","2026-12-21T05:00");
        assert !open("sh","2026-12-21T07:00");
        assert !open("hk","2026-12-21T08:00");
        assert !open("hk","2026-12-24T05:00");
        assert !open("us","2026-12-21T13:30");
        assert open("us","2026-12-21T14:30");
        assert open("us","2026-07-06T13:30");
        assert !open("us","2026-12-24T18:00");
        assert !open("us","2026-12-25T15:00");
        assert !open("sh","2026-10-01T02:00");
        assert !open("hk","2026-12-20T02:00");
        calendar2027();
    }
}
