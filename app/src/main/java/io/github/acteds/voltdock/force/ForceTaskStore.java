package io.github.acteds.voltdock.force;

import android.content.Context;
import android.content.SharedPreferences;

/** Persists the editable force-charge draft independently from Android views. */
final class ForceTaskStore {
    static final class Config {
        final int count, lower, upper;
        final boolean saved;

        Config(int count, int lower, int upper, boolean saved) {
            this.count = count;
            this.lower = lower;
            this.upper = upper;
            this.saved = saved;
        }
    }

    private final SharedPreferences prefs;

    ForceTaskStore(Context context) {
        prefs = context.getSharedPreferences("force_charge_config", Context.MODE_PRIVATE);
    }

    Config load() {
        boolean saved = prefs.contains("force_upper");
        int count = clamp(prefs.getInt("force_count", 1), 1, 99);
        int lower = clamp(prefs.getInt("force_lower", 75), 0, 99);
        int upper = clamp(prefs.getInt("force_upper", 100), 1, 100);
        if (lower >= upper) lower = Math.max(0, upper - 1);
        return new Config(count, lower, upper, saved);
    }

    void save(int count, int lower, int upper) {
        prefs.edit()
                .putInt("force_count", clamp(count, 1, 99))
                .putInt("force_lower", clamp(lower, 0, 99))
                .putInt("force_upper", clamp(upper, 1, 100))
                .apply();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
