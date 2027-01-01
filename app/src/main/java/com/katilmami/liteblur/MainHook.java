package com.katilmami.liteblur;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Module entry point that applies DevicesOverlay resource overrides and
 * LiteBlur Animation behavior to SystemUI through LSPosed.
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "[LiteBlur] ";
    private static final String SYSTEMUI_PACKAGE = "com.android.systemui";
    private static final String PLUGIN_PACKAGE = "miui.systemui.plugin";

    private static boolean globalHooksInstalled = false;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!SYSTEMUI_PACKAGE.equals(lpparam.packageName)
                && !PLUGIN_PACKAGE.equals(lpparam.packageName)) {
            return;
        }

        ConfigStore.init();

        HookConfig cfg = ConfigStore.get();
        XposedBridge.log(TAG + "Loaded: package=" + lpparam.packageName
                + " process=" + lpparam.processName);
        XposedBridge.log(TAG + "Config: animFull=" + cfg.animForceFull
                + " powerMenuBlur=" + cfg.powerMenuBlur
                + " bools=" + cfg.bools
                + " integers=" + cfg.integers
                + " dimens=" + cfg.dimens);

        synchronized (MainHook.class) {
            if (!globalHooksInstalled) {
                ResourcesHook.install();
                ClassLoadHook.install();
                globalHooksInstalled = true;
            }
        }

        SystemUIResourcesHelperHook.install(lpparam.classLoader);
        AnimationHook.install(lpparam.classLoader);
        PowerMenuBlurHook.install(lpparam.classLoader);
    }
}
