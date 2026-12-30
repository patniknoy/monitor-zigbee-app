package com.patniknoy.monitorzigbee;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.EditText;

/** A name, a text to type, and a line below it. The letters start exactly where the line starts. */
class Field extends ViewGroup {

    final EditText edit;
    private final Label name;
    private final Paint line = new Paint();
    private final float dp;

    Field(Context context, String label) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClipChildren(false);
        line.setColor(0xFF5F6368);
        name = new Label(context, Label.LEFT, 14);
        name.setText(label);
        name.setTextColor(0xFF9AA0A6);
        addView(name);
        edit = new Plain(context);
        edit.setSingleLine(); // Before the type, or a password is not hidden.
        edit.setTextSize(18);
        edit.setTextColor(0xFFFFFFFF);
        edit.setHintTextColor(0xFF80868B);
        edit.setContentDescription(label);
        edit.setBackground(null);
        edit.setPadding(0, px(10), 0, px(9)); // Easier to hit.
        edit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                requestLayout();
            }
        });
        addView(edit);
    }

    /** A visible password would get the letters of a typewriter. */
    private static final class Plain extends EditText {
        Plain(Context context) {
            super(context);
        }

        @Override
        public void setInputType(int type) {
            super.setInputType(type);
            setTypeface(Typeface.DEFAULT);
        }
    }

    private int px(float size) {
        return Math.round(size * dp);
    }

    private int capital() {
        return Math.round(Label.ink(edit.getPaint(), "H").height());
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        name.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        edit.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        setMeasuredDimension(width, name.cap() + px(11) + capital() + px(9.5f) + Math.max(1, px(1)));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        name.layout(0, 0, name.getMeasuredWidth(), name.getMeasuredHeight());
        int top = name.cap() + px(11) + capital() - edit.getBaseline();
        edit.layout(0, top, r - l, top + edit.getMeasuredHeight());
        CharSequence seen = edit.length() == 0 ? edit.getHint() : edit.getTransformationMethod() == null ? edit.getText()
                : edit.getTransformationMethod().getTransformation(edit.getText(), edit);
        edit.setTranslationX(seen == null || seen.length() == 0 ? 0
                : -Label.ink(edit.getPaint(), seen.toString().substring(0, 1)).left);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawRect(0, getHeight() - Math.max(1, px(1)), getWidth(), getHeight(), line);
    }
}
