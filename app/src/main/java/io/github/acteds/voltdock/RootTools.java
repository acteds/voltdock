package io.github.acteds.voltdock;

import io.github.acteds.voltdock.ui.UiKit;

import io.github.acteds.voltdock.ui.CareDialog;

import io.github.acteds.voltdock.acc.AccState;

import io.github.acteds.voltdock.acc.AccBackend;

import android.app.AlertDialog;
import android.os.Build;
import android.widget.*;
import io.local.rootward.analysis.CycleReport;
import io.local.rootward.analysis.WakeStats;
import io.local.rootward.shizuku.AnalysisTools;
import io.local.rootward.shizuku.RootSampling;
import java.text.DateFormat;
import java.util.Date;

final class RootTools {
  interface Done {
    void show(String text);
  }

  interface Job {
    String run() throws Exception;
  }

  static void work(MainActivity a, Job job, Done done) {
    MainActivity.ACC_WORK.execute(
        () -> {
          try {
            String value = job.run();
            a.runOnUiThread(
                () -> {
                  if (!a.isDestroyed() && !a.isFinishing()) done.show(value);
                });
          } catch (Exception e) {
            String why = e.getMessage() == null ? "未确认结果，请刷新。" : e.getMessage();
            a.runOnUiThread(
                () -> {
                  if (!a.isDestroyed() && !a.isFinishing()) message(a, "操作未确认", why);
                });
          }
        });
  }

  static void call(MainActivity a, String action, int lo, int hi, Done done) {
    work(a, () -> AccBackend.tools(a.raw(R.raw.rootward_tools), action, lo, hi), done);
  }

  static String field(String s, String name) {
    for (String l : s.split("\n"))
      if (l.startsWith(name + "=")) return l.substring(name.length() + 1);
    return "";
  }

  static void message(MainActivity a, String title, String body) {
    new AlertDialog.Builder(a)
        .setTitle(title)
        .setMessage(body)
        .setPositiveButton("关闭", null)
        .show();
  }

  static void confirm(MainActivity a, String title, String body, Runnable yes) {
    new AlertDialog.Builder(a)
        .setTitle(title)
        .setMessage(body)
        .setPositiveButton("确认", (d, w) -> yes.run())
        .setNegativeButton("取消", null)
        .show();
  }

  static void show(MainActivity a) {
    boolean record = RootSampling.recording(a);
    String recordTitle = record ? "停止后台养护采样" : "开启后台养护采样";
    String recordDescription = record
        ? "后台常驻中；停止后保留最近记录和容量摘要。"
        : "每分钟采样并保留记录；需要泊电允许自启动并常驻后台。";
    UiKit.showMenu(
        a,
        "巡航检查与养护工具",
        "检查运行状态、验证巡航、配置自动化与查看养护分析。",
        new UiKit.Item("巡航与验证", "巡航运行检查与恢复", "查看插件、系统冻结状态与最近处理时间",
            () -> call(a, "status", 0, 0, r -> runtime(a, r))),
        new UiKit.Item(null, "验证本轮跨插拔巡航", "记录电量、拔插、驱动状态和电流，验证保持逻辑",
            () -> call(a, "status", 0, 0, r -> cycle(a, r))),
        new UiKit.Item("养护与自动化", recordTitle, recordDescription,
            () -> confirm(
                a,
                recordTitle,
                record
                    ? "已保存的容量档案和配件记录可以继续查看。"
                    : "约每分钟读取本机电池和 ACC 状态，保留近 30 天样本及每月容量摘要。\n\n"
                        + "提醒：开启后泊电需要在后台常驻。请允许自启动并把省电策略设为「无限制」；"
                        + "系统停止泊电后，这轮采样会中断。",
                () -> {
                  RootSampling.record(a, !record);
                  if (!record) notifications(a);
                })),
        new UiKit.Item(null, "低温暂停与回温恢复", "设置低温暂停线和回温线，回温后沿用原巡航阶段",
            () -> call(a, "status", 0, 0, r -> cold(a, r))),
        new UiKit.Item(null, "跟随系统闹钟补电", "按下一次系统闹钟提前准备电量；需要泊电常驻后台",
            () -> call(a, "status", 0, 0, r -> alarm(a, r))),
        new UiKit.Item("分析与工具", "慢充限流与恢复", "按驱动可读回的恒流节点设置慢充档位",
            () -> call(a, "status", 0, 0, r -> slow(a, r))),
        new UiKit.Item(null, "容量、待机、配件与部件能耗", "查看容量月报、夜间待机诊断和配件对比",
            () -> analysis(a)));
  }

  static void analysis(MainActivity a) {
    AnalysisTools.show(
        a,
        cb ->
            MainActivity.ACC_WORK.execute(
                () -> {
                  String result = "";
                  Process run = null;
                  try {
                    run =
                        new ProcessBuilder(
                                "su",
                                "-c",
                                "/system/bin/dumpsys -t 6 batterystats -c --charged")
                            .redirectErrorStream(true)
                            .start();
                    result =
                        WakeStats.read(
                            run.getInputStream(), android.os.Process.myUid());
                    if (run.waitFor() != 0) result = "";
                  } catch (Exception ignored) {
                  } finally {
                    if (run != null) run.destroy();
                  }
                  String value = result;
                  a.runOnUiThread(
                      () -> {
                        if (!a.isDestroyed()) cb.accept(value);
                      });
                }));
  }

  static void notifications(MainActivity a) {
    if (Build.VERSION.SDK_INT >= 33
        && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED)
      a.requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 53);
  }

  static String time(long t) {
    return DateFormat.getDateTimeInstance().format(new Date(t));
  }

  static void runtime(MainActivity a, String r) {
    String freeze = field(r, "freezer"),
        plugin = field(r, "plugin"),
        tick = field(r, "tick"),
        when = "尚无本进程的处理记录";
    try {
      when = time(Long.parseLong(tick) * 1000);
    } catch (NumberFormatException ignored) {
    }
    AlertDialog.Builder b =
        new AlertDialog.Builder(a)
            .setTitle("巡航运行检查")
            .setMessage(
                "插件　"
                    + (plugin.equals("current")
                        ? "当前版本已载入"
                        : plugin.equals("previous") ? "已安装旧版本" : "待核对")
                    + "\n系统冻结状态　"
                    + (freeze.equals("frozen")
                        ? "已确认冻结"
                        : freeze.equals("active") ? "当前未冻结" : "系统未提供确定读数")
                    + "\n最近处理电池状态　"
                    + when
                    + "\n检查点约两分钟更新。休眠和等待插线会延长间隔。")
            .setPositiveButton("刷新", (d, w) -> call(a, "status", 0, 0, v -> runtime(a, v)))
            .setNegativeButton("关闭", null);
    if (freeze.equals("frozen") && field(r, "hierarchy").equals("v1"))
      b.setNeutralButton(
          "恢复 ACC",
          (d, w) ->
              confirm(
                  a,
                  "恢复已冻结的 ACC",
                  "将已核对身份的 ACC 进程及其睡眠子进程移出冻结组，随后读回运行状态。",
                  () -> call(a, "recover", 0, 0, v -> runtime(a, v))));
    else if (!plugin.equals("current")) b.setNeutralButton("载入新版插件", (d, w) -> upgrade(a));
    b.show();
  }

  static void upgrade(MainActivity a) {
    confirm(
        a,
        "更新巡航插件",
        "已开启巡航时会沿用本轮阶段，并按需重启一次 ACC。",
        () ->
            work(
                a,
                () -> {
                  AccState s = AccBackend.read();
                  if (!Boolean.TRUE.equals(s.cableHold))
                    throw new java.io.IOException("请先在充电控制开启跨插拔巡航。");
                  AccBackend.setCableHold(true, a.readHoldPlugin(), false);
                  return AccBackend.tools(a.raw(R.raw.rootward_tools), "status", 0, 0);
                },
                r -> {
                  a.refresh();
                  runtime(a, r);
                }));
  }

  static void cycle(MainActivity a, String r) {
    if (!field(r, "recording").equals("true")) {
      if (!field(r, "plugin").equals("current")) {
        runtime(a, r);
        return;
      }
      confirm(
          a,
          "验证本轮跨插拔巡航",
          "ACC 将在后台记录电量、USB 连接、驱动状态和带符号净电流。按平常方式使用，随时可回来查看。",
          () -> call(a, "cycle-start", 0, 0, v -> message(a, "巡航验证", "已开始记录。")));
    } else
      call(
          a,
          "cycle-read",
          0,
          0,
          v ->
              new AlertDialog.Builder(a)
                  .setTitle("本轮巡航实测")
                  .setMessage(CycleReport.describe(v, "USB "))
                  .setPositiveButton("关闭", null)
                  .setNeutralButton(
                      "结束并清除此轮",
                      (d, w) ->
                          confirm(
                              a,
                              "清除此轮观测",
                              "此操作会清除本轮验证样本。日常充电策略继续运行。",
                              () ->
                                  call(
                                      a,
                                      "cycle-stop",
                                      0,
                                      0,
                                      result -> message(a, "巡航验证", "本轮记录已清除。"))))
                  .show());
  }

  static void slow(MainActivity a, String r) {
    String base = field(r, "rate"), driver = field(r, "driver_ua"), saved = field(r, "saved_rate");
    String detail =
        "ACC 配置　"
            + (base.equals("default") ? "设备默认" : base + " mA")
            + "\n驱动恒流设定　"
            + (driver.isEmpty() ? "未提供" : driver + " µA")
            + "\n电池实际净电流与温度可在仪表盘查看。档位需要设备实际接受且读回一致。";
    if (!field(r, "current_sensor").equals("true"))
      detail += "\n本机没有可单独读回的恒流节点，慢充档位不会提供；这与停充功能无关。";
    AlertDialog.Builder b =
        new AlertDialog.Builder(a)
            .setTitle("慢充限流")
            .setMessage(detail)
            .setNegativeButton("关闭", null);
    if (!saved.isEmpty())
      b.setPositiveButton("恢复原限流", (d, w) -> call(a, "undo", 0, 0, v -> message(a, "慢充限流", v)));
    else if (field(r, "current_sensor").equals("true"))
      b.setPositiveButton(
          "选择档位",
          (d, w) ->
              new AlertDialog.Builder(a)
                  .setTitle("电池恒流上限")
                  .setItems(
                      new String[] {"500 mA", "750 mA", "1000 mA"},
                      (x, i) -> {
                        int ma = new int[] {500, 750, 1000}[i];
                        confirm(
                            a,
                            "应用 " + ma + " mA",
                            "将保存原档位，提交给 ACC 并读取驱动恒流设定。",
                            () -> call(a, "slow", ma, 0, v -> message(a, "慢充限流", v)));
                      })
                  .setNegativeButton("取消", null)
                  .show());
    b.show();
  }

  static EditText number(MainActivity a, LinearLayout l, String label, int value) {
    return UiKit.numberField(a, l, label, value);
  }

  private static ScrollView form(MainActivity a, LinearLayout content) {
    ScrollView scroll = new ScrollView(a);
    scroll.addView(content);
    return scroll;
  }

  static void cold(MainActivity a, String r) {
    if (!field(r, "plugin").equals("current")) {
      runtime(a, r);
      return;
    }
    String cfg = field(r, "cold");
    String[] pair = cfg.matches("[0-9]{1,2} [0-9]{1,2}") ? cfg.split(" ") : new String[] {"5", "8"};
    LinearLayout l = new LinearLayout(a);
    l.setPadding(32, 12, 32, 0);
    l.setOrientation(1);
    EditText lo = number(a, l, "电池低温暂停线（°C）", Integer.parseInt(pair[0]));
    EditText hi = number(a, l, "回温恢复线（°C）", Integer.parseInt(pair[1]));
    AlertDialog b =
        new AlertDialog.Builder(a)
            .setTitle("低温保护 · " + (cfg.isEmpty() ? "关闭" : "开启"))
            .setView(form(a, l))
            .setPositiveButton("启用并保存", null)
            .setNegativeButton("取消", null)
            .setNeutralButton(
                "关闭保护", (d, w) -> call(a, "cold", 0, 0, v -> message(a, "低温保护", "已关闭自定义低温线。")))
            .show();
    b.getButton(-1)
        .setOnClickListener(
            v -> {
              try {
                int low = Integer.parseInt(lo.getText().toString()),
                    warm = Integer.parseInt(hi.getText().toString());
                if (low < 0 || warm <= low || warm > 25) throw new NumberFormatException();
                b.dismiss();
                call(
                    a,
                    "cold",
                    low,
                    warm,
                    x ->
                        message(
                            a, "低温保护", "已保存 " + low + "°C 暂停、" + warm + "°C 回温。回温后继续按原巡航阶段判定。"));
              } catch (NumberFormatException e) {
                hi.setError("请满足 0 ≤ 暂停线 < 回温线 ≤ 25");
              }
            });
  }

  static void alarm(MainActivity a, String r) {
    boolean enabled = RootAlarm.enabled(a);
    if (!enabled && !field(r, "plugin").equals("current")) {
      runtime(a, r);
      return;
    }
    long next = RootAlarm.next(a);
    android.content.SharedPreferences p = RootAlarm.prefs(a);
    LinearLayout l = new LinearLayout(a);
    l.setPadding(32, 12, 32, 0);
    l.setOrientation(1);
    TextView info = new TextView(a);
    info.setText(
        (next == 0 ? "系统未登记闹钟" : time(next))
            + "\n"
            + p.getString("status", "")
            + "\n\n提醒：此项需要泊电在后台常驻。请允许自启动并把省电策略设为「无限制」；"
            + "否则闹钟临近时可能无法更新补电授权。");
    l.addView(info);
    EditText lead = number(a, l, "闹钟前允许补电的分钟数（10–360）", p.getInt("lead", 60));
    EditText goal = number(a, l, "出发电量目标（%）", p.getInt("target", 75));
    AlertDialog b =
        new AlertDialog.Builder(a)
            .setTitle("跟随系统闹钟 · " + (enabled ? "已开启（需保持常驻）" : "开启（需常驻后台）"))
            .setView(form(a, l))
            .setPositiveButton("确认跟随", null)
            .setNegativeButton("取消", null)
            .setNeutralButton(
                "停用",
                (d, w) -> {
                  p.edit().putBoolean("enabled", false).apply();
                  RootSampling.update(a);
                  work(
                      a,
                      () -> {
                        RootAlarm.sync(a);
                        return "已停止跟随。";
                      },
                      v -> message(a, "闹钟补电", v));
                })
            .show();
    b.getButton(-1)
        .setOnClickListener(
            v -> {
              try {
                int m = Integer.parseInt(lead.getText().toString()),
                    soc = Integer.parseInt(goal.getText().toString());
                if (m < 10 || m > 360 || soc < 1 || soc > 100) throw new NumberFormatException();
                work(
                    a,
                    () -> {
                      AccState s = AccBackend.read();
                      if (soc < s.upper || !Boolean.TRUE.equals(s.cableHold) || !s.holdLoaded)
                        throw new java.io.IOException("目标须达到常规上限，且巡航须已运行。");
                      return "";
                    },
                    x -> {
                      if (!b.isShowing()) return;
                      b.dismiss();
                      p.edit()
                          .putInt("lead", m)
                          .putInt("target", soc)
                          .putBoolean("enabled", true)
                          .apply();
                      RootSampling.update(a);
                      notifications(a);
                    });
              } catch (NumberFormatException e) {
                goal.setError("请核对目标与提前分钟数");
              }
            });
  }

  private RootTools() {}
}
