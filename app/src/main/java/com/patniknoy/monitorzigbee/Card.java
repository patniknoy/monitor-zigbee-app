package com.patniknoy.monitorzigbee;

import static com.patniknoy.monitorzigbee.T.t;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The card of one device. */
class Card extends LinearLayout {

    interface Listener {
        void onSwitch(Device device, Device.Switch one);

        void onDetails(Device device);

        /** The card with the timer was swiped. */
        void onSwipe();

        /** The card was held. False if it cannot be moved now. */
        boolean onLift(Card card);

        /** How far the finger went since it came down, and where it is on the screen. */
        void onDrag(Card card, float dx, float dy, float fingerY);

        /** The finger let go, or the move was stopped. */
        void onDrop(Card card, boolean stopped);
    }

    private static final int GRAY = 0xFF9AA0A6;
    private static final int GRAY_ON_LIGHT = 0xFF44484C;
    private static final int TEAL = 0xFF2BD49A;
    private static final int RED = 0xFFFF8A80;
    private static final int RED_ON_LIGHT = 0xFFB3261E;
    private static final int WHITE = 0xFFFFFFFF; // The light is on, with the normal timer.
    private static final int ORANGE = 0xFFFFB74D; // Bypass, too early to turn it off.
    private static final int LIGHT_GREEN = 0xFFA8EBB8; // Bypass, a swipe turns it off.
    /** How far to swipe, in dp. */
    private static final int SWIPE = 90;
    /** How long a press may take before the switch shows the old state again. */
    static final long PATIENCE_MILLIS = 6000;

    final Device device;
    private final float dp;
    private final List<TextView> texts = new ArrayList<>();
    private final List<TextView> grays = new ArrayList<>();
    private final List<SwitchView> views = new ArrayList<>();
    private final TextView details;
    private ImageView motor;
    private TextView running;
    private TextView power;
    private TextView current;
    private TextView voltage;
    private TextView energy;
    private final TextView heard;
    private final TextView signal;
    private final Listener listener;
    private final int slop;
    private float downX;
    private float downY;
    private boolean swipes;
    private boolean showsMore;
    private boolean movable;
    private boolean lifted;
    private boolean ended; // Nothing more until the next press.
    private int color = 0xFF000000;
    private final Runnable hold = this::lift;
    private String swipeText; // While the finger is far enough.

    Card(Context context, Device device, Listener listener) {
        super(context);
        this.device = device;
        this.listener = listener;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        dp = getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        setPadding(px(12), px(6), px(12), px(5));

        LinearLayout top = row();
        top.setGravity(Gravity.TOP); // Details stays away from the switch below it.
        top.setMinimumHeight(px(28));
        top.setBaselineAligned(false); // Or the box moves down to the letters of the name.
        TextView title = text(20, Typeface.BOLD, texts);
        title.setText(device.title());
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(title, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        if (device.isMotor()) {
            motor = new ImageView(context);
            motor.setImageResource(R.drawable.ic_motor);
            LayoutParams place = new LayoutParams(px(32), px(24));
            place.leftMargin = px(8);
            place.topMargin = px(2);
            top.addView(motor, place);
        }
        top.addView(new View(context), new LayoutParams(0, 1, 1));
        details = text(13, Typeface.NORMAL, texts);
        details.setText(t("Details", "Rincian"));
        details.setGravity(Gravity.CENTER);
        details.setPadding(px(9), 0, px(9), 0);
        details.setOnClickListener(v -> listener.onDetails(device));
        Bounce.on(details);
        top.addView(details, new LayoutParams(LayoutParams.WRAP_CONTENT, px(24)));

        LinearLayout line = null;
        int count = device.switches.size();
        for (int i = 0; i < count; i++) {
            Device.Switch one = device.switches.get(i);
            if (i % 2 == 0) {
                line = row();
            } else {
                line.addView(new View(context), new LayoutParams(0, 1, 1));
            }
            TextView label = text(17, Typeface.NORMAL, texts);
            label.setText(one.label);
            line.addView(label);
            if (count == 1) {
                line.addView(new View(context), new LayoutParams(0, 1, 1));
            }
            SwitchView view = new SwitchView(context);
            view.setOnClickListener(v -> listener.onSwitch(device, one));
            LayoutParams place = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            place.leftMargin = px(12);
            line.addView(view, place);
            views.add(view);
        }

        if (device.isMotor()) {
            TextView[] both = pair(texts, grays);
            running = both[0];
            running.setTypeface(Typeface.DEFAULT_BOLD);
            running.setTextSize(15);
        }
        if (device.hasMeter) {
            TextView[] both = pair(texts, texts);
            power = both[0];
            current = both[1];
            both = pair(texts, texts);
            voltage = both[0];
            energy = both[1];
        }
        TextView[] both = pair(grays, grays);
        heard = both[0];
        signal = both[1];
    }

    private int px(float size) {
        return Math.round(size * dp);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        // The lines share the room of a card that is higher than needed.
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    private TextView text(float size, int style, List<TextView> kind) {
        TextView view = new TextView(getContext());
        view.setTextSize(size);
        view.setTypeface(Typeface.DEFAULT, style);
        kind.add(view);
        return view;
    }

    /** A line with a text on the left and one on the right. */
    private TextView[] pair(List<TextView> leftKind, List<TextView> rightKind) {
        LinearLayout row = row();
        TextView left = text(14, Typeface.NORMAL, leftKind);
        TextView right = text(14, Typeface.NORMAL, rightKind);
        right.setGravity(Gravity.END);
        row.addView(left, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        row.addView(right, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        row.setPadding(0, px(1), 0, px(1));
        return new TextView[] {left, right};
    }

    /** Takes over from the switches and the scrolling when the finger goes sideways, or holds the card. */
    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return (device.timed() != null || movable) && follow(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (device.timed() == null && !movable) {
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
                ended = false;
                removeCallbacks(hold);
                if (movable) {
                    postDelayed(hold, ViewConfiguration.getLongPressTimeout());
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                removeCallbacks(hold); // Two fingers do not hold a card.
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (lifted && event.getActionIndex() == 0) { // The other finger is somewhere else.
                    drop(true);
                    return true;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (lifted) {
                    listener.onDrag(this, dx, dy, event.getRawY());
                }
                if (lifted || ended) {
                    return true;
                }
                if (Math.abs(dx) > slop || Math.abs(dy) > slop) {
                    removeCallbacks(hold);
                }
                if (!swipes && device.timed() != null && Math.abs(dx) > slop && Math.abs(dx) > 1.5f * Math.abs(dy)) {
                    swipes = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (swipes) {
                    setTranslationX(dx * 0.6f);
                    swipeText = Math.abs(dx) > SWIPE * dp ? t("Release", "Lepaskan") : t("Swipe further", "Geser lagi");
                    heard.setText(swipeText);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(hold);
                if (lifted) {
                    drop(event.getActionMasked() == MotionEvent.ACTION_CANCEL);
                }
                if (ended) {
                    return true; // Not a tap on the switch.
                }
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

    void setMovable(boolean movable) {
        this.movable = movable;
    }

    private void lift() {
        if (!swipes && listener.onLift(this)) {
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            getParent().requestDisallowInterceptTouchEvent(true); // No scrolling.
            setLifted(true);
        }
    }

    private void drop(boolean stopped) {
        setLifted(false);
        ended = true;
        listener.onDrop(this, stopped);
    }

    /** A lifted card is a little smaller, with a white border. */
    private void setLifted(boolean lifted) {
        this.lifted = lifted;
        setTranslationZ(lifted ? px(12) : 0);
        animate().scaleX(lifted ? 0.95f : 1).scaleY(lifted ? 0.95f : 1).setDuration(150).setInterpolator(null);
        paintBack();
    }

    /** The green frame around the card whose place the lifted one takes. */
    void setTarget(boolean target) {
        GradientDrawable frame = new GradientDrawable();
        frame.setStroke(px(4), SwitchView.GREEN);
        setForeground(target ? frame : null);
    }

    private void paintBack() {
        if (!lifted) {
            setBackgroundColor(color);
            return;
        }
        GradientDrawable back = new GradientDrawable();
        back.setColor(color == 0xFF000000 ? 0xFF0C0E10 : color);
        back.setCornerRadius(px(8));
        back.setStroke(px(2), WHITE);
        setBackground(back);
    }

    private static void set(TextView view, String text) {
        if (!text.contentEquals(view.getText())) {
            view.setText(text);
        }
    }

    void setShowsMore(boolean shows) {
        showsMore = shows;
    }

    /** Shows the state of now. Without a connection it is gray, because it may be old. */
    void show(long now, boolean connected, Bypass bypass) {
        Device.Switch timed = device.timed();
        Boolean timedOn = timed == null ? null : device.isOn(timed);
        boolean white = Boolean.TRUE.equals(timedOn); // Or another light color.
        color = !white ? 0xFF000000 : bypass == null || !bypass.isOn(now) ? WHITE
                : bypass.waitLeft(now) > 0 ? ORANGE : LIGHT_GREEN;
        paintBack();
        setAlpha(connected ? 1 : 0.5f);
        for (TextView view : texts) {
            view.setTextColor(white ? 0xFF111111 : 0xFFF1F3F4);
        }
        for (TextView view : grays) {
            view.setTextColor(white ? GRAY_ON_LIGHT : GRAY);
        }
        if (details.getBackground() == null || details.getTag() != (Object) white) {
            GradientDrawable box = new GradientDrawable();
            box.setCornerRadius(px(3));
            box.setColor(white ? 0xFFFFFFFF : 0xFF1C2022);
            box.setStroke(Math.max(1, px(1)), white ? 0xFF80868B : 0xFF5F6368);
            details.setBackground(box);
            details.setTag(white);
        }
        for (int i = 0; i < views.size(); i++) {
            Device.Switch one = device.switches.get(i);
            views.get(i).show(device.isOn(one), one.asked != 0, device.title() + " " + one.label);
            views.get(i).setEnabled(connected);
        }
        if (motor != null) {
            Boolean runs = device.isRunning();
            boolean yes = Boolean.TRUE.equals(runs);
            motor.setColorFilter(yes ? SwitchView.GREEN : GRAY);
            set(running, runs == null ? t("Motor: not known", "Motor: belum diketahui") : yes ? t("Motor running", "Motor berjalan") : t("Motor stopped", "Motor berhenti"));
            running.setTextColor(yes ? TEAL : GRAY);
        }
        if (power != null) {
            set(power, device.reading(t("Power", "Daya"), "power", "W"));
            set(current, device.reading(t("Current", "Arus"), "current", "A"));
            set(voltage, device.reading(t("Voltage", "Tegangan"), "voltage", "V"));
            set(energy, device.reading(t("Energy", "Energi"), "energy", "kWh"));
        }
        String plan = timed == null ? device.countdownText(now) : bypass == null ? null : bypass.text(now);
        // What a swipe does, also in words.
        String advice = timed == null || bypass == null || !bypass.isKnown(now) ? null : !bypass.isOn(now) || !white
                ? t("Swipe for bypass", "Geser untuk bypass")
                : bypass.waitLeft(now) > 0 ? t("Wait ", "Tunggu ") + (bypass.waitLeft(now) + 999) / 1000
                + t(" seconds", " detik") : t("Swipe to turn OFF", "Geser untuk mematikan");
        set(heard, swipeText != null ? swipeText : advice != null ? advice : device.heardText(now, showsMore));
        heard.setTypeface(advice != null ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        if (advice != null) {
            heard.setTextColor(white ? 0xFF111111 : 0xFFF1F3F4);
        }
        if (plan != null) { // A timer of the Pi, or inside a socket.
            set(signal, plan);
            signal.setTypeface(Typeface.DEFAULT_BOLD);
            signal.setTextColor(white ? 0xFF111111 : TEAL);
        } else {
            signal.setTypeface(Typeface.DEFAULT);
            set(signal, showsMore && device.state.has("linkquality")
                    ? t("Signal ", "Sinyal ") + device.state.opt("linkquality") : "");
        }
        if (device.silent && swipeText == null) { // Something is wrong: show what helps.
            set(heard, t("No answer. ", "Tidak menjawab. ") + device.heardText(now));
            heard.setTypeface(Typeface.DEFAULT_BOLD);
            heard.setTextColor(white ? RED_ON_LIGHT : RED);
            if (plan == null && device.state.has("linkquality")) {
                set(signal, t("Signal ", "Sinyal ") + device.state.opt("linkquality"));
            }
        }
        // Without texts the last line takes no room.
        boolean empty = heard.length() == 0 && signal.length() == 0;
        ((View) heard.getParent()).setVisibility(empty ? GONE : VISIBLE);
    }
}
