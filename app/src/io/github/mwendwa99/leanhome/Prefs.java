package io.github.mwendwa99.leanhome;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the person changed on the TV: hidden apps, added apps (phone-style apps put on the grid), their grid order, and
 * the apps the home screen opened. :home only.
 */
final class Prefs {
    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("lean-home", Context.MODE_PRIVATE);
    }

    Set<String> hidden() {
        return new HashSet<>(sp.getStringSet("hidden", new HashSet<String>()));
    }

    void setHidden(String pkg, boolean hide) {
        Set<String> s = hidden();
        if (hide) s.add(pkg); else s.remove(pkg);
        sp.edit().putStringSet("hidden", s).apply();
    }

    Set<String> added() {
        return new HashSet<>(sp.getStringSet("added", new HashSet<String>()));
    }

    void setAdded(String pkg, boolean add) {
        Set<String> s = added();
        if (add) s.add(pkg); else s.remove(pkg);
        sp.edit().putStringSet("added", s).apply();
    }

    List<String> userOrder() {
        String s = sp.getString("order", "");
        return s.isEmpty() ? new ArrayList<String>() : new ArrayList<>(Arrays.asList(s.split(",")));
    }

    void setUserOrder(List<String> order) {
        sp.edit().putString("order", String.join(",", order)).apply();
    }

    Map<String, Long> launched() {
        Map<String, Long> out = new HashMap<>();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            if (e.getKey().startsWith("l:") && e.getValue() instanceof Long) out.put(e.getKey().substring(2), (Long) e.getValue());
        }
        return out;
    }

    void recordLaunch(String pkg, long at) {
        sp.edit().putLong("l:" + pkg, at).apply();
    }
}
