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

    /** Tips on the home screen: shown until hidden in Settings. */
    boolean tipsHidden() {
        return sp.getBoolean("tipsHidden", false);
    }

    void setTipsHidden(boolean hide) {
        sp.edit().putBoolean("tipsHidden", hide).apply();
    }

    /** Kids only or All ages was chosen, rather than left at the default. */
    boolean picturesChosen() {
        return sp.getBoolean("picturesChosen", false);
    }

    void setPicturesChosen() {
        sp.edit().putBoolean("picturesChosen", true).apply();
    }

    boolean weatherChosen() {
        return sp.getBoolean("weatherChosen", false);
    }

    void setWeatherChosen() {
        sp.edit().putBoolean("weatherChosen", true).apply();
    }

    /** The person moved, hid or added an app. */
    boolean arranged() {
        return !userOrder().isEmpty() || !hidden().isEmpty() || !added().isEmpty();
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
