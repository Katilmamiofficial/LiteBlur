package com.katilmami.liteblur;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.view.animation.DecelerateInterpolator;

import java.util.LinkedHashMap;
import java.util.Map;

public class MainActivity extends Activity {

    private SharedPreferences prefs;
    private boolean updatingUi = false;

    private TextView activePreset;
    private View presetBasic;
    private View presetAnimation;

    private static final int REQUEST_SETTINGS = 1;

    private final Map<String, MaterialSwitch> boolSwitches = new LinkedHashMap<>();
    private MaterialSwitch intSwitch;
    private final Map<String, MaterialSwitch> dimenSwitches = new LinkedHashMap<>();
    private final Map<String, EditText> dimenValues = new LinkedHashMap<>();
    private MaterialSwitch animSwitch;
    private MaterialSwitch powerMenuBlurSwitch;
    private String lastPresetLabel;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(ThemeHelper.wrap(LocaleHelper.wrap(newBase)));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = openPrefs();
        if (!prefs.contains(PrefsSpec.KEY_INITIALIZED)) {
            writePreset(false);
        }

        activePreset = findViewById(R.id.active_preset);
        presetBasic = findViewById(R.id.preset_basic);
        presetAnimation = findViewById(R.id.preset_animation);

        buildBoolRows();
        buildIntRow();
        buildDimenRows();
        buildAnimRow();
        buildPowerMenuBlurRow();
        hideLastDivider(findViewById(R.id.container_int));
        hideLastDivider(findViewById(R.id.container_dimens));
        hideLastDivider(findViewById(R.id.container_anim));
        hideLastDivider(findViewById(R.id.container_power_menu));

        presetBasic.setOnClickListener(v -> {
            writePreset(false);
            refreshUiFromPrefs();
        });
        presetAnimation.setOnClickListener(v -> {
            writePreset(true);
            refreshUiFromPrefs();
        });

        ImageButton settings = findViewById(R.id.btn_settings);
        settings.setOnClickListener(v -> startActivityForResult(
                new Intent(this, SettingsActivity.class), REQUEST_SETTINGS));

        Button reset = findViewById(R.id.btn_reset);
        reset.setOnClickListener(v -> {
            writePreset(false);
            refreshUiFromPrefs();
            Toast.makeText(this, R.string.toast_basic_applied, Toast.LENGTH_SHORT).show();
        });

        Button restart = findViewById(R.id.btn_restart);
        restart.setOnClickListener(v -> restartSystemUi());

        refreshUiFromPrefs();
    }

    private SharedPreferences openPrefs() {
        try {
            return getSharedPreferences(PrefsSpec.PREFS_NAME, Context.MODE_WORLD_READABLE);
        } catch (Throwable t) {
            return getSharedPreferences(PrefsSpec.PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_SETTINGS && resultCode == RESULT_OK) {
            recreate();
        }
    }

    // ---------------------------------------------------------------- rows

    private void buildBoolRows() {
        LinearLayout container = findViewById(R.id.container_bools);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (String name : PrefsSpec.BOOL_RESOURCES) {
            View row = inflater.inflate(R.layout.row_toggle, container, false);
            TextView title = row.findViewById(R.id.row_title);
            TextView desc = row.findViewById(R.id.row_desc);
            MaterialSwitch sw = row.findViewById(R.id.row_switch);

            int titleRes = boolTitleRes(name);
            if (titleRes != 0) {
                title.setText(titleRes);
            } else {
                title.setText(name);
            }
            int descRes = boolDescRes(name);
            if (descRes != 0) {
                desc.setText(descRes);
            } else {
                desc.setText(R.string.bool_default_desc);
            }
            bindToggleRow(row, sw, title, desc);
            sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingUi) {
                    return;
                }
                prefs.edit().putBoolean(PrefsSpec.boolKey(name), isChecked).apply();
                refreshPresetIndicator();
            });

            boolSwitches.put(name, sw);
            container.addView(row);
        }
    }

    private void buildIntRow() {
        LinearLayout container = findViewById(R.id.container_int);
        View row = LayoutInflater.from(this).inflate(R.layout.row_toggle, container, false);
        TextView title = row.findViewById(R.id.row_title);
        TextView desc = row.findViewById(R.id.row_desc);
        intSwitch = row.findViewById(R.id.row_switch);

        title.setText(R.string.int_title);
        desc.setText(R.string.int_desc);
        bindToggleRow(row, intSwitch, title, desc);
        intSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingUi) {
                return;
            }
            prefs.edit().putBoolean(PrefsSpec.intKey(), isChecked).apply();
            refreshPresetIndicator();
        });

        container.addView(row);
    }

    private void buildDimenRows() {
        LinearLayout container = findViewById(R.id.container_dimens);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (Map.Entry<String, Integer> entry : PrefsSpec.DIMEN_DEFAULTS.entrySet()) {
            final String name = entry.getKey();
            final int defaultPx = entry.getValue();

            View row = inflater.inflate(R.layout.row_dimen, container, false);
            TextView title = row.findViewById(R.id.row_title);
            TextView desc = row.findViewById(R.id.row_desc);
            EditText value = row.findViewById(R.id.row_value);
            MaterialSwitch sw = row.findViewById(R.id.row_switch);
            value.setSaveEnabled(false);

            int titleRes = dimenTitleRes(name);
            if (titleRes != 0) {
                title.setText(titleRes);
            } else {
                title.setText(name);
            }
            int descRes = dimenDescRes(name);
            desc.setText(getString(R.string.dimen_desc,
                    descRes != 0 ? getString(descRes) : "", defaultPx));
            sw.setContentDescription(title.getText() + ", " + desc.getText());

            sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingUi) {
                    return;
                }
                prefs.edit().putBoolean(PrefsSpec.dimenEnabledKey(name), isChecked).apply();
                value.setEnabled(isChecked);
                value.setAlpha(isChecked ? 1f : 0.38f);
                refreshPresetIndicator();
            });

            value.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (updatingUi) {
                        return;
                    }
                    Integer parsed = parsePx(s.toString());
                    if (parsed != null) {
                        prefs.edit().putInt(PrefsSpec.dimenValueKey(name), parsed).apply();
                        refreshPresetIndicator();
                    }
                }
            });

            value.setOnFocusChangeListener((v, hasFocus) -> {
                if (!hasFocus) {
                    Integer parsed = parsePx(value.getText().toString());
                    if (parsed == null) {
                        int saved = prefs.getInt(PrefsSpec.dimenValueKey(name), defaultPx);
                        updatingUi = true;
                        value.setText(String.valueOf(saved));
                        updatingUi = false;
                    }
                }
            });

            dimenSwitches.put(name, sw);
            dimenValues.put(name, value);
            container.addView(row);
        }
    }

    private void buildAnimRow() {
        LinearLayout container = findViewById(R.id.container_anim);
        View row = LayoutInflater.from(this).inflate(R.layout.row_toggle, container, false);
        TextView title = row.findViewById(R.id.row_title);
        TextView desc = row.findViewById(R.id.row_desc);
        animSwitch = row.findViewById(R.id.row_switch);

        title.setText(R.string.anim_title);
        desc.setText(R.string.anim_desc);
        bindToggleRow(row, animSwitch, title, desc);
        animSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingUi) {
                return;
            }
            prefs.edit().putBoolean(PrefsSpec.KEY_ANIM_FULL, isChecked).apply();
            refreshPresetIndicator();
        });

        container.addView(row);
    }

    private void buildPowerMenuBlurRow() {
        LinearLayout container = findViewById(R.id.container_power_menu);
        View row = LayoutInflater.from(this).inflate(R.layout.row_toggle, container, false);
        TextView title = row.findViewById(R.id.row_title);
        TextView desc = row.findViewById(R.id.row_desc);
        powerMenuBlurSwitch = row.findViewById(R.id.row_switch);

        title.setText(R.string.power_menu_blur_title);
        desc.setText(R.string.power_menu_blur_desc);
        bindToggleRow(row, powerMenuBlurSwitch, title, desc);
        powerMenuBlurSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingUi) {
                return;
            }
            prefs.edit().putBoolean(PrefsSpec.KEY_POWER_MENU_BLUR, isChecked).apply();
            refreshPresetIndicator();
        });

        container.addView(row);
    }

    // ---------------------------------------------------------------- state

    private void writePreset(boolean animation) {
        SharedPreferences.Editor e = prefs.edit();
        e.putBoolean(PrefsSpec.KEY_INITIALIZED, true);
        for (String name : PrefsSpec.BOOL_RESOURCES) {
            e.putBoolean(PrefsSpec.boolKey(name), true);
        }
        e.putBoolean(PrefsSpec.intKey(), true);
        for (Map.Entry<String, Integer> entry : PrefsSpec.DIMEN_DEFAULTS.entrySet()) {
            e.putBoolean(PrefsSpec.dimenEnabledKey(entry.getKey()), true);
            e.putInt(PrefsSpec.dimenValueKey(entry.getKey()), entry.getValue());
        }
        e.putBoolean(PrefsSpec.KEY_ANIM_FULL, animation);
        e.putBoolean(PrefsSpec.KEY_POWER_MENU_BLUR, true);
        e.apply();
    }

    private void refreshUiFromPrefs() {
        updatingUi = true;
        for (Map.Entry<String, MaterialSwitch> entry : boolSwitches.entrySet()) {
            entry.getValue().setChecked(prefs.getBoolean(PrefsSpec.boolKey(entry.getKey()), true));
        }
        intSwitch.setChecked(prefs.getBoolean(PrefsSpec.intKey(), true));
        for (Map.Entry<String, MaterialSwitch> entry : dimenSwitches.entrySet()) {
            String name = entry.getKey();
            boolean enabled = prefs.getBoolean(PrefsSpec.dimenEnabledKey(name), true);
            entry.getValue().setChecked(enabled);
            EditText value = dimenValues.get(name);
            value.setEnabled(enabled);
            value.setAlpha(enabled ? 1f : 0.38f);
            int px = prefs.getInt(PrefsSpec.dimenValueKey(name), PrefsSpec.DIMEN_DEFAULTS.get(name));
            value.setText(String.valueOf(px));
        }
        animSwitch.setChecked(prefs.getBoolean(PrefsSpec.KEY_ANIM_FULL, false));
        powerMenuBlurSwitch.setChecked(prefs.getBoolean(PrefsSpec.KEY_POWER_MENU_BLUR, true));
        updatingUi = false;
        refreshPresetIndicator();
    }

    private void refreshPresetIndicator() {
        boolean allBasicOn = true;
        for (String name : PrefsSpec.BOOL_RESOURCES) {
            if (!prefs.getBoolean(PrefsSpec.boolKey(name), true)) {
                allBasicOn = false;
            }
        }
        if (!prefs.getBoolean(PrefsSpec.intKey(), true)) {
            allBasicOn = false;
        }
        boolean dimenDefault = true;
        for (Map.Entry<String, Integer> entry : PrefsSpec.DIMEN_DEFAULTS.entrySet()) {
            String name = entry.getKey();
            if (!prefs.getBoolean(PrefsSpec.dimenEnabledKey(name), true)
                    || prefs.getInt(PrefsSpec.dimenValueKey(name), entry.getValue()) != entry.getValue()) {
                dimenDefault = false;
            }
        }
        boolean anim = prefs.getBoolean(PrefsSpec.KEY_ANIM_FULL, false);
        if (!prefs.getBoolean(PrefsSpec.KEY_POWER_MENU_BLUR, true)) {
            allBasicOn = false;
        }

        String label;
        boolean basicSelected = false;
        boolean animationSelected = false;
        boolean custom = false;
        if (allBasicOn && dimenDefault && !anim) {
            label = getString(R.string.preset_basic);
            basicSelected = true;
        } else if (allBasicOn && dimenDefault && anim) {
            label = getString(R.string.preset_animation);
            animationSelected = true;
        } else {
            label = getString(R.string.preset_custom);
            custom = true;
        }

        boolean animateChange = lastPresetLabel != null && !label.equals(lastPresetLabel);
        lastPresetLabel = label;

        activePreset.setText(label);
        if (custom) {
            activePreset.setBackgroundResource(R.drawable.bg_pill_custom);
            activePreset.setTextColor(getColor(R.color.on_secondary_container));
        } else {
            activePreset.setBackgroundResource(R.drawable.bg_pill);
            activePreset.setTextColor(getColor(R.color.on_primary));
        }
        if (animateChange) {
            activePreset.animate().cancel();
            activePreset.setScaleX(0.92f);
            activePreset.setScaleY(0.92f);
            activePreset.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
        presetBasic.setSelected(basicSelected);
        presetAnimation.setSelected(animationSelected);
    }

    // ---------------------------------------------------------------- helpers

    private void bindToggleRow(View row, MaterialSwitch sw, TextView title, TextView desc) {
        sw.setContentDescription(title.getText() + ", " + desc.getText());
        View content = row.findViewById(R.id.row_content);
        if (content != null) {
            content.setOnClickListener(v -> sw.toggle());
            content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
    }

    private static void hideLastDivider(LinearLayout container) {
        int count = container.getChildCount();
        if (count == 0) {
            return;
        }
        View divider = container.getChildAt(count - 1).findViewById(R.id.row_divider);
        if (divider != null) {
            divider.setVisibility(View.GONE);
        }
    }

    private static Integer parsePx(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        if (s.isEmpty() || s.length() > 3) {
            return null;
        }
        try {
            int v = Integer.parseInt(s);
            if (v < 0 || v > 400) {
                return null;
            }
            return v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int boolTitleRes(String name) {
        switch (name) {
            case "config_switch_sim_locked_tips":
                return R.string.bool_config_switch_sim_locked_tips;
            case "force_shade_low_end_anim":
                return R.string.bool_force_shade_low_end_anim;
            case "shade_screenshot_blur":
                return R.string.bool_shade_screenshot_blur;
            case "status_bar_separate_data_and_voice":
                return R.string.bool_status_bar_separate_data_and_voice;
            default:
                return 0;
        }
    }

    private static int boolDescRes(String name) {
        switch (name) {
            case "config_switch_sim_locked_tips":
                return R.string.bool_config_switch_sim_locked_tips_desc;
            case "force_shade_low_end_anim":
                return R.string.bool_force_shade_low_end_anim_desc;
            case "shade_screenshot_blur":
                return R.string.bool_shade_screenshot_blur_desc;
            case "status_bar_separate_data_and_voice":
                return R.string.bool_status_bar_separate_data_and_voice_desc;
            default:
                return 0;
        }
    }

    private static int dimenDescRes(String name) {
        switch (name) {
            case "rounded_corner_content_padding":
                return R.string.dimen_rounded_corner_content_padding_desc;
            case "status_bar_padding_top":
                return R.string.dimen_status_bar_padding_top_desc;
            default:
                return 0;
        }
    }

    private static int dimenTitleRes(String name) {
        switch (name) {
            case "rounded_corner_content_padding":
                return R.string.dimen_rounded_corner_content_padding;
            case "status_bar_padding_top":
                return R.string.dimen_status_bar_padding_top;
            default:
                return 0;
        }
    }

    private void restartSystemUi() {
        Toast.makeText(this, R.string.toast_restarting, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String message;
            try {
                String uid = runSu("id -u").trim();
                if (!"0".equals(uid)) {
                    message = getString(R.string.error_root_denied);
                } else {
                    // Linux truncates comm to 15 characters, so killall does not
                    // match "com.android.systemui". Use pkill -f against the full
                    // cmdline first, then killall with the truncated comm name.
                    runSu("if command -v pkill >/dev/null 2>&1; then "
                            + "pkill -9 -f 'com\\.android\\.systemui' >/dev/null 2>&1; fi; "
                            + "killall -9 com.android.sys >/dev/null 2>&1; true");
                    message = getString(R.string.toast_restarted);
                }
            } catch (Throwable t) {
                String detail = t.getMessage();
                String reason = t.getClass().getSimpleName()
                        + (detail == null ? "" : " (" + detail + ")");
                message = getString(R.string.error_root_command, reason);
            }
            final String result = message;
            runOnUiThread(() -> Toast.makeText(this, result, Toast.LENGTH_LONG).show());
        }).start();
    }

    /** Locations where the su binary may live across root solutions. */
    private static final String[] SU_CANDIDATES = {
            "/system/bin/su",
            "/system/xbin/su",
            "/system_ext/bin/su",
            "/sbin/su",
            "/su/bin/su",
            "/debug_ramdisk/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su",
            "/data/adb/magisk/su",
            "su"
    };

    /** Runs a command in a root shell and returns stdout. */
    private static String runSu(String command) throws Exception {
        Exception lastError = null;
        boolean triedAny = false;
        for (String su : SU_CANDIDATES) {
            if (!"su".equals(su) && !new java.io.File(su).exists()) {
                continue;
            }
            triedAny = true;
            try {
                Process process = new ProcessBuilder(su, "-c", command).start();
                String stdout = readStream(process.getInputStream());
                readStream(process.getErrorStream());
                process.waitFor();
                return stdout;
            } catch (java.io.IOException e) {
                lastError = e;
            }
        }
        if (lastError != null) {
            throw lastError;
        }
        throw new java.io.IOException(triedAny
                ? "su could not be executed"
                : "no su binary found on device");
    }

    private static String readStream(java.io.InputStream in) throws java.io.IOException {
        StringBuilder sb = new StringBuilder();
        byte[] buffer = new byte[1024];
        int n;
        while ((n = in.read(buffer)) != -1) {
            sb.append(new String(buffer, 0, n, java.nio.charset.StandardCharsets.UTF_8));
        }
        return sb.toString();
    }
}
