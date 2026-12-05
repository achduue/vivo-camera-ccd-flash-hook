# How it works / 实现说明

## 中文

观察到的现象：vivo 相机在「人像 → 个性 → CCD」下按快门时，闪光灯亮度明显低于普通拍照模式。

对相机应用代码结构的分析结果：

1. 人像 CCD 属于「闪光灯人像」路径，按快门时调用
   `FlashStyleAddition.startFlashStyleCapture(Runnable)`；
2. 该方法会先执行 `mCamera.submitParam(CustomKey.FLASH_MODE, FlashMode.TORCH.getValue())`，
   即把闪光灯设为**常亮补光**（值为 3），等待 AE/AF 稳定后再执行拍摄；
3. 普通拍照模式走的是 `FLASH_MODE = ON`（值为 1），即真正的闪光灯，亮度更高。

因此亮度差异来自「常亮」与「闪光」两种模式，而不是强度档位。

模块的处理：

- 在 `startFlashStyleCapture` 返回后，把 `FLASH_MODE` 重新提交为 `ON(1)`；
- 在 `FlashAddition.configCaptureParam` 的拍摄参数中写入
  `android.flash.strengthLevel = 100`，确保强度为最高档；
- 通过 `pref_custom_style_key` 判断是否处于 CCD 风格，仅在该风格下生效。

## English

Observed behavior: in vivo camera's Portrait → Personality → CCD mode, pressing the shutter
produces a much dimmer flash than the normal photo mode.

Findings from analyzing the camera app's code structure:

1. The CCD portrait style belongs to the "flash portrait" path; pressing the shutter calls
   `FlashStyleAddition.startFlashStyleCapture(Runnable)`;
2. That method first calls `mCamera.submitParam(CustomKey.FLASH_MODE, FlashMode.TORCH.getValue())`,
   i.e. sets the light to **constant torch fill** (value 3), waits for AE/AF to settle, then captures;
3. The normal photo mode uses `FLASH_MODE = ON` (value 1), the real flash strobe, which is brighter.

So the brightness difference comes from the mode (torch vs flash), not from a strength level.

What the module does:

- After `startFlashStyleCapture` returns, re-submits `FLASH_MODE` as `ON(1)`;
- Writes `android.flash.strengthLevel = 100` into the capture params built by
  `FlashAddition.configCaptureParam`;
- Uses `pref_custom_style_key` to detect the CCD style, and only acts in that style.
