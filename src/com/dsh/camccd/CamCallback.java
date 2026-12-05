package com.dsh.camccd;

import de.robv.android.xposed.XC_MethodHook;

public class CamCallback extends XC_MethodHook {

    private final int mode;

    public CamCallback(int mode) {
        this.mode = mode;
    }

    @Override
    protected void afterHookedMethod(MethodHookParam p) {
        try {
            switch (mode) {
                case Hook.MODE_CTOR:
                    Hook.sFlashAdd = p.thisObject;
                    Hook.log("FlashAddition created");
                    break;
                case Hook.MODE_STYLE_READ:
                    if (p.args != null && p.args.length > 0 && Hook.STYLE_KEY.equals(p.args[0])) {
                        Object r = p.getResult();
                        Hook.onStyleRead(p.thisObject, r == null ? null : r.toString());
                    }
                    break;
                case Hook.MODE_FLASHSTYLE:
                    Hook.forceRealFlash(p.thisObject);
                    break;
                case Hook.MODE_CAPTURE:
                    if (p.args != null && p.args.length > 0 && p.args[0] != null) {
                        Hook.dumpCapture(p.args[0]);
                    }
                    if (Hook.sCcd && p.args != null && p.args.length > 0 && p.args[0] != null) {
                        Hook.applyStrength(p.args[0], "capture");
                    }
                    break;
                case Hook.MODE_PREVIEW:
                    Hook.logOnce("previewcall", "configPreviewParam called");
                    if (Hook.sCcd && p.args != null && p.args.length > 1 && p.args[1] != null) {
                        Hook.applyStrength(p.args[1], "preview");
                    }
                    break;
                default:
                    break;
            }
        } catch (Throwable t) {
            Hook.log("after error: " + t);
        }
    }
}
