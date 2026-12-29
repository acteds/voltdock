package io.github.acteds.voltdock.acc;

import io.github.acteds.voltdock.profile.CareProfile;

import java.io.IOException;

/** Synchronous operations for the background worker. Only ACC writes its own settings. */
public final class AccBackend {
    // Request the necessary fields. ACC configs may also contain the owner's shell scripts.
    private static final String SELECT = "^(resume_capacity|pause_capacity|shutdown_capacity|"
            + "max_temp|resume_temp|shutdown_temp|cooldown_temp|cooldown_capacity|"
            + "cooldown_charge|cooldown_pause|cooldown_current|prioritize_batt_idle_mode|"
            + "allow_idle_above_pcap|idle_threshold|batt_status_workaround|cooldown_custom|force_off|charging_switch|max_charging_current|max_charging_voltage)=";
    private static final String SNAPSHOT =
            "printf '\\n__VERSION__\\n'\n"
            + "\"$acc\" -v || exit $?\n"
            + "\"$acc\" -D >/dev/null 2>&1; daemon_code=$?\n"
            + "printf '\\n__DAEMON__\\n%s\\n__SETTINGS__\\n' \"$daemon_code\"\n"
            + "\"$acc\" -sp '" + SELECT + "' || exit $?\n"
            + StrictHold.SNAPSHOT
            + "cd /sys/class/power_supply || exit 0\n"
            + "gauge=battery; gauge_seen=0\n"
            + "iface=/dev/.vr25/acc/.batt-interface.sh\n"
            + "if [ -r \"$iface\" ]; then while IFS='=' read -r key node; do\n"
            + "  case \"$node\" in */*) ;; *) continue;; esac\n"
            + "  case \"$key:${node#*/}\" in battCapacity:capacity|battStatus:status|temp:temp|temp:batt_temp) ;; *) continue;; esac\n"
            + "  case \"${node%%/*}\" in ''|.|..|*[!a-zA-Z0-9_.:-]*) continue;; esac\n"
            + "  if [ \"$key\" = battCapacity ]; then\n"
            + "    if [ \"$gauge_seen\" = 0 ]; then gauge=${node%%/*}; gauge_seen=1;\n"
            + "    elif [ \"$gauge\" != \"${node%%/*}\" ]; then gauge=''; fi\n"
            + "  fi\n"
            + "  if [ -r \"$node\" ] && IFS= read -r value < \"$node\"; then printf '\\n@driver/%s=%s\\n' \"$key\" \"$value\"; fi\n"
            + "done < \"$iface\"; fi\n"
            + "if [ -n \"$gauge\" ]; then case \"$(cat \"$gauge/type\" 2>/dev/null)\" in Battery|BMS)\n"
            + "  if [ \"$(cat \"$gauge/scope\" 2>/dev/null)\" != Device ] && [ \"$(cat \"$gauge/present\" 2>/dev/null)\" != 0 ]; then\n"
            + "    for key in charge_full charge_full_design; do\n"
            + "      if [ -r \"$gauge/$key\" ] && IFS= read -r value < \"$gauge/$key\"; then printf '\\n@gauge/%s=%s\\n' \"$key\" \"$value\"; fi\n"
            + "    done\n"
            + "  fi;; esac; fi\n"
            + "for node in usb/online battery/cycle_count bms/cycle_count; do\n"
            + "  if [ -r \"$node\" ]; then printf '\\n@%s=%s\\n' \"$node\" "
            + "\"$(cat \"$node\" 2>/dev/null)\"; fi\n"
            + "done\n";
    private AccBackend() {}

    public static synchronized AccState read() throws Exception {
        return snapshot("");
    }

    public static synchronized AccState startDaemon() throws Exception {
        AccState saved = snapshot(StrictHold.ENV + StrictHold.RUNTIME + writeDeadline()
                + "\"$acc\" -D >/dev/null 2>&1; rc=$?\n"
                + "case $rc in 0) ;; 9) prepare_daemon_start || exit 83; \"$acc\" -D start </dev/null >/dev/null 2>&1; rc=$?\n"
                + "  case $rc in 0|8) ;; *) echo 'ACC 启动失败'; exit $rc;; esac\n"
                + "  for attempt in 1 2 3 4 5; do \"$acc\" -D >/dev/null 2>&1 && break; sleep 1; done;;\n"
                + "  *) echo '无法确认 ACC 的运行状态'; exit $rc;; esac\n");
        if (!"运行中".equals(saved.daemon)) throw new IOException("已请求启动，尚未读到运行中的 ACC。");
        return saved;
    }

    public static synchronized AccState stopDaemon() throws Exception {
        AccState saved = snapshot(StrictHold.ENV + StrictHold.RUNTIME + writeDeadline()
                + "\"$acc\" -D >/dev/null 2>&1; rc=$?\n"
                + "case $rc in 0) \"$acc\" -D stop </dev/null >/dev/null 2>&1; rc=$?\n"
                + "  [ \"$rc\" = 0 ] || { echo 'ACC 停止失败'; exit $rc; }\n"
                + "  for attempt in 1 2 3 4 5; do \"$acc\" -D >/dev/null 2>&1; [ \"$?\" = 9 ] && break; sleep 1; done;;\n"
                + "  9) ;; *) echo '无法确认 ACC 的运行状态'; exit $rc;; esac\n");
        if (!"已停止".equals(saved.daemon)) throw new IOException("已请求停止，尚未确认 ACC 已停止。");
        return saved;
    }

    public static synchronized AccState apply(int lower, int upper) throws Exception {
        CareProfile.validateCapacity(lower, upper);
        AccState current = read();
        checkCapacity(current, lower);
        AccState saved = write("resume_capacity=" + lower + " pause_capacity=" + upper);
        if (saved.lower != lower || saved.upper != upper) throw mismatch();
        return saved;
    }

    private static void checkCapacity(AccState current, int lower) throws IOException {
        if (current.upper > 100 || current.lower > 100) {
            throw new IOException("现有电量阈值超出 0–100%，请先在 ACC 确认单位和区间。");
        }
        int shutdown = current.number("shutdown_capacity");
        if (shutdown <= 3000 && lower <= shutdown) {
            throw new IOException("恢复电量须高于 ACC 的关机阈值 " + shutdown + "%。");
        }
    }

    public static synchronized AccState applyTemperature(int resume, int pause) throws Exception {
        CareProfile.validateTemperature(resume, pause);
        AccState current = read();
        checkTemperature(current, pause);
        String value = resume + (current.resumeOverridesCapacity ? "r" : "");
        AccState saved = write("resume_temp=" + value + " max_temp=" + pause);
        if (!value.equals(saved.fields.get("resume_temp")) || saved.maxTemp != pause) throw mismatch();
        return saved;
    }

    private static void checkTemperature(AccState current, int pause) throws IOException {
        int shutdown = current.number("shutdown_temp");
        if (shutdown > 0 && pause >= shutdown) {
            throw new IOException("暂停温度须低于 ACC 的关机温度 " + shutdown + "°C。");
        }
    }

    public static synchronized AccState applyProfile(CareProfile profile) throws Exception {
        profile.validate();
        AccState current = read();
        checkCapacity(current, profile.lower);
        checkTemperature(current, profile.pause);
        String temperature = profile.resume + (current.resumeOverridesCapacity ? "r" : "");
        AccState saved = write("resume_capacity=" + profile.lower + " pause_capacity=" + profile.upper
                + " resume_temp=" + temperature + " max_temp=" + profile.pause);
        if (saved.lower != profile.lower || saved.upper != profile.upper || saved.maxTemp != profile.pause
                || !temperature.equals(saved.fields.get("resume_temp"))) throw mismatch();
        return saved;
    }

    public static synchronized AccState setCableHold(boolean enabled, String pluginBody, boolean seedHold) throws Exception {
        AccState current = read();
        if (current.cableHold == null) throw new IOException("当前 ACC 版本或插件路径不支持跨插拔保持。");
        if (enabled) {
            if (!StrictHold.VERSION.equals(current.version) || !"运行中".equals(current.daemon)) {
                throw new IOException("请先运行受支持版本的 ACC 守护进程。");
            }
            if (current.lower >= current.upper || current.upper > 100 || current.resumeOverridesCapacity) {
                throw new IOException("跨插拔保持需要有效的百分比区间，且恢复温度不能覆盖电量下限。");
            }
        }
        AccState saved = snapshot(writeDeadline() + StrictHold.command(enabled, pluginBody, seedHold));
        if (!Boolean.valueOf(enabled).equals(saved.cableHold) || (enabled && !saved.holdLoaded)) throw mismatch();
        return saved;
    }

    public static synchronized AccState setManualResume(boolean enabled, String pluginBody) throws Exception {
        AccState current = read();
        if (enabled) {
            if (!Boolean.TRUE.equals(current.cableHold) || !current.holdLoaded) {
                throw new IOException("请先开启严格巡航，并确认 ACC 守护进程已载入插件。");
            }
            if (current.manualResume) return current;
            if (!current.holding || current.resumeOverridesCapacity) {
                throw new IOException("当前未在严格回落阶段，或恢复温度配置覆盖了电量下限。");
            }
        } else if (!current.manualResume) {
            return current;
        }
        AccState saved = snapshot(writeDeadline() + StrictHold.manualCommand(enabled, pluginBody));
        if (saved.manualResume != enabled) throw mismatch();
        return saved;
    }

    public static synchronized AccState schedule(long seconds, String pluginBody) throws Exception {
        AccState saved = snapshot(writeDeadline() + StrictHold.scheduleCommand(seconds, pluginBody));
        if (saved.scheduledAt != seconds) throw mismatch();
        return saved;
    }

    public static synchronized AccState trip(int target, int minutes, String pluginBody) throws Exception {
        AccState saved = snapshot(writeDeadline() + StrictHold.tripCommand(target, minutes, pluginBody));
        if (saved.tripTarget != target || (target != 0 && (!saved.holdLoaded || saved.tripUntil == 0)))
            throw mismatch();
        return saved;
    }

    public static synchronized AccState force(int count, int lower, int target, String pluginBody) throws Exception {
        AccState saved = snapshot(writeDeadline() + StrictHold.forceCommand(count, lower, target, pluginBody));
        if (saved.forceCount != count || (count > 0
                && (saved.forceLower != lower || saved.forceTarget != target))) throw mismatch();
        return saved;
    }

    public static synchronized AccState setChargeMode(int mode, String toolsScript) throws Exception {
        String expected = mode == 0 ? "停充 0mA" : mode == 1 ? "空闲保持" : "断开输入";
        String wanted = mode == 0 ? "off" : mode == 1 ? "idle" : mode == 2 ? "cut" : "";
        if (wanted.isEmpty()) throw new IOException("停充方式不支持。");
        String result = tools(toolsScript, "charge-mode", mode, 0);
        if (!result.contains("已切换为" + expected) && !result.contains("当前已是" + expected))
            throw new IOException(result.isEmpty() ? "停充方式未确认。" : result);
        AccState saved = read();
        if (!wanted.equals(saved.chargeMode)) throw mismatch();
        return saved;
    }

    private static AccState write(String fields) throws Exception {
        return snapshot(writeDeadline() + "\"$acc\" -D >/dev/null 2>&1 || { echo 'ACC 未运行，无法应用本次设置。'; exit 83; }\n"
                + "\"$acc\" -s " + fields + " || exit $?\n");
    }

    private static String writeDeadline() {
        // Root managers can keep a permission prompt open after the UI times out.
        long expires = System.currentTimeMillis() / 1000 + 40;
        return "if [ \"$(date +%s)\" -ge " + expires
                + " ]; then echo '本次写入已过期，请刷新重试'; exit 82; fi\n";
    }

    private static IOException mismatch() {
        return new IOException("ACC 接收了命令，但回读值与请求不一致。请刷新查看实际值。");
    }

    private static AccState snapshot(String write) throws Exception {
        String output = AccShell.run(AccShell.PROBE + write + SNAPSHOT);
        return new AccState(output.replace("\r", ""));
    }

    public static synchronized String tools(String script, String action, long low, long high) throws Exception {
        if (!action.matches("status|recover|cycle-start|cycle-read|cycle-stop|slow|undo|charge-mode|cold|alarm|alarm-clear"))
            throw new IOException("未知操作。");
        return AccShell.run(AccShell.PROBE + StrictHold.ENV + StrictHold.RUNTIME + script
                + "\ndo_tool " + action + " " + low + " " + high + "\n");
    }
}
