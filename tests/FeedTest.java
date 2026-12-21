package app.price.bell;
import java.nio.file.*;
import java.util.*;
public class FeedTest {
    public static void main(String[] args) throws Exception {
        long now = System.currentTimeMillis()/1000;
        Map<String,Quote> data=new HashMap<>();
        Set<String> ids=new HashSet<>(Arrays.asList("hk00700","usAAPL","usTSLA","sh600519","sz000001"));
        for(String s:Files.readAllLines(Paths.get(args[0]))) Feeds.accept(data,ids,s,now);
        assert data.size()==5;
        Quote hk=data.get("hk00700");
        assert hk.label.contains("腾讯控股");
        Quote us=data.get("usAAPL");
        String json=new String(Files.readAllBytes(Paths.get(args[1])),"UTF-8");
        Quote backup=Feeds.nasdaq("AAPL",json,now);
        assert backup.minuteOnly;
        System.out.println(us.label+" "+us.elapsed()+" / "+backup.label);
        assert backup.newer(new Quote("AAPL","$100","Dec 1, 2025 10:00 AM ET",now));
        for(String bad:new String[]{json.replace("true","false"),json.replace("AAPL","MSFT")}){
            try{Feeds.nasdaq("AAPL",bad,now);throw new AssertionError();}catch(java.io.IOException expected){}
        }
        String line=Files.readAllLines(Paths.get(args[0])).stream().filter(s->s.startsWith("v_r_hk00700=")).findFirst().get();
        String[] fields=line.split("~",-1);
        fields[30]=java.time.Instant.ofEpochSecond(hk.stamp-900).atZone(java.time.ZoneId.of("Asia/Shanghai"))
            .format(java.time.format.DateTimeFormatter.ofPattern("uuuu/MM/dd HH:mm:ss"));
        String earlier=String.join("~",fields).replace("v_r_","v_");
        data.clear();
        Feeds.accept(data,ids,earlier,hk.stamp);
        assert !data.get("hk00700").fresh(false);
        Feeds.accept(data,ids,line,hk.stamp);
        Feeds.accept(data,ids,earlier,hk.stamp);
        assert data.get("hk00700").fresh(false) && data.get("hk00700").stamp==hk.stamp;
        System.out.println("PASS");
    }
}
