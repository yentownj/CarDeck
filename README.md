# CarDeck

基于 **[fw867/hypercar](https://github.com/fw867/hypercar)**（`v0.1.0.734`，`GPL v3`）深度重构的开源车机投屏项目，包名 `io.github.cardeck.app`。

## 主要特性（相对上游新增/改造）

- **全新品牌与深层重构**：独立包名 `io.github.cardeck.app`、原生库 `libcardeck_core.so`、原创自适应图标、独立设置与更新源（默认关闭对上游仓库的自动更新检查）。
- **仿 CarPlay 三态车机 UI**：左侧固定窄 Dock（时间 / 信号 / 电量 + 3 个常用图标 + 九宫格⇄仪表盘切换）、左 60% 地图 + 右 40% 导航/音乐双卡、4×2 圆角应用九宫格、昼夜双配色、零实时高斯模糊；保留一键切回原版主题的开关。
- **无线车机模块增强**：新增 `wireless_carplay_box_bt` 配置（`disableBluetooth` 交接消除 15–17s 断连、放宽 `/info.audioFormats` 严格筛选、HID 0..4 启用、支持 `Honda HFT` 蓝牙 A2DP 直通）。
- **折叠屏 / One UI 9.0 增强**：适配 `STATE_DOZE` 虚拟屏持续唤醒，以及 Galaxy Z Flip7 合盖时外屏纯黑无边框实时导航仪表卡（`CoverScreenHudView.kt`）。

## 构建方式

需要 **JDK 17**、**Android SDK (35 / NDK r27c)**、**Rust (`aarch64-linux-android`)** 与 **cargo-ndk**。

```bash
# 1. 编译 Rust 核心库 (libcardeck_core.so)
cd rust-core
source "$HOME/.cargo/env"
ANDROID_NDK_HOME=/opt/homebrew/share/android-commandlinetools/ndk/27.2.12479018 \
  CMAKE_POLICY_VERSION_MINIMUM=3.5 \
  CMAKE_GENERATOR=Ninja \
  CMAKE_TOOLCHAIN_FILE="$PWD/cmake/arm64-android.cmake" \
  cargo ndk -t arm64-v8a -o ../app/src/main/jniLibs build --release

# 2. 编译 Android Debug APK
cd ..
JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
  ./gradlew :app:assembleDebug --no-daemon
```

## 开源许可与致谢

本项目严格遵循 **[GNU General Public License v3.0 (GPL v3)](./LICENSE)** 开源协议，衍生自 **[fw867/hypercar](https://github.com/fw867/hypercar)**。完整变更说明见 [NOTICE](./NOTICE)。
