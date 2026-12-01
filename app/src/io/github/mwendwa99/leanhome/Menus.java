package io.github.mwendwa99.leanhome;

import java.util.ArrayList;
import java.util.List;

/** What holding OK on an app offers. No Android imports: unit-tested on the computer. */
final class Menus {
    private Menus() {}

    static final String MOVE = "Move", HIDE = "Hide", UNINSTALL = "Uninstall", INFO = "App info";

    /**
     * `self`: Lean Home's own tile (the way to Original: never hidden or uninstalled); `removable`: an app the owner
     * installed (system apps are never offered); `movable`: below the first row (the first row orders itself by use).
     */
    static String[] forApp(boolean self, boolean removable, boolean movable) {
        List<String> out = new ArrayList<>();
        if (movable) out.add(MOVE);
        if (!self) out.add(HIDE);
        if (!self && removable) out.add(UNINSTALL);
        out.add(INFO);
        return out.toArray(new String[0]);
    }
}
