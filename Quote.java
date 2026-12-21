package app.price.bell;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.*;
import java.util.Locale;

class Quote {
    final String label;
    final BigDecimal price;
    final long stamp;
    final boolean minuteOnly;
    long age;

    Quote(String id,String line,long now) {
        String key = id.startsWith("r_") ? id.substring(2) : id;
        if (!line.startsWith("v_"+id+"=\"")) throw new IllegalArgumentException();
        String[] a = line.split("~");
        if (!a[2].split("[.]")[0].equalsIgnoreCase(key.substring(2))) throw new IllegalArgumentException();
        price = new BigDecimal(a[3]);
        if (price.signum() <= 0) throw new IllegalArgumentException();
        boolean us = key.startsWith("us");
        LocalDateTime t = LocalDateTime.parse(a[30].replaceAll("[^0-9]",""),
                DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withResolverStyle(ResolverStyle.STRICT));
        stamp = t.atZone(ZoneId.of(us?"America/New_York":"Asia/Shanghai")).toEpochSecond();
        minuteOnly = false;
        age = now-stamp;
        label = a[1]+"  "+price+" · "+t.format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss"))
                +(us?" 美东":" 北京")+" · "+(id.startsWith("r_")?"腾讯 R":"腾讯");
    }

    Quote(String ticker,String value,String time,long now) {
        price = new BigDecimal(value.replace("$","").replace(",",""));
        if (price.signum() <= 0) throw new IllegalArgumentException();
        LocalDateTime t = LocalDateTime.parse(time,DateTimeFormatter.ofPattern(
                "MMM d, uuuu h:mm a 'ET'",Locale.US).withResolverStyle(ResolverStyle.STRICT));
        stamp = t.atZone(ZoneId.of("America/New_York")).toEpochSecond();
        minuteOnly = true;
        age = now-stamp;
        label = ticker+"  "+price+" · "+t.format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))+" 美东 · Nasdaq";
    }

    boolean newer(Quote old) {
        return age >= -5 && (old == null || old.age < -5 || stamp > old.stamp);
    }
    String elapsed() {
        if (age < -5) return "设备或报价时间异常";
        if (minuteOnly) return "约 "+Math.max(0,age/60)+" 分钟前（分钟精度）";
        return age < 60 ? Math.max(0,age)+" 秒前" : age/60+" 分 "+age%60+" 秒前";
    }
    boolean fresh(boolean delayed){return age>=-5 && age<=(delayed?1200:120);}
    boolean hit(String dir,String target){int c=price.compareTo(new BigDecimal(target));return dir.equals("买入")?c<=0:c>=0;}
}
