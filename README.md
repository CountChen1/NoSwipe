# NoSwipe —— 通知左滑不删除，改成切页

HyperOS 4 / MIUI 的通知栏里，把某条通知横向滑走一直是「删除这条通知」。很多人（包括我）手感上还是老 MIUI 那套：**在通知页任意位置横滑 = 在通知页和快捷开关页之间翻页**。

NoSwipe 是一个极小的 Xposed 模块，只干一件事：在通知行上横向拖动时不再调用 `dismiss`，把事件让给通知面板的翻页容器处理。效果就是滑动不删通知，左滑等于切到控制中心页。

## 功能

- 通知行横滑不再删除通知，横滑手势交回给 `NotificationPanelViewController` 的翻页容器
- 默认开启，可通过桌面 `NoSwipe` 图标或「设置 → 应用 → NoSwipe」里的开关关闭
- 也可以直接用 adb 改：

```bash
settings put global doubao_noswipe_left_swipe 1   # 开启（默认）
settings put global doubao_noswipe_left_swipe 0   # 关闭
```

## 实测环境

| 项目 | 值 |
| --- | --- |
| 机型 | Redmi K90 至尊版（warsaw / M332BF） |
| 系统 | HyperOS 4.0.8.0.XHPCNXM，Android 17 |
| 框架 | Magisk Alpha + Vector（LSPosed，模块 API 93） |
| 作用域 | 仅 `com.android.systemui` |

## 安装

### 方式 A：LSPosed / Vector（推荐）

1. 安装 `apk/NoSwipe-1.0.apk`（普通应用安装）。
2. 打开 LSPosed / Vector 管理器 → 模块 → 勾选 `NoSwipe` 启用。
3. 作用域只勾「系统界面」（`com.android.systemui`）。
4. 重启手机（或结束 SystemUI 进程，等它自己起来）。

### 方式 B：Magisk / KernelSU 卡刷

Magisk 应用 → 模块 → 从本地安装 → 选 `module/NoSwipe-1.0.zip` → 重启。

> 卡刷会把包内 APK 以系统应用形式挂载。已经用方式 A 装过的话二选一，不要重复装，否则会出现两个同包名的 APK。

## 编译

`build.ps1` 是我本机用的脚本，里面写死了 JDK / build-tools / android.jar 的路径，用之前先把开头这几行改成你自己的：

```powershell
$root       = '<你的工具链目录>'
$jdk        = "$root\jdk\jdk-17"
$bt         = "$root\bt\android-14"      # 需要 aapt / d8 / apksigner / zipalign
$androidJar = "$root\plat\android-36\android.jar"
$xposedJar  = "$root\api-82.jar"          # LSPosed 的 API jar
```

依赖：JDK 17、Android build-tools（aapt、d8、apksigner、zipalign）、Android SDK platform 的 `android.jar`、LSPosed API jar。

编译产物在 `out\NoSwipe.apk`。签名用自己的 keystore；仓库里不放签名文件。

目录说明：

```
src/AndroidManifest.xml                 模块清单（含 xposed 元数据、xposedscope 数组）
src/assets/xposed_init                  入口类声明
src/java/com/doubao/noswipe/MainHook.java         hook 主体
src/java/com/doubao/noswipe/SettingsActivity.java 开关设置页
src/res/values/arrays.xml               作用域默认值
apk/NoSwipe-1.0.apk                     已编译成品
module/NoSwipe-1.0.zip                  Magisk 模块包
```

## 原理

`NotificationSwipeHelper#dismissChild` 是通知行横滑到底后的回调，正常路径下它会移除这条通知并给孩子播放消失动画。模块 hook 掉这个回调，在开关打开时直接返回，不执行删除；因为行视图没有被吃掉这次事件序列，横向手势会继续往上冒泡，最终由通知面板的翻页容器（`ShadeSwitchControllerImpl` / `NotificationPanelViewController`）接管，于是表现为「左滑切页」。

代码里对类名、方法名都做了失败兜底，找不到就直接放弃 hook 并打日志，不会让 SystemUI 崩。

## 已知限制

- 只是 Xposed 模块，必须依赖 LSPosed / Vector 这类框架，单独装 APK 不会生效。
- 强依赖 HyperOS 通知栏内部类名（`com.android.systemui.statusbar.NotificationSwipeHelper`、`com.miui.systemui.shade.ShadeSwitchControllerImpl`）。系统大版本 OTA 或换 ROM 后类名变动就会失效，需要重新适配。
- 未在非小米机型、非 HyperOS 4 上验证。

## 作者

- 酷安：**@空尘望如梦**
- 其他平台：**空尘望如梦** / **空尘**、**望如梦**
- GitHub：[@CountChen1](https://github.com/CountChen1)

## 许可与二创

MIT License，见 [LICENSE](LICENSE)。

可以随便改、随便二创、随便再发布，商用也行。唯一的要求（也是 MIT 本身的要求）：**保留原作者的版权声明，注明原作者**。

本项目在 AI 协助下完成。
