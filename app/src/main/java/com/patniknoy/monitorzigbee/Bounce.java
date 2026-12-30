package com.patniknoy.monitorzigbee;

import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/** Makes a view a little smaller while it is pressed, and lets it spring back. */
class Bounce {

    private Bounce() {
    }

    static void on(View view) {
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).setInterpolator(null);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1).scaleY(1).setDuration(350)
                            .setInterpolator(new OvershootInterpolator(4));
                    break;
                default:
            }
            return false; // The press itself goes on as usual.
        });
    }
}
