package io.github.acteds.voltdock.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.rootleaf.ui.ThemePack;

/** Shared visual primitives for the ACC edition's system-view dialogs and cards. */
public final class UiKit {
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

    public static void showMenu(Activity activity, String title, String hint, Item... items) {
        ThemePack theme = theme(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] dialog = new AlertDialog[1];
        String section = null;
        for (Item item : items) {
            if (item.section != null && !item.section.equals(section)) {
                section = item.section;
                body.addView(sectionLabel(activity, theme, section));
            }
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(activity, 8);
            body.addView(navRow(activity, theme, item.title, item.description, () -> {
                if (dialog[0] != null) dialog[0].dismiss();
                item.action.run();
            }), params);
        }
        CareDialog builder = new CareDialog(activity).setTitle(title);
        if (hint != null && !hint.isEmpty()) builder.setMessage(hint);
        dialog[0] = builder.setBody(body).setNegativeButton("关闭", null).create();
        dialog[0].show();
    }

    public static ThemePack theme(Activity activity) {
        return ThemePack.load(activity, true);
    }

    public static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    public static TextView text(Activity activity, String value, int size, int color, boolean medium) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (medium) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    public static GradientDrawable rounded(Activity activity, int fill, int radiusDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(activity, radiusDp));
        if (strokeColor != 0) drawable.setStroke(dp(activity, 1), strokeColor);
        return drawable;
    }

    public static TextView sectionLabel(Activity activity, ThemePack theme, String label) {
        TextView view = text(activity, label, 12, theme.accent, true);
        view.setLetterSpacing(0.08f);
        view.setPadding(0, dp(activity, 8), 0, dp(activity, 6));
        return view;
    }

    public static Button actionButton(Activity activity, ThemePack theme, String label, boolean primary) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextSize(14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setAllCaps(false);
        button.setMinHeight(dp(activity, 48));
        button.setMinimumHeight(dp(activity, 48));
        button.setPadding(dp(activity, 10), 0, dp(activity, 10), 0);
        button.setTextColor(primary ? contrast(theme.accent) : theme.accent);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888),
                rounded(activity, primary ? theme.accent : theme.soft, 12, 0), null));
        button.setStateListAnimator(null);
        return button;
    }

    public static int contrast(int color) {
        int brightness = (Color.red(color) + Color.green(color) + Color.blue(color)) / 3;
        return brightness > 165 ? 0xff173824 : Color.WHITE;
    }

    public static LinearLayout navRow(Activity activity, ThemePack theme, String title,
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

    public static EditText numberField(Activity activity, LinearLayout parent, String label, int value) {
        ThemePack theme = theme(activity);
        TextView title = text(activity, label, 14, theme.muted, false);
        title.setPadding(0, dp(activity, 10), 0, dp(activity, 5));
        parent.addView(title);
        EditText field = new EditText(activity);
        field.setId(android.view.View.generateViewId());
        title.setLabelFor(field.getId());
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setText(Integer.toString(value));
        field.setTextSize(17);
        field.setTextColor(theme.ink);
        field.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));
        field.setBackground(new RippleDrawable(ColorStateList.valueOf(0x11888888),
                rounded(activity, theme.page, 12, theme.rule), null));
        parent.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return field;
    }

    private UiKit() {}
}
