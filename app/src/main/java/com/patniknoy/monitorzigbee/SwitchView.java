package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.OvershootInterpolator;

/** A green or dark switch with On or Off in it. The knob bounces when it arrives. */
class SwitchView extends View {

    static final int GREEN = 0xFF00C838;
    private static final int DARK = 0xFF4A5054;
    static final int HIGH = 36; // What you see of it, in dp.

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final ArgbEvaluator colors = new ArgbEvaluator();
    private final float dp;
    private Boolean on;
    private boolean waits;
    private boolean edge;
    private final RectF onInk;
    private final RectF offInk;
    private final float cap;
    private boolean drawn;
    private float knob = 0.5f; // 0 is off, 1 is on, and the middle is waiting or not known.
    private ValueAnimator move;

    SwitchView(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(18 * dp);
        onInk = Label.ink(paint, "On");
        offInk = Label.ink(paint, "Off");
        cap = Label.ink(paint, "H").height();
        setClickable(true);
        setFocusable(true);
        Bounce.on(this);
    }

    /** With an edge it is easier to see on a card with a light color. */
    void show(Boolean on, boolean waits, boolean edge, String label) {
        if (this.edge != edge) {
            this.edge = edge;
            invalidate();
        }
        if (this.waits != waits || (on == null ? this.on != null : !on.equals(this.on))) {
            this.on = on;
            this.waits = waits;
            moveTo(waits || on == null ? 0.5f : on ? 1 : 0);
        }
        String text = label + (on == null ? t(": not known", ": belum diketahui") : on ? t(": on", ": nyala") : t(": off", ": mati"));
        if (!text.contentEquals(getContentDescription() == null ? "" : getContentDescription())) {
            setContentDescription(text);
        }
    }

    private void moveTo(float place) {
        if (move != null) {
            move.cancel();
        }
        if (!drawn) { // Nothing to see yet.
            knob = place;
            invalidate();
            return;
        }
        move = ValueAnimator.ofFloat(knob, place);
        move.setDuration(380);
        move.setInterpolator(new OvershootInterpolator(2.5f));
        move.addUpdateListener(a -> {
            knob = (float) a.getAnimatedValue();
            invalidate();
        });
        move.start();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Switch");
        info.setCheckable(true);
        info.setChecked(Boolean.TRUE.equals(on));
    }

    @Override
    protected void onMeasure(int width, int height) {
        // Higher than it looks, so that a finger hits it easily.
        setMeasuredDimension(Math.round(84 * dp), Math.round(42 * dp));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        drawn = true;
        float w = getWidth();
        float middle = getHeight() / 2f;
        float r = 18 * dp;
        float place = Math.max(0, Math.min(1, knob));
        int alpha = waits ? 150 : 255;
        paint.setColor((int) colors.evaluate(place, DARK, GREEN));
        paint.setAlpha(alpha);
        canvas.drawRoundRect(0, middle - r, w, middle + r, r, r, paint);
        if (!waits && on != null) {
            paint.setColor(on ? 0xFF000000 : 0xFFFFFFFF);
            String text = on ? "On" : "Off";
            // In the middle of the part beside the knob.
            float center = on ? (w - 2 * r) / 2 + 2 * dp : 2 * r + (w - 2 * r) / 2 - 2 * dp;
            canvas.drawText(text, center - (on ? onInk : offInk).centerX(), middle + cap / 2, paint);
        }
        if (edge) {
            float in = 0.75f * dp;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * in);
            paint.setColor(0xFF111111);
            paint.setAlpha(alpha);
            canvas.drawRoundRect(in, middle - r + in, w - in, middle + r - in, r - in, r - in, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        // It goes a little too far and comes back, but never outside of the switch.
        float x = Math.max(r - 2 * dp, Math.min(w - r + 2 * dp, r + knob * (w - 2 * r)));
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(alpha);
        canvas.drawCircle(x, middle, r - 4 * dp, paint);
    }
}
