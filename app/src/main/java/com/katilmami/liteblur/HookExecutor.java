package com.katilmami.liteblur;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.robv.android.xposed.XposedBridge;

/**
 * Runs reflection and method hooking off the SystemUI main thread.
 * Hook installation must never block ClassLoader.loadClass or plugin loading.
 */
final class HookExecutor {

    private static final String TAG = "[LiteBlur] ";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "LiteBlur-hook-installer");
        thread.setDaemon(true);
        return thread;
    });

    private HookExecutor() {
    }

    static void execute(Runnable task) {
        EXECUTOR.execute(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                XposedBridge.log(TAG + "Background hook task failed: " + t);
            }
        });
    }
}
