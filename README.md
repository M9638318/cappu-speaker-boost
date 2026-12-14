# 小米平板 3（cappu）扬声器音量增强

在 **LineageOS 17.1 / Android 10** 的小米平板 3（`cappu`）上，用系统自带的音频效果器
`DynamicsProcessing` 把扬声器响度提升 **+10 dB 左右**，并附带多段压缩与软限幅防破音。

全项目**不修改任何系统文件**，不替换音效库、不改 `audio_effects.conf`、不改 `audio_policy`。
所有处理都发生在系统运行时的效果实例里，卸载即完全恢复原样。

---

## 它做了什么

音频链路：

```
App(任意播放器) → AudioTrack → AudioFlinger(全局输出 mix, session 0)
      → DynamicsProcessing 效果实例 → 音频 HAL(android.hardware.audio@2.0-service, 32 位)
      → tfa98xx 功放 → 扬声器
```

处理链：

| 环节 | 参数 | 作用 |
|---|---|---|
| 输入增益 | 默认 +10 dB，左右声道可独立 ±6 dB 微调 | 主要响度提升 |
| 6 段多段压缩 | 分频 220 / 542 / 1336 / 3293 / 8115 / 20000 Hz，比率 1.8~2.5:1 | 压住爆音、让小声更清楚 |
| 软限幅 | -3 dBFS，20:1，启动 1 ms / 释放 80 ms | 削掉增益后顶到 0 dBFS 以上的部分 |

---

## 已验证的事实（真机实测）

| 项目 | 结果 | 证据 |
|---|---|---|
| 软件能否增强扬声器 | 可以 | 测试音播放时 tfa98xx 功放温度 32°→62°，用户确认可闻 |
| `DynamicsProcessing` 能否挂全局输出 | 能 | `new DynamicsProcessing(0)`，`hasControl=true`，id 创建成功 |
| 增益是否真的改变响度 | 会 | 0/+6/+10 dB 三轮循环，听感阶梯明显，参数写入无报错 |
| 是否需要用 NDK 自写音效库 | 不需要 | 系统效果输入增益、6 段压缩、6 段 EQ、限幅器全部 in-use |
| 重启后是否自动生效 | 是 | 模块日志 `service.sh start` → 看门狗拉起服务，`isForeground=true` |
| 进程被杀能否自愈 | 能 | `kill -9` 后 5 秒内重建，参数重新下发 |
| 手动「强行停止」能否恢复 | 能 | 看门狗 60 秒巡检内重新拉起，`stopped=false` |

### 设备环境

- 机型：小米平板 3（`cappu`），arm64-v8a
- 系统：LineageOS 17.1（`17.1-20261209-UNOFFICIAL-cappu`），Android 10 / SDK 29
- Magisk 30.0
- 音频 HAL：`/vendor/bin/hw/android.hardware.audio@2.0-service`（32 位，音效库映射在其进程内）
- 音效库：`/vendor/lib/soundfx/` 与 `/vendor/lib64/soundfx/`，含 `libdynproc.so`（DynamicsProcessing）

---

## 目录结构

```
app/                     Android 控制 App（Java，无第三方依赖）
  src/main/java/com/cappu/audioprobe/
    ControlActivity.java 控制界面：增益 / 左右偏移 / 压缩强度 / 限幅
    BoostEngine.java     效果封装：创建、参数下发、释放
    BoostService.java    前台服务：让效果在后台与锁屏持续生效
    BootReceiver.java    开机自启
    ToneActivity.java    增益 A/B 对照测试
    ToneOnlyActivity.java 纯发声验证（不挂效果）
    ProbeActivity.java   效果能力探测
magisk-module/           Magisk 模块：开机拉起 + root 看门狗巡检
scripts/                 Windows 一键脚本（需 ADB）
docs/                    现状与回滚说明
```

---

## 编译

需要 JDK 17、Android SDK（platform-tools、platforms;android-32、build-tools;34.0.0）、Gradle 8.2。

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
cd app-parent
gradle assembleDebug --no-daemon
```

`compileSdk 32 / minSdk 23 / targetSdk 29`，产物 `app/build/outputs/apk/debug/app-debug.apk`。

安装：

```bash
adb install -r -g app-debug.apk
```

---

## 使用

1. 打开「扬声器增强」，总增益默认 +10 dB
2. 压缩强度建议「标准」；追求更足的低频力度可选「强」
3. 限幅保持开启，阈值 -3 dBFS
4. 效果由前台服务持有，App 退到后台不影响

### 开机自启（可选，需 Magisk）

```bash
adb push cappu_speaker_boost.zip /data/local/tmp/
adb shell "su -c '/data/adb/magisk/magisk --install-module /data/local/tmp/cappu_speaker_boost.zip'"
adb reboot
```

模块会在 `sys.boot_completed=1` 后 15 秒拉起服务，之后每 60 秒巡检一次，
进程丢失就重新拉起；模块目录被删除时看门狗自动退出。日志：`/data/local/tmp/cappu_boost_boot.log`。

---

## 回滚

| 方式 | 操作 | 结果 |
|---|---|---|
| 温和关闭 | App 里关掉「启用增强」 | 声音立即回原样，效果仍挂着但不处理 |
| 彻底摘除 | App 里点「完全关闭并摘除效果」 | 释放效果实例、停服务、关自启 |
| 彻底卸载 | 卸载 App + 删除 Magisk 模块 | 回到原厂音频状态 |
| 一键脚本 | `scripts/紧急关闭增强.bat`、`恢复增强.bat`、`彻底卸载.bat` | 双击执行，需 ADB 在 `C:\adb` |

全程没有修改系统文件，所以卸载不存在"刷回原厂"的问题。

---

## 已知限制与风险

1. **功放发热**：tfa98xx 在满功率测试音下 30 秒从 32° 升到 62°。长时间大音量 +10 dB 会触发硬件热保护（自动降功率），这是硬件自保，不是故障。
2. **效果独占**：同一 session 上 `DynamicsProcessing` 通常只能被一个进程持有，装了其他音效 App 会互相抢。
3. **不要用 `dumpsys media.audio_flinger` 排查本机音频问题**：该 HAL 的 `Device::debug()` 会空指针崩溃（SIGSEGV at `0x0`），实测触发 5 次，每次都让 audioserver 重启、声音短暂中断。查音频状态请用 `pidof`、`/proc/<pid>/maps`、logcat。
4. **看门狗粒度 60 秒**：手动「强行停止」后最坏要等 1 分钟才恢复。
5. **软件增益有上限**：+10 dB 是数字域增益，喇叭物理极限和功放功率不会因此变大；再高只会更快触发限幅和热保护。

---

## 设备侧 API 踩坑记录

本机 android-32 SDK 的 `DynamicsProcessing` 签名与常见文档有差异，实际可用形式：

```java
new DynamicsProcessing(0)                     // 单参数是 audioSession，必须 0
dp.setInputGainbyChannel(ch, gainDb)          // 不是 setInputGain
dp.getChannelCount()                          // Config 上没有 getChannelCount
new DynamicsProcessing.Limiter(inUse, enabled, linkGroup, attack, release, ratio, threshold, postGain)
mb.getKneeWidth()                             // 不是 getKnee
```

`new DynamicsProcessing(2)` 会把 2 当成 audioSession 并报 `invalid sessionId`，
`new DynamicsProcessing(2, 48000, cfg)` 在本机 ROM 上不可用（variant 1 未实现）。