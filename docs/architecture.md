# 架构说明

## 应用结构

泊电 ACC 版的应用入口为 `io.github.acteds.voltdock.MainActivity`。Java 代码按职责分包：

| 包 | 职责 |
| --- | --- |
| `io.github.acteds.voltdock` | Activity、主页视图、历史、闹钟和系统集成 |
| `.acc` | ACC 命令执行、状态解析、控制操作、插件身份与安装 |
| `.profile` | 电量与温控方案模型、存储、排序和方案界面 |
| `.force` | 强制补电组件和本地草稿持久化 |
| `.ui` | 通用对话框、滑块和界面辅助组件 |

共享的根叶界面组件位于 `io.github.rootleaf.ui`；后台采样、历史分析和桌面组件沿用历史兼容包名。

## 控制链路

```text
MainActivity
  -> AccBackend
  -> AccShell
  -> su -c ...
  -> ACC / rootward-hold 插件
  -> 充电驱动 sysfs
  -> AccState 回读
  -> BatteryView / 仪表盘
```

- `AccShell` 只负责执行 root 命令、超时、输出上限和错误归一化。
- `AccBackend` 只负责 ACC 控制操作。
- `AccState` 解析 ACC 和插件快照，不包含控制操作。
- `PluginIdentity` 固定插件版本、允许的历史摘要和归属标识。
- `PluginInstaller` 负责插件校验、迁移、安装、重启确认和失败回滚。
- `StrictHold` 负责巡航、预约、出行和强制补电命令构造。

## 插件优先级

在严格巡航启用且插件已载入时，临时授权优先级为：

1. 低温与温度安全保护
2. 强制补电
3. 出行目标 / 系统闹钟授权
4. 普通预约与单次继续充电
5. 日常区间与跨插拔阶段

强制补电次数消耗后，需要等待电量回落到设置的强制下限，才会开始下一轮。

## 持久化

| 数据 | 位置 |
| --- | --- |
| 强制补电草稿 | App SharedPreferences `force_charge_config` |
| 方案内容与顺序 | App SharedPreferences `care_profiles`、`__order__` |
| 充电历史与容量记录 | App 私有数据库 `history.sqlite` |
| ACC 插件与运行阶段 | `/data/adb/vr25/acc-data/` 及 `/data/adb/vr25/acc-data/plugins/` |

ACC 插件目录和状态文件名继续使用 `rootward-*`，即使应用显示名称已改为“泊电”，这样不会破坏已有 ACC 配置和历史阶段。

## 停止与恢复

- 切换停充方式会先验证目标节点，再重启 ACC 并回读。
- 从 `input_suspend` 切回其他模式时，会先显式把输入挂起状态写回 0。
- 安装插件校验失败、ACC 重启失败或回读不一致时，会恢复旧插件或旧充电开关。
- 界面上显示的“已应用”只表示命令已写入并回读成功，不替代电池端电流和温度的实物确认。
