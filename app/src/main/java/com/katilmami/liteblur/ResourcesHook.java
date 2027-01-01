package com.katilmami.liteblur;

import android.content.res.Resources;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Resource overrides at the Resources level.
 *
 * Enabled resources are read from the live settings snapshot in ConfigStore.
 */
final class ResourcesHook {

    private static final String TAG = "[LiteBlur] ";
    static final String TARGET_PACKAGE = "com.android.systemui";

    private static final ThreadLocal<Boolean> RESOLVING = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };

    private static final WeakHashMap<Resources, Registry> REGISTRIES = new WeakHashMap<>();

    /**
     * Stock overlays do not contain resources added by the mod, so
     * getIdentifier returns 0 for them. To catch the caller's following
     * getBoolean/getInteger/getDimension call, we generate our own synthetic IDs.
     * The 0x7e package ID is not assigned by Android, so it never collides with
     * a real resource ID.
     */
    private static final int SYNTHETIC_BASE = 0x7e000000;
    private static final Map<Integer, String> SYNTHETIC_BOOLS = new HashMap<>();
    private static final Map<Integer, String> SYNTHETIC_INTS = new HashMap<>();
    private static final Map<Integer, String> SYNTHETIC_DIMENS = new HashMap<>();
    private static final Map<String, Integer> SYNTHETIC_IDS = new HashMap<>();
    private static final java.util.Set<String> LOGGED_SYNTHETIC = new java.util.HashSet<>();
    private static volatile boolean loggedResolvedIds = false;

    static {
        int next = 1;
        for (String name : PrefsSpec.BOOL_RESOURCES) {
            int id = SYNTHETIC_BASE + next++;
            SYNTHETIC_BOOLS.put(id, name);
            SYNTHETIC_IDS.put("bool:" + name, id);
        }
        {
            int id = SYNTHETIC_BASE + next++;
            SYNTHETIC_INTS.put(id, PrefsSpec.INT_RESOURCE);
            SYNTHETIC_IDS.put("integer:" + PrefsSpec.INT_RESOURCE, id);
        }
        for (String name : PrefsSpec.DIMEN_DEFAULTS.keySet()) {
            int id = SYNTHETIC_BASE + next++;
            SYNTHETIC_DIMENS.put(id, name);
            SYNTHETIC_IDS.put("dimen:" + name, id);
        }
    }

    private ResourcesHook() {
    }

    static void install() {
        XposedHelpers.findAndHookMethod(Resources.class, "getBoolean", int.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        int id = (Integer) param.args[0];
                        String name = registry((Resources) param.thisObject).boolNameForId(id);
                        if (name != null && Boolean.TRUE.equals(ConfigStore.get().bools.get(name))) {
                            param.setResult(Boolean.TRUE);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(Resources.class, "getInteger", int.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        int id = (Integer) param.args[0];
                        String name = registry((Resources) param.thisObject).intNameForId(id);
                        Integer value = name == null ? null : ConfigStore.get().integers.get(name);
                        if (value != null) {
                            param.setResult(value);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(Resources.class, "getDimensionPixelSize", int.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        int id = (Integer) param.args[0];
                        String name = registry((Resources) param.thisObject).dimenNameForId(id);
                        Integer value = name == null ? null : ConfigStore.get().dimens.get(name);
                        if (value != null) {
                            param.setResult(value);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(Resources.class, "getDimensionPixelOffset", int.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        int id = (Integer) param.args[0];
                        String name = registry((Resources) param.thisObject).dimenNameForId(id);
                        Integer value = name == null ? null : ConfigStore.get().dimens.get(name);
                        if (value != null) {
                            param.setResult(value);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(Resources.class, "getDimension", int.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        int id = (Integer) param.args[0];
                        String name = registry((Resources) param.thisObject).dimenNameForId(id);
                        Integer value = name == null ? null : ConfigStore.get().dimens.get(name);
                        if (value != null) {
                            param.setResult(value.floatValue());
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(Resources.class, "getIdentifier",
                String.class, String.class, String.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(RESOLVING.get())) {
                            return;
                        }
                        Object result = param.getResult();
                        if (!(result instanceof Integer)) {
                            return;
                        }
                        int id = (Integer) result;
                        if (id != 0) {
                            String name = (String) param.args[0];
                            String type = (String) param.args[1];
                            String pkg = (String) param.args[2];
                            if (!TARGET_PACKAGE.equals(pkg) || name == null || type == null) {
                                return;
                            }
                            registry((Resources) param.thisObject).registerByName(type, name, id);
                            return;
                        }
                        handleIdentifierLookup(param);
                    }
                });
    }

    /**
     * If getIdentifier returns 0 and the requested resource is one we override,
     * return a synthetic ID. This makes resources added by the mod and absent
     * from the stock APK (e.g. force_shade_low_end_anim) work when read by name.
     */
    private static void handleIdentifierLookup(XC_MethodHook.MethodHookParam param) {
        if (Boolean.TRUE.equals(RESOLVING.get())) {
            return;
        }
        Object result = param.getResult();
        if (!(result instanceof Integer) || ((Integer) result) != 0) {
            return;
        }
        String name = (String) param.args[0];
        String type = (String) param.args[1];
        String pkg = (String) param.args[2];
        if (!TARGET_PACKAGE.equals(pkg) || name == null || type == null) {
            return;
        }
        String key = type + ":" + name;
        Integer synthetic = SYNTHETIC_IDS.get(key);
        if (synthetic == null || !isOverrideEnabled(type, name)) {
            return;
        }
        param.setResult(synthetic);
        boolean log;
        synchronized (LOGGED_SYNTHETIC) {
            log = LOGGED_SYNTHETIC.add(key);
        }
        if (log) {
            XposedBridge.log(TAG + "Resource missing from stock package, using synthetic ID: "
                    + key + " -> 0x" + Integer.toHexString(synthetic));
        }
    }

    private static boolean isOverrideEnabled(String type, String name) {
        HookConfig cfg = ConfigStore.get();
        if ("bool".equals(type)) {
            return Boolean.TRUE.equals(cfg.bools.get(name));
        }
        if ("integer".equals(type)) {
            return cfg.integers.containsKey(name);
        }
        if ("dimen".equals(type)) {
            return cfg.dimens.containsKey(name);
        }
        return false;
    }

    private static synchronized Registry registry(Resources res) {
        Registry registry = REGISTRIES.get(res);
        if (registry == null) {
            registry = new Registry(res);
            REGISTRIES.put(res, registry);
        }
        return registry;
    }

    private static final class Registry {
        private final Resources res;
        private final Map<Integer, String> bools = new HashMap<>();
        private final Map<Integer, String> integers = new HashMap<>();
        private final Map<Integer, String> dimens = new HashMap<>();
        private boolean loaded = false;

        Registry(Resources res) {
            this.res = res;
        }

        private synchronized void ensureLoaded() {
            if (loaded) {
                return;
            }
            loaded = true;

            Boolean previous = RESOLVING.get();
            RESOLVING.set(Boolean.TRUE);
            try {
                for (String name : PrefsSpec.BOOL_RESOURCES) {
                    int id = res.getIdentifier(name, "bool", TARGET_PACKAGE);
                    if (id != 0) {
                        bools.put(id, name);
                    }
                }
                int intId = res.getIdentifier(PrefsSpec.INT_RESOURCE, "integer", TARGET_PACKAGE);
                if (intId != 0) {
                    integers.put(intId, PrefsSpec.INT_RESOURCE);
                }
                for (String name : PrefsSpec.DIMEN_DEFAULTS.keySet()) {
                    int id = res.getIdentifier(name, "dimen", TARGET_PACKAGE);
                    if (id != 0) {
                        dimens.put(id, name);
                    }
                }
                if (!bools.isEmpty() || !integers.isEmpty() || !dimens.isEmpty()) {
                    if (!loggedResolvedIds) {
                        loggedResolvedIds = true;
                        XposedBridge.log(TAG + "Resource IDs: bool=" + bools
                                + " integer=" + integers + " dimen=" + dimens);
                    }
                }
            } catch (Throwable t) {
                XposedBridge.log(TAG + "Could not resolve resource IDs: " + t);
            } finally {
                RESOLVING.set(previous);
            }
        }

        synchronized void registerByName(String type, String name, int id) {
            if ("bool".equals(type) && PrefsSpec.isBoolResource(name)) {
                bools.put(id, name);
            } else if ("integer".equals(type) && PrefsSpec.INT_RESOURCE.equals(name)) {
                integers.put(id, name);
            } else if ("dimen".equals(type) && PrefsSpec.isDimenResource(name)) {
                dimens.put(id, name);
            }
        }

        String boolNameForId(int id) {
            String synthetic = SYNTHETIC_BOOLS.get(id);
            if (synthetic != null) {
                return synthetic;
            }
            ensureLoaded();
            synchronized (this) {
                return bools.get(id);
            }
        }

        String intNameForId(int id) {
            String synthetic = SYNTHETIC_INTS.get(id);
            if (synthetic != null) {
                return synthetic;
            }
            ensureLoaded();
            synchronized (this) {
                return integers.get(id);
            }
        }

        String dimenNameForId(int id) {
            String synthetic = SYNTHETIC_DIMENS.get(id);
            if (synthetic != null) {
                return synthetic;
            }
            ensureLoaded();
            synchronized (this) {
                return dimens.get(id);
            }
        }
    }
}
