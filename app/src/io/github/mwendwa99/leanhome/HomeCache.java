package io.github.mwendwa99.leanhome;

import java.util.ArrayList;
import java.util.List;

/**
 * What the home screen shows, saved as a small text file so the next start draws it at once. A bad or old file reads
 * as empty (the home screen then builds it again). No Android imports: unit-tested on the computer.
 */
final class HomeCache {
    private HomeCache() {}

    private static final String HEADER = "lean-home-cache 1";

    static final class App {
        final String pkg, label;

        App(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    static final class Data {
        final List<App> apps = new ArrayList<>();
        final List<String> recent = new ArrayList<>();
    }

    static String format(Data d) {
        StringBuilder sb = new StringBuilder(HEADER).append('\n');
        for (String pkg : d.recent) sb.append("r\t").append(clean(pkg)).append('\n');
        for (App a : d.apps) sb.append("a\t").append(clean(a.pkg)).append('\t').append(clean(a.label)).append('\n');
        return sb.toString();
    }

    static Data parse(String text) {
        Data d = new Data();
        if (text == null) return d;
        String[] lines = text.split("\n");
        if (lines.length == 0 || !lines[0].equals(HEADER)) return d;
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split("\t", -1);
            if (f.length == 2 && f[0].equals("r") && !f[1].isEmpty()) d.recent.add(f[1]);
            else if (f.length == 3 && f[0].equals("a") && !f[1].isEmpty()) d.apps.add(new App(f[1], f[2]));
        }
        return d;
    }

    private static String clean(String s) {
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }
}
