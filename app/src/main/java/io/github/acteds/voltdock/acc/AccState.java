package io.github.acteds.voltdock.acc;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

public final class AccState {
    public final int lower, upper, resumeTemp, maxTemp;
    /** Configured option, not proof that ACC is currently enforcing a hold. */
    public final Boolean forceOff;
    /** Persisted opt-in (null when unavailable). The PID handshake is reported separately. */
    public final Boolean cableHold;
    public final boolean holding, holdLoaded, coldHeld;
    public final String freezer;
    public final long processedAt;
    /** Persisted permission to top up to the previously approved upper threshold once. */
    public final boolean manualResume;
    public final long scheduledAt;
    /** A persisted, still time-valid trip authorization. holdLoaded reports daemon ownership separately. */
    public final int tripTarget;
    public final long tripUntil;
    public final int forceCount, forceLower, forceTarget;
    public final boolean forceReached;
    public final String chargeMode;
    public final boolean resumeOverridesCapacity;
    public final String version, daemon, settings, details;
    /** Hardware readings taken at snapshotMillis, independent of Android's battery broadcasts. */
    public final Integer usbOnline, cycleCount, driverLevel, driverTempTenths;
    public final int fullUah, designUah;
    public final String driverStatus;
    public final long snapshotMillis;
    final Map<String, String> fields;

    public AccState(String output) throws IOException {
        int versionMark = output.indexOf("__VERSION__\n");
        int daemonMark = output.indexOf("__DAEMON__\n", versionMark + 1);
        int settingsMark = output.indexOf("__SETTINGS__\n", daemonMark + 1);
        if (versionMark < 0 || daemonMark <= versionMark || settingsMark <= daemonMark) {
            throw new IOException("无法识别 ACC 的响应，请确认模块版本。");
        }
        version = output.substring(versionMark + "__VERSION__\n".length(), daemonMark).trim();
        String code = output.substring(daemonMark + "__DAEMON__\n".length(), settingsMark).trim();
        daemon = code.equals("0") ? "运行中" : code.equals("9") ? "已停止" : "未知";
        fields = new LinkedHashMap<>();
        StringBuilder report = new StringBuilder();
        for (String line : output.substring(settingsMark + "__SETTINGS__\n".length()).split("\n")) {
            int equals = line.indexOf('=');
            if (equals < 1) continue;
            String key = line.substring(0, equals).trim();
            String value = line.substring(equals + 1).trim();
            if (fields.containsKey(key) && key.startsWith("@driver/")) {
                // A conflicting optional sensor cannot invalidate the ACC configuration.
                fields.put(key, "");
                continue;
            }
            if (fields.put(key, value) != null) throw new IOException("ACC 返回了重复字段 " + key);
            if (!key.startsWith("@")) report.append(key).append('=').append(value).append('\n');
        }
        coldHeld = "true".equals(fields.get("@cold_held"));
        freezer=fields.get("@freezer");
        String lastTick=fields.get("@tick");
        processedAt=lastTick!=null && lastTick.matches("[1-9][0-9]{9}") ? Long.parseLong(lastTick)*1000 : 0;
        snapshotMillis = System.currentTimeMillis();
        fullUah = gaugeCharge("@gauge/charge_full");
        designUah = gaugeCharge("@gauge/charge_full_design");
        String online = fields.get("@usb/online");
        usbOnline = "1".equals(online) || "0".equals(online) ? Integer.valueOf(online) : null;
        driverLevel = reading("@driver/battCapacity", 0, 100);
        driverTempTenths = reading("@driver/temp", -600, 1500);
        String raw = fields.get("@driver/battStatus");
        switch (raw == null ? "" : raw) {
            case "Charging": driverStatus = "充电中"; break;
            case "Discharging": driverStatus = "放电中"; break;
            case "Not charging": driverStatus = "未充电"; break;
            case "Full": driverStatus = "已满"; break;
            case "Idle": driverStatus = "Idle（空闲）"; break;
            default: driverStatus = null;
        }
        Integer batteryCount = optionalCount("@battery/cycle_count");
        Integer bmsCount = optionalCount("@bms/cycle_count");
        // Some kernels expose a permanent zero or two disagreeing counters. Bin arrays
        // (cycle_counts) use a separate convention and never stand in for full cycles.
        if (batteryCount != null && bmsCount != null) {
            cycleCount = batteryCount.equals(bmsCount) ? batteryCount : null;
        } else {
            Integer only = batteryCount != null ? batteryCount : bmsCount;
            cycleCount = only != null && only > 0 ? only : null;
        }
        lower = number("resume_capacity");
        upper = number("pause_capacity");
        maxTemp = number("max_temp");
        resumeTemp = number("resume_temp");
        resumeOverridesCapacity = fields.get("resume_temp").endsWith("r");
        String configured = fields.get("force_off");
        forceOff = "true".equals(configured) ? Boolean.TRUE
                : "false".equals(configured) ? Boolean.FALSE : null;
        String holdSetting = fields.get("@hold_setting");
        cableHold = "true".equals(holdSetting) ? Boolean.TRUE
                : StrictHold.VERSION.equals(version) && "false".equals(holdSetting) ? Boolean.FALSE : null;
        manualResume = Boolean.TRUE.equals(cableHold) && "true".equals(fields.get("@manual_resume"));
        String at = fields.get("@scheduled_at");
        scheduledAt = Boolean.TRUE.equals(cableHold) && at != null && at.matches("[0-9]{10}")
                ? Long.parseLong(at) : 0;
        Integer goal = reading("@trip_target", upper, 100);
        String until = fields.get("@trip_until");
        boolean trip = StrictHold.VERSION.equals(version) && Boolean.TRUE.equals(cableHold)
                && !resumeOverridesCapacity && Integer.valueOf(lower).equals(reading("@trip_lo", 0, 100))
                && Integer.valueOf(upper).equals(reading("@trip_hi", 0, 100)) && goal != null && goal > 0
                && until != null && until.matches("[1-9][0-9]{9}");
        tripTarget = trip ? goal : 0;
        tripUntil = trip ? Long.parseLong(until) : 0;
        Integer pendingForce = reading("@force_count", 0, 99);
        Integer forceFloor = reading("@force_lower", 0, 99);
        Integer forceGoal = reading("@force_target", 1, 100);
        if (pendingForce == null || pendingForce == 0 || forceFloor == null || forceGoal == null
                || forceFloor >= forceGoal) {
            forceCount = 0;
            forceLower = 0;
            forceTarget = 0;
            forceReached = false;
        } else {
            forceCount = pendingForce;
            forceLower = forceFloor;
            forceTarget = forceGoal;
            forceReached = "true".equals(fields.get("@force_reached"));
        }
        String switching = fields.get("charging_switch");
        if (switching != null && switching.endsWith(" --"))
            switching = switching.substring(0, switching.length() - 3);
        if ("battery/constant_charge_current_max 3300000 0".equals(switching)) chargeMode = "off";
        else if ("battery/constant_charge_current_max 3300000 10000".equals(switching)) chargeMode = "idle";
        else if ("battery/input_suspend 0 1".equals(switching)) chargeMode = "cut";
        else chargeMode = "unsupported";
        holding = !manualResume && Boolean.TRUE.equals(cableHold) && "true".equals(fields.get("@hold_phase"));
        holdLoaded = StrictHold.VERSION.equals(version) && "运行中".equals(daemon)
                && "true".equals(fields.get("@hold_loaded"));
        settings = report.toString().trim();
        details = "ACC " + version + " · 守护进程" + daemon;
    }

    private String quantity(String key, String unit) {
        String value = fields.get(key);
        if (value == null) return "未上报";
        if (value.isEmpty()) return "未设置";
        return value.matches("[0-9]{1,8}") ? value + unit : "格式未知";
    }

    private String choice(String key) {
        String value = fields.get(key);
        if (value == null) return "未上报";
        if ("false".equals(value)) return "关闭";
        if ("true".equals(value)) return "开启";
        return value.isEmpty() ? "未设置" : "格式未知";
    }

    private String configured(String key, String present, String empty) {
        String value = fields.get(key);
        return value == null ? "未上报" : value.isEmpty() ? empty : present;
    }

    public static String capacityUnit(int value) {
        // ACC v2023.10.16 compares values up to 3000 with the reported percentage.
        if (value > 3000) return " mV";
        return value > 100 ? "%（超出电量范围）" : "%";
    }

    public String capacityRange() {
        String loUnit = capacityUnit(lower), hiUnit = capacityUnit(upper);
        return lower + (loUnit.equals(hiUnit) ? "" : loUnit) + "–" + upper + hiUnit;
    }

    public String advancedReport() {
        Integer threshold = reading("cooldown_capacity", 0, 99999);
        String idle = fields.get("prioritize_batt_idle_mode");
        String idlePreference = "no".equals(idle) ? "优先非空闲开关" : choice("prioritize_batt_idle_mode");
        return "来源为 ACC 配置（acc -sp）。实际供电状态与电池端电流可在仪表盘对照。"
                + "\n\n充电限制\n电流上限  " + quantity("max_charging_current", " mA")
                + "\n电压上限  " + quantity("max_charging_voltage", " mV")
                + "\n\n分段冷却\n起始电量或电压  " + quantity("cooldown_capacity", threshold == null ? "" : capacityUnit(threshold))
                + "\n起始温度  " + quantity("cooldown_temp", " °C")
                + "\n充电段  " + quantity("cooldown_charge", " 秒")
                + "\n冷却段  " + quantity("cooldown_pause", " 秒")
                + "\n冷却时限流  " + quantity("cooldown_current", " mA")
                + "\n自定义冷却  " + configured("cooldown_custom", "已配置，优先于常规冷却", "未设置")
                + "\n周期冷却需要成对的充电和冷却时长。冷却限流也可单独配置。"
                + "\n\n空闲与供电\n自动选择开关时优先空闲模式  " + idlePreference
                + "\n超过上限时允许空闲  " + choice("allow_idle_above_pcap")
                + "\n按电流辅助判断空闲  " + choice("batt_status_workaround")
                + "\n空闲电流阈值（绝对值）  " + quantity("idle_threshold", " mA")
                + "\n充电开关  " + configured("charging_switch", "已配置", "自动探测")
                + "\n实际旁路能力取决于机型和当前驱动。";
    }

    private Integer optionalCount(String key) {
        String value = fields.get(key);
        return value != null && value.matches("[0-9]{1,6}") ? Integer.valueOf(value) : null;
    }

    private int gaugeCharge(String key) {
        String value = fields.get(key);
        return value != null && value.matches("[0-9]{1,9}") ? Integer.parseInt(value) : -1;
    }

    private Integer reading(String key, int min, int max) {
        String raw = fields.get(key);
        if (raw == null || !raw.matches("-?[0-9]{1,5}")) return null;
        int value = Integer.parseInt(raw);
        return value >= min && value <= max ? value : null;
    }

    int number(String key) throws IOException {
        String value = fields.get(key);
        if ("resume_temp".equals(key) && value != null && value.endsWith("r")) {
            value = value.substring(0, value.length() - 1);
        }
        if (value != null && value.matches("[0-9]{1,5}")) return Integer.parseInt(value);
        throw new IOException("ACC 未返回可识别的 " + key + "。");
    }
}
