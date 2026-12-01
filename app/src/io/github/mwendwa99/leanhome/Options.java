package io.github.mwendwa99.leanhome;

/** The weather preferences, in a file both processes read. No Android imports: unit-tested on the computer. */
final class Options {
    final boolean weather, fahrenheit;

    Options(boolean weather, boolean fahrenheit) {
        this.weather = weather;
        this.fahrenheit = fahrenheit;
    }

    String format() {
        return "weather=" + (weather ? "on" : "off") + "\nunit=" + (fahrenheit ? "F" : "C") + "\n";
    }

    /** Weather is on unless turned off; the unit follows the TV's country until one is chosen. */
    static Options read(String saved, String country) {
        boolean weather = true, fahrenheit = "US".equals(country);
        if (saved != null) {
            for (String line : saved.split("\n")) {
                String l = line.trim();
                if (l.equals("weather=off")) weather = false;
                else if (l.equals("unit=F")) fahrenheit = true;
                else if (l.equals("unit=C")) fahrenheit = false;
            }
        }
        return new Options(weather, fahrenheit);
    }

    /** A Celsius reading in the chosen unit. */
    Weather.Now shown(Weather.Now n) {
        if (n == null || !weather) return null;
        return fahrenheit ? new Weather.Now((int) Math.round(n.temp * 9 / 5.0 + 32), n.kind, n.at) : n;
    }
}
