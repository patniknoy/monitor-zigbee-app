package com.patniknoy.monitorzigbee;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.OvershootInterpolator;

/**
 * Makes a view a little smaller while it is pressed, and lets it spring back. A finger that moves
 * is not a tap: then nothing gets smaller, and nothing is pressed.
 */
class Bounce implements View.OnTouchListener {

    private final Runnable shrink;
    private final int slop;
    private float downX;
    private float downY;
    private boolean moved;

    private Bounce(View view) {
        slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        shrink = () -> view.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).setInterpolator(null);
    }

    static void on(View view) {
        view.setOnTouchListener(new Bounce(view));
    }

    private static void back(View view) {
        view.animate().scaleX(1).scaleY(1).setDuration(350).setInterpolator(new OvershootInterpolator(4));
    }

    @Override
    public boolean onTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                moved = false;
                // First sees if the finger stays.
                view.removeCallbacks(shrink);
                view.postDelayed(shrink, ViewConfiguration.getTapTimeout());
                return false; // The press itself goes on as usual.
            case MotionEvent.ACTION_MOVE:
                if (!moved && (Math.abs(event.getRawX() - downX) > slop || Math.abs(event.getRawY() - downY) > slop)) {
                    moved = true;
                    view.removeCallbacks(shrink);
                    back(view);
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    view.onTouchEvent(cancel); // Not a press any more.
                    cancel.recycle();
                }
                return moved;
            case MotionEvent.ACTION_UP:
                view.removeCallbacks(shrink);
                if (!moved) {
                    view.setScaleX(0.9f); // Also a quick tap can be seen.
                    view.setScaleY(0.9f);
                    back(view);
                }
                return moved;
            case MotionEvent.ACTION_CANCEL:
                view.removeCallbacks(shrink);
                back(view);
                return moved;
            default:
                return moved;
        }
    }
}
