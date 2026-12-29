package io.github.acteds.voltdock.profile;

import io.github.acteds.voltdock.ui.UiKit;

import io.github.acteds.voltdock.ui.CareDialog;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import io.github.rootleaf.ui.ThemePack;
import io.github.acteds.voltdock.acc.AccState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;

public final class CareProfiles {
    public interface Apply { void accept(CareProfile profile); }

    private static final String[] BUILT_INS = {"长期接电", "日常巡航", "出行"};
    private static final CareProfile[] PRESETS = {
            new CareProfile(45, 55, 35, 38), new CareProfile(50, 75, 35, 40),
            new CareProfile(65, 90, 35, 40)
    };

    public static void open(Activity activity, AccState current, boolean writable, Apply apply) {
        ProfileStore store = new ProfileStore(activity);
        showMenu(activity, current, writable, apply, store);
    }

    private static void showMenu(Activity activity, AccState current, boolean writable,
                                 Apply apply, ProfileStore store) {
        TreeMap<String, CareProfile> saved = store.all();
        String[] names = store.orderedNames(saved);
        ThemePack theme = UiKit.theme(activity);
        int dp = Math.round(16 * activity.getResources().getDisplayMetrics().density);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView hint = new TextView(activity);
        hint.setText("点按应用方案；长按自定义方案可删除。");
        hint.setTextSize(14);
        hint.setTextColor(theme.muted);
        hint.setPadding(0, 0, 0, dp / 2);
        list.addView(hint);
        final AlertDialog[] menu = new AlertDialog[1];
        list.addView(sectionLabel(activity, theme, "内置方案"));
        for (int i = 0; i < BUILT_INS.length; i++) {
            final String name = BUILT_INS[i];
            final CareProfile profile = PRESETS[i];
            LinearLayout row = profileCard(activity, theme, name, profile, "内置", false,
                    matches(current, profile));
            row.setOnClickListener(v -> choose(activity, current, writable, apply, name, profile));
            row.setOnLongClickListener(v -> {
                Toast.makeText(activity, "内置方案不可删除。", Toast.LENGTH_SHORT).show();
                return true;
            });
            list.addView(row, bottomMargin(activity, 8));
        }
        list.addView(sectionLabel(activity, theme, "自定义方案" + (names.length == 0 ? "" : " · " + names.length)));
        if (names.length == 0) {
            TextView empty = new TextView(activity);
            empty.setText("还没有自定义方案\n可从当前阈值添加，或覆盖、排序已有方案。");
            empty.setTextSize(14);
            empty.setTextColor(theme.muted);
            empty.setPadding(dp, dp, dp, dp);
            empty.setBackground(theme.shape(activity, theme.soft, false));
            list.addView(empty, bottomMargin(activity, 8));
        }
        for (int i = 0; i < names.length; i++) {
            final String name = names[i];
            final CareProfile profile = saved.get(name);
            LinearLayout row = profileCard(activity, theme, name, profile, "自定义", true,
                    matches(current, profile));
            row.setOnClickListener(v -> choose(activity, current, writable, apply, name, profile));
            row.setOnLongClickListener(v -> {
                confirmDelete(activity, store, name, current, writable, apply, menu[0]);
                return true;
            });
            list.addView(row, bottomMargin(activity, 8));
        }
        CareProfile snapshot = current == null ? null
                : new CareProfile(current.lower, current.upper, current.resumeTemp, current.maxTemp);
        boolean validSnapshot = snapshot != null && CareProfile.decode(snapshot.encode()) != null;
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp / 2, 0, 0);
        Button add = actionButton(activity, theme, "＋ 添加", true);
        add.setEnabled(validSnapshot);
        add.setAlpha(validSnapshot ? 1f : 0.45f);
        add.setOnClickListener(v -> addProfile(activity, store, snapshot, current, writable, apply, menu[0]));
        actions.addView(add, weighted());
        Button overwrite = actionButton(activity, theme, "覆盖", false);
        overwrite.setEnabled(validSnapshot && !saved.isEmpty());
        overwrite.setAlpha(validSnapshot && !saved.isEmpty() ? 1f : 0.45f);
        overwrite.setOnClickListener(v -> chooseOverwrite(
                activity, store, saved, snapshot, current, writable, apply, menu[0]));
        actions.addView(overwrite, weightedWithMargin(dp(activity, 6)));
        Button sort = actionButton(activity, theme, "排序", false);
        sort.setEnabled(saved.size() > 1);
        sort.setAlpha(saved.size() > 1 ? 1f : 0.45f);
        sort.setOnClickListener(v -> openSort(activity, store, current, writable, apply, menu[0]));
        actions.addView(sort, weightedWithMargin(dp(activity, 6)));
        list.addView(actions);
        CareDialog menuBuilder = new CareDialog(activity).setTitle("电量与温控方案")
                .setBody(list).setNegativeButton("关闭", null);
        menu[0] = menuBuilder.create();
        menu[0].show();
    }

    private static void choose(Activity activity, AccState current, boolean writable,
                               Apply apply, String name, CareProfile profile) {
        ThemePack theme = UiKit.theme(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), 0);

        boolean active = matches(current, profile);
        LinearLayout heading = new LinearLayout(activity);
        heading.setOrientation(LinearLayout.HORIZONTAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView subtitle = text(activity, profile.describe(), 15, theme.muted, false);
        heading.addView(subtitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (active) heading.addView(badge(activity, theme, "当前", true), badgeParams(activity));
        body.addView(heading, bottomMargin(activity, 8));

        LinearLayout power = detailCard(activity, theme);
        power.addView(sectionLabel(activity, theme, "电量控制"));
        power.addView(detailRow(activity, theme, "恢复电量（下限）", profile.lower + "%"));
        power.addView(detailRow(activity, theme, "停充上限", profile.upper + "%"));
        power.addView(detailRow(activity, theme, "自然回落幅度", (profile.upper - profile.lower) + " 个百分点"));
        body.addView(power, bottomMargin(activity, 8));

        LinearLayout thermal = detailCard(activity, theme);
        thermal.addView(sectionLabel(activity, theme, "温度保护"));
        thermal.addView(detailRow(activity, theme, "恢复温度", profile.resume + "°C"));
        thermal.addView(detailRow(activity, theme, "暂停温度", profile.pause + "°C"));
        thermal.addView(detailRow(activity, theme, "温度回差", (profile.pause - profile.resume) + "°C"));
        body.addView(thermal, bottomMargin(activity, 8));

        LinearLayout compare = detailCard(activity, theme);
        compare.addView(sectionLabel(activity, theme, "与当前配置"));
        String currentText = current == null ? "尚未读到 ACC 配置"
                : current.capacityRange() + " · " + current.resumeTemp + "–" + current.maxTemp + " °C";
        compare.addView(text(activity, "当前 ACC  " + currentText, 14, theme.muted, false));
        TextView relation = text(activity, active ? "与当前 ACC 配置一致" : "与当前 ACC 配置不同，应用后才会更新",
                14, active ? theme.accent : theme.ink, true);
        relation.setPadding(0, dp(activity, 6), 0, 0);
        compare.addView(relation);
        if (current != null && current.resumeOverridesCapacity) {
            TextView r = text(activity, "当前 ACC 带有恢复温度覆盖下限的 r 规则，应用方案时会沿用。",
                    13, theme.muted, false);
            r.setPadding(0, dp(activity, 6), 0, 0);
            compare.addView(r);
        }
        body.addView(compare, bottomMargin(activity, 8));

        TextView scope = text(activity,
                "方案只包含以上四项电量与温度阈值。应用方案不会改变停充方式、跨插拔保持、强制补电或低温保护。",
                13, theme.muted, false);
        scope.setPadding(dp(activity, 4), dp(activity, 6), dp(activity, 4), dp(activity, 4));
        body.addView(scope);
        if (!writable) {
            TextView lock = text(activity, "当前 ACC 只读；请先刷新并确认处于可写的百分比模式。",
                    13, theme.accent, true);
            lock.setPadding(dp(activity, 4), dp(activity, 6), dp(activity, 4), 0);
            body.addView(lock);
        }

        CareDialog confirm = new CareDialog(activity).setTitle(name + " · 方案详情").setBody(body)
                .setNegativeButton("关闭", null);
        if (writable) confirm.setPositiveButton("应用并核对", (ignored, w) -> apply.accept(profile));
        confirm.show();
    }

    private static void confirmDelete(Activity activity, ProfileStore store, String name,
                                      AccState current, boolean writable, Apply apply,
                                      AlertDialog menu) {
        new CareDialog(activity).setTitle("删除「" + name + "」？")
                .setMessage("只删除本机保存的方案，当前 ACC 的阈值继续生效。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> {
                    store.remove(name);
                    Toast.makeText(activity, "已删除「" + name + "」", Toast.LENGTH_SHORT).show();
                    if (menu != null) menu.dismiss();
                    showMenu(activity, current, writable, apply, store);
                }).show();
    }

    private static void addProfile(Activity activity, ProfileStore store, CareProfile profile,
                                   AccState current, boolean writable, Apply apply, AlertDialog menu) {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint("方案名称");
        input.setContentDescription("方案名称");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        new CareDialog(activity).setTitle("添加方案 · " + profile.describe()).setBody(input)
                .setNegativeButton("取消", null).setPositiveButton("添加", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        new CareDialog(activity).setTitle("无法添加")
                                .setMessage("请输入方案名称。").setPositiveButton("关闭", null).show();
                        return;
                    }
                    if (store.contains(name) || isBuiltIn(name)) {
                        new CareDialog(activity).setTitle("方案已存在")
                                .setMessage("请使用「覆盖方案」或换一个名称。")
                                .setPositiveButton("关闭", null).show();
                        return;
                    }
                    store.add(name, profile);
                    Toast.makeText(activity, "已添加「" + name + "」", Toast.LENGTH_SHORT).show();
                    if (menu != null) menu.dismiss();
                    showMenu(activity, current, writable, apply, store);
                }).show();
    }

    private static void chooseOverwrite(Activity activity, ProfileStore store,
                                        TreeMap<String, CareProfile> saved, CareProfile profile,
                                        AccState current, boolean writable, Apply apply,
                                        AlertDialog menu) {
        if (saved.isEmpty()) {
            Toast.makeText(activity, "暂无自定义方案，请先添加。", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = store.orderedNames(saved);
        String[] rows = new String[names.length];
        for (int i = 0; i < names.length; i++)
            rows[i] = names[i] + "  " + saved.get(names[i]).describe();
        new CareDialog(activity).setTitle("覆盖哪个方案？").setItems(rows, (d, index) -> {
            String name = names[index];
            CareProfile old = saved.get(name);
            new CareDialog(activity).setTitle("覆盖「" + name + "」？")
                    .setMessage("原方案  " + old.describe() + "\n新方案  " + profile.describe()
                            + "\n\n只更新本机方案，当前 ACC 阈值不变。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("覆盖", (dlg, which) -> {
                        store.overwrite(name, profile);
                        Toast.makeText(activity, "已覆盖「" + name + "」", Toast.LENGTH_SHORT).show();
                        if (menu != null) menu.dismiss();
                        showMenu(activity, current, writable, apply, store);
                    }).show();
        }).setNegativeButton("关闭", null).show();
    }

    private static void openSort(Activity activity, ProfileStore store,
                                 AccState current, boolean writable, Apply apply,
                                 AlertDialog menu) {
        TreeMap<String, CareProfile> saved = store.all();
        List<String> order = new ArrayList<>();
        Collections.addAll(order, store.orderedNames(saved));
        ThemePack theme = UiKit.theme(activity);
        int dp = Math.round(16 * activity.getResources().getDisplayMetrics().density);
        LinearLayout rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            rows.removeAllViews();
            for (int i = 0; i < order.size(); i++) {
                final int index = i;
                String name = order.get(index);
                CareProfile profile = saved.get(name);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp, dp / 2, dp / 2, dp / 2);
                row.setBackground(theme.shape(activity, theme.surface, true));
                TextView label = new TextView(activity);
                label.setText((index + 1) + ". " + name + "\n" + (profile == null ? "" : profile.describe()));
                label.setTextSize(15);
                label.setTextColor(theme.ink);
                label.setLineSpacing(dp(activity, 2), 1f);
                row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                Button up = actionButton(activity, theme, "↑", false);
                up.setContentDescription("上移 " + name);
                up.setEnabled(index > 0);
                up.setOnClickListener(v -> {
                    Collections.swap(order, index, index - 1);
                    store.writeOrder(order);
                    render[0].run();
                });
                LinearLayout.LayoutParams iconSize = new LinearLayout.LayoutParams(dp * 3, dp * 3);
                iconSize.leftMargin = dp(activity, 4);
                row.addView(up, iconSize);
                Button down = actionButton(activity, theme, "↓", false);
                down.setContentDescription("下移 " + name);
                down.setEnabled(index + 1 < order.size());
                down.setOnClickListener(v -> {
                    Collections.swap(order, index, index + 1);
                    store.writeOrder(order);
                    render[0].run();
                });
                LinearLayout.LayoutParams downSize = new LinearLayout.LayoutParams(dp * 3, dp * 3);
                downSize.leftMargin = dp(activity, 4);
                row.addView(down, downSize);
                rows.addView(row, bottomMargin(activity, 8));
            }
        };
        render[0].run();
        AlertDialog sort = new CareDialog(activity).setTitle("调整自定义方案顺序")
                .setMessage("使用 ↑ / ↓ 调整；返回后保存当前顺序。")
                .setBody(rows).setNegativeButton("完成", null).create();
        sort.setOnDismissListener(d -> {
            if (menu != null) menu.dismiss();
            showMenu(activity, current, writable, apply, store);
        });
        sort.show();
    }

    private static boolean matches(AccState current, CareProfile profile) {
        return current != null && current.lower == profile.lower && current.upper == profile.upper
                && current.resumeTemp == profile.resume && current.maxTemp == profile.pause;
    }

    private static LinearLayout profileCard(Activity activity, ThemePack theme, String name,
                                            CareProfile profile, String tag, boolean custom,
                                            boolean current) {
        int dp = dp(activity, 16);
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp, dp(activity, 12), dp, dp(activity, 12));
        GradientDrawable background = rounded(activity, current ? theme.soft : theme.surface, 16,
                current ? theme.accent : theme.rule);
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22888888), background, null));
        card.setClickable(true);
        card.setFocusable(true);

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(activity, name, 16, theme.ink, true);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(badge(activity, theme, tag, false), badgeParams(activity));
        if (current) top.addView(badge(activity, theme, "当前", true), badgeParams(activity));
        card.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView description = text(activity, profile.describe(), 14, theme.muted, false);
        description.setPadding(0, dp(activity, 5), 0, 0);
        card.addView(description, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setContentDescription(name + "，" + profile.describe()
                + (current ? "，当前方案" : "") + (custom ? "，长按删除" : "，内置方案"));
        return card;
    }

    private static LinearLayout detailCard(Activity activity, ThemePack theme) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 12));
        card.setBackground(rounded(activity, theme.page, 16, theme.rule));
        return card;
    }

    private static LinearLayout detailRow(Activity activity, ThemePack theme, String label, String value) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(activity, 5), 0, dp(activity, 5));
        row.addView(text(activity, label, 14, theme.muted, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(text(activity, value, 14, theme.ink, true));
        return row;
    }

    private static TextView badge(Activity activity, ThemePack theme, String label, boolean primary) {
        TextView badge = text(activity, label, 11, primary ? UiKit.contrast(theme.accent) : theme.accent, true);
        badge.setPadding(dp(activity, 7), dp(activity, 3), dp(activity, 7), dp(activity, 3));
        badge.setBackground(rounded(activity, primary ? theme.accent : theme.soft, 8, 0));
        return badge;
    }

    private static LinearLayout.LayoutParams badgeParams(Activity activity) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(activity, 4);
        return params;
    }

    private static TextView sectionLabel(Activity activity, ThemePack theme, String label) {
        return UiKit.sectionLabel(activity, theme, label);
    }

    private static Button actionButton(Activity activity, ThemePack theme, String label, boolean primary) {
        return UiKit.actionButton(activity, theme, label, primary);
    }

    private static TextView text(Activity activity, String value, int size, int color, boolean medium) {
        return UiKit.text(activity, value, size, color, medium);
    }

    private static GradientDrawable rounded(Activity activity, int fill, int radiusDp, int strokeColor) {
        return UiKit.rounded(activity, fill, radiusDp, strokeColor);
    }

    private static LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    private static LinearLayout.LayoutParams weightedWithMargin(int marginPx) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        params.leftMargin = marginPx;
        return params;
    }

    private static LinearLayout.LayoutParams bottomMargin(Activity activity, int bottomDp) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(activity, bottomDp);
        return params;
    }

    private static int dp(Activity activity, int value) {
        return UiKit.dp(activity, value);
    }

    private static boolean isBuiltIn(String name) {
        for (String builtIn : BUILT_INS) if (builtIn.equals(name)) return true;
        return false;
    }

    private CareProfiles() {}
}
