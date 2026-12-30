package com.patniknoy.monitorzigbee;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.widget.TextView;

/** Some lines of small gray text. Every line starts exactly at the left. */
class Paragraph extends TextView {

    private final int cap;

    Paragraph(Context context, String text) {
        super(context);
        setPaintFlags(getPaintFlags() | Paint.SUBPIXEL_TEXT_FLAG);
        setTextSize(13);
        setTextColor(0xFF9AA0A6);
        setText(text);
        cap = Math.round(Label.ink(getPaint(), "H").height());
    }

    /** From the top of the first capital to the line of the last letters. */
    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        Layout layout = getLayout();
        int last = layout.getLineCount() - 1;
        setMeasuredDimension(getMeasuredWidth(), cap + layout.getLineBaseline(last) - layout.getLineBaseline(0));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Layout layout = getLayout();
        Paint paint = getPaint();
        paint.setColor(getCurrentTextColor());
        for (int i = 0; i < layout.getLineCount(); i++) {
            String line = getText().subSequence(layout.getLineStart(i), layout.getLineEnd(i)).toString();
            canvas.drawText(line, -Label.ink(paint, line).left,
                    cap + layout.getLineBaseline(i) - layout.getLineBaseline(0), paint);
        }
    }
}
