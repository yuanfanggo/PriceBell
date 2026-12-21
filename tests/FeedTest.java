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
        Quote fast=Feeds.snapshot("usAAPL",json,now);
        assert fast.price.signum()>0 && fast.label.contains("腾讯美股快照");
        System.out.println(us.label+" / "+fast.label);
        for(String bad:new String[]{json.replace("real","delayed"),json.replace("AAPL.OQ","TSLA.OQ"),"{}"}){
            boolean failed=false;
            try{Feeds.snapshot("usAAPL",bad,now);}catch(Exception expected){failed=true;}
            assert failed;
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
        Feeds feeds=new Feeds();
        try {
            assert feeds.ordered(ids,data).size()==1;
            data.clear();
            Feeds.accept(data,ids,earlier,hk.stamp);
            assert feeds.ordered(ids,data).isEmpty();
        } finally {feeds.close();}
        System.out.println("PASS");
    }
}
