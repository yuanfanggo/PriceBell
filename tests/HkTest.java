package app.price.bell;
import java.time.Instant;
import java.nio.file.*;
class HkTest {
    public static void main(String[] args)throws Exception{
        long now=Instant.parse("2026-12-22T02:04:42Z").getEpochSecond();
        String body="{\"ret\":0,\"rsp\":{\"ret_code\":0,\"data\":\"{\\\"BaseInfo\\\":{\\\"Code\\\":\\\"00700\\\",\\\"Setcode\\\":31},\\\"HQInfo\\\":{\\\"HQDate\\\":20261222,\\\"HQTime\\\":100440,\\\"Now\\\":350.6}}\"}}";
        Quote q=HkFeed.parse("hk00700",body,now);
        assert q.age==2 && q.hit("买入","350.60") && q.hit("卖出","350.6");
        for(String bad:new String[]{body.replace("00700","01810"),body.replace("350.6","0"),body.replace("100440","110440"),body.replace("31","74")}){
            try{HkFeed.parse("hk00700",bad,now);throw new AssertionError();}catch(Exception expected){}
        }
        try{HkFeed.parse("hk00700","{\"ret\":5002}",now);throw new AssertionError();}catch(HkFeed.InvalidKey expected){}
        for(String id:args){
            Quote live=HkFeed.parse("hk"+id,new String(Files.readAllBytes(Paths.get("/tmp/hk-safe-"+id)),"UTF-8"),System.currentTimeMillis()/1000);
            assert live.fresh(false);
            System.out.println(live.label+" "+live.elapsed());
        }
    }
}
