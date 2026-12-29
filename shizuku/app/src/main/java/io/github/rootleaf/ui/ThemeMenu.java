package io.github.rootleaf.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Theme-aware card menu shared by the ACC and Shizuku editions. */
public final class ThemeMenu {
    public static final class Item {
        final String section, title, description;
        final Runnable action;

        public Item(String section, String title, String description, Runnable action) {
            this.section = section;
            this.title = title;
            this.description = description;
            this.action = action;
        }
    }

    public static void show(Activity activity, String title, String hint, Item... items) {
        ThemePack theme = ThemePack.load(activity, true);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 18);
        content.setPadding(pad, dp(activity, 16), pad, dp(activity, 8));

        TextView heading = text(activity, title, 21, theme.ink, true);
        content.addView(heading);
        if (hint != null && !hint.isEmpty()) {
            TextView summary = text(activity, hint, 14, theme.muted, false);
            summary.setPadding(0, dp(activity, 5), 0, dp(activity, 4));
            content.addView(summary);
        }
        final AlertDialog[] dialog = new AlertDialog[1];
        String currentSection = null;
        for (Item item : items) {
            if (item.section != null && !item.section.equals(currentSection)) {
                currentSection = item.section;
                TextView section = text(activity, currentSection, 12, theme.accent, true);
                section.setLetterSpacing(0.08f);
                section.setPadding(0, dp(activity, 10), 0, dp(activity, 6));
                content.addView(section);
            }
            LinearLayout row = row(activity, theme, item.title, item.description, () -> {
                if (dialog[0] != null) dialog[0].dismiss();
                item.action.run();
            });
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(activity, 8);
            content.addView(row, params);
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content);
        dialog[0] = new AlertDialog.Builder(activity).setView(scroll).setNegativeButton("关闭", null).create();
        dialog[0].show();
    }

    private static LinearLayout row(Activity activity, ThemePack theme, String title,
                                    String description, Runnable action) {
        int pad = dp(activity, 14);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(pad, dp(activity, 12), pad, dp(activity, 12));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22888888),
                rounded(activity, theme.surface, 16, theme.rule), null));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(title + "，" + description);
        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(activity, title, 16, theme.ink, true));
        TextView detail = text(activity, description, 13, theme.muted, false);
        detail.setPadding(0, dp(activity, 3), 0, 0);
        labels.addView(detail);
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView chevron = text(activity, "›", 24, theme.accent, false);
        chevron.setPadding(dp(activity, 8), 0, 0, 0);
        row.addView(chevron);
        row.setOnClickListener(v -> action.run());
        return row;
    }

    private static TextView text(Activity activity, String value, int size, int color, boolean medium) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (medium) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    private static GradientDrawable rounded(Activity activity, int fill, int radiusDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(activity, radiusDp));
        if (strokeColor != 0) drawable.setStroke(dp(activity, 1), strokeColor);
        return drawable;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private ThemeMenu() {}
}
