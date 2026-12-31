package com.patniknoy.monitorzigbee;

import android.content.Context;
import android.graphics.Canvas;
import android.view.Choreographer;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

/**
 * All cards below each other. It gives every card the same room between its lines, so that together
 * they fill the display, and it moves them. A held card floats below the finger, the others flow
 * aside as far as it pushes them, and every card glides to its place like on a soft spring.
 */
class Board extends ViewGroup {

    interface Listener {
        /** The user moved a card. */
        void onOrder(List<Device> devices);
    }

    private static final int EMPTY = 0xFF22272A; // Seen between the cards while they move.
    private static final int GAP = 6; // Between the lines of a card, if the display is not filled. In dp.
    // How fast a card follows. Higher is faster.
    private static final float FINGER = 80;
    private static final float ASIDE = 26;
    private static final float HOME = 13;
    private static final float LIFT = 14;

    private final List<Card> cards = new ArrayList<>(); // In their order.
    private final Listener listener;
    private final float dp;
    private final int slop;
    private boolean movable;
    private int columns = 1;
    private float gap;

    private Card held; // The finger is on it.
    private Card lifted;
    private int target; // Where the lifted card will go.
    private boolean ended; // Nothing more until the next press.
    private boolean moves; // Some cards are not in their place.
    private boolean runs; // And they are on their way.
    private float downX;
    private float downY;
    private float fingerX;
    private float fingerY;
    private float grabX;
    private float grabY;
    private long frameTime;
    private final Runnable hold = this::lift;
    private final Choreographer.FrameCallback frame = this::step;

    Board(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        dp = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setWillNotDraw(false);
        setClipChildren(false);
    }

    List<Card> cards() {
        return cards;
    }

    void setMovable(boolean movable) {
        this.movable = movable;
    }

    void setCards(List<Card> fresh) {
        stop();
        cards.clear();
        removeAllViews();
        cards.addAll(fresh);
        for (Card card : cards) {
            addView(card);
        }
    }

    /** Puts the same cards in another order, at once or gliding. */
    void setOrder(List<Device> devices, boolean glides) {
        List<Card> sorted = new ArrayList<>();
        for (Device device : devices) {
            for (Card card : cards) {
                if (card.device == device) {
                    sorted.add(card);
                }
            }
        }
        if (!sorted.equals(cards) && sorted.size() == cards.size()) {
            if (glides) {
                removeCallbacks(hold);
                held = null;
                lifted = null;
                ended = true;
            } else {
                stop();
            }
            cards.clear();
            cards.addAll(sorted);
            requestLayout();
            if (glides) {
                run();
            }
        }
    }

    private void stop() {
        removeCallbacks(hold);
        held = null;
        lifted = null;
        moves = false;
        runs = false;
        Choreographer.getInstance().removeFrameCallback(frame);
        ended = true;
        for (Card card : cards) {
            card.setLift(0);
            card.liftSpeed = 0;
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stop();
    }

    // The layout

    private float height(float gap) {
        float all = 0;
        for (int i = 0; i < cards.size(); i += columns) {
            all += rowHeight(cards, i, gap);
        }
        return all;
    }

    private float rowHeight(List<Card> order, int first, float gap) {
        float high = 0;
        for (int i = first; i < Math.min(first + columns, order.size()); i++) {
            high = Math.max(high, order.get(i).fixed() + order.get(i).gaps() * gap);
        }
        return high;
    }

    /** The left and top edge of every place in this order, and the bottom of the last one. */
    private float[] places(List<Card> order) {
        float[] places = new float[2 * order.size() + 1];
        float top = 0;
        for (int i = 0; i < order.size(); i++) {
            places[2 * i] = i % columns * getMeasuredWidth() / (float) columns;
            places[2 * i + 1] = top;
            if (i % columns == columns - 1 || i == order.size() - 1) {
                top += rowHeight(order, i - i % columns, gap);
            }
        }
        places[2 * order.size()] = top;
        return places;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        columns = width >= 600 * dp ? 2 : 1;
        gap = GAP * dp;
        float height = height(gap);
        if (MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY) {
            float room = MeasureSpec.getSize(heightSpec);
            if (room > height && !cards.isEmpty()) { // Finds the gap that fills it.
                float low = gap;
                float high = room;
                for (int i = 0; i < 30; i++) {
                    gap = (low + high) / 2;
                    if (height(gap) > room) {
                        high = gap;
                    } else {
                        low = gap;
                    }
                }
            }
            height = room;
        }
        setMeasuredDimension(width, Math.round(height));
        float[] places = places(cards);
        for (int i = 0; i < cards.size(); i++) {
            cards.get(i).setLineAtLeft(i % columns > 0);
            int first = i - i % columns;
            int next = 2 * Math.min(first + columns, cards.size()) + (first + columns < cards.size() ? 1 : 0);
            cards.get(i).measure(MeasureSpec.makeMeasureSpec(width / columns, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.round(places[next]) - Math.round(places[2 * i + 1]),
                            MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        float[] places = places(cards);
        for (int i = 0; i < cards.size(); i++) {
            Card card = cards.get(i);
            int left = Math.round(places[2 * i]);
            int top = Math.round(places[2 * i + 1]);
            card.layout(left, top, left + card.getMeasuredWidth(), top + card.getMeasuredHeight());
            if (!moves) {
                card.x = left;
                card.y = top;
                card.speedX = 0;
                card.speedY = 0;
                card.setTranslationY(0);
                if (columns > 1) {
                    card.setTranslationX(0);
                }
            } else {
                place(card);
            }
        }
    }

    private void place(Card card) {
        if (columns > 1) { // In one column this belongs to the swipe.
            card.setTranslationX(card.x - card.getLeft());
        }
        card.setTranslationY(card.y - card.getTop());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (moves) {
            canvas.drawColor(EMPTY);
        }
    }

    // The finger

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return follow(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return follow(event) || movable;
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallow) {
        super.requestDisallowInterceptTouchEvent(disallow);
        if (disallow) { // The card is swiped.
            removeCallbacks(hold);
        }
    }

    private boolean follow(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (lifted != null) {
                    drop(true);
                }
                downX = event.getRawX();
                downY = event.getRawY();
                fingerX = downX;
                fingerY = downY;
                ended = false;
                held = cardAt(event.getX(), event.getY());
                removeCallbacks(hold);
                if (movable && held != null && cards.size() > 1) {
                    postDelayed(hold, ViewConfiguration.getLongPressTimeout());
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                removeCallbacks(hold); // Two fingers do not hold a card.
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (lifted != null && event.getActionIndex() == 0) { // The other finger is somewhere else.
                    drop(true);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (lifted == null && (Math.abs(event.getRawX() - downX) > slop
                        || Math.abs(event.getRawY() - downY) > slop)) {
                    removeCallbacks(hold);
                }
                fingerX = event.getRawX();
                fingerY = event.getRawY();
                if (lifted != null) {
                    run();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(hold);
                if (lifted != null) {
                    drop(event.getActionMasked() == MotionEvent.ACTION_CANCEL);
                }
                break;
            default:
        }
        return lifted != null || ended; // Not a tap on the switch below the finger.
    }

    private Card cardAt(float x, float y) {
        for (Card card : cards) {
            if (x >= card.x && x < card.x + card.getWidth() && y >= card.y && y < card.y + card.getHeight()) {
                return card;
            }
        }
        return null;
    }

    private void lift() {
        lifted = held;
        target = cards.indexOf(lifted);
        int[] corner = new int[2];
        getLocationOnScreen(corner);
        grabX = fingerX - corner[0] - lifted.x;
        grabY = fingerY - corner[1] - lifted.y;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        getParent().requestDisallowInterceptTouchEvent(true); // No scrolling.
        run();
    }

    private void drop(boolean stopped) {
        Card card = lifted;
        lifted = null;
        ended = true;
        int from = cards.indexOf(card);
        if (!stopped && target != from) {
            cards.remove(from);
            cards.add(target, card);
            requestLayout();
            List<Device> devices = new ArrayList<>();
            for (Card one : cards) {
                devices.add(one.device);
            }
            listener.onOrder(devices);
        }
        run();
    }

    // The movement

    private void run() {
        if (!moves) {
            moves = true;
            invalidate();
        }
        if (!runs) {
            runs = true;
            frameTime = 0;
            Choreographer.getInstance().postFrameCallback(frame);
        }
    }

    /** Once for every picture of the display, so 60, 90 or 120 times a second. */
    private void step(long nanos) {
        if (!runs) {
            return;
        }
        float seconds = frameTime == 0 ? 1 / 120f : Math.max(0, Math.min(0.05f, (nanos - frameTime) / 1e9f));
        frameTime = nanos;
        float[] places = places(cards);
        for (int i = 0; i < cards.size(); i++) {
            cards.get(i).toX = places[2 * i];
            cards.get(i).toY = places[2 * i + 1];
        }
        boolean rests = lifted == null || !drag(places, seconds);
        for (Card card : cards) {
            boolean up = card == lifted;
            float speed = up ? FINGER : card.lift() > 0.02f ? HOME : ASIDE;
            float ease = (float) Math.exp(-speed * seconds);
            // A spring that never swings back.
            float away = card.x - card.toX;
            float pull = card.speedX + speed * away;
            card.x = card.toX + (away + pull * seconds) * ease;
            card.speedX = (card.speedX - speed * pull * seconds) * ease;
            away = card.y - card.toY;
            pull = card.speedY + speed * away;
            card.y = card.toY + (away + pull * seconds) * ease;
            card.speedY = (card.speedY - speed * pull * seconds) * ease;
            ease = (float) Math.exp(-LIFT * seconds);
            away = card.lift() - (up ? 1 : 0);
            pull = card.liftSpeed + LIFT * away;
            card.liftSpeed = (card.liftSpeed - LIFT * pull * seconds) * ease;
            float lift = (up ? 1 : 0) + (away + pull * seconds) * ease;
            card.setLift(lift < 0.004f && !up ? 0 : lift > 0.996f && up ? 1 : Math.min(1, lift));
            rests &= Math.abs(card.x - card.toX) < 0.5f && Math.abs(card.y - card.toY) < 0.5f
                    && Math.abs(card.speedY) < 20 && card.lift() == (up ? 1 : 0);
        }
        if (rests && lifted == null) {
            runs = false;
            moves = false;
            for (Card card : cards) {
                card.x = card.toX;
                card.y = card.toY;
                card.speedX = 0;
                card.speedY = 0;
                card.setTranslationY(0);
                if (columns > 1) {
                    card.setTranslationX(0);
                }
            }
            invalidate();
            return;
        }
        for (Card card : cards) {
            place(card);
        }
        if (rests) { // The finger holds still. Nothing to do until it moves.
            runs = false;
        } else {
            Choreographer.getInstance().postFrameCallback(frame);
        }
    }

    private static float smooth(float part) {
        float p = Math.max(0, Math.min(1, part));
        return p * p * p * (p * (6 * p - 15) + 10);
    }

    /** Says where all cards should be now. True while it scrolls. */
    private boolean drag(float[] places, float seconds) {
        boolean scrolls = scroll(seconds);
        int[] corner = new int[2];
        getLocationOnScreen(corner);
        float end = places[2 * cards.size()];
        int from = cards.indexOf(lifted);
        lifted.toX = columns == 1 ? 0 : fingerX - corner[0] - grabX;
        lifted.toY = Math.max(-20 * dp, Math.min(end - lifted.getHeight() + 20 * dp, fingerY - corner[1] - grabY));
        target = from;
        if (columns == 1) { // Each card makes room little by little.
            for (int i = 0; i < cards.size(); i++) {
                Card card = cards.get(i);
                float home = places[2 * i + 1];
                if (i > from) {
                    float part = (lifted.y + lifted.getHeight() - home) / card.getHeight();
                    card.toY = home - lifted.getHeight() * smooth(part);
                    target = part > 0.5f ? i : target;
                } else if (i < from) {
                    float part = (home + card.getHeight() - lifted.y) / card.getHeight();
                    card.toY = home + lifted.getHeight() * smooth(part);
                    target = part > 0.5f ? Math.min(target, i) : target;
                }
            }
            return scrolls;
        }
        double least = Double.MAX_VALUE;
        for (int i = 0; i < cards.size(); i++) {
            double away = Math.hypot(places[2 * i] - lifted.x, places[2 * i + 1] - lifted.y);
            if (away < least) {
                least = away;
                target = i;
            }
        }
        List<Card> after = new ArrayList<>(cards);
        after.remove(from);
        after.add(target, lifted);
        float[] next = places(after);
        for (int i = 0; i < after.size(); i++) {
            if (after.get(i) != lifted) {
                after.get(i).toX = next[2 * i];
                after.get(i).toY = next[2 * i + 1];
            }
        }
        return scrolls;
    }

    /** Scrolls while a card is held near the top or the bottom. */
    private boolean scroll(float seconds) {
        View parent = (View) getParent();
        if (parent instanceof ScrollView) {
            int[] corner = new int[2];
            parent.getLocationOnScreen(corner);
            float edge = 50 * dp;
            int way = fingerY < corner[1] + edge ? -1 : fingerY > corner[1] + parent.getHeight() - edge ? 1 : 0;
            if (way != 0 && parent.canScrollVertically(way)) {
                parent.scrollBy(0, Math.round(way * 400 * dp * seconds));
                return true;
            }
        }
        return false;
    }
}
