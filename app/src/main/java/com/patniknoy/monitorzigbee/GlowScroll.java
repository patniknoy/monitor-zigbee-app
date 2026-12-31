package com.patniknoy.monitorzigbee;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/** Scrolls, and glows at the top or bottom where the finger pulls past the end. Also if everything fits. */
class GlowScroll extends ScrollView {

    // All in dp.
    private static final float HIGH = 83;
    private static final float HALF_WIDTH = 187;
    private static final float FULL_PULL = 207;
    private static final float STRENGTH = 0.4f;
    private static final float GROWS = 17; // How fast it follows the finger, and how fast it goes away.
    private static final float FADES = 5;
    private static final float SIZE = 100; // Of the round light before it is stretched, in pixels.

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final int slop;
    private float downX;
    private float downY;
    private float lastY;
    private boolean pulls; // The finger goes up or down, and not to move or swipe a card.
    private boolean taken; // A card is moved or swiped.
    private float pull; // Past the top if above 0, past the bottom if below.
    private float light; // The same, from -1 to 1, a little later.
    private float fingerX;
    private boolean runs;
    private long frameTime;
    private final Choreographer.FrameCallback frame = this::step;

    GlowScroll(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setOverScrollMode(OVER_SCROLL_NEVER); // This glow instead of the one of Android.
        int[] colors = new int[17];
        float[] places = new float[17];
        for (int i = 0; i < colors.length; i++) {
            places[i] = i / 16f;
            double soft = Math.pow(1 - places[i] * places[i], 2.2);
            colors[i] = SwitchView.GREEN & 0xFFFFFF | (int) Math.round(255 * soft) << 24;
        }
        paint.setShader(new RadialGradient(0, 0, SIZE, colors, places, Shader.TileMode.CLAMP));
    }

    /** From -1, at the bottom, to 1, at the top. */
    float light() {
        return light;
    }

    float fingerX() {
        return fingerX;
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallow) {
        super.requestDisallowInterceptTouchEvent(disallow);
        if (disallow) {
            taken = true;
            letGo();
        }
    }

    /** Looks at every touch, whoever uses it. */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                lastY = downY;
                pulls = false;
                taken = false;
                pull = 0;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP: // Another finger counts now.
                taken = true;
                letGo();
                break;
            case MotionEvent.ACTION_MOVE:
                if (!pulls && Math.abs(event.getY() - downY) > slop
                        && Math.abs(event.getY() - downY) > Math.abs(event.getX() - downX)) {
                    pulls = true;
                    lastY = event.getY();
                }
                if (pulls && !taken) {
                    float way = event.getY() - lastY;
                    lastY = event.getY();
                    fingerX = event.getX();
                    if (pull != 0 && way * pull < 0) { // Back again.
                        pull = Math.abs(way) >= Math.abs(pull) ? 0 : pull + way;
                    } else if (way > 0 && !canScrollVertically(-1) || way < 0 && !canScrollVertically(1)) {
                        pull += way;
                    }
                    run();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                letGo();
                break;
            default:
        }
        return super.dispatchTouchEvent(event);
    }

    private void letGo() {
        pull = 0;
        run();
    }

    private void run() {
        if (!runs && wanted() != light) {
            runs = true;
            frameTime = 0;
            Choreographer.getInstance().postFrameCallback(frame);
        }
    }

    private float wanted() {
        return Math.signum(pull) * (1 - (float) Math.exp(-2.2f * Math.abs(pull) / (FULL_PULL * dp)));
    }

    private void step(long nanos) {
        if (!runs) {
            return;
        }
        float seconds = frameTime == 0 ? 1 / 120f : Math.max(0, Math.min(0.05f, (nanos - frameTime) / 1e9f));
        frameTime = nanos;
        float wanted = wanted();
        float speed = Math.abs(wanted) > Math.abs(light) ? GROWS : FADES;
        light += (wanted - light) * (1 - (float) Math.exp(-speed * seconds));
        if (Math.abs(wanted - light) < 0.005f) { // Rests until the finger moves.
            light = wanted;
            runs = false;
        } else {
            Choreographer.getInstance().postFrameCallback(frame);
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        Choreographer.getInstance().removeFrameCallback(frame);
        runs = false;
        light = 0;
        pull = 0;
    }

    @Override
    public void draw(Canvas canvas) {
        super.draw(canvas);
        float strength = Math.abs(light);
        if (strength < 0.005f) {
            return;
        }
        canvas.save();
        canvas.translate(getScrollX(), getScrollY());
        canvas.clipRect(0, 0, getWidth(), getHeight());
        canvas.translate(fingerX, light > 0 ? 0 : getHeight());
        canvas.scale(HALF_WIDTH * dp / SIZE, HIGH * dp * strength / SIZE);
        paint.setColor(Color.BLACK);
        paint.setAlpha(Math.round(255 * STRENGTH * Math.min(1, 1.2f * strength)));
        canvas.drawCircle(0, 0, SIZE, paint);
        canvas.restore();
    }
}
