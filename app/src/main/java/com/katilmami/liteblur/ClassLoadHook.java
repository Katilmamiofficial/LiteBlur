package com.katilmami.liteblur;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * MIUI SystemUI plugin classes may be loaded by a separate ClassLoader.
 * Hooks are installed whenever target classes are loaded by any ClassLoader.
 *
 * Important: ClassLoader.loadClass is called thousands of times in SystemUI.
 * The class name passed as the argument is therefore checked against a very
 * narrow filter first; classes that do not match are ignored. This avoids
 * reflection or additional class loading during class loading.
 */
final class ClassLoadHook {

    private static final String TAG = "[LiteBlur] ";

    private ClassLoadHook() {
    }

    static void install() {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.args == null || param.args.length == 0
                        || !(param.args[0] instanceof String)) {
                    return;
                }
                String name = (String) param.args[0];
                if (!isTargetName(name)) {
                    return;
                }
                Object result = param.getResult();
                if (!(result instanceof Class)) {
                    return;
                }
                try {
                    handle(name, (Class<?>) result);
                } catch (Throwable t) {
                    XposedBridge.log(TAG + "Class-load handling failed for "
                            + name + ": " + t);
                }
            }
        };

        try {
            // ClassLoader.loadClass(String) already delegates to
            // loadClass(String, boolean), so only the second overload is hooked;
            // this way the hook runs once per class load.
            XposedHelpers.findAndHookMethod(ClassLoader.class, "loadClass",
                    String.class, boolean.class, hook);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Failed to install ClassLoader hook: " + t);
        }
    }

    private static boolean isTargetName(String name) {
        return SystemUIResourcesHelperHook.isCandidateName(name)
                || AnimationHook.isCandidateName(name)
                || PowerMenuBlurHook.isCandidateName(name);
    }

    private static void handle(String name, Class<?> clazz) {
        if (SystemUIResourcesHelperHook.isCandidateName(name)) {
            SystemUIResourcesHelperHook.install(clazz);
        }
        if (AnimationHook.isCandidateName(name)) {
            AnimationHook.install(clazz);
        }
        if (PowerMenuBlurHook.isCandidateName(name)) {
            PowerMenuBlurHook.install(clazz);
        }
    }
}
