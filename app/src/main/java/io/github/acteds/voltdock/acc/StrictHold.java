package io.github.acteds.voltdock.acc;

import io.github.acteds.voltdock.profile.CareProfile;

import java.io.IOException;

/** Installs only the reviewed, bundled plugin on the matching ACC daemon. */
public final class StrictHold {
    public static final String VERSION = PluginIdentity.VERSION;
    public static final String DIGEST = PluginIdentity.DIGEST;
    static final String INSTALL = PluginInstaller.INSTALL;
    public static final String ENV =
            "base=/data/adb/vr25/acc-data\ndir=$base/rootward-hold\nplugins=$base/plugins\n"
            + "plugin=$plugins/rootward-hold.sh\nlock=/dev/.vr25/acc/acc.lock\n"
            + "has() { [ -e \"$1\" ] || [ -L \"$1\" ]; }\n"
            + "reg() { [ ! -L \"$1\" ] && [ -f \"$1\" ] && [ \"$(stat -c %u \"$1\")\" = 0 ]; }\n"
            + "secure_parent() { [ ! -L \"$1\" ] && [ -d \"$1\" ] || return 1\n"
            + "  case \"$(stat -c %u:%a \"$1\")\" in 0:700|0:750|0:755) return 0;; *) return 1;; esac; }\n"
            // ACC installs its BusyBox applets for the daemon. Its child shell cannot export
            // that PATH back to this independently launched root command on older Android.
            + "applets=/dev/.vr25/busybox\n"
            + "if secure_parent /dev/.vr25 && secure_parent \"$applets\""
            + " && [ -x \"$applets/sha256sum\" ] && [ -x \"$applets/mv\" ]; then\n"
            + "  case $PATH in \"$applets\"|\"$applets\":*) ;; *) PATH=$applets:$PATH; export PATH;; esac\nfi\n"
            + "private_dir() { [ ! -L \"$dir\" ] && [ -d \"$dir\" ] && [ \"$(stat -c %u:%g:%a \"$dir\")\" = 0:0:700 ]"
            + " && reg \"$dir/owner\" && [ \"$(cat \"$dir/owner\")\" = '" + PluginIdentity.OWNER + "' ]; }\n"
            + "matches_plugin() { reg \"$plugin\" && [ \"$(stat -c %a \"$plugin\")\" = 600 ]"
            + " && [ \"$(sha256sum \"$plugin\" | cut -d' ' -f1)\" = \"$1\" ]; }\n"
            + "valid_plugin() { matches_plugin '" + DIGEST + "'; }\n"
            + "v23_plugin() { matches_plugin '" + PluginIdentity.V23_DIGEST + "'; }\n"
            + "v22_plugin() { matches_plugin '" + PluginIdentity.V22_DIGEST + "'; }\n"
            + "v21_plugin() { matches_plugin '" + PluginIdentity.V21_DIGEST + "'; }\n"
            + "trip_plugin() { valid_plugin || v23_plugin || v22_plugin || v21_plugin || v20_plugin; }\n"
            + "v20_plugin() { matches_plugin '" + PluginIdentity.V20_DIGEST + "'; }\n"
            + "v19_plugin() { matches_plugin '" + PluginIdentity.V19_DIGEST + "'; }\n"
            + "v14_plugin() { matches_plugin '" + PluginIdentity.V14_DIGEST + "'; }\n"
            + "legacy_plugin() { v23_plugin || v22_plugin || v21_plugin || v20_plugin || v19_plugin || v14_plugin || matches_plugin '" + PluginIdentity.LEGACY_DIGEST + "'; }\n"
            + "loaded() { local stamp=\"$dir/${1:-loaded-v7-pid}\"; reg \"$stamp\" && [ \"$(stat -c %a \"$stamp\")\" = 600 ] || return 1\n"
            + "  reg \"$lock\" && read -r daemon_pid < \"$lock\" || return 1\n"
            + "  case \"$daemon_pid\" in ''|0|*[!0-9]*) return 1;; esac\n"
            + "  [ \"$(cat \"$stamp\")\" = \"$daemon_pid\" ] && kill -0 \"$daemon_pid\" 2>/dev/null"
            + " && tr '\\000' '\\n' < /proc/\"$daemon_pid\"/cmdline | grep -Fxq /data/adb/vr25/acc/accd.sh; }\n"
            + "tick_plugin_loaded() { { valid_plugin && loaded; } || { v23_plugin && loaded; } || { v22_plugin && loaded loaded-v6-pid; } || { v21_plugin && loaded loaded-v5-pid; }; }\n"
            + "known_plugin_loaded() { tick_plugin_loaded || { v20_plugin && loaded loaded-v4-pid; }"
            + " || { v19_plugin && loaded loaded-v3-pid; } || { v14_plugin && loaded loaded-v2-pid; }"
            + " || { matches_plugin '" + PluginIdentity.LEGACY_DIGEST + "' && loaded loaded-pid; }; }\n";

    public static final String RUNTIME =
            "pid_ok() {\n"
            + "  reg \"$lock\" && IFS= read -r pid < \"$lock\" || return 1\n"
            + "  case \"$pid\" in ''|*[!0-9]*) return 1;; esac\n"
            + "  [ \"$pid\" -gt 1 ] &&\n"
            + "    [ \"$(awk '/^Uid:/{print $2}' /proc/\"$pid\"/status)\" = 0 ] &&\n"
            + "    tr '\\000' '\\n' < /proc/\"$pid\"/cmdline | grep -Fxq /data/adb/vr25/acc/accd.sh\n"
            + "}\n"
            + "frozen_group() {\n"
            + "  local group\n"
            + "  freezer=unknown; hierarchy=\n"
            + "  pid_ok || return 0\n"
            + "  group=$(sed -n 's/^[0-9]*:freezer://p' /proc/\"$pid\"/cgroup)\n"
            + "  case \"$group\" in *..*|*[!a-zA-Z0-9/_.:-]*|'') ;; /*)\n"
            + "    if [ \"$group\" = / ]; then freezer=active; return 0; fi\n"
            + "    case \"$(cat \"/dev/freezer$group/freezer.state\" 2>/dev/null)\" in\n"
            + "      FROZEN) freezer=frozen; hierarchy=v1; return 0;; THAWED) freezer=active; return 0;; esac;;\n"
            + "  esac\n"
            + "  group=$(sed -n 's/^0:://p' /proc/\"$pid\"/cgroup)\n"
            + "  case \"$group\" in *..*|*[!a-zA-Z0-9/_.:-]*|'') return 0;; /*)\n"
            + "    case \"$(sed -n 's/^frozen //p' \"/sys/fs/cgroup$group/cgroup.events\" 2>/dev/null)\" in\n"
            + "      1) freezer=frozen; hierarchy=v2;; 0) freezer=active;; esac;;\n"
            + "  esac\n"
            + "}\n"
            + "# Only move this root subprocess out of a v1 freezer before spawning ACC.\n"
            + "prepare_daemon_start() {\n"
            + "  if [ -w /dev/freezer/cgroup.procs ] && grep -Eq '^[0-9]+:freezer:/[^ ]+' /proc/$$/cgroup; then\n"
            + "    echo \"$$\" > /dev/freezer/cgroup.procs || return 1\n"
            + "  fi\n"
            + "}\n";

    // Avoid printing phase/health into the raw ACC settings portion of the response.
    public static final String SNAPSHOT = ENV + RUNTIME
            + "hold_setting=unsupported; hold_phase=false; hold_loaded=false; manual_resume=false; scheduled_at=0; trip_target=0; trip_until=0; trip_lo=; trip_hi=; force_count=0; force_lower=0; force_target=0; force_reached=false\n"
            + "if private_dir; then\n"
            + "  if reg \"$dir/enabled\"; then hold_setting=true; reg \"$dir/holding\" && hold_phase=true\n"
            + "  elif ! has \"$dir/enabled\" && { valid_plugin || legacy_plugin || ! has \"$plugin\"; }; then hold_setting=false; fi\n"
            + "  if $hold_phase && { trip_plugin || v19_plugin || v14_plugin; } && reg \"$dir/resume-once\"; then manual_resume=true; fi\n"
            + "  if { trip_plugin || v19_plugin; } && reg \"$dir/enabled\"; then for plan in \"$dir\"/plan-*; do reg \"$plan\" || continue; tail=${plan##*/plan-}; scheduled_at=${tail%%-*}; break; done; fi\n"
            + "if trip_plugin && reg \"$dir/enabled\"; then\n"
            + "    . \"$plugin\"\n"
            + "    set -- \"$dir\"/trip.*\n"
            + "    if [ \"$#\" = 1 ] && rootward_trip_record \"$1\" && rootward_trip_clock_ok \"$1\" read; then\n"
            + "      trip_target=$rw_goal; trip_until=$rw_until; trip_lo=$rw_lo; trip_hi=$rw_hi\n"
            + "    fi\n"
            + "  fi\n"
            + "  if [ \"$daemon_code\" = 0 ] && known_plugin_loaded; then hold_loaded=true; fi\n"
            + "  if reg \"$dir/force\" && [ \"$(stat -c %a \"$dir/force\")\" = 600 ]; then\n"
            + "    IFS=' ' read -r fc fl ft fr extra < \"$dir/force\" || fc=; valid=true\n"
            + "    case \"$fc\" in [1-9]|[1-9][0-9]) ;; *) valid=false;; esac\n"
            + "    case \"$fl\" in 0|[1-9]|[1-9][0-9]) ;; *) valid=false;; esac\n"
            + "    case \"$ft\" in [1-9]|[1-9][0-9]|100) ;; *) valid=false;; esac\n"
            + "    [ \"$fl\" -lt \"$ft\" ] 2>/dev/null || valid=false\n"
            + "    case \"$fr\" in 0) ;; 1) force_reached=true;; *) valid=false;; esac\n"
            + "    [ -z \"$extra\" ] || valid=false\n"
            + "    if $valid; then force_count=$fc; force_lower=$fl; force_target=$ft; fi\n"
            + "  fi\n"
            + "elif secure_parent \"$base\" && secure_parent \"$plugins\" && ! has \"$dir\" && ! has \"$plugin\"; then hold_setting=false; fi\n"
            + "frozen_group; echo @freezer=$freezer\n"
            + "if private_dir && reg \"$dir/cold-held\" && reg \"$dir/cold\"; then echo @cold_held=true; fi\n"
            + "if private_dir && tick_plugin_loaded && reg \"$dir/tick\"; then read -r p up at soc < \"$dir/tick\" && [ \"$p\" = \"$daemon_pid\" ] && echo @tick=$at; fi\n"
            + "printf '\\n@hold_setting=%s\\n@hold_phase=%s\\n@hold_loaded=%s\\n@manual_resume=%s\\n' \"$hold_setting\" \"$hold_phase\" \"$hold_loaded\" \"$manual_resume\"\nprintf '@scheduled_at=%s\\n' \"$scheduled_at\"\n"
            + "printf '@trip_target=%s\\n@trip_until=%s\\n@trip_lo=%s\\n@trip_hi=%s\\n' \"$trip_target\" \"$trip_until\" \"$trip_lo\" \"$trip_hi\"\n"
            + "printf '@force_count=%s\\n@force_lower=%s\\n@force_target=%s\\n@force_reached=%s\\n' \"$force_count\" \"$force_lower\" \"$force_target\" \"$force_reached\"\n";

    // Load only the locally verified version which owns this record format.
    static final String CLEAR_TRIP =
            "clear_trip() { set -- \"$dir\"/trip.*; ! has \"$1\" && return 0; "
            + "trip_plugin && . \"$plugin\" && rootward_trip_clear \"$@\"; }\n";

    public static String command(boolean enable, String body, boolean seed) throws Exception {
        return command(enable, body, seed, "");
    }

    public static String command(boolean enable, String body, boolean seed, String precondition) throws Exception {
        return PluginInstaller.command(enable, body, seed, precondition);
    }
    private static final String STRICT_ENABLED =
            "private_dir && reg \"$dir/enabled\" || fail '请先启用严格巡航。'\n";
    private static final String WAITING = STRICT_ENABLED
            + "reg \"$dir/holding\" || fail '请先等待进入回落阶段。'\n";
    // A daemon inside ACC's wait_plug may not have removed an expired grant yet.
    private static final String NO_TRIP =
            "set -- \"$dir\"/trip.*\n"
            + "if has \"$1\"; then\n"
            + "  [ \"$#\" = 1 ] && trip_plugin && . \"$plugin\" && rootward_trip_record \"$1\" || fail '存在未能核验的出行记录。'\n"
            + "  previous=$1\n"
            + "  if rootward_trip_clock_ok \"$previous\" read; then\n"
            + "    limits=$(\"$acc\" -sp '^(resume_capacity|pause_capacity|resume_temp)=') || fail '无法核对原出行授权。'\n"
            + "    old_lo=$(echo \"$limits\" | sed -n 's/^resume_capacity=//p'); old_hi=$(echo \"$limits\" | sed -n 's/^pause_capacity=//p')\n"
            + "    old_rt=$(echo \"$limits\" | sed -n 's/^resume_temp=//p')\n"
            + "    [ -n \"$old_lo\" ] && [ -n \"$old_hi\" ] && [ -n \"$old_rt\" ] || fail '无法核对原出行授权。'\n"
            + "    if [ \"$old_lo\" = \"$rw_lo\" ] && [ \"$old_hi\" = \"$rw_hi\" ] && rootward_percent \"$old_rt\"; then fail '请先取消已有出行授权。'; fi\n"
            + "  fi\n"
            + "  rootward_trip_clear \"$previous\" || fail '无法清理已失效的出行授权。'\n"
            + "fi\n";

    /** The marker records the approved ceiling; ACC owns every charger transition. */
    public static String manualCommand(boolean enabled, String pluginBody) throws Exception {
        if (!enabled) return ENV + INSTALL
            + "private_dir || fail '未配置严格巡航。'\n"
            + "rm -f \"$dir/resume-once\" || fail '取消单次继续充电失败。'\n";
        return command(true, pluginBody, false, WAITING) + NO_TRIP
            + "private_dir && valid_plugin && loaded && reg \"$dir/enabled\" && reg \"$dir/holding\" || fail '需要正在等待回落的严格巡航。'\n"
            + "node=$(sed -n 's/^battCapacity=//p' /dev/.vr25/acc/.batt-interface.sh)\n"
            + "case \"$node\" in ''|/*|*..*|*[!a-zA-Z0-9_./-]*) fail '无法获取 ACC 电量。';; esac\n"
            + "soc=$(cat \"/sys/class/power_supply/$node\") || fail '无法获取 ACC 电量。'\n"
            + "case \"$soc\" in ''|*[!0-9]*) fail '电量读数无效。';; esac\n"
            + "[ \"$soc\" -gt \"$lo\" ] && [ \"$soc\" -lt \"$hi\" ] || fail '电量须在恢复线和停充上限之间。'\n"
            + "mark=$(mktemp \"$dir/.resume-once.XXXXXX\") || fail '无法准备单次请求。'\n"
            + "trap 'rm -f \"$mark\"' EXIT\n"
            + "printf '%s\\n' \"$hi\" > \"$mark\" && chmod 600 \"$mark\" && mv -f \"$mark\" \"$dir/resume-once\" || fail '保存单次请求失败。'\n"
            + "trap - EXIT; rm -f \"$dir\"/plan-*\n";
    }

    public static String scheduleCommand(long seconds, String pluginBody) throws Exception {
        String clear = "rm -f \"$dir\"/plan-* || fail '取消预约失败。'\n";
        if (seconds == 0) return ENV + INSTALL + "private_dir || fail '未配置巡航。'\n" + clear;
        if (seconds < 1_000_000_000L || seconds > 9_999_999_999L) throw new IOException("预约时间无效。");
        return command(true, pluginBody, false, WAITING) + NO_TRIP
            + "now=$(date +%s); at=" + seconds + "\n"
            + "[ \"$at\" -gt \"$now\" ] && [ \"$((at - now))\" -le 90000 ] || fail '请选择未来一天内的时间。'\n"
            + "reg \"$dir/enabled\" && reg \"$dir/holding\" && ! has \"$dir/resume-once\" || fail '请在等待回落且未手动补电时预约。'\n"
            + "set -- \"$dir\"/plan-*; ! has \"$1\" || fail '请先取消已有预约。'\n"
            + "mktemp \"$dir/plan-$at-$lo-$hi.XXXXXX\" >/dev/null || fail '无法保存预约。'\n";
    }

    /** A separate one-time authorization. ACC owns every physical switch operation. */
    public static String tripCommand(int target, int minutes, String pluginBody) throws Exception {
        if (target == 0 && minutes == 0) return ENV + INSTALL + STRICT_DIRECTORY + CLEAR_TRIP
            + "clear_trip || fail '无法取消出行授权。'\n";
        if (target < 1 || target > 100 || minutes < 10 || minutes > 360)
            throw new IOException("请选择有效的出行电量与 10–360 分钟的时限。");
        String existing = STRICT_ENABLED + NO_TRIP
            + "set -- \"$dir\"/plan-*; ! has \"$1\" && ! has \"$dir/resume-once\" || fail '请先取消普通预约或手动继续充电。'\n"
            + "known_plugin_loaded || fail '请先确认已启用并运行严格巡航。'\n";
        return command(true, pluginBody, false, existing) + NO_TRIP
            + "goal=" + target + "\nseconds=" + minutes * 60 + "\n"
            + "private_dir && valid_plugin && loaded && reg \"$dir/enabled\" || fail '需要由受支持的 ACC 守护进程运行严格巡航。'\n"
            + "set -- \"$dir\"/plan-*; ! has \"$1\" && ! has \"$dir/resume-once\" || fail '请先取消普通预约或手动继续充电。'\n"
            + ". \"$plugin\"\n"
            + "rootward_percent \"$goal\" && rootward_percent \"$lo\" && rootward_percent \"$hi\" && [ \"$goal\" -ge \"$hi\" ] || fail '出行目标须介于常规上限及 100% 之间。'\n"
            + "iface=/dev/.vr25/acc/.batt-interface.sh\n"
            + "node() {\n"
            + "  raw=$(sed -n \"s/^$1=//p\" \"$iface\") || return 1\n"
            + "  case \"$raw\" in */*) ;; *) return 1;; esac\n"
            + "  case \"${raw%%/*}\" in ''|.|..|*[!a-zA-Z0-9_.:-]*) return 1;; esac\n"
            + "  case \"$1:${raw#*/}\" in battCapacity:capacity|battStatus:status|temp:temp|temp:batt_temp) ;; *) return 1;; esac\n"
            + "  printf \"/sys/class/power_supply/%s\" \"$raw\"\n"
            + "}\n"
            + "cap=$(node battCapacity) && sensor=$(node temp) || fail '无法确认真实电量与温度传感器。'\n"
            + "status=$(node battStatus) || status=\n"
            + "IFS= read -r level < \"$cap\" && rootward_percent \"$level\" && [ \"$level\" -lt \"$goal\" ] || fail '当前电量无效或已达到出行目标。'\n"
            + "mt=$(\"$acc\" -sp '^max_temp=' | sed -n 's/^max_temp=//p')\n"
            + "rootward_trip_sensors \"$cap\" \"$sensor\" \"$status\" \"$rt\" \"$mt\" 0 || fail '温控配置、实测温度或电池健康状态不允许启动出行。'\n"
            + "rootward_clock || fail '无法核实系统时钟和启动时间。'\n"
            + "until=$((rw_now+seconds))\n"
            + "staged=$(mktemp -d \"$dir/.trip.XXXXXX\") || fail '无法准备出行授权。'\n"
            + "trap 'rm -rf \"$staged\"' EXIT\n"
            + "printf '%s %s %s %s %s %s\\n' \"$rw_now\" \"$until\" \"$lo\" \"$hi\" \"$goal\" \"$rw_observed_health\" > \"$staged/request\" &&\n"
            + "  printf '%s %s %s %s\\n' \"$rw_boot\" \"$rw_up\" \"$rw_now\" \"$((rw_up+seconds))\" > \"$staged/clock\" &&\n"
            + "  mv -n \"$staged\" \"$dir/trip.${staged##*.}\" && [ ! -e \"$staged\" ] || fail '无法保存出行授权。'\n"
            + "trap - EXIT\n"
            + "record=$dir/trip.${staged##*.}\n"
            + "rootward_trip_record \"$record\" && [ \"$rw_goal\" = \"$goal\" ] && [ \"$rw_until\" = \"$until\" ] && "
            + "rootward_trip_clock_ok \"$record\" read || fail '出行授权回读失败，请刷新查看当前状态。'\n";
    }

    /** Force top-ups outrank every other temporary authorization and spend one count per completed charge. */
    public static String forceCommand(int count, int lower, int target, String pluginBody) throws Exception {
        if (count == 0 && lower == 0 && target == 0)
            return ENV + INSTALL
                    + "if private_dir && has \"$dir/force\"; then rm -f \"$dir/force\" || fail '取消强制补电失败。'; fi\n";
        if (count < 1 || count > 99 || lower < 0 || lower > 99 || target < 1 || target > 100 || lower >= target)
            throw new IOException("请设置 1–99 次、0–99% 下限和更高的补电上限。");
        String existing = STRICT_ENABLED
                + "known_plugin_loaded || fail '请先确认已启用并运行严格巡航。';\n";
        return command(true, pluginBody, false, existing) + CLEAR_TRIP
                + "clear_trip || fail '无法清理原有临时授权。';\n"
                + "rm -f \"$dir\"/plan-* \"$dir/resume-once\" || fail '无法清理原有临时授权。';\n"
                + "pending=$(mktemp \"$dir/.force.XXXXXX\") || fail '无法准备强制补电。';\n"
                + "printf '%s %s %s 0\\n' " + count + " " + lower + " " + target
                + " > \"$pending\" && chmod 600 \"$pending\" && mv -f \"$pending\" \"$dir/force\""
                + " || { rm -f \"$pending\"; fail '无法保存强制补电。'; }\n";
    }

    private static final String STRICT_DIRECTORY = "private_dir || fail '未配置严格巡航。'\n";

    private StrictHold() {}
}
