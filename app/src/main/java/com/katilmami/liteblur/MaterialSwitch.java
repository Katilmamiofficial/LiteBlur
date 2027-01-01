package com.katilmami.liteblur;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;

/**
 * Material 3 style switch drawn by a single view.
 *
 * The platform Switch aligns custom thumb and track drawables from their top
 * edges, which makes a 24dp thumb on a 32dp track look crooked. Drawing both
 * shapes here keeps the thumb perfectly centered, gives it the Material
 * thickness animation and keeps the touch target at 48dp tall.
 */
public class MaterialSwitch extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(MaterialSwitch view, boolean isChecked);
    }

    private static final int TRACK_WIDTH_DP = 52;
    private static final int TRACK_HEIGHT_DP = 32;
    private static final int VIEW_HEIGHT_DP = 48;
    private static final float THUMB_OFF_RADIUS_DP = 10f;
    private static final float THUMB_ON_RADIUS_DP = 12f;
    private static final float THUMB_PRESSED_EXTRA_DP = 3f;
    private static final long TOGGLE_DURATION_MS = 220L;
    private static final long PRESS_DURATION_MS = 120L;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final ArgbEvaluator argbEvaluator = new ArgbEvaluator();

    private final float density;
    private final float trackWidth;
    private final float trackHeight;
    private final float desiredHeight;
    private final float thumbOffRadius;
    private final float thumbOnRadius;
    private final float thumbPressedExtra;

    private final int colorTrackOn;
    private final int colorTrackOff;
    private final int colorTrackOutline;
    private final int colorThumbOn;
    private final int colorThumbOff;

    private boolean checked;
    private float checkedFraction;
    private float pressedFraction;
    private OnCheckedChangeListener listener;
    private ValueAnimator toggleAnimator;
    private ValueAnimator pressAnimator;

    public MaterialSwitch(Context context) {
        this(context, null);
    }

    public MaterialSwitch(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public MaterialSwitch(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = getResources().getDisplayMetrics().density;
        trackWidth = TRACK_WIDTH_DP * density;
        trackHeight = TRACK_HEIGHT_DP * density;
        desiredHeight = VIEW_HEIGHT_DP * density;
        thumbOffRadius = THUMB_OFF_RADIUS_DP * density;
        thumbOnRadius = THUMB_ON_RADIUS_DP * density;
        thumbPressedExtra = THUMB_PRESSED_EXTRA_DP * density;

        colorTrackOn = context.getColor(R.color.primary);
        colorTrackOff = context.getColor(R.color.switch_off);
        colorTrackOutline = context.getColor(R.color.switch_thumb_off);
        colorThumbOn = context.getColor(R.color.on_primary);
        colorThumbOff = context.getColor(R.color.switch_thumb_off);

        setClickable(true);
        setFocusable(true);
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean checked) {
        applyChecked(checked, false, false);
    }

    public void toggle() {
        if (isEnabled()) {
            performClick();
        }
    }

    private void applyChecked(boolean newChecked, boolean animate, boolean notify) {
        boolean changed = checked != newChecked;
        checked = newChecked;

        if (toggleAnimator != null) {
            toggleAnimator.cancel();
            toggleAnimator = null;
        }
        float target = newChecked ? 1f : 0f;
        if (animate && changed) {
            toggleAnimator = ValueAnimator.ofFloat(checkedFraction, target);
            toggleAnimator.setDuration(TOGGLE_DURATION_MS);
            toggleAnimator.setInterpolator(new DecelerateInterpolator(1.6f));
            toggleAnimator.addUpdateListener(animation -> {
                checkedFraction = (float) animation.getAnimatedValue();
                invalidate();
            });
            toggleAnimator.start();
        } else {
            checkedFraction = target;
            invalidate();
        }

        if (notify && changed && listener != null) {
            listener.onCheckedChanged(this, newChecked);
        }
        if (changed) {
            sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        applyChecked(!checked, true, true);
        return true;
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (pressAnimator != null) {
            pressAnimator.cancel();
            pressAnimator = null;
        }
        float target = pressed ? 1f : 0f;
        pressAnimator = ValueAnimator.ofFloat(pressedFraction, target);
        pressAnimator.setDuration(PRESS_DURATION_MS);
        pressAnimator.addUpdateListener(animation -> {
            pressedFraction = (float) animation.getAnimatedValue();
            invalidate();
        });
        pressAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (toggleAnimator != null) {
            toggleAnimator.cancel();
            toggleAnimator = null;
        }
        if (pressAnimator != null) {
            pressAnimator.cancel();
            pressAnimator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = resolveSize(Math.round(trackWidth), widthMeasureSpec);
        int height = resolveSize(Math.round(desiredHeight), heightMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        float left = (width - trackWidth) / 2f;
        float top = (height - trackHeight) / 2f;
        float corner = trackHeight / 2f;
        float fraction = checkedFraction;

        trackRect.set(left, top, left + trackWidth, top + trackHeight);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(colorTrackOff, colorTrackOn, fraction));
        canvas.drawRoundRect(trackRect, corner, corner, paint);

        if (fraction < 0.995f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(density);
            paint.setColor(blend(colorTrackOutline, colorTrackOn, fraction));
            float inset = density / 2f;
            canvas.drawRoundRect(
                    left + inset, top + inset,
                    left + trackWidth - inset, top + trackHeight - inset,
                    corner, corner, paint);
        }

        float thumbRadius = thumbOffRadius
                + (thumbOnRadius - thumbOffRadius) * fraction
                + pressedFraction * thumbPressedExtra;
        float startX = left + trackHeight / 2f;
        float endX = left + trackWidth - trackHeight / 2f;
        float centerX = startX + (endX - startX) * fraction;
        float centerY = top + trackHeight / 2f;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(colorThumbOff, colorThumbOn, fraction));
        canvas.drawCircle(centerX, centerY, thumbRadius, paint);
    }

    private int blend(int from, int to, float fraction) {
        return (Integer) argbEvaluator.evaluate(fraction, from, to);
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return "android.widget.Switch";
    }

    @Override
    public void onInitializeAccessibilityEvent(AccessibilityEvent event) {
        super.onInitializeAccessibilityEvent(event);
        event.setClassName("android.widget.Switch");
        event.setChecked(checked);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Switch");
        info.setCheckable(true);
        info.setChecked(checked);
    }
}
