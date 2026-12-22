package app.price.bell;
import java.time.Instant;
public class RulesTest {
    static boolean open(String id,String time){return MarketHours.open(id,Instant.parse(time+":00Z"));}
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
    }
}
