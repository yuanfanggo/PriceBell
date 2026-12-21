package app.price.bell;
import java.time.Instant;
public class RulesTest {
    static boolean open(String id,String time){return MarketHours.open(id,Instant.parse(time+":00Z"));}
    public static void main(String[] args) {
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
