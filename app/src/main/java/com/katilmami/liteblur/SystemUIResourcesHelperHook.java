package com.katilmami.liteblur;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Catches name-based resource reads performed through
 * SystemUIResourcesHelperImpl in miui.systemui.plugin.
 *
 * Package names may change between HyperOS versions, so this is applied to
 * candidates whose class name ends with "ResourcesHelperImpl"; the main
 * guarantee comes from the getIdentifier + Resources getter hooks in
 * ResourcesHook.
 */
final class SystemUIResourcesHelperHook {

    private static final String TAG = "[LiteBlur] ";
    static final String HELPER_CLASS =
            "miui.systemui.util.SystemUIResourcesHelperImpl";

    private static final Object LOCK = new Object();
    private static Class<?> hookedClass;

    private SystemUIResourcesHelperHook() {
    }

    static void install(ClassLoader classLoader) {
        try {
            install(XposedHelpers.findClass(HELPER_CLASS, classLoader));
        } catch (Throwable t) {
            XposedBridge.log(TAG + HELPER_CLASS
                    + " not found in this ClassLoader; falling back to Resources hooks.");
        }
    }

    static void install(Class<?> helper) {
        if (helper == null || !isCandidateName(helper.getName())) {
            return;
        }
        synchronized (LOCK) {
            if (hookedClass == helper) {
                return;
            }
            hookedClass = helper;
        }
        HookExecutor.execute(() -> hookHelper(helper));
    }

    private static void hookHelper(Class<?> helper) {
        XposedBridge.log(TAG + "Hooking " + helper.getName() + ".");

        try {
            XposedHelpers.findAndHookMethod(helper, "getBoolean", String.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            String name = param.args.length > 0 ? (String) param.args[0] : null;
                            if (name != null
                                    && Boolean.TRUE.equals(ConfigStore.get().bools.get(name))) {
                                param.setResult(Boolean.TRUE);
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }

        try {
            XposedHelpers.findAndHookMethod(helper, "getInteger", String.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            String name = param.args.length > 0 ? (String) param.args[0] : null;
                            Integer value = name == null
                                    ? null : ConfigStore.get().integers.get(name);
                            if (value != null) {
                                param.setResult(value);
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }

        try {
            XposedHelpers.findAndHookMethod(helper, "getDimensionPixelSize", String.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            String name = param.args.length > 0 ? (String) param.args[0] : null;
                            Integer value = name == null
                                    ? null : ConfigStore.get().dimens.get(name);
                            if (value != null) {
                                param.setResult(value);
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    static boolean isCandidateName(String name) {
        return name != null && (name.equals(HELPER_CLASS)
                || name.endsWith("SystemUIResourcesHelperImpl")
                || name.endsWith("ResourcesHelperImpl"));
    }
}
