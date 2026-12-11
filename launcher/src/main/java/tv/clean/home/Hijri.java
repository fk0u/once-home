package tv.clean.home;

import java.util.Date;
import java.util.TimeZone;

/** Hijri (Umm al-Qura) date for the Minimal home, e.g. "20 Jumadilakhir 1448 H". Empty before Android 7 (no ICU calendar). */
final class Hijri {
    private Hijri() {}

    private static final String[] ID = {"Muharram", "Safar", "Rabiulawal", "Rabiulakhir", "Jumadilawal", "Jumadilakhir",
            "Rajab", "Syakban", "Ramadan", "Syawal", "Zulkaidah", "Zulhijah"};
    private static final String[] EN = {"Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
            "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qadah", "Dhu al-Hijjah"};

    static String today(String lang, TimeZone tz) {
        if (android.os.Build.VERSION.SDK_INT < 24) return "";
        try {
            android.icu.util.IslamicCalendar c = new android.icu.util.IslamicCalendar(android.icu.util.TimeZone.getTimeZone(tz.getID()));
            c.setCalculationType(android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
            c.setTime(new Date());
            int m = c.get(android.icu.util.IslamicCalendar.MONTH);
            boolean id = lang.startsWith("id") || lang.startsWith("ms");
            return c.get(android.icu.util.IslamicCalendar.DAY_OF_MONTH) + " " + (id ? ID : EN)[m] + " " + c.get(android.icu.util.IslamicCalendar.YEAR) + (id ? " H" : " AH");
        } catch (RuntimeException e) { return ""; }
    }
}
