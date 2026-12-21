package app.price.bell;

import java.util.List;

public class SearchTest {
    public static void main(String[] args) throws Exception {
        List<StockSearch.Match> hits = StockSearch.parse(
            "v_hint=\"sh~000847~index~tx~ZS^hk~00700~\\u817e\\u8baf~tx~GP^us~aapl.oq~Apple~apple~GP^sh~600519~Moutai~gzmt~GP-A\"");
        assert hits.size() == 3;
        assert hits.get(0).name.equals("腾讯") && hits.get(0).code.equals("00700") && hits.get(0).market == 1;
        assert hits.get(1).code.equals("AAPL") && hits.get(1).market == 2;
        assert hits.get(2).code.equals("600519") && hits.get(2).market == 0;
        assert StockSearch.parse("v_hint=\"\"").isEmpty();
        for (String query : args) {
            System.out.println(query + " " + StockSearch.query(query).get(0));
        }
    }
}
