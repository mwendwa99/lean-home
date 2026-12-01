package io.github.mwendwa99.leanhome;

/**
 * The weather in the status capsule: which icon a WMO weather code gets, and weather.txt, the line the background job
 * (WeatherJob, main process) writes and the home screen reads. No Android imports: unit-tested on the computer.
 */
final class Weather {
    private Weather() {}

    static final int SUN = 0, MOON = 1, PARTLY_DAY = 2, PARTLY_NIGHT = 3, CLOUD = 4, FOG = 5, RAIN = 6, STORM = 7, SNOW = 8;
    /** How often the job fetches, and how old a reading may be before the capsule stops showing it. */
    static final long EVERY = 30 * 60_000L, SHOW_FOR = 3 * 3600_000L;

    /** A reading: whole degrees Celsius, an icon kind, and when it was fetched (ms). */
    static final class Now {
        final int temp, kind;
        final long at;

        Now(int temp, int kind, long at) {
            this.temp = temp;
            this.kind = kind;
            this.at = at;
        }
    }

    /** The icon for a WMO weather code (Open-Meteo's weather_code), by day or night. */
    static int kind(int code, boolean day) {
        if (code <= 1) return day ? SUN : MOON;
        if (code == 2) return day ? PARTLY_DAY : PARTLY_NIGHT;
        if (code == 3) return CLOUD;
        if (code == 45 || code == 48) return FOG;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return SNOW;
        if (code >= 95) return STORM;
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return RAIN;
        return CLOUD;
    }

    static String format(Now n) {
        return "1|" + n.temp + "|" + n.kind + "|" + n.at;
    }

    /** Null for a missing, broken or unknown-version line. */
    static Now parse(String s) {
        if (s == null) return null;
        String[] p = s.trim().split("\\|");
        if (p.length != 4 || !p[0].equals("1")) return null;
        try {
            int kind = Integer.parseInt(p[2]);
            if (kind < SUN || kind > SNOW) return null;
            return new Now(Integer.parseInt(p[1]), kind, Long.parseLong(p[3]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Shown only while recent: an old reading (the TV was offline for hours) would mislead. */
    static boolean showable(Now n, long now) {
        return n != null && now - n.at >= -60_000 && now - n.at < SHOW_FOR;
    }

    /** "21°", "-3°". */
    static String degrees(Now n) {
        return n.temp + "°";
    }
}
