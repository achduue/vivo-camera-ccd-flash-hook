# CamCCD — vivo 相机 CCD 风格闪光增强模块

> 一个用于 vivo 相机的 LSPosed 模块：在**人像 → 风格 → 个性 → CCD** 下拍摄时，
> 将闪光灯从「常亮补光」切换为真实闪光灯，并把闪光强度设为最高档。

## 原理

对相机应用的代码结构进行分析后，可以看到人像 CCD 风格与普通拍照模式使用了不同的闪光流程：

| 场景 | 闪光流程 |
| --- | --- |
| 普通拍照模式 | `FLASH_MODE = ON`（真实闪光灯），亮度高 |
| 人像 CCD 风格 | `FlashStyleAddition.startFlashStyleCapture()` 先提交 `FLASH_MODE = TORCH(3)`（常亮补光），等待 AE/AF 稳定后再拍摄，亮度明显偏低 |

本模块在 CCD 风格生效时做两件事：

1. Hook `FlashStyleAddition.startFlashStyleCapture(Runnable)`：把刚提交的 `TORCH` 覆盖为 `ON(1)`，走真实闪光灯；
2. Hook `FlashAddition.configCaptureParam(CaptureParam)`：向拍摄请求写入 `android.flash.strengthLevel = 100`（最高档，HAL 通过 `strengthMaximumLevel` 能力上报）。

只影响 CCD 拍摄瞬间，其他模式、其他风格、预览均不修改。

## 适用条件

- 目标应用：vivo 相机（`com.android.camera`）；
- 触发条件：当前为 `portrait` 模块，且 `pref_custom_style_key` 属于 CCD 风格集合；
- 已内置的风格 id：`ccd_vintage_rear`、`ccd_vintage_front`、`flash_portrait_v2`
  （部分机型 UI 的「CCD」卡片实际写入的是 `flash_portrait_v2`，其余两个是代码中的 CCD id）；
- 其他机型如风格 id 不同，可在 `Hook.CCD_STYLES` 中补充。

## 构建

依赖：

- JDK 8+（`javac`、`keytool`）
- Android SDK build-tools（含 `lib/d8.jar` 与 `apksigner`）
- `aapt`
- `android.jar`（平台 API 33+）

```bash
ANDROID_JAR=/path/to/android.jar \
BUILD_TOOLS=/path/to/build-tools \
./build.sh
# 产物：build/camccd.apk
```

> 若 `aapt` 报资源表解析错误，可改用较旧平台的 `android.jar`（如 API 33）进行打包。

## 安装

1. 安装 `camccd.apk`；
2. 在 LSPosed 管理器中启用「CamCCD Hook」，作用域勾选 **相机**（`com.android.camera`）；
3. 强制停止相机后重新打开。

## 验证

```bash
adb logcat -s CamCCD
```

在 CCD 风格下按下快门，应出现：

```
CCD ON: flash strength will be 100
CCD capture: FLASH_MODE -> ON(1) instead of TORCH
FLASH_STRENGTH_LEVEL=100 on capture
```

## 免责声明

本项目仅供个人学习与技术研究，属于实验性代码，不保证任何效果。

修改相机拍摄流程可能导致曝光异常、拍摄失败或风格效果变化，请自行承担风险；
出现问题可通过禁用模块并重启相机恢复。本项目与 vivo 官方无关，
不包含、不分发任何厂商私有代码或资源。

## 许可

MIT
