# Android 兼容性

## 系统范围

- 泊电 ACC 版最低 Android 6.0（API 23），目标 API 37。
- 通过 `su` 调用 ACC；仅有 root 权限但没有可用充电节点时，无法停止充电。

## 确认是否真正生效

建议同时检查：

- 当前使用的充电开关及写入值；
- 电池电流方向与大小；
- `usb/online`、`input_suspend` 状态；
- Android 电池状态；
- 温度是否达到保护阈值。

“已应用”只代表配置写入并回读成功。不同内核可能仍报告 `Charging`，需要结合实际电流判断。

## 权限与后台

- ACC 版：需要 root 授权。ACC 守护进程负责持续执行充电规则。
- 后台养护采样与系统闹钟跟随：需要泊电常驻后台，并建议允许自启动、关闭省电限制。

## 验证命令

```bash
adb shell dumpsys battery
adb shell su -c 'acc -D'
adb shell su -c 'cat /sys/class/power_supply/battery/current_now'
adb shell su -c 'acc -sp ^charging_switch='
```
