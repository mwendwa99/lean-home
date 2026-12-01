package io.github.mwendwa99.leanhome;

import java.util.ArrayList;
import java.util.List;

/**
 * The list of shelf titles the background job leaves for the home screen (filesDir/shelf/family-N.txt or top10-N.txt): for each
 * title, its app, name, one line under it and its picture file. No Android imports: unit-tested on the computer.
 */
final class ShelfIndex {
    private ShelfIndex() {}

    /** Raise when the all-ages rules change (Netflix's Top 10 and what's popular elsewhere). */
    static final int ALL_AGES_VERSION = 1;

    /**
     * The list's file for kids only or all ages, named after the rules it was made with (Rating.VERSION): lists made
     * under other rules, or for the other setting, are never read.
     */
    static String file(boolean kidsOnly) {
        return kidsOnly ? "family-" + Rating.VERSION + ".txt" : "top10-" + ALL_AGES_VERSION + ".txt";
    }

    private static final String HEADER = "lean-home-shelf 1";

    static final class Title {
        final String pkg, name, meta, file;

        Title(String pkg, String name, String meta, String file) {
            this.pkg = pkg;
            this.name = name;
            this.meta = meta;
            this.file = file;
        }
    }

    static String format(List<Title> titles) {
        StringBuilder sb = new StringBuilder(HEADER).append('\n');
        for (Title t : titles) {
            sb.append("t\t").append(clean(t.pkg)).append('\t').append(clean(t.name)).append('\t').append(clean(t.meta))
                    .append('\t').append(clean(t.file)).append('\n');
        }
        return sb.toString();
    }

    static List<Title> parse(String text) {
        List<Title> out = new ArrayList<>();
        if (text == null) return out;
        String[] lines = text.split("\n");
        if (lines.length == 0 || !lines[0].equals(HEADER)) return out;
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split("\t", -1);
            if (f.length != 5 || !f[0].equals("t") || f[1].isEmpty() || !safeFile(f[4])) continue;
            out.add(new Title(f[1], f[2], f[3], f[4]));
        }
        return out;
    }

    static List<Title> forApp(List<Title> titles, String pkg) {
        List<Title> out = new ArrayList<>();
        for (Title t : titles) if (t.pkg.equals(pkg)) out.add(t);
        return out;
    }

    /** A bare file name in the shelf folder: nothing that could point elsewhere. */
    private static boolean safeFile(String f) {
        return !f.isEmpty() && !f.contains("/") && !f.contains("\\") && !f.contains("..");
    }

    private static String clean(String s) {
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }
}
