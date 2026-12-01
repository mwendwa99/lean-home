package io.github.mwendwa99.leanhome;

import java.util.ArrayList;
import java.util.List;

/**
 * APK files on the TV (Downloads, and USB drives) that Add apps can install. Listing and copying run in the TV's shell
 * through Lean Home's own ADB connection, so every path is checked and quoted here. The install itself goes through
 * Android's installer, from Lean Home's private copy, and Android asks before installing. No Android imports:
 * unit-tested on the computer.
 */
final class ApkFiles {
    private ApkFiles() {}

    /** Lists the APKs in Downloads and on the top level and Download folder of USB drives, one path per line. */
    static final String LIST = "for f in /sdcard/Download/*.apk /storage/*/*.apk /storage/*/Download/*.apk; do"
            + " [ -f \"$f\" ] && echo \"$f\"; done";

    /** The APK paths in LIST's output, in order, without repeats or anything unsafe. */
    static List<String> parse(String output) {
        List<String> out = new ArrayList<>();
        for (String line : output.split("\n")) {
            String path = line.trim();
            if (safe(path) && !out.contains(path)) out.add(path);
        }
        return out;
    }

    /**
     * A path LIST could print: under /sdcard/ or /storage/, ending in .apk, no "..", no newlines or quotes. Anything
     * else is never put in a command.
     */
    static boolean safe(String path) {
        if (!(path.startsWith("/sdcard/") || path.startsWith("/storage/"))) return false;
        if (!path.toLowerCase(java.util.Locale.ROOT).endsWith(".apk") || path.contains("..")) return false;
        for (int i = 0; i < path.length(); i++) {
            char ch = path.charAt(i);
            if (ch < 0x20 || ch == '\'' || ch == '"' || ch == '\\' || ch == '`' || ch == '$') return false;
        }
        return true;
    }

    /** The command that prints this APK's bytes (to copy it into Lean Home's storage), or null if the path isn't safe. */
    static String copyCommand(String path) {
        return safe(path) ? "cat '" + path + "'" : null;
    }

    /**
     * Lets Lean Home ask Android to install apps ("Install unknown apps"); Android still shows its own confirmation for
     * each one. Original sets it back (DISALLOW_INSTALL).
     */
    static final String ALLOW_INSTALL = "appops set " + Safety.PKG + " REQUEST_INSTALL_PACKAGES allow";
    static final String DISALLOW_INSTALL = "appops set " + Safety.PKG + " REQUEST_INSTALL_PACKAGES default";

    /** The file's name without the folder, for the list. */
    static String name(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** Why an install failed, in a few words for the screen, from the installer's message (e.g. INSTALL_FAILED_…). */
    static String failure(String output) {
        int at = output.indexOf("INSTALL_");
        if (at < 0) return output.trim().isEmpty() ? "it didn't install" : output.trim();
        int end = at;
        while (end < output.length() && (Character.isLetterOrDigit(output.charAt(end)) || output.charAt(end) == '_')) end++;
        String code = output.substring(at, end);
        switch (code) {
            case "INSTALL_FAILED_NO_MATCHING_ABIS": return "it's made for a different kind of device";
            case "INSTALL_FAILED_VERSION_DOWNGRADE": return "a newer version is already installed";
            case "INSTALL_FAILED_UPDATE_INCOMPATIBLE": return "an installed version comes from someone else";
            case "INSTALL_FAILED_INSUFFICIENT_STORAGE": return "the TV is out of space";
            case "INSTALL_PARSE_FAILED_NOT_APK":
            case "INSTALL_PARSE_FAILED_NO_CERTIFICATES": return "the file is damaged or incomplete";
            default: return code;
        }
    }
}
