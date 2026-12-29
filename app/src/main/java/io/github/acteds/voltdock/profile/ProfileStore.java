package io.github.acteds.voltdock.profile;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Owns profile persistence, validation and manual ordering. */
final class ProfileStore {
    private static final String ORDER_KEY = "__order__";
    private final SharedPreferences prefs;

    ProfileStore(Context context) {
        prefs = context.getSharedPreferences("care_profiles", Context.MODE_PRIVATE);
    }

    TreeMap<String, CareProfile> all() {
        TreeMap<String, CareProfile> saved = new TreeMap<>();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (!(entry.getValue() instanceof String)) continue;
            CareProfile profile = CareProfile.decode((String) entry.getValue());
            if (profile != null) saved.put(entry.getKey(), profile);
        }
        return saved;
    }

    String[] orderedNames(Map<String, CareProfile> saved) {
        List<String> order = parseOrder(prefs.getString(ORDER_KEY, ""));
        Iterator<String> iterator = order.iterator();
        while (iterator.hasNext()) if (!saved.containsKey(iterator.next())) iterator.remove();
        List<String> remaining = new ArrayList<>(saved.keySet());
        Collections.sort(remaining);
        for (String name : remaining) if (!order.contains(name)) order.add(name);
        return order.toArray(new String[0]);
    }

    boolean contains(String name) {
        return prefs.contains(name);
    }

    void add(String name, CareProfile profile) {
        Map<String, CareProfile> before = all();
        List<String> order = new ArrayList<>();
        Collections.addAll(order, orderedNames(before));
        if (!order.contains(name)) order.add(name);
        writeOrder(order);
        prefs.edit().putString(name, profile.encode()).apply();
    }

    void overwrite(String name, CareProfile profile) {
        prefs.edit().putString(name, profile.encode()).apply();
    }

    void remove(String name) {
        prefs.edit().remove(name).apply();
        List<String> order = parseOrder(prefs.getString(ORDER_KEY, ""));
        order.remove(name);
        writeOrder(order);
    }

    void writeOrder(List<String> order) {
        StringBuilder value = new StringBuilder();
        for (String name : order) {
            if (value.length() > 0) value.append('\n');
            value.append(name);
        }
        if (value.length() == 0) prefs.edit().remove(ORDER_KEY).apply();
        else prefs.edit().putString(ORDER_KEY, value.toString()).apply();
    }

    private static List<String> parseOrder(String raw) {
        List<String> order = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return order;
        for (String name : raw.split("\n")) if (!name.isEmpty() && !order.contains(name)) order.add(name);
        return order;
    }
}
