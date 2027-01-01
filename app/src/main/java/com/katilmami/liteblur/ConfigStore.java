package com.katilmami.liteblur;

/**
 * Single, thread-safe access to settings in the hook process.
 * Settings are read at process start (while SystemUI/plugin loads).
 */
final class ConfigStore {

    private static volatile HookConfig current;

    private ConfigStore() {
    }

    static void init() {
        current = HookConfig.load();
    }

    static HookConfig get() {
        HookConfig c = current;
        if (c == null) {
            synchronized (ConfigStore.class) {
                c = current;
                if (c == null) {
                    c = HookConfig.load();
                    current = c;
                }
            }
        }
        return c;
    }
}
