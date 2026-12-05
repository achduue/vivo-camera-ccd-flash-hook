# CamCCD — Flash enhancement for vivo camera CCD style

> An LSPosed module for the vivo camera: when shooting in **Portrait → Style → Personality → CCD**,
> it switches the flash from constant torch fill light to the real flash strobe and raises the
> flash strength to the maximum level.

## How it works

Analysis of the camera app's code structure shows that the CCD portrait style and the normal photo
mode use different flash flows:

| Scenario | Flash flow |
| --- | --- |
| Normal photo mode | `FLASH_MODE = ON` (real flash strobe), bright |
| Portrait CCD style | `FlashStyleAddition.startFlashStyleCapture()` first submits `FLASH_MODE = TORCH(3)` (constant fill light), waits for AE/AF to settle, then captures — noticeably dimmer |

While the CCD style is active, the module:

1. Hooks `FlashStyleAddition.startFlashStyleCapture(Runnable)` and overrides the submitted `TORCH`
   with `ON(1)`, so the real flash strobe is used;
2. Hooks `FlashAddition.configCaptureParam(CaptureParam)` and writes
   `android.flash.strengthLevel = 100` (maximum level, as advertised by the HAL's
   `strengthMaximumLevel` capability).

Only the CCD capture moment is affected; other modes, styles and the preview are untouched.

## Requirements

- Target app: vivo camera (`com.android.camera`);
- Trigger: current module is `portrait` and `pref_custom_style_key` belongs to the CCD style set;
- Built-in style ids: `ccd_vintage_rear`, `ccd_vintage_front`, `flash_portrait_v2`
  (on some devices the "CCD" card actually writes `flash_portrait_v2`; the other two are CCD ids
  used in code);
- For other devices with different style ids, extend `Hook.CCD_STYLES`.

## Build

Dependencies:

- JDK 8+ (`javac`, `keytool`)
- Android SDK build-tools (with `lib/d8.jar` and `apksigner`)
- `aapt`
- `android.jar` (platform API 33+)

```bash
ANDROID_JAR=/path/to/android.jar \
BUILD_TOOLS=/path/to/build-tools \
./build.sh
# output: build/camccd.apk
```

> If `aapt` fails to parse the resource table, package with an older platform `android.jar`
> (e.g. API 33).

## Install

1. Install `camccd.apk`;
2. Enable “CamCCD Hook” in LSPosed Manager and scope it to **Camera** (`com.android.camera`);
3. Force-stop the camera and open it again.

## Verify

```bash
adb logcat -s CamCCD
```

Press the shutter in the CCD style; the following should appear:

```
CCD ON: flash strength will be 100
CCD capture: FLASH_MODE -> ON(1) instead of TORCH
FLASH_STRENGTH_LEVEL=100 on capture
```

## Disclaimer

This project is for personal learning and technical research only. It is experimental and
provider no guarantee of any result.

Modifying the camera capture flow may cause exposure anomalies, failed captures or style changes.
Use at your own risk; disable the module and restart the camera to restore the original behavior.
This project is not affiliated with vivo and does not contain or distribute any vendor
proprietary code or resources.

## License

MIT
