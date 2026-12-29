package io.github.acteds.voltdock.acc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Validates and installs the pinned ACC plugin with rollback. */
final class PluginInstaller {
    static final String INSTALL =
        "fail() { echo \"$1\"; exit 83; }\numask 077\n"
        + "secure_parent \"$base\" || fail 'ACC 数据目录不可用或权限异常。'\n"
        + "if has \"$dir\"; then private_dir || fail '同名控制目录归属未知。'; fi\n";
    private static final String ENABLE =
        "secure_parent \"$plugins\" || fail 'ACC 插件目录不可用或权限异常。'\n"
        + "command -v sha256sum >/dev/null || fail '缺少 SHA-256 工具。请按 ACC 要求安装 BusyBox 并启动守护进程。'\n"
        + "if has \"$plugin\" && ! valid_plugin && ! legacy_plugin; then fail '同名 ACC 插件无法核对归属。'; fi\n"
        + "[ \"$(\"$acc\" -v | sed '/^$/d')\" = '" + PluginIdentity.VERSION + "' ] && \"$acc\" -D >/dev/null 2>&1"
        + " || fail '需要已运行的 ACC " + PluginIdentity.VERSION + "。'\n"
        + "settings=$(\"$acc\" -sp '^(resume_capacity|pause_capacity|resume_temp)=') || fail '无法读取当前阈值。'\n"
        + "lo=$(echo \"$settings\" | sed -n 's/^resume_capacity=//p'); hi=$(echo \"$settings\" | sed -n 's/^pause_capacity=//p')\n"
        + "rt=$(echo \"$settings\" | sed -n 's/^resume_temp=//p'); case \"$rt\" in ''|*[!0-9]*) fail '恢复温度配置与严格回落不兼容。';; esac\n"
        + "[ \"$lo\" -ge 0 ] && [ \"$hi\" -le 100 ] && [ \"$lo\" -lt \"$hi\" ] || fail '需要有效的百分比充电区间。'\n"
        + "stage=$(mktemp -d \"$base/.rootward-install.XXXXXX\") || fail '无法准备安装目录。'\n"
        + "created_plugin=false; migrated=false; newly_enabled=false; restarted=false\n"
        + "cleanup() { result=$?; trap - EXIT; if [ \"$result\" != 0 ]; then\n"
        + "  if $newly_enabled && private_dir; then rm -f \"$dir/enabled\" \"$dir/holding\" \"$dir/resume-once\" \"$dir\"/plan-*; fi\n"
        + "  if $created_plugin && valid_plugin; then rm -f \"$plugin\"; fi\n"
        + "  if $migrated && valid_plugin && [ -f \"$stage/previous\" ]; then\n"
        + "    mv -f \"$stage/previous\" \"$plugin\" && \"$acc\" -D restart </dev/null >/dev/null 2>&1 || :; fi\n"
        + "  if $restarted && ! \"$acc\" -D >/dev/null 2>&1; then \"$acc\" -D start </dev/null >/dev/null 2>&1; fi\n"
        + "fi; rm -rf \"$stage\"; exit \"$result\"; }; trap cleanup EXIT\n"
        + "if ! has \"$dir\"; then mkdir -m 700 \"$stage/state\" && chown 0:0 \"$stage/state\" && echo '" + PluginIdentity.OWNER + "' > \"$stage/state/owner\""
        // Android 8.1's system mv supports -n but not -T. Source removal
        // still proves the rename happened rather than entering an old dir.
        + " && mv -n \"$stage/state\" \"$dir\" && [ ! -e \"$stage/state\" ] || fail '无法创建泊电控制目录。'; fi\n"
        + "private_dir || fail '泊电控制目录校验失败。'\n"
        + "for item in enabled holding resume-once force loaded-pid loaded-v2-pid loaded-v3-pid loaded-v4-pid loaded-v5-pid loaded-v6-pid loaded-v7-pid; do if has \"$dir/$item\" && ! reg \"$dir/$item\"; then fail '状态文件归属异常。'; fi; done\n"
        + "if ! valid_plugin; then\n"
        + "  printf %s \"$body\" > \"$stage/plugin\" && chmod 600 \"$stage/plugin\" || fail '准备插件失败。'\n"
        + "  [ \"$(sha256sum \"$stage/plugin\" | cut -d' ' -f1)\" = '" + PluginIdentity.DIGEST + "' ] && /system/bin/sh -n \"$stage/plugin\" || fail '插件校验失败。'\n"
        + "  if legacy_plugin; then\n"
        + "    set -- \"$dir\"/trip.*; trip_plugin || ! has \"$1\" || fail '旧版插件的控制目录存在未知的出行记录。'\n"

        + "    cp -p \"$plugin\" \"$stage/previous\" && cmp -s \"$stage/previous\" \"$plugin\" && legacy_plugin && mv -f \"$stage/plugin\" \"$plugin\" || fail '升级旧版插件失败。'\n"
        + "    migrated=true\n"
        + "  elif ! has \"$plugin\"; then\n"
        + "    ln \"$stage/plugin\" \"$plugin\" || fail '安装插件失败。'; created_plugin=true\n"
        + "  else fail '同名插件内容已更改。'; fi\n"
        + "fi\n"
        + "valid_plugin || fail '泊电插件校验失败。'\n"
        + "if ! reg \"$dir/enabled\"; then\n"
        + "  node=$(sed -n 's/^battCapacity=//p' /dev/.vr25/acc/.batt-interface.sh); soc=\n"
        + "  case \"$node\" in ''|/*|*..*|*[!a-zA-Z0-9_./-]*) ;; *) soc=$(cat \"/sys/class/power_supply/$node\" 2>/dev/null);; esac\n"
        + "  case \"$soc\" in ''|*[!0-9]*) fail '无法获取 ACC 电量。';; esac\n"
        + "  [ \"$soc\" -le 100 ] || fail 'ACC 电量无效。'\n"
        + "  newly_enabled=true\n"
        + "  if [ \"$soc\" -ge \"$hi\" ] || { $seed && [ \"$soc\" -gt \"$lo\" ]; }; then"
        + " touch \"$dir/holding\" || fail '初始化保持状态失败。'; else rm -f \"$dir/holding\" || fail '清除旧状态失败。'; fi\n"
        + "  touch \"$dir/enabled\" || fail '无法启用保持。'; fi\n"
        + "if $migrated || ! loaded; then prepare_daemon_start || fail '无法为 ACC 准备独立运行环境。'; restarted=true; \"$acc\" -D restart </dev/null >/dev/null 2>&1 || fail 'ACC 重启失败。'\n"
        + "  tries=0; until loaded && \"$acc\" -D >/dev/null 2>&1; do tries=$((tries + 1));"
        + " [ \"$tries\" -lt 18 ] || fail 'ACC 未确认载入插件。'; sleep 1; done; fi\n"
        + "trap - EXIT; rm -rf \"$stage\"\n";

    static String command(boolean enable, String body, boolean seed) throws Exception {
        return command(enable, body, seed, "");
    }

    static String command(boolean enable, String body, boolean seed, String precondition) throws Exception {
        if (!enable) return StrictHold.ENV + INSTALL + StrictHold.CLEAR_TRIP
                + "if has \"$dir\"; then clear_trip && rm -f \"$dir/enabled\" \"$dir/holding\" \"$dir/resume-once\" \"$dir/force\" \"$dir\"/plan-* || fail '停用保持失败。'; fi\n";
        if (body == null || body.length() > 36000) throw new IOException("泊电插件内容异常。");
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        StringBuilder digest = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) {
            digest.append(Character.forDigit((b & 0xff) >>> 4, 16)).append(Character.forDigit(b & 15, 16));
        }
        if (!PluginIdentity.DIGEST.contentEquals(digest)) throw new IOException("泊电插件内容校验失败。");
        return StrictHold.ENV + StrictHold.RUNTIME + INSTALL + precondition
                + "body='" + body.replace("'", "'\\''") + "'\nseed=" + seed + "\n" + ENABLE;
    }

    private PluginInstaller() {}
}
