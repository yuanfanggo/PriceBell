package app.price.bell;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class Amount {
    static String shares(String price, String amount) {
        if (!price.matches("[0-9]{1,8}([.][0-9]{1,6})?") ||
            !amount.matches("[0-9]{1,14}([.][0-9]{1,2})?")) return "";
        BigDecimal p = new BigDecimal(price);
        if (p.signum() <= 0) return "";
        return new BigDecimal(amount).divide(p,0,RoundingMode.DOWN).toPlainString();
    }
}
