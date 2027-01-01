package com.katilmami.liteblur;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Shared constants for the UI, presets and hook side.
 */
final class PrefsSpec {

    static final String MODULE_PACKAGE = "com.katilmami.liteblur";
    static final String PREFS_NAME = "settings";

    static final String KEY_INITIALIZED = "initialized";
    static final String KEY_ANIM_FULL = "anim_force_full";
    static final String KEY_POWER_MENU_BLUR = "power_menu_blur";

    /** SystemUI bool resources (set to true by the mod). */
    static final String[] BOOL_RESOURCES = {
            "config_switch_sim_locked_tips",
            "force_shade_low_end_anim",
            "shade_screenshot_blur",
            "status_bar_separate_data_and_voice"
    };

    /** SystemUI integer resource (set to 0 by the mod). */
    static final String INT_RESOURCE = "force_use_control_panel";

    /** SystemUI dimen resources and their default px values in the mod. */
    static final Map<String, Integer> DIMEN_DEFAULTS;

    static {
        Map<String, Integer> dimen = new LinkedHashMap<>();
        dimen.put("rounded_corner_content_padding", 54);
        dimen.put("status_bar_padding_top", 16);
        DIMEN_DEFAULTS = Collections.unmodifiableMap(dimen);
    }

    private PrefsSpec() {
    }

    static String boolKey(String resName) {
        return "bool_" + resName;
    }

    static String intKey() {
        return "int_" + INT_RESOURCE;
    }

    static String dimenEnabledKey(String resName) {
        return "dimen_on_" + resName;
    }

    static String dimenValueKey(String resName) {
        return "dimen_val_" + resName;
    }

    static boolean isBoolResource(String name) {
        for (String s : BOOL_RESOURCES) {
            if (s.equals(name)) {
                return true;
            }
        }
        return false;
    }

    static boolean isDimenResource(String name) {
        return DIMEN_DEFAULTS.containsKey(name);
    }
}
