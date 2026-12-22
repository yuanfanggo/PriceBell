package app.price.bell;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class Amount {
    static String currency(String id) {
        return id.startsWith("hk") ? "港元" : id.startsWith("us") ? "美元" : "元";
    }
    static String total(String price,String count) {
        return new BigDecimal(price).multiply(new BigDecimal(count)).stripTrailingZeros().toPlainString();
    }
    static String headline(String[] rule) {
        boolean budget=rule.length>4 && !rule[4].isEmpty();
        String value=budget?rule[4]:total(rule[2],rule[3]);
        return rule[0].substring(2)+" · "+rule[1]+(budget?" ":" 约 ")+value+" "+currency(rule[0]);
    }
    static String reference(String[] rule) {
        return "目标价 "+(rule[1].equals("买入")?"≤ ":"≥ ")+rule[2]+" "+currency(rule[0])+" · 参考 "+rule[3]+" 股";
    }
    static String shares(String price, String amount) {
        if (!price.matches("[0-9]{1,8}([.][0-9]{1,6})?") ||
            !amount.matches("[0-9]{1,14}([.][0-9]{1,2})?")) return "";
        BigDecimal p = new BigDecimal(price);
        if (p.signum() <= 0) return "";
        return new BigDecimal(amount).divide(p,0,RoundingMode.DOWN).toPlainString();
    }
}
