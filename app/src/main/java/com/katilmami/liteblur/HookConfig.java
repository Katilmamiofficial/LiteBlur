package com.katilmami.liteblur;

import android.content.SharedPreferences;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import de.robv.android.xposed.XSharedPreferences;

/**
 * Snapshot of settings in the hook process.
 *
 * When prefs are missing, the Basic preset is applied by default:
 * all resource overrides enabled, full animation hook disabled.
 */
final class HookConfig {

    final boolean animForceFull;
    final boolean powerMenuBlur;
    /** bool resource name -> whether override is enabled. */
    final Map<String, Boolean> bools;
    /** integer resource name -> value (when enabled), otherwise null. */
    final Map<String, Integer> integers;
    /** dimen resource name -> px value (when enabled), otherwise null. */
    final Map<String, Integer> dimens;

    private HookConfig(boolean animForceFull,
                       boolean powerMenuBlur,
                       Map<String, Boolean> bools,
                       Map<String, Integer> integers,
                       Map<String, Integer> dimens) {
        this.animForceFull = animForceFull;
        this.powerMenuBlur = powerMenuBlur;
        this.bools = Collections.unmodifiableMap(bools);
        this.integers = Collections.unmodifiableMap(integers);
        this.dimens = Collections.unmodifiableMap(dimens);
    }

    static HookConfig load() {
        XSharedPreferences prefs;
        try {
            prefs = new XSharedPreferences(PrefsSpec.MODULE_PACKAGE, PrefsSpec.PREFS_NAME);
            prefs.reload();
            return from(prefs);
        } catch (Throwable t) {
            de.robv.android.xposed.XposedBridge.log(
                    "[LiteBlur] Could not read settings, using Basic defaults: " + t);
            return defaults();
        }
    }

    private static HookConfig from(SharedPreferences prefs) {
        boolean animFull = prefs.getBoolean(PrefsSpec.KEY_ANIM_FULL, false);
        boolean powerMenuBlur = prefs.getBoolean(PrefsSpec.KEY_POWER_MENU_BLUR, true);

        Map<String, Boolean> bools = new LinkedHashMap<>();
        for (String name : PrefsSpec.BOOL_RESOURCES) {
            bools.put(name, prefs.getBoolean(PrefsSpec.boolKey(name), true));
        }

        Map<String, Integer> integers = new LinkedHashMap<>();
        if (prefs.getBoolean(PrefsSpec.intKey(), true)) {
            integers.put(PrefsSpec.INT_RESOURCE, 0);
        }

        Map<String, Integer> dimens = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : PrefsSpec.DIMEN_DEFAULTS.entrySet()) {
            String name = e.getKey();
            boolean enabled = prefs.getBoolean(PrefsSpec.dimenEnabledKey(name), true);
            if (enabled) {
                int value = prefs.getInt(PrefsSpec.dimenValueKey(name), e.getValue());
                dimens.put(name, value);
            }
        }

        return new HookConfig(animFull, powerMenuBlur, bools, integers, dimens);
    }

    static HookConfig defaults() {
        Map<String, Boolean> bools = new LinkedHashMap<>();
        for (String name : PrefsSpec.BOOL_RESOURCES) {
            bools.put(name, true);
        }
        Map<String, Integer> integers = new LinkedHashMap<>();
        integers.put(PrefsSpec.INT_RESOURCE, 0);
        Map<String, Integer> dimens = new LinkedHashMap<>(PrefsSpec.DIMEN_DEFAULTS);
        return new HookConfig(false, true, bools, integers, dimens);
    }
}
