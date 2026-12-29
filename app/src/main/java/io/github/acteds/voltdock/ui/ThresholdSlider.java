package io.github.acteds.voltdock.ui;

import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.SeekBar;

/** Expose the same physical range and units on platforms with and without SeekBar.setMin. */
public final class ThresholdSlider extends SeekBar {
    private final int minimum;
    private final String label;
    private final String unit;

    public ThresholdSlider(Context context, int minimum, int maximum, String label, String unit) {
        super(context);
        this.minimum = minimum;
        this.label = label;
        this.unit = unit;
        if (Build.VERSION.SDK_INT >= 26) setMin(0);
        setUpperBound(maximum);
        setContentDescription(label);
    }

    public int value() { return getProgress() + minimum; }
    public void setValue(int value) { setProgress(value - minimum); }
    public void setUpperBound(int maximum) { setMax(maximum - minimum); }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        String reading = value() + unit;
        if (Build.VERSION.SDK_INT >= 30) info.setStateDescription(reading);
        else info.setContentDescription(label + "，" + reading);
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, minimum, getMax() + minimum, value()));
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        if (Build.VERSION.SDK_INT >= 24 && args != null
                && action == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()
                && args.containsKey(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)) {
            Bundle adjusted = new Bundle(args);
            adjusted.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,
                    args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE) - minimum);
            return super.performAccessibilityAction(action, adjusted);
        }
        return super.performAccessibilityAction(action, args);
    }
}
