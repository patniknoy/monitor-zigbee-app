package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.List;

/**
 * The card of one device: a gray line on top, the name with Details, the switches, and lines with
 * texts. The room between them is the same on every card, and comes from the Board.
 */
class Card extends ViewGroup {

    interface Listener {
        void onSwitch(Device device, Device.Switch one);

        void onDetails(Device device);

        /** The card with the timer was swiped. */
        void onSwipe();
    }

    private static final int GRAY = 0xFF9AA0A6;
    private static final int TEAL = 0xFF2BD49A;
    private static final int TEAL_ON_LIGHT = 0xFF111111;
    private static final int RED = 0xFFFF8A80;
    private static final int RED_ON_LIGHT = 0xFFB3261E;
    private static final int LINE_COLOR = 0xFF808080;
    private static final int BLACK = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF; // The light is on, with the normal timer.
    private static final int ORANGE = 0xFFFFB74D; // Bypass, too early to turn it off. Or the pump runs long.
    private static final int DEEP_RED = 0xFFC62828; // The pump runs very long.
    private static final int LIGHT_GREEN = 0xFFA8EBB8; // Bypass, a swipe turns it off.
    // All in dp.
    static final int LINE = 3;
    private static final int SIDE = 12;
    private static final int MARGIN = 8; // Above and below.
    private static final int HEAD = 24; // The Details box.
    /** After this the card of the pump is orange, and then red. */
    private static final long LONG_RUN_MILLIS = 30 * 60_000;
    private static final long VERY_LONG_RUN_MILLIS = 60 * 60_000;
    private static final float TIME = 32; // The size of the time left.
    /** How far to swipe. */
    private static final int SWIPE = 90;
    /** How long a press may take before the switch shows the old state again. */
    static final long PATIENCE_MILLIS = 6000;

    /** A line below the switches. The two on the right stand beside each other. */
    private static final class Line {
        final Label left;
        final Label middle;
        final Label right;

        Line(Label left, Label middle, Label right) {
            this.left = left;
            this.middle = middle;
            this.right = right;
        }

        int cap() {
            return Math.max(left.cap(), right.cap());
        }
    }

    final Device device;
    // Where the Board moves it, in pixels.
    float x;
    float y;
    float speedX;
    float speedY;
    float toX;
    float toY;
    float liftSpeed;
    private float lift; // From 0, in its place, to 1, lifted.

    private final float dp;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Label> texts = new ArrayList<>();
    private final List<Label> names = new ArrayList<>(); // Left and Right, one for each switch.
    private final List<SwitchView> switches = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private final Label title;
    private final Label note;
    private final Label details;
    private ImageView motor;
    private Label running;
    private Label ran;
    private Label power;
    private Label current;
    private Label voltage;
    private Label energy;
    private Label advice;
    private Label word;
    private Label time;
    private final Line more;
    private final Listener listener;
    private final int slop;
    private boolean showsMore;
    private boolean lineAtLeft;
    int color = BLACK; // Of the whole card.
    private float downX;
    private float downY;
    private boolean swipes;
    private String swipeText; // While the finger is far enough.

    Card(Context context, Device device, Listener listener) {
        super(context);
        this.device = device;
        this.listener = listener;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        dp = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClipChildren(false); // The tails of letters hang below their line.
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, getWidth(), getHeight(), 12 * dp * lift);
            }
        });

        title = text(Label.LEFT, 20).bold();
        title.setText(device.title());
        if (device.isMotor()) {
            motor = new ImageView(context);
            motor.setImageResource(R.drawable.ic_motor);
            addView(motor);
        }
        note = add(new Label(context, Label.RIGHT, 14).bold().steady());
        details = text(Label.CENTER, 13);
        details.setText(t("Details", "Rincian"));
        details.setOnClickListener(v -> listener.onDetails(device));
        Bounce.on(details);

        for (Device.Switch one : device.switches) {
            Label name = text(isRight(switches.size()) && device.switches.size() > 1 ? Label.RIGHT : Label.LEFT, 17);
            name.setText(one.label());
            names.add(name);
            SwitchView view = new SwitchView(context);
            view.setOnClickListener(v -> listener.onSwitch(device, one));
            addView(view);
            switches.add(view);
        }
        if (device.isMotor()) {
            running = add(new Label(context, Label.LEFT, 15).bold());
            ran = add(new Label(context, Label.RIGHT, 20).bold().steady()); // Since when it runs, from the Pi.
            lines.add(new Line(running, null, ran));
        }
        if (device.hasMeter) {
            power = text(Label.LEFT, 14);
            current = text(Label.RIGHT, 14);
            lines.add(new Line(power, null, current));
            voltage = text(Label.LEFT, 14);
            energy = text(Label.RIGHT, 14);
            lines.add(new Line(voltage, null, energy));
        }
        if (device.timed() != null) {
            advice = text(Label.LEFT, 14).bold();
            word = text(Label.RIGHT, 14).bold();
            time = text(Label.RIGHT, TIME).bold().steady();
            lines.add(new Line(advice, word, time));
        }
        more = new Line(add(new Label(context, Label.LEFT, 14)), null, add(new Label(context, Label.RIGHT, 14)));
        more.left.setVisibility(GONE);
        more.right.setVisibility(GONE);
    }

    private Label add(Label label) {
        addView(label);
        return label;
    }

    private Label text(int side, float size) {
        Label label = add(new Label(getContext(), side, size));
        texts.add(label);
        return label;
    }

    /** With one switch it stands on the right, and with more every second one. */
    private boolean isRight(int number) {
        return number % 2 == 1 || device.switches.size() == 1;
    }

    private int px(float size) {
        return Math.round(size * dp);
    }

    // The layout

    /** How many times the room between the lines is needed. */
    int gaps() {
        return (switches.size() + 1) / 2 + lines.size();
    }

    /** The height without that room. */
    int fixed() {
        int height = px(LINE) + 2 * px(MARGIN) + px(HEAD) + (switches.size() + 1) / 2 * px(SwitchView.HIGH);
        for (Line line : lines) {
            height += line.cap();
        }
        return height;
    }

    /** The card on the right in two columns has a line at its left, too. */
    void setLineAtLeft(boolean line) {
        lineAtLeft = line;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int room = width - 2 * px(SIDE);
        int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST), free);
        }
        details.measure(exactly(details.getMeasuredWidth() + px(20)), exactly(px(HEAD)));
        int used = details.getMeasuredWidth() + px(10);
        if (motor != null) {
            motor.measure(exactly(px(32)), exactly(px(24)));
            used += px(42);
        }
        if (note.length() > 0) {
            used += note.getMeasuredWidth() + px(8);
        }
        title.measure(MeasureSpec.makeMeasureSpec(Math.max(0, room - used), MeasureSpec.AT_MOST), free);
        for (Line line : lines) { // With big letters the right side comes first.
            int right = line.right.getMeasuredWidth() + px(8);
            if (line.middle != null) {
                fitTime(room - line.left.getMeasuredWidth() - line.middle.getMeasuredWidth() - px(15), free);
                right = line.right.getMeasuredWidth() + line.middle.getMeasuredWidth() + px(15);
            }
            line.left.measure(MeasureSpec.makeMeasureSpec(Math.max(0, room - right), MeasureSpec.AT_MOST), free);
        }
        setMeasuredDimension(width, MeasureSpec.getSize(heightSpec));
    }

    /** The big time gets smaller only if the letters of the phone are so big that it does not fit. */
    private void fitTime(int room, int free) {
        if (time.length() == 0) {
            return;
        }
        time.size(TIME);
        time.measure(free, free);
        if (time.getMeasuredWidth() > room) {
            time.size(Math.max(18, TIME * room / time.getMeasuredWidth() - 0.5f));
            time.measure(free, free);
        }
    }

    private static int exactly(int size) {
        return MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
    }

    /** Puts a view with its middle at this height. */
    private static void put(View view, int left, float middle) {
        int top = Math.round(middle - view.getMeasuredHeight() / 2f);
        view.layout(left, top, left + view.getMeasuredWidth(), top + view.getMeasuredHeight());
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int left = px(SIDE);
        int right = r - l - left;
        float gap = (b - t - fixed()) / (float) gaps();
        float top = px(LINE) + px(MARGIN);
        float middle = top + px(HEAD) / 2f;
        put(title, left, middle);
        if (motor != null) {
            put(motor, title.getRight() + px(10), middle - 0.5f * dp); // Its feet are thinner than its top.
        }
        put(details, right - details.getMeasuredWidth(), middle);
        put(note, details.getLeft() - px(10) - note.getMeasuredWidth(), middle);
        top += px(HEAD);
        for (int i = 0; i < switches.size(); i += 2) {
            top += gap;
            middle = top + px(SwitchView.HIGH) / 2f;
            for (int j = i; j < Math.min(i + 2, switches.size()); j++) {
                Label name = names.get(j);
                SwitchView view = switches.get(j);
                boolean only = switches.size() == 1;
                int at = isRight(j) ? right - view.getMeasuredWidth() : left + name.getMeasuredWidth() + px(12);
                put(view, at, middle);
                put(name, only || !isRight(j) ? left : at - px(12) - name.getMeasuredWidth(), middle);
            }
            top += px(SwitchView.HIGH);
        }
        for (Line line : lines) {
            top += gap + line.cap();
            int bottom = Math.round(top); // All letters of a line stand on it.
            stand(line.left, left, bottom);
            stand(line.right, right - line.right.getMeasuredWidth(), bottom);
            if (line.middle != null) {
                int space = line.right.length() == 0 ? 0 : px(7);
                stand(line.middle, line.right.getLeft() - space - line.middle.getMeasuredWidth(), bottom);
            }
        }
    }

    private static void stand(View view, int left, int bottom) {
        view.layout(left, bottom - view.getMeasuredHeight(), left + view.getMeasuredWidth(), bottom);
    }

    // The look

    float lift() {
        return lift;
    }

    /** A lifted card is a little smaller and round, with a white border and a shadow. */
    void setLift(float lift) {
        if (this.lift == lift) {
            return;
        }
        this.lift = lift;
        setScaleX(1 - 0.035f * lift);
        setScaleY(1 - 0.035f * lift);
        setTranslationZ(lift == 0 ? 0 : (1 + 12 * lift) * dp);
        invalidateOutline();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        float round = 12 * dp * lift;
        canvas.drawRoundRect(0, 0, width, height, round, round, paint);
        if (lift < 1) {
            paint.setColor(LINE_COLOR);
            paint.setAlpha(Math.round(255 * (1 - lift)));
            canvas.drawRect(round, 0, width - round, px(LINE), paint);
            if (lineAtLeft) {
                canvas.drawRect(0, round, px(LINE), height - round, paint);
            }
        }
        if (lift > 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * dp);
            paint.setColor(WHITE);
            paint.setAlpha(Math.round(255 * lift));
            float in = 1.25f * dp;
            canvas.drawRoundRect(in, in, width - in, height - in, round, round, paint);
        }
    }

    // The swipe

    /** Takes over from the switches and the scrolling when the finger goes sideways. */
    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return device.timed() != null && follow(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (device.timed() == null) {
            return super.onTouchEvent(event);
        }
        follow(event);
        return true;
    }

    private boolean follow(MotionEvent event) {
        float dx = event.getRawX() - downX; // Raw, because the card itself moves.
        float dy = event.getRawY() - downY;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                swipes = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!swipes && Math.abs(dx) > slop && Math.abs(dx) > 1.5f * Math.abs(dy)) {
                    swipes = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (swipes) {
                    setTranslationX(dx * 0.6f);
                    swipeText = Math.abs(dx) > SWIPE * dp ? t("Release", "Lepaskan") : t("Swipe further", "Geser lebih jauh");
                    advice.show(swipeText);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (swipes) {
                    swipes = false;
                    swipeText = null;
                    animate().translationX(0).setDuration(400)
                            .setInterpolator(new OvershootInterpolator(2));
                    if (event.getActionMasked() == MotionEvent.ACTION_UP && Math.abs(dx) > SWIPE * dp) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                        listener.onSwipe();
                    }
                }
                break;
            default:
        }
        return swipes;
    }

    // The state

    /** What is chosen in Settings. */
    void choose(boolean showsMore) {
        if (this.showsMore != showsMore) {
            this.showsMore = showsMore;
            more.left.setVisibility(showsMore ? VISIBLE : GONE);
            more.right.setVisibility(showsMore ? VISIBLE : GONE);
            if (showsMore) {
                lines.add(more);
            } else {
                lines.remove(more);
            }
            requestLayout();
        }
    }

    /** Shows the state of now. While it is not connected the card is gray, because it may be old. */
    void show(long now, boolean connected, float bright, Bypass bypass) {
        Device.Switch timed = device.timed();
        boolean lamp = timed != null && Boolean.TRUE.equals(device.isOn(timed));
        Boolean runs = motor == null ? null : device.isRunning();
        boolean yes = Boolean.TRUE.equals(runs);
        long millis = yes && bypass != null ? bypass.pumpMillis(now) : -1;
        int newColor = millis >= VERY_LONG_RUN_MILLIS ? DEEP_RED : millis >= LONG_RUN_MILLIS ? ORANGE
                : !lamp ? BLACK : bypass == null || !bypass.isOn(now) ? WHITE
                : bypass.waitLeft(now) > 0 ? ORANGE : LIGHT_GREEN;
        boolean light = newColor != BLACK; // Dark letters on it.
        boolean red = newColor == DEEP_RED; // All letters black, because gray and red are hard to read on it.
        if (color != newColor) {
            color = newColor;
            invalidate();
        }
        setAlpha(connected ? 1 : bright);
        int ink = red ? BLACK : light ? 0xFF111111 : 0xFFF1F3F4;
        for (Label label : texts) {
            label.setTextColor(ink);
        }
        if (details.getBackground() == null || details.getTag() != (Object) light) {
            GradientDrawable box = new GradientDrawable();
            box.setCornerRadius(px(3));
            box.setColor(light ? 0xFFFFFFFF : 0xFF1C2022);
            box.setStroke(Math.max(1, px(1)), light ? 0xFF80868B : 0xFF5F6368);
            details.setBackground(box);
            details.setTag(light);
        }
        for (int i = 0; i < switches.size(); i++) {
            Device.Switch one = device.switches.get(i);
            switches.get(i).show(device.isOn(one), one.asked != 0, light, device.title() + " " + one.label());
            switches.get(i).setEnabled(connected);
        }
        if (motor != null) {
            motor.setColorFilter(light ? ink : yes ? SwitchView.GREEN : GRAY); // The card has the warning.
            running.show(runs == null ? t("Motor: not known", "Motor: belum diketahui") : yes ? t("Motor running", "Motor berjalan") : t("Motor stopped", "Motor berhenti"));
            running.setTextColor(light ? ink : yes ? TEAL : GRAY);
            ran.show(millis < 0 ? "" : bypass.pumpText(now));
            ran.setTextColor(light ? ink : TEAL);
        }
        if (power != null) {
            power.show(device.reading(t("Power", "Daya"), "power", "W"));
            current.show(device.reading(t("Current", "Arus"), "current", "A"));
            voltage.show(device.reading(t("Voltage", "Tegangan"), "voltage", "V"));
            energy.show(device.reading(t("Energy", "Energi"), "energy", "kWh"));
        }
        if (timed != null) {
            boolean known = bypass != null && bypass.isKnown(now);
            // What a swipe does, also in words.
            advice.show(swipeText != null ? swipeText : !known ? t("Timer not known", "Timer belum diketahui")
                    : !bypass.isOn(now) || !lamp ? t("Swipe for bypass", "Geser untuk bypass")
                    : bypass.waitLeft(now) > 0 ? t("Wait ", "Tunggu ") + (bypass.waitLeft(now) + 999) / 1000
                    + t(" seconds", " detik") : t("Swipe to turn OFF", "Geser untuk mematikan"));
            word.show(known ? bypass.word() : "");
            time.show(known ? bypass.time(now) : "");
        }
        // Beside Details, so that nothing else has to move.
        String countdown = timed == null ? device.countdownText(now) : null;
        boolean unknown = device.heard == 0 && !device.saved;
        note.size(countdown != null && !device.silent ? 20 : 14);
        note.show(device.silent ? t("No answer", "Tak menjawab") : countdown != null ? countdown
                : unknown ? t("No status yet", "Tanpa status") : "");
        note.setTextColor(red ? ink : device.silent ? light ? RED_ON_LIGHT : RED
                : countdown != null ? light ? TEAL_ON_LIGHT : TEAL : GRAY);
        if (showsMore) {
            more.left.show(device.heardText(now));
            more.right.show(device.state.has("linkquality") ? t("Signal ", "Sinyal ") + device.state.opt("linkquality") : "");
            more.left.setTextColor(red ? ink : light ? 0xFF44484C : GRAY);
            more.right.setTextColor(red ? ink : light ? 0xFF44484C : GRAY);
        }
    }
}
