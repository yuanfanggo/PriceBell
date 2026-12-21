package app.price.bell;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

final class StockSearch {
    static final class Match {
        final int market;
        final String code, name;
        Match(int market, String code, String name) {
            this.market = market;
            this.code = code;
            this.name = name;
        }
        public String toString() {
            return new String[]{"A股", "港股", "美股"}[market] + "   " + code + "   " + name;
        }
    }

    private static final Pattern ESCAPE = Pattern.compile(Pattern.quote("\\u") + "([0-9a-fA-F]{4})");
    static List<Match> parse(String line) throws IOException {
        if (line == null || !line.startsWith("v_hint=\"") || line.lastIndexOf('"') < 8)
            throw new IOException("Invalid response");
        List<Match> results = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String item : line.substring(8,line.lastIndexOf('"')).split("\\^")) {
            String[] f = item.split("~");
            if (f.length < 5 || !f[4].startsWith("GP")) continue;
            String code = f[1].toUpperCase(Locale.US);
            int market;
            if ((f[0].equals("sh") && code.matches("6[0-9]{5}")) ||
                (f[0].equals("sz") && code.matches("[03][0-9]{5}"))) market = 0;
            else if (f[0].equals("hk") && code.matches("[0-9]{5}")) market = 1;
            else if (f[0].equals("us") && code.matches("[A-Z]{1,6}([.][A-Z]+)?")) {
                market = 2;
                code = code.split("[.]")[0];
            } else continue;
            if (!seen.add(code)) continue;
            Matcher m = ESCAPE.matcher(f[2]);
            StringBuffer name = new StringBuffer();
            while (m.find()) m.appendReplacement(name, Matcher.quoteReplacement(
                    String.valueOf((char)Integer.parseInt(m.group(1),16))));
            m.appendTail(name);
            results.add(new Match(market,code,name.toString()));
            if (results.size() == 6) break;
        }
        return results;
    }

    static List<Match> query(String text) throws IOException {
        URL url = new URL("https://smartbox.gtimg.cn/s3/?q=" + URLEncoder.encode(text,"UTF-8") + "&t=all");
        HttpURLConnection conn = (HttpURLConnection)url.openConnection();
        conn.setConnectTimeout(3500);
        conn.setReadTimeout(3500);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(),"UTF-8"))) {
            return parse(reader.readLine());
        } finally {
            conn.disconnect();
        }
    }
}
