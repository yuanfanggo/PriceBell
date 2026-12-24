package app.price.bell;
import java.time.*;

final class MarketHours {
    // The app installs one validated snapshot on the main thread. Tests and offline
    // launches use the embedded exchange calendars until a snapshot is available.
    interface Schedule {
        int session(String market, LocalDate date);
    }
    static final int UNKNOWN=-1, CLOSED=0, FULL=1, SHORT=2;
    static volatile Schedule schedule;
    static volatile boolean connect;

    static boolean open(String id, Instant instant) {
        boolean us = id.startsWith("us"), hk = id.startsWith("hk");
        ZonedDateTime local = instant.atZone(ZoneId.of(us ? "America/New_York" :
                hk ? "Asia/Hong_Kong" : "Asia/Shanghai"));
        if (local.getDayOfWeek().getValue() > 5) return false;
        int minute = local.getHour()*60 + local.getMinute();
        if (minute < 570 || minute >= (us || hk ? 960 : 900)) return false;
        if (!us && minute >= (hk ? 720 : 690) && minute < 780) return false;
        LocalDate day=local.toLocalDate();
        boolean south=hk && connect;
        String market=us ? "US" : south ? "HK_CONNECT" : hk ? "HK" : "CN";
        Schedule current=schedule;
        int session=current==null ? UNKNOWN : current.session(market,day);
        if(session==UNKNOWN){
            String date=day.toString();
            if((us ? US : hk ? HK : CN).contains(date) || (south && CN.contains(date)))return false;
            if((hk && HK_SHORT.contains(date)) || (us && US_SHORT.contains(date)))session=SHORT;
        }
        return session!=CLOSED && (session!=SHORT || minute<(us ? 780 : 720));
    }
    // Weekday closures and shortened sessions. Sources and coverage are in README.
    // CN 2027: SSE notice dated 2026-12-23. Weekends are already excluded above.
    private static final String CN =
            "2025-01-01 2025-01-28 2025-01-29 2025-01-30 2025-01-31 2025-02-03 2025-02-04 2025-04-04 2025-05-01 2025-05-02 2025-05-05 2025-06-02 2025-10-01 2025-10-02 2025-10-03 2025-10-06 2025-10-07 2025-10-08 " +
            "2026-01-01 2026-01-02 2026-02-16 2026-02-17 2026-02-18 2026-02-19 2026-02-20 2026-02-23 2026-04-06 2026-05-01 2026-05-04 2026-05-05 2026-06-19 2026-09-25 2026-10-01 2026-10-02 2026-10-05 2026-10-06 2026-10-07 " +
            "2027-01-01 " +
            "2027-02-05 2027-02-08 2027-02-09 2027-02-10 2027-02-11 2027-02-12 " +
            "2027-04-05 2027-05-03 2027-05-04 2027-05-05 2027-06-09 2027-09-15 " +
            "2027-10-01 2027-10-04 2027-10-05 2027-10-06 2027-10-07";
    // HK tracks local securities sessions, independently of Stock Connect availability.
    private static final String HK = "2025-01-01 2025-01-29 2025-01-30 2025-01-31 2025-04-04 2025-04-18 2025-04-21 2025-05-01 2025-05-05 2025-07-01 2025-10-01 2025-10-07 2025-10-29 2025-12-25 2025-12-26 2026-01-01 2026-02-17 2026-02-18 2026-02-19 2026-04-03 2026-04-06 2026-04-07 2026-05-01 2026-05-25 2026-06-19 2026-07-01 2026-10-01 2026-10-19 2026-12-25 2027-01-01 2027-02-08 2027-02-09 2027-03-26 2027-03-29 2027-04-05 2027-05-13 2027-06-09 2027-07-01 2027-09-16 2027-10-01 2027-10-08 2027-12-27 2028-01-26 2028-01-27 2028-01-28 2028-04-04 2028-04-14 2028-04-17 2028-05-01 2028-05-02 2028-05-29 2028-10-02 2028-10-04 2028-10-26 2028-12-25 2028-12-26 2029-01-01 2029-02-13 2029-02-14 2029-02-15 2029-03-30 2029-04-02 2029-04-04 2029-05-01 2029-05-21 2029-07-02 2029-10-01 2029-10-16 2029-12-25 2029-12-26 2030-01-01 2030-02-04 2030-02-05 2030-02-06 2030-04-05 2030-04-19 2030-04-22 2030-05-01 2030-05-09 2030-06-05 2030-07-01 2030-09-13 2030-10-01 2030-12-25 2030-12-26";
    private static final String HK_SHORT = "2025-01-28 2025-12-24 2025-12-31 2026-02-16 2026-12-24 2026-12-31 2027-02-05 2027-12-24 2027-12-31 2028-01-25 2029-02-12 2029-12-24 2029-12-31 2030-12-24 2030-12-31";
    private static final String US = "2025-01-01 2025-01-09 2025-01-20 2025-02-17 2025-04-18 2025-05-26 2025-06-19 2025-07-04 2025-09-01 2025-11-27 2025-12-25 2026-01-01 2026-01-19 2026-02-16 2026-04-03 2026-05-25 2026-06-19 2026-07-03 2026-09-07 2026-11-26 2026-12-25 2027-01-01 2027-01-18 2027-02-15 2027-03-26 2027-05-31 2027-06-18 2027-07-05 2027-09-06 2027-11-25 2027-12-24 2028-01-17 2028-02-21 2028-04-14 2028-05-29 2028-06-19 2028-07-04 2028-09-04 2028-11-23 2028-12-25 2029-01-01 2029-01-15 2029-02-19 2029-03-30 2029-05-28 2029-06-19 2029-07-04 2029-09-03 2029-11-22 2029-12-25 2030-01-01 2030-01-21 2030-02-18 2030-04-19 2030-05-27 2030-06-19 2030-07-04 2030-09-02 2030-11-28 2030-12-25";
    private static final String US_SHORT = "2025-07-03 2025-11-28 2025-12-24 2026-11-27 2026-12-24 2027-11-26 2028-07-03 2028-11-24 2029-07-03 2029-11-23 2029-12-24 2030-07-03 2030-11-29 2030-12-24";
}
