package app.price.bell;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.*;
class Quote {
 String label; BigDecimal price; long age;
 Quote(String id,String line,long now){
 if(!line.startsWith("v_"+id+"=\""))throw new IllegalArgumentException();
 String[] a=line.split("~");
 price=new BigDecimal(a[3]);
 if(price.signum()<=0)throw new IllegalArgumentException();
 boolean us=id.startsWith("us");
 LocalDateTime t=LocalDateTime.parse(a[30].replaceAll("[^0-9]",""),DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withResolverStyle(ResolverStyle.STRICT));
 age=now-t.atZone(ZoneId.of(us?"America/New_York":"Asia/Shanghai")).toEpochSecond();
 label=a[1]+"  "+price+" · "+t.format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss"))+(us?" 美东":" 北京");
 }
 boolean fresh(boolean delayed){return age>=-30 && age<=(delayed?1200:120);}
 boolean hit(String dir,String target){int c=price.compareTo(new BigDecimal(target));return dir.equals("买入")?c<=0:c>=0;}
}
