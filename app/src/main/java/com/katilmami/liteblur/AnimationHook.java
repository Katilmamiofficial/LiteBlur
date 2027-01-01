package com.katilmami.liteblur;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * LiteBlur "Animation ver." behavior:
 * MainPanelController$Companion.getLowEndAnim() always returns false.
 *
 * Class names and locations may change between HyperOS versions, so the hook
 * is not tied to a single exact class name; classes containing
 * MainPanelController are scanned as they are loaded. Scanning is limited to
 * this narrow scope and does not use reflection on unrelated classes.
 */
final class AnimationHook {

    private static final String TAG = "[LiteBlur] ";
    static final String COMPANION_CLASS =
            "miui.systemui.controlcenter.panel.main.MainPanelController$Companion";
    private static final String METHOD_NAME = "getLowEndAnim";

    private static final Object LOCK = new Object();
    private static final Set<Class<?>> attemptedClasses = new HashSet<>();

    private AnimationHook() {
    }

    static void install(ClassLoader classLoader) {
        try {
            install(XposedHelpers.findClass(COMPANION_CLASS, classLoader));
        } catch (Throwable ignored) {
            // The class is not present in this ClassLoader yet; ClassLoadHook will catch it.
        }
    }

    static void install(Class<?> clazz) {
        if (clazz == null || !isCandidateName(clazz.getName())) {
            return;
        }
        synchronized (LOCK) {
            if (!attemptedClasses.add(clazz)) {
                return;
            }
        }
        HookExecutor.execute(() -> scanAndHook(clazz));
    }

    static boolean isCandidateName(String className) {
        if (className == null) {
            return false;
        }
        if (COMPANION_CLASS.equals(className)) {
            return true;
        }
        // The Companion class may move to another inner class or be renamed
        // between HyperOS versions; scan only the same outer class family.
        return className.startsWith("miui.systemui.")
                && className.contains("MainPanelController");
    }

    private static void scanAndHook(Class<?> clazz) {
        try {
            for (Method method : clazz.getDeclaredMethods()) {
                if (!METHOD_NAME.equals(method.getName()) || method.getParameterCount() != 0) {
                    continue;
                }
                Class<?> returnType = method.getReturnType();
                if (returnType != boolean.class && returnType != Boolean.class) {
                    continue;
                }
                hookMethod(clazz, method);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + "getLowEndAnim scan failed ("
                    + clazz.getName() + "): " + t);
        }
    }

    private static void hookMethod(Class<?> clazz, Method method) {
        try {
            XposedBridge.hookMethod(method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (ConfigStore.get().animForceFull) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
            XposedBridge.log(TAG + clazz.getName() + "." + METHOD_NAME + " hooked.");
        } catch (Throwable t) {
            XposedBridge.log(TAG + clazz.getName() + "." + METHOD_NAME
                    + " could not be hooked: " + t);
        }
    }
}
