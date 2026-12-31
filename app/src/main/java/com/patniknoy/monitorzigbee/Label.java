package com.patniknoy.monitorzigbee;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.widget.TextView;

/**
 * One line of text that is as wide and as high as what you see of it: from the first to the last
 * letter, and as high as a capital. A normal TextView has room around the letters, different for
 * every letter, so texts below each other never line up exactly.
 */
class Label extends TextView {

    static final int LEFT = 0;
    static final int CENTER = 1;
    static final int RIGHT = 2;

    private final int side;
    private final boolean ready; // Not while the TextView is still being made.
    private boolean steady;
    private float inkLeft;
    private float inkRight;
    private int cap;
    private String shown = "";

    Label(Context context, int side, float size) {
        super(context);
        this.side = side;
        setPaintFlags(getPaintFlags() | Paint.SUBPIXEL_TEXT_FLAG);
        setTextSize(size);
        ready = true;
        renew();
    }

    Label bold() {
        setTypeface(Typeface.DEFAULT_BOLD);
        renew();
        return this;
    }

    /** For a running time: measured as if every number is a 0, so that it does not tremble. */
    Label steady() {
        steady = true;
        renew();
        return this;
    }

    void size(float sp) {
        float old = getTextSize();
        setTextSize(sp);
        if (old != getTextSize()) {
            renew();
        }
    }

    /** Sets the text only if it is another one. */
    void show(String text) {
        if (!text.contentEquals(getText())) {
            setText(text);
        }
    }

    /** What you see of a text, from its start and its line. */
    static RectF ink(Paint paint, String text) {
        Path path = new Path();
        paint.getTextPath(text, 0, text.length(), 0, 0, path);
        RectF ink = new RectF();
        path.computeBounds(ink, true);
        return ink;
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int before, int after) {
        super.onTextChanged(text, start, before, after);
        if (ready) {
            renew();
        }
    }

    private void renew() {
        int oldWidth = width();
        int oldCap = cap;
        String text = getText().toString();
        RectF ink = ink(getPaint(), steady ? text.replaceAll("\\d", "0") : text);
        inkLeft = ink.left;
        inkRight = ink.right;
        cap = Math.round(ink(getPaint(), "H").height());
        shown = text;
        if (oldWidth != width() || oldCap != cap) {
            requestLayout();
        }
        shorten(getWidth());
        invalidate();
    }

    private int width() {
        return (int) Math.ceil(inkRight - inkLeft);
    }

    int side() {
        return side;
    }

    boolean isSteady() {
        return steady;
    }

    /** As high as a capital. */
    int cap() {
        return cap;
    }

    /** Cuts a text that is too long for its place, and ends it with dots. */
    private void shorten(int room) {
        String text = getText().toString();
        shown = text;
        if (room <= 0 || width() <= room + 1) {
            return;
        }
        for (int end = text.length() - 1; end >= 0; end--) {
            shown = text.substring(0, end).trim() + "\u2026";
            if (ink(getPaint(), shown).width() <= room) {
                return;
            }
        }
    }

    /** What is drawn: the text, or as much of it as fits. */
    String shown() {
        return shown;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = width();
        if (MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY) {
            width = MeasureSpec.getSize(widthSpec);
        } else if (MeasureSpec.getMode(widthSpec) == MeasureSpec.AT_MOST) {
            width = Math.min(width, MeasureSpec.getSize(widthSpec));
        }
        if (getMaxWidth() > 0) {
            width = Math.min(width, getMaxWidth());
        }
        setMeasuredDimension(width, MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightSpec) : cap);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        shorten(right - left);
    }

    /** The line that the letters stand on. */
    @Override
    public int getBaseline() {
        return Math.round((getHeight() + cap) / 2f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        boolean cut = shown.length() != getText().length() || !shown.contentEquals(getText());
        float x = side == LEFT || cut ? -inkLeft : side == RIGHT ? getWidth() - inkRight
                : (getWidth() - inkLeft - inkRight) / 2;
        Paint paint = getPaint();
        paint.setColor(getCurrentTextColor());
        canvas.drawText(shown, x, getBaseline(), paint);
    }
}
