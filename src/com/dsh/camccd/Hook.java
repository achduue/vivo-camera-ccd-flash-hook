package com.dsh.camccd;

import android.util.Log;

import java.lang.reflect.Method;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * CamCCD：vivo 相机 CCD 风格下，把拍摄瞬间的闪光灯强度拉到最高。
 *
 * 手段：在 CCD 生效时，给 FlashAddition.configCaptureParam 产出的 CaptureParam
 * 写入 android.flash.strengthLevel = 100（HAL 已上报 strengthMaximumLevel 能力）。
 *
 * CCD 判定：portrait 模块 + pref_custom_style_key ∈
 *   {ccd_vintage_rear, ccd_vintage_front, flash_portrait_v2}。
 * 本机 UI「CCD」卡片实测写的是 flash_portrait_v2，其余两个是代码里的 CCD id。
 */
public class Hook implements IXposedHookLoadPackage {

    static final String TAG = "CamCCD";
    static final String CAMERA_PKG = "com.android.camera";
    static final String STYLE_KEY = "pref_custom_style_key";
    static final String[] CCD_STYLES = {
            "ccd_vintage_rear", "ccd_vintage_front", "flash_portrait_v2"
    };
    static final int MAX_STRENGTH = 100;

    static final int MODE_STYLE_READ = 1;
    static final int MODE_FLASHSTYLE = 5;
    static final int MODE_CAPTURE = 2;
    static final int MODE_PREVIEW = 3;
    static final int MODE_CTOR = 4;

    static Object sStrengthKey;
    static volatile Object sFlashAdd;
    static volatile boolean sCcd;
    static String sLastLog = "";
    static String sLastStyle = "";

    static void log(String s) {
        try { Log.d(TAG, s); } catch (Throwable ignored) {}
        try { XposedBridge.log(TAG + ": " + s); } catch (Throwable ignored) {}
    }

    static void logOnce(String key, String s) {
        if (!key.equals(sLastLog)) {
            sLastLog = key;
            log(s);
        }
    }

    @Override
    public void handleLoadPackage(LoadPackageParam lp) {
        if (lp == null || !CAMERA_PKG.equals(lp.packageName)) return;
        log("loaded in " + lp.processName);
        try {
            Class<?> fa = XposedHelpers.findClass("com.android.camera.addition.flash.FlashAddition", lp.classLoader);
            XposedBridge.hookAllConstructors(fa, new CamCallback(MODE_CTOR));
            XposedHelpers.findAndHookMethod(fa, "configCaptureParam",
                    XposedHelpers.findClass("com.android.camera.cameradevice.api.param.CaptureParam", lp.classLoader),
                    new CamCallback(MODE_CAPTURE));
            XposedHelpers.findAndHookMethod(fa, "configPreviewParam",
                    XposedHelpers.findClass("com.android.camera.utils.cameradevice.param.CameraParam", lp.classLoader),
                    XposedHelpers.findClass("com.android.camera.cameradevice.api.param.PreviewParam", lp.classLoader),
                    new CamCallback(MODE_PREVIEW));
            log("hooked FlashAddition capture/preview params");

            Class<?> fsa = XposedHelpers.findClass("com.android.camera.portrait.addition.FlashStyleAddition", lp.classLoader);
            XposedHelpers.findAndHookMethod(fsa, "startFlashStyleCapture", Runnable.class,
                    new CamCallback(MODE_FLASHSTYLE));
            log("hooked FlashStyleAddition.startFlashStyleCapture");

            Class<?> sm = XposedHelpers.findClass("com.android.camera.setting.SettingManager", lp.classLoader);
            XposedHelpers.findAndHookMethod(sm, "getSettingValueFromKey", String.class, Class[].class,
                    new CamCallback(MODE_STYLE_READ));
            log("hooked SettingManager style read");
            log("strengthKey available: " + (strengthKey() != null));
        } catch (Throwable t) {
            log("hook failed: " + t);
        }
    }

    static void onStyleRead(Object sm, String style) {
        try {
            if (style == null) return;
            if (!style.equals(sLastStyle)) {
                sLastStyle = style;
                log("style -> " + style);
            }
            boolean ccd = isCcdStyle(style) && isPortrait(sm);
            if (ccd != sCcd) {
                sCcd = ccd;
                log(ccd ? ("CCD ON: flash strength will be " + MAX_STRENGTH)
                        : "CCD OFF: flash strength back to default");
            }
        } catch (Throwable t) {
            log("styleRead error: " + t);
        }
    }

    static void forceRealFlash(Object styleAdd) {
        try {
            Object sm = getField(styleAdd, "mSettingManager");
            String style = sm == null ? null : currentStyle(sm);
            if (style == null || !isCcdStyle(style)) {
                logOnce("noflash", "startFlashStyleCapture style=" + style + " (not CCD), keep default");
                return;
            }
            Object cam = getField(styleAdd, "mCamera");
            if (cam == null) return;
            Class<?> ck = XposedHelpers.findClass("com.android.camera.cameradevice.api.param.key.CustomKey",
                    styleAdd.getClass().getClassLoader());
            Object flashKey = XposedHelpers.getStaticObjectField(ck, "FLASH_MODE");
            callLoose(cam, "submitParam", flashKey, Integer.valueOf(1));
            logOnce("realflash", "CCD capture: FLASH_MODE -> ON(1) instead of TORCH");
        } catch (Throwable t) {
            log("forceRealFlash error: " + t);
        }
    }

    static void dumpCapture(Object param) {
        try {
            Object flash = callLoose(param, "get", camKey("FLASH_MODE"));
            Object ae = callLoose(param, "get", camKey("CONTROL_AE_MODE"));
            Object sp = callLoose(param, "get", camKey("FLASH_STRENGTH_LEVEL"));
            Object trig = callLoose(param, "get", camKey("CONTROL_AE_PRECAPTURE_TRIGGER"));
            Object sm = sFlashAdd == null ? null : XposedHelpers.getObjectField(sFlashAdd, "mSettingManager");
            String style = sm == null ? "?" : currentStyle(sm);
            String mod = "?";
            try {
                Object mid = XposedHelpers.callMethod(sm, "getCurrentModuleId");
                mod = String.valueOf(XposedHelpers.callMethod(mid, "getModuleId"));
            } catch (Throwable ignored) {}
            log("captureParams module=" + mod + " style=" + style + " flashMode=" + flash
                    + " aeMode=" + ae + " strength=" + sp + " preTrigger=" + trig);
        } catch (Throwable t) {
            log("dumpCapture error: " + t);
        }
    }

    static Object camKey(String name) {
        try {
            Class<?> c = Class.forName("android.hardware.camera2.CaptureRequest");
            return c.getField(name).get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    static Object strengthKey() {
        if (sStrengthKey == null) {
            try {
                Class<?> c = Class.forName("android.hardware.camera2.CaptureRequest");
                sStrengthKey = c.getField("FLASH_STRENGTH_LEVEL").get(null);
            } catch (Throwable t) {
                logOnce("nokey", "FLASH_STRENGTH_LEVEL unavailable: " + t);
            }
        }
        return sStrengthKey;
    }

    static void applyStrength(Object param, String kind) {
        try {
            Object key = strengthKey();
            if (key == null) return;
            callLoose(param, "set", key, Integer.valueOf(MAX_STRENGTH));
            logOnce("strength:" + kind, "FLASH_STRENGTH_LEVEL=" + MAX_STRENGTH + " on " + kind);
        } catch (Throwable t) {
            logOnce("strengthErr:" + kind, "set strength on " + kind + " failed: " + t);
        }
    }

    static Object callLoose(Object target, String name, Object... args) throws Exception {
        for (Method m : target.getClass().getMethods()) {
            if (!m.getName().equals(name)) continue;
            Class<?>[] ps = m.getParameterTypes();
            if (ps.length != args.length) continue;
            boolean ok = true;
            for (int i = 0; i < ps.length; i++) {
                if (args[i] != null && !ps[i].isAssignableFrom(args[i].getClass())) { ok = false; break; }
            }
            if (!ok) continue;
            m.setAccessible(true);
            return m.invoke(target, args);
        }
        throw new NoSuchMethodException(name);
    }

    static Object getField(Object obj, String name) {
        try { return XposedHelpers.getObjectField(obj, name); }
        catch (Throwable t) { return null; }
    }

    static String currentStyle(Object sm) {
        try {
            return (String) XposedHelpers.callMethod(sm, "getSettingValueFromKey", STYLE_KEY, new Class[0]);
        } catch (Throwable t) { return null; }
    }

    static boolean isCcdStyle(String style) {
        for (String s : CCD_STYLES) if (s.equals(style)) return true;
        return false;
    }

    static boolean isPortrait(Object sm) {
        try {
            Object mid = XposedHelpers.callMethod(sm, "getCurrentModuleId");
            String m = (String) XposedHelpers.callMethod(mid, "getModuleId");
            return "portrait".equals(m);
        } catch (Throwable t) {
            return true;
        }
    }
}
