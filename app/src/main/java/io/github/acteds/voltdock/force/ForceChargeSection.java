package io.github.acteds.voltdock.force;

import io.github.acteds.voltdock.ui.UiKit;

import io.github.acteds.voltdock.ui.ThresholdSlider;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import io.github.rootleaf.ui.ThemePack;

/** Self-contained force-charge card, draft persistence and slider constraints. */
public final class ForceChargeSection {
    public interface Actions {
        void apply(int count, int lower, int upper);
        void cancel();
    }

    public final LinearLayout view;
    private final Activity activity;
    private final Actions actions;
    private final ThemePack theme;
    private final ForceTaskStore store;
    private final ThresholdSlider countBar, lowerBar, upperBar;
    private final TextView countValue, lowerValue, upperValue, state, error;
    private final Button apply, cancel;
    private boolean dirty, initialized;

    public ForceChargeSection(Activity activity, Actions actions) {
        this.activity = activity;
        this.actions = actions;
        theme = UiKit.theme(activity);
        store = new ForceTaskStore(activity);
        ForceTaskStore.Config saved = store.load();

        view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        view.setPadding(pad, pad, pad, pad);
        view.setBackground(UiKit.rounded(activity, theme.surface, theme.radius, theme.rule));
        view.addView(UiKit.sectionLabel(activity, theme, "临时补电"));
        gap(5);
        view.addView(UiKit.text(activity, "强制补电", 21, theme.ink, true));
        gap(5);
        state = UiKit.text(activity, "优先于其他临时授权；每一轮到达上限后等待电量回落。", 14, theme.muted, false);
        view.addView(state);
        gap(10);

        countValue = valueLine("补电次数", "1 次");
        countBar = slider(1, 99, "强制补电次数", " 次");
        gap(6);
        lowerValue = valueLine("补电下限", "75%");
        lowerBar = slider(0, 99, "补电下限", "%");
        gap(6);
        upperValue = valueLine("补电上限", "100%");
        upperBar = slider(1, 100, "补电上限", "%");
        countBar.setValue(saved.count);
        lowerBar.setValue(saved.lower);
        upperBar.setValue(saved.upper);
        initialized = saved.saved;
        countBar.setOnSeekBarChangeListener(listener(null));
        lowerBar.setOnSeekBarChangeListener(listener(upperBar));
        upperBar.setOnSeekBarChangeListener(listener(lowerBar));
        labels();

        error = UiKit.text(activity, "", 13, theme.accent, true);
        view.addView(error);
        gap(10);
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        apply = UiKit.actionButton(activity, theme, "应用并开始", true);
        apply.setOnClickListener(v -> submit());
        buttons.addView(apply, weighted());
        cancel = UiKit.actionButton(activity, theme, "取消强制补电", false);
        cancel.setOnClickListener(v -> {
            dirty = false;
            save();
            actions.cancel();
        });
        LinearLayout.LayoutParams cancelSize = weighted();
        cancelSize.leftMargin = dp(8);
        buttons.addView(cancel, cancelSize);
        view.addView(buttons);
    }

    public void setState(boolean active, int count, int lower, int target, boolean reached,
                  boolean available, String status, int dailyLower, boolean working) {
        if (active && countBar.value() == count && lowerBar.value() == lower && upperBar.value() == target)
            dirty = false;
        if (!dirty) {
            if (active) {
                countBar.setValue(count);
                lowerBar.setValue(lower);
                upperBar.setValue(target);
                initialized = true;
            } else if (!initialized) {
                countBar.setValue(1);
                lowerBar.setValue(dailyLower);
                upperBar.setValue(100);
                initialized = true;
            }
            labels();
            if (active) save();
        }
        apply.setText(active ? "更新强制补电" : "应用并开始");
        apply.setEnabled(!working && (active || available));
        apply.setAlpha(apply.isEnabled() ? 1f : 0.45f);
        cancel.setEnabled(!working && active);
        cancel.setAlpha(cancel.isEnabled() ? 1f : 0.45f);
        cancel.setVisibility(active ? LinearLayout.VISIBLE : LinearLayout.GONE);
        if (active) {
            state.setText("剩余 " + count + " 次 · " + lower + "–" + target + "%。"
                    + (reached ? "本轮目标已达到，等待电量回落到 " + lower + "% 后开始下一次。"
                    : "最高优先级，覆盖出行目标、预约和本次继续充电；沿用 ACC 温控。"));
        } else {
            state.setText(status);
        }
    }

    private TextView valueLine(String title, String initial) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(UiKit.text(activity, title, 15, theme.ink, true), weighted());
        TextView value = UiKit.text(activity, initial, 17, theme.accent, true);
        row.addView(value);
        view.addView(row);
        return value;
    }

    private ThresholdSlider slider(int min, int max, String label, String unit) {
        ThresholdSlider bar = new ThresholdSlider(activity, min, max, label, unit);
        bar.setPadding(dp(10), 0, dp(10), 0);
        bar.setProgressTintList(ColorStateList.valueOf(theme.accent));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(theme.rule));
        bar.setThumbTintList(ColorStateList.valueOf(theme.accent));
        view.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        return bar;
    }

    private SeekBar.OnSeekBarChangeListener listener(ThresholdSlider linked) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { save(); }
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                ThresholdSlider current = (ThresholdSlider) bar;
                if (linked == upperBar) {
                    if (current.value() >= linked.value())
                        current.setValue(Math.max(0, linked.value() - 1));
                } else if (linked == lowerBar) {
                    if (current.value() <= linked.value())
                        current.setValue(Math.min(100, linked.value() + 1));
                }
                dirty = true;
                error.setText("");
                labels();
            }
        };
    }

    private void labels() {
        countValue.setText(countBar.value() + " 次");
        lowerValue.setText(lowerBar.value() + "%");
        upperValue.setText(upperBar.value() + "%");
    }

    private void save() {
        store.save(countBar.value(), lowerBar.value(), upperBar.value());
    }

    private void submit() {
        int count = countBar.value(), lower = lowerBar.value(), upper = upperBar.value();
        if (lower >= upper) {
            error.setText("补电下限必须低于补电上限。");
            return;
        }
        error.setText("");
        save();
        actions.apply(count, lower, upper);
    }

    private void gap(int value) {
        view.addView(new android.view.View(activity), new LinearLayout.LayoutParams(1, dp(value)));
    }

    private static LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    private int dp(int value) {
        return UiKit.dp(activity, value);
    }
}
