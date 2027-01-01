package com.katilmami.liteblur;

import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BlendMode;
import android.graphics.BlendModeColorFilter;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Adds a static, screenshot-based blur behind the HyperOS power menu.
 *
 * On low-end devices the stock SliderView/BlurUtils code paints a solid gray
 * background instead of blurring. Here the screen is captured right before
 * the power-menu dialog is shown and inserted behind the existing dark scrim
 * and slider. The rendering mirrors HyperOS 2 Control Center's static
 * screenshot blur (the same pipeline enabled by LiteBlur's
 * shade_screenshot_blur resource): half-resolution capture with blur radius
 * 75 capture pixels (150 screen pixels) and a 30% #555555 SRC_ATOP tint.
 * When the capture-time blur/tint APIs are unavailable, the same look is
 * produced with a RenderEffect blur of radius 150 and the same tint. If
 * capture is unavailable the stock background is left untouched.
 *
 * The capture is requested synchronously while the power-menu window has not
 * been added yet. Blocking the main thread for that short WindowManager call
 * guarantees that the screenshot cannot contain the power menu itself; the
 * expensive bitmap conversion and blur run on a worker thread.
 */
final class PowerMenuBlurHook {

    private static final String TAG = "[LiteBlur] ";
    private static final String SHOW_DIALOG = "showDialog";
    private static final String GLOBAL_ACTIONS_CLASS =
            "com.android.systemui.miui.globalactions.MiuiGlobalActionsDialog";
    private static final String BLUR_TAG = "liteblur_power_menu_blur";
    private static final String READ_FRAME_BUFFER = "android.permission.READ_FRAME_BUFFER";
    private static final float CAPTURE_SCALE = 0.5f;
    private static final int MAX_BITMAP_DIMEN = 600;
    private static final long FADE_IN_MS = 220L;

    // HyperOS 2 Control Center screenshot-blur values
    // (ScreenshotDrawableHelper and ShadeSolidBackgroundController):
    // DEBUG_SCALE=2 (frameScale 0.5), DEBUG_SCREENSHOT_BLUR_RATIO=150,
    // capture blur radius = 150 / 2 = 75, tint 0x4D555555 with SRC_ATOP.
    private static final float BLUR_RADIUS = 150f;
    private static final int CAPTURE_BLUR_RADIUS = 75;
    private static final int TINT_COLOR = 0x4D555555;

    private static final Object LOCK = new Object();
    private static final Set<Class<?>> attemptedClasses = new HashSet<>();
    private static final AtomicInteger GENERATION = new AtomicInteger();
    private static final AtomicBoolean failureLogged = new AtomicBoolean(false);
    private static final AtomicBoolean appliedLogged = new AtomicBoolean(false);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "LiteBlur-power-menu-blur");
        thread.setDaemon(true);
        return thread;
    });

    private PowerMenuBlurHook() {
    }

    static void install(ClassLoader classLoader) {
        if (classLoader == null) {
            return;
        }
        try {
            install(Class.forName(GLOBAL_ACTIONS_CLASS, false, classLoader));
        } catch (Throwable ignored) {
            // Not loaded/present yet; ClassLoadHook will catch it when it loads.
        }
    }

    static boolean isCandidateName(String className) {
        if (className == null || !className.endsWith("GlobalActionsDialog")) {
            return false;
        }
        return className.startsWith("com.android.systemui.")
                || className.startsWith("miui.systemui.");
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

    private static void scanAndHook(Class<?> clazz) {
        try {
            Field rootField = null;
            Field dialogField = null;
            Field contextField = null;
            Method showDialog = null;

            for (Field field : clazz.getDeclaredFields()) {
                if ("mRoot".equals(field.getName())) {
                    rootField = field;
                } else if ("mDialog".equals(field.getName())) {
                    dialogField = field;
                } else if ("mContext".equals(field.getName())) {
                    contextField = field;
                }
            }
            for (Method method : clazz.getDeclaredMethods()) {
                if (SHOW_DIALOG.equals(method.getName()) && method.getParameterCount() == 0) {
                    showDialog = method;
                }
            }

            if (rootField == null || dialogField == null || showDialog == null) {
                XposedBridge.log(TAG + clazz.getName()
                        + " does not expose the expected power-menu fields; blur skipped.");
                return;
            }

            rootField.setAccessible(true);
            dialogField.setAccessible(true);
            if (contextField != null) {
                contextField.setAccessible(true);
            }
            final Field root = rootField;
            final Field dialog = dialogField;
            final Field context = contextField;

            XposedBridge.hookMethod(showDialog, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        onShowDialog(param.thisObject, root, dialog, context);
                    } catch (Throwable t) {
                        logFailureOnce("could not start capture: " + t);
                    }
                }
            });
            XposedBridge.log(TAG + clazz.getName() + ".showDialog hooked for power menu blur.");
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Power menu blur hook failed ("
                    + clazz.getName() + "): " + t);
        }
    }

    private static void onShowDialog(Object instance, Field rootField, Field dialogField,
                                     Field contextField) throws Exception {
        if (!ConfigStore.get().powerMenuBlur) {
            return;
        }

        Object currentDialog = dialogField.get(instance);
        if (currentDialog instanceof Dialog && ((Dialog) currentDialog).isShowing()) {
            return;
        }

        if (!hasCapturePermission(instance, contextField)) {
            logFailureOnce("READ_FRAME_BUFFER is not granted");
            return;
        }

        final int generation = GENERATION.incrementAndGet();

        // Capture now, while the power-menu window has not been added yet, so
        // the screenshot shows exactly what was behind the menu.
        final CaptureResult capture = captureScreenshot(instance, contextField);
        if (capture == null || capture.bitmap == null) {
            logFailureOnce("screenshot capture returned no bitmap");
            return;
        }
        final Bitmap screenshot = capture.bitmap;
        final boolean captureEffectsApplied = capture.captureEffectsApplied;

        WORKER.execute(() -> {
            if (generation != GENERATION.get()) {
                screenshot.recycle();
                return;
            }
            Bitmap prepared = scaleForBlur(screenshot);
            if (prepared == null) {
                logFailureOnce("could not scale screenshot");
                return;
            }
            if (generation != GENERATION.get()) {
                prepared.recycle();
                return;
            }
            // Posted from the worker while the main thread is still inside
            // showDialog(); this runs only after the dialog is shown.
            MAIN.post(() -> applyBlur(instance, rootField, dialogField, generation,
                    prepared, captureEffectsApplied));
        });
    }

    private static final class CaptureResult {
        final Bitmap bitmap;
        final boolean captureEffectsApplied;

        CaptureResult(Bitmap bitmap, boolean captureEffectsApplied) {
            this.bitmap = bitmap;
            this.captureEffectsApplied = captureEffectsApplied;
        }
    }

    private static boolean hasCapturePermission(Object instance, Field contextField) {
        if (contextField == null) {
            // Field moved/renamed; try the capture and let the API decide.
            return true;
        }
        try {
            Object value = contextField.get(instance);
            if (value instanceof Context) {
                return ((Context) value).checkSelfPermission(READ_FRAME_BUFFER)
                        == PackageManager.PERMISSION_GRANTED;
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    private static CaptureResult captureScreenshot(Object instance, Field contextField) {
        try {
            Class<?> screenCapture = Class.forName("android.window.ScreenCapture");
            Class<?> captureArgsClass = Class.forName(
                    "android.window.ScreenCapture$CaptureArgs");
            Class<?> builderClass = Class.forName(
                    "android.window.ScreenCapture$CaptureArgs$Builder");
            Class<?> listenerClass = Class.forName(
                    "android.window.ScreenCapture$ScreenCaptureListener");
            Class<?> syncListenerClass = Class.forName(
                    "android.window.ScreenCapture$SynchronousScreenCaptureListener");

            Context context = getContext(instance, contextField);
            Rect crop = getCaptureBounds(context);

            Object builder;
            boolean captureEffectsApplied;
            try {
                builder = buildCaptureArgs(builderClass, crop, true);
                captureEffectsApplied = true;
            } catch (Throwable captureEffectsError) {
                // Match ShadeSolidBackgroundController: if either capture-time
                // effect API is missing, fall back to the RenderEffect chain.
                builder = buildCaptureArgs(builderClass, crop, false);
                captureEffectsApplied = false;
            }
            Object captureArgs = builderClass.getMethod("build").invoke(builder);

            Object listener = screenCapture.getMethod("createSyncCaptureListener")
                    .invoke(null);

            Class<?> windowManagerGlobal = Class.forName(
                    "android.view.WindowManagerGlobal");
            Object windowManager = windowManagerGlobal
                    .getMethod("getWindowManagerService").invoke(null);
            Class<?> windowManagerInterface = Class.forName(
                    "android.view.IWindowManager");
            Method captureDisplay = windowManagerInterface.getMethod(
                    "captureDisplay", int.class, captureArgsClass, listenerClass);

            // One-way call: returns immediately, the listener blocks until the
            // (already downscaled) capture is produced.
            captureDisplay.invoke(windowManager, 0, captureArgs, listener);
            Object buffer = syncListenerClass.getMethod("getBuffer").invoke(listener);
            Bitmap screenshot = bufferToSoftwareBitmap(buffer);
            if (screenshot != null) {
                return new CaptureResult(screenshot, captureEffectsApplied);
            }
        } catch (Throwable ignored) {
        }

        // Very old fallback, kept only in case the WindowManager capture API
        // is unavailable on a particular build.
        return new CaptureResult(captureLegacySurfaceControl(), false);
    }

    private static Context getContext(Object instance, Field contextField) {
        if (contextField != null) {
            try {
                Object value = contextField.get(instance);
                if (value instanceof Context) {
                    return (Context) value;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Rect getCaptureBounds(Context context) {
        if (context != null) {
            try {
                WindowManager windowManager = (WindowManager) context
                        .getSystemService(Context.WINDOW_SERVICE);
                if (windowManager != null) {
                    WindowMetrics metrics = windowManager.getCurrentWindowMetrics();
                    if (metrics != null && metrics.getBounds() != null) {
                        return new Rect(metrics.getBounds());
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        DisplayMetrics metrics = Resources.getSystem().getDisplayMetrics();
        return new Rect(0, 0, metrics.widthPixels, metrics.heightPixels);
    }

    private static Object buildCaptureArgs(Class<?> builderClass, Rect crop,
                                           boolean applyCaptureEffects) throws Exception {
        Constructor<?> builderCtor = builderClass.getDeclaredConstructor();
        builderCtor.setAccessible(true);
        Object builder = builderCtor.newInstance();

        // These match ScreenshotDrawableHelper's capture arguments on
        // HyperOS 2: crop to the display bounds, skip system bar layers and
        // capture at half resolution.
        tryInvokeBuilder(builderClass, builder, "setSourceCrop",
                new Class<?>[]{Rect.class}, crop);
        tryInvokeBuilder(builderClass, builder, "setCaptureSecureLayers",
                new Class<?>[]{boolean.class}, true);
        tryInvokeBuilder(builderClass, builder, "setAllowProtected",
                new Class<?>[]{boolean.class}, true);
        tryInvokeBuilder(builderClass, builder, "setCaptureMode",
                new Class<?>[]{int.class}, 1);
        tryInvokeBuilder(builderClass, builder, "setExcludeOrIncludeLayerNames",
                new Class<?>[]{String[].class},
                (Object) new String[]{"NavigationBar0#", "StatusBar#"});
        builderClass.getMethod("setFrameScale", float.class)
                .invoke(builder, CAPTURE_SCALE);

        if (applyCaptureEffects) {
            Method blurMethod = findDeclaredMethod(builderClass,
                    "setCaptureBlurRadius", int.class);
            Method blendsMethod = findDeclaredMethod(builderClass,
                    "setCaptureBlends", ArrayList.class);
            if (blurMethod == null || blendsMethod == null) {
                throw new NoSuchMethodException("capture blur/tint APIs unavailable");
            }
            blurMethod.setAccessible(true);
            blendsMethod.setAccessible(true);
            blurMethod.invoke(builder, CAPTURE_BLUR_RADIUS);

            ArrayList<Point> blends = new ArrayList<>();
            blends.add(new Point(BlendMode.SRC_ATOP.ordinal(), TINT_COLOR));
            blendsMethod.invoke(builder, blends);
        }
        return builder;
    }

    private static Method findDeclaredMethod(Class<?> clazz, String name,
                                             Class<?>... parameterTypes) {
        try {
            return clazz.getDeclaredMethod(name, parameterTypes);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void tryInvokeBuilder(Class<?> builderClass, Object builder,
                                         String name, Class<?>[] types,
                                         Object... args) {
        try {
            Method method = builderClass.getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(builder, args);
        } catch (Throwable ignored) {
        }
    }

    private static Bitmap captureLegacySurfaceControl() {
        try {
            Class<?> surfaceControl = Class.forName("android.view.SurfaceControl");
            DisplayMetrics metrics = android.content.res.Resources.getSystem()
                    .getDisplayMetrics();
            Method screenshot = surfaceControl.getMethod("screenshot",
                    Rect.class, int.class, int.class, int.class);
            Object result = screenshot.invoke(null, new Rect(),
                    metrics.widthPixels, metrics.heightPixels, 0);
            if (!(result instanceof Bitmap)) {
                return null;
            }
            Bitmap bitmap = (Bitmap) result;
            if (bitmap.getConfig() == Bitmap.Config.ARGB_8888) {
                return bitmap;
            }
            Bitmap software = bitmap.copy(Bitmap.Config.ARGB_8888, false);
            bitmap.recycle();
            return software;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap bufferToSoftwareBitmap(Object buffer) {
        if (buffer == null) {
            return null;
        }
        try {
            Object result = buffer.getClass().getMethod("asBitmap").invoke(buffer);
            if (!(result instanceof Bitmap)) {
                return null;
            }
            Bitmap bitmap = (Bitmap) result;
            if (bitmap.getConfig() == Bitmap.Config.ARGB_8888) {
                return bitmap;
            }
            Bitmap software = bitmap.copy(Bitmap.Config.ARGB_8888, false);
            bitmap.recycle();
            return software;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap scaleForBlur(Bitmap source) {
        if (source == null || source.isRecycled()) {
            return null;
        }
        Bitmap result = null;
        try {
            int sourceWidth = source.getWidth();
            int sourceHeight = source.getHeight();
            if (sourceWidth <= 0 || sourceHeight <= 0) {
                return null;
            }
            float scale = Math.min(1f,
                    (float) MAX_BITMAP_DIMEN / Math.max(sourceWidth, sourceHeight));
            int width = Math.max(1, Math.round(sourceWidth * scale));
            int height = Math.max(1, Math.round(sourceHeight * scale));
            if (width == sourceWidth && height == sourceHeight) {
                result = source;
                return result;
            }
            result = Bitmap.createScaledBitmap(source, width, height, true);
            return result;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (result != source && !source.isRecycled()) {
                source.recycle();
            }
        }
    }

    private static RenderEffect createControlCenterBlurEffect() {
        // Same chain as ShadeSolidBackgroundController's RenderEffect fallback:
        // blur radius 150 followed by 0x4D555555 SRC_ATOP tint.
        RenderEffect blurEffect = RenderEffect.createBlurEffect(
                BLUR_RADIUS, BLUR_RADIUS, Shader.TileMode.CLAMP);
        RenderEffect tintEffect = RenderEffect.createColorFilterEffect(
                new BlendModeColorFilter(TINT_COLOR, BlendMode.SRC_ATOP));
        return RenderEffect.createChainEffect(tintEffect, blurEffect);
    }

    /**
     * Software fallback used only if RenderEffect cannot be applied. It
     * emulates the same blur radius and 0x4D555555 SRC_ATOP tint as the
     * Control Center blur pipeline.
     */
    private static Bitmap blurSoftwareCopy(Bitmap source) {
        try {
            if (source == null || source.isRecycled()) {
                return null;
            }
            int width = source.getWidth();
            int height = source.getHeight();
            if (width <= 0 || height <= 0) {
                return null;
            }

            DisplayMetrics metrics = Resources.getSystem().getDisplayMetrics();
            float screenWidth = Math.max(1, metrics.widthPixels);
            float screenHeight = Math.max(1, metrics.heightPixels);
            float scale = Math.max(width / screenWidth, height / screenHeight);
            int radius = Math.max(1, Math.round(BLUR_RADIUS * scale));

            int[] pixels = new int[width * height];
            source.getPixels(pixels, 0, width, 0, 0, width, height);

            int[] red = new int[pixels.length];
            int[] green = new int[pixels.length];
            int[] blue = new int[pixels.length];
            for (int i = 0; i < pixels.length; i++) {
                int color = pixels[i];
                red[i] = (color >> 16) & 0xFF;
                green[i] = (color >> 8) & 0xFF;
                blue[i] = color & 0xFF;
            }

            blurChannel(red, width, height, radius);
            blurChannel(green, width, height, radius);
            blurChannel(blue, width, height, radius);

            // 0x4D555555 SRC_ATOP: dst * (1 - alpha) + #555555 * alpha.
            float tintAlpha = ((TINT_COLOR >>> 24) & 0xFF) / 255f;
            float tintR = ((TINT_COLOR >> 16) & 0xFF) * tintAlpha;
            float tintG = ((TINT_COLOR >> 8) & 0xFF) * tintAlpha;
            float tintB = (TINT_COLOR & 0xFF) * tintAlpha;
            float dstWeight = 1f - tintAlpha;
            for (int i = 0; i < pixels.length; i++) {
                int r = Math.round(tintR + red[i] * dstWeight);
                int g = Math.round(tintG + green[i] * dstWeight);
                int b = Math.round(tintB + blue[i] * dstWeight);
                pixels[i] = 0xFF000000
                        | (Math.min(255, r) << 16)
                        | (Math.min(255, g) << 8)
                        | Math.min(255, b);
            }

            Bitmap output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            output.setPixels(pixels, 0, width, 0, 0, width, height);
            return output;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Three box-blur passes approximate a Gaussian blur while staying fast on
     * the small downscaled bitmap.
     */
    private static void blurChannel(int[] data, int width, int height, int radius) {
        int length = width * height;
        int[] temp = new int[length];
        int divisor = radius * 2 + 1;

        for (int pass = 0; pass < 3; pass++) {
            for (int y = 0; y < height; y++) {
                int row = y * width;
                int sum = 0;
                for (int x = -radius; x <= radius; x++) {
                    sum += data[row + clamp(x, 0, width - 1)];
                }
                for (int x = 0; x < width; x++) {
                    temp[row + x] = sum / divisor;
                    int outgoing = clamp(x - radius, 0, width - 1);
                    int incoming = clamp(x + radius + 1, 0, width - 1);
                    sum += data[row + incoming] - data[row + outgoing];
                }
            }
            for (int x = 0; x < width; x++) {
                int sum = 0;
                for (int y = -radius; y <= radius; y++) {
                    sum += temp[clamp(y, 0, height - 1) * width + x];
                }
                for (int y = 0; y < height; y++) {
                    data[y * width + x] = sum / divisor;
                    int outgoing = clamp(y - radius, 0, height - 1) * width + x;
                    int incoming = clamp(y + radius + 1, 0, height - 1) * width + x;
                    sum += temp[incoming] - temp[outgoing];
                }
            }
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void applyBlur(Object instance, Field rootField, Field dialogField,
                                  int generation, Bitmap bitmap,
                                  boolean captureEffectsApplied) {
        if (generation != GENERATION.get()) {
            bitmap.recycle();
            return;
        }
        try {
            Object dialogObject = dialogField.get(instance);
            if (!(dialogObject instanceof Dialog) || !((Dialog) dialogObject).isShowing()) {
                bitmap.recycle();
                return;
            }
            Object rootObject = rootField.get(instance);
            if (!(rootObject instanceof ViewGroup)) {
                bitmap.recycle();
                return;
            }

            ViewGroup root = (ViewGroup) rootObject;
            for (int i = root.getChildCount() - 1; i >= 0; i--) {
                View child = root.getChildAt(i);
                if (BLUR_TAG.equals(child.getTag())) {
                    root.removeViewAt(i);
                }
            }

            ImageView image = new ImageView(root.getContext());
            image.setTag(BLUR_TAG);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImageBitmap(bitmap);
            image.setAlpha(0f);
            image.setFocusable(false);
            image.setClickable(false);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            image.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    if (v instanceof ImageView) {
                        Drawable drawable = ((ImageView) v).getDrawable();
                        ((ImageView) v).setImageDrawable(null);
                        if (drawable instanceof BitmapDrawable) {
                            Bitmap b = ((BitmapDrawable) drawable).getBitmap();
                            if (b != null && !b.isRecycled()) {
                                b.recycle();
                            }
                        }
                    }
                }
            });

            boolean renderEffectApplied = false;
            if (!captureEffectsApplied) {
                // The capture already contains the blur/tint when the
                // HyperOS capture-time APIs are available. Otherwise mirror
                // ShadeSolidBackgroundController's RenderEffect fallback.
                try {
                    image.setRenderEffect(createControlCenterBlurEffect());
                    renderEffectApplied = true;
                } catch (Throwable ignored) {
                    // Fall through to the software blur fallback below.
                }
            }

            // Index 0 keeps the blur behind the dark scrim and the slider layout.
            root.addView(image, 0, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            image.animate()
                    .alpha(1f)
                    .setDuration(FADE_IN_MS)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();

            if (captureEffectsApplied) {
                logAppliedOnce("Power menu blur applied (capture 75px + 0x4D555555 tint, "
                        + bitmap.getWidth() + "x" + bitmap.getHeight() + ").");
            } else if (renderEffectApplied) {
                logAppliedOnce("Power menu blur applied (RenderEffect 150 + 0x4D555555 tint, "
                        + bitmap.getWidth() + "x" + bitmap.getHeight() + ").");
            } else {
                applySoftwareFallback(image, bitmap);
            }
        } catch (Throwable t) {
            if (!bitmap.isRecycled()) {
                bitmap.recycle();
            }
            logFailureOnce("could not attach blur view: " + t);
        }
    }

    private static void applySoftwareFallback(ImageView image, Bitmap bitmap) {
        final Bitmap source;
        try {
            source = bitmap.copy(Bitmap.Config.ARGB_8888, false);
        } catch (Throwable t) {
            logFailureOnce("could not prepare software blur: " + t);
            return;
        }
        if (source == null) {
            logFailureOnce("could not prepare software blur");
            return;
        }
        WORKER.execute(() -> {
            Bitmap blurred = blurSoftwareCopy(source);
            source.recycle();
            if (blurred == null) {
                logFailureOnce("software blur produced no bitmap");
                return;
            }
            MAIN.post(() -> {
                if (!image.isAttachedToWindow()) {
                    blurred.recycle();
                    return;
                }
                Drawable old = image.getDrawable();
                image.setImageBitmap(blurred);
                if (old instanceof BitmapDrawable) {
                    Bitmap oldBitmap = ((BitmapDrawable) old).getBitmap();
                    if (oldBitmap != null && oldBitmap != blurred && !oldBitmap.isRecycled()) {
                        oldBitmap.recycle();
                    }
                }
                logAppliedOnce("Power menu blur applied (software "
                        + blurred.getWidth() + "x" + blurred.getHeight() + ").");
            });
        });
    }

    private static void logAppliedOnce(String message) {
        if (appliedLogged.compareAndSet(false, true)) {
            XposedBridge.log(TAG + message + " Same pipeline as Control Center blur.");
        }
    }

    private static void logFailureOnce(String reason) {
        if (failureLogged.compareAndSet(false, true)) {
            XposedBridge.log(TAG + "Power menu blur skipped, stock background kept: " + reason);
        }
    }
}
